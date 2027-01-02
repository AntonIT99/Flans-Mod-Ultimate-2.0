package com.flansmodultimate.client.particle;

import com.flansmodultimate.FlansModParticles;
import com.flansmodultimate.client.outside.OutsideScene;
import com.flansmodultimate.client.outside.SceneLocal;
import com.flansmodultimate.common.FlanParticles;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.platform.client.ParticlePlatform;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.ConcurrentHashMap;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ParticleHelper
{
    /** Simultaneous sustained emissions, so a barrage cannot stack unbounded emitters. */
    private static final int MAX_ACTIVE_EMITTERS = 16;
    /** Smoke-launcher shells in flight at once, the cap the server used to keep per vehicle. */
    private static final int MAX_SMOKE_SHELLS = 64;
    /** Reported when no particle was created, so a caller cannot mistake it for a lifetime. */
    private static final int NO_PARTICLE = -1;
    /**
     * Wave interval used when the opening wave produced nothing to measure, roughly the life of a
     * vanilla explosion puff. That happens when the burst was culled for distance or ran into the
     * per-tick particle budget, which a barrage can do; the emission still has to register or the
     * whole effect is lost rather than just its first wave.
     */
    private static final int FALLBACK_WAVE_INTERVAL_TICKS = 8;

    private static final Map<String, Optional<ParticleOptions>> PARTICLE_OPTIONS_CACHE = new ConcurrentHashMap<>();
    private static final SceneLocal<List<SustainedEmission>> ACTIVE_EMISSIONS = new SceneLocal<>(ArrayList::new);
    private static final SceneLocal<List<SmokeShell>> SMOKE_SHELLS = new SceneLocal<>(ArrayList::new);
    /** Fixed separate ceiling: client cosmetic budgets cannot starve tactical concealment. */
    private static final int MAX_TACTICAL_SMOKE_PER_TICK = 128;
    private static ClientLevel tacticalSmokeLevel;
    private static long tacticalSmokeTick = Long.MIN_VALUE;
    private static int tacticalSmokeCreated;
    private static long particleBudgetTick = Long.MIN_VALUE;
    private static int particlesCreatedThisTick;
    private static final SceneLocal<AtomicReference<ClientLevel>> EMISSION_LEVEL = new SceneLocal<>(AtomicReference::new);
    private static final SceneLocal<Map<Entity, List<Particle>>> OWNED_COLUMNS = new SceneLocal<>(HashMap::new);
    /** Natural range of the effect currently spawning inside {@link #withLandmarkRange}, or zero outside one. */
    private static double landmarkRangeOverride;

    /**
     * Runs {@code spawner} with every particle it creates treated as part of a landmark drawn to
     * {@code range}, so a heavy explosion's fireball and smoke are seen as far as its column. A
     * range no longer than an ordinary particle's changes nothing. Client thread only.
     */
    @SuppressWarnings("java:S2696") // Scoped client-thread state, restored in finally.
    public static void withLandmarkRange(double range, Runnable spawner)
    {
        double previous = landmarkRangeOverride;
        landmarkRangeOverride = Math.max(previous, range);
        try
        {
            spawner.run();
        }
        finally
        {
            landmarkRangeOverride = previous;
        }
    }

    /**
     * Spawns a sub-particle from inside another particle's tick, honouring this mod's particle
     * render distance rather than vanilla's.
     * <p>
     * {@code ClientLevel.addParticle} routes through {@code LevelRenderer.addParticleInternal},
     * which discards anything more than 32 blocks from the camera. That budget suits an ambient
     * torch flame, but several of this mod's particles are only a controller whose whole visible
     * effect is the sub-particles it emits - the vehicle smoke launcher is the clearest case, as
     * its cloud is entirely the exhaust that {@code BigSmokeParticle} gives off - so under vanilla's
     * cull a smoke screen simply did not exist beyond 32 blocks, which is well inside the range it
     * is deployed at. Going straight to the particle engine lifts that, and {@link #shouldSpawn}
     * still applies the configured render distance, the distance density falloff and the per-tick
     * budget, so the cost stays bounded by the client's own settings instead of a fixed number.
     */
    public static void spawnSubParticle(ParticleOptions options, double x, double y, double z, double vx, double vy, double vz)
    {
        if (shouldSpawn(x, y, z))
            Minecraft.getInstance().particleEngine.createParticle(options, x, y, z, vx, vy, vz);
    }

    /** Child puffs of the bounded vehicle smoke controller use the same protected path as smoke grenades. */
    static void spawnTacticalSmokeSubParticle(ParticleOptions options, double x, double y, double z)
    {
        if (shouldSpawnTacticalSmoke(x, y, z))
            Minecraft.getInstance().particleEngine.createParticle(options, x, y, z, 0D, 0D, 0D);
    }

    @SuppressWarnings("java:S2696") // Fixed allowance belongs to the client level and tick.
    private static boolean shouldSpawnTacticalSmoke(double x, double y, double z)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
            return false;
        // The packet's server range determines availability; local graphics cannot shorten its useful range.
        double range = Math.max(DEFAULT_PARTICLE_RANGE, ModCommonConfig.smokeParticlesRange());
        if (distanceSquaredToCamera(minecraft, x, y, z) > range * range)
            return false;
        long tick = minecraft.level.getGameTime();
        if (tacticalSmokeLevel != minecraft.level || tacticalSmokeTick != tick)
        {
            tacticalSmokeLevel = minecraft.level;
            tacticalSmokeTick = tick;
            tacticalSmokeCreated = 0;
        }
        if (tacticalSmokeCreated >= MAX_TACTICAL_SMOKE_PER_TICK)
            return false;
        tacticalSmokeCreated++;
        return true;
    }

    /** As {@link #spawnSubParticle(ParticleOptions, double, double, double, double, double, double)}, at rest. */
    public static void spawnSubParticle(ParticleOptions options, double x, double y, double z)
    {
        spawnSubParticle(options, x, y, z, 0.0D, 0.0D, 0.0D);
    }

    /** Starts a column that follows its wreck and can be canceled when an external entity respawns or changes model. */
    public static void spawnOwnedColumn(String name, Entity owner, Vec3 at, float scale)
    {
        Particle particle = createFromString(name, at.x, at.y, at.z, 0D, 0D, 0D, scale, 1F);
        if (particle instanceof LegacyEffectParticle column)
        {
            column.follow(owner);
            OWNED_COLUMNS.get().computeIfAbsent(owner, ignored -> new ArrayList<>()).add(column);
        }
    }

    public static void cancelOwnedColumns(Entity owner)
    {
        List<Particle> particles = OWNED_COLUMNS.get().remove(owner);
        if (particles != null)
            particles.forEach(Particle::remove);
    }

    public static void spawnFromString(String s, double x, double y, double z, double vx, double vy, double vz, float scale)
    {
        spawnFromString(s, x, y, z, vx, vy, vz, scale, 1.0F);
    }

    public static void spawnFromString(String s, double x, double y, double z, double vx, double vy, double vz, float scale, float lifetimeScale)
    {
        spawnMeasured(s, x, y, z, vx, vy, vz, scale, lifetimeScale);
    }

    /**
     * Spawns one particle and reports the lifetime it ended up with, which is what lets a sustained
     * emission pace its waves against the particle actually in play instead of an assumed figure.
     *
     * @return the particle's lifetime in ticks, or {@link #NO_PARTICLE} when none was created
     */
    private static int spawnMeasured(String s, double x, double y, double z, double vx, double vy, double vz, float scale, float lifetimeScale)
    {
        Particle particle = createFromString(s, x, y, z, vx, vy, vz, scale, lifetimeScale);
        return particle == null ? NO_PARTICLE : particle.getLifetime();
    }

    /** Creates a particle through the shared budget, allowing a smoke source to retain ownership of it. */
    @Nullable
    @SuppressWarnings("java:S107") // Mirrors the existing particle API's position, velocity, scale and lifetime options.
    static Particle createFromString(String s, double x, double y, double z, double vx, double vy, double vz, float scale, float lifetimeScale)
    {
        return createFromString(s, x, y, z, vx, vy, vz, scale, lifetimeScale, false);
    }

    /** Tactical smoke has its own bounded source allowances and must survive client graphics reductions. */
    @Nullable
    @SuppressWarnings("java:S107") // Matches the existing position, velocity and scale particle API.
    static Particle createTacticalSmoke(String type, double x, double y, double z, double vx, double vy, double vz, float scale)
    {
        return createFromString(type, x, y, z, vx, vy, vz, scale, 1F, true);
    }

    @Nullable
    @SuppressWarnings("java:S107") // Same particle API with a separate path for bounded tactical smoke sources.
    private static Particle createFromString(String s, double x, double y, double z, double vx, double vy, double vz, float scale, float lifetimeScale, boolean tacticalSmoke)
    {
        String normalized = normalize(s);
        if (normalized == null)
        {
            warnCouldNotParse(s);
            return null;
        }

        boolean landmark = normalized.equals(FlanParticles.FM_NU_FLASH) || normalized.equals(FlanParticles.FM_TANK_DEATH) || normalized.equals(FlanParticles.FM_SHIP_DEATH)
            || normalized.equals(FlanParticles.FM_NUKE);
        double range = landmark ? Math.max(320D, landmarkRangeOverride) : landmarkRangeOverride;
        boolean allowed;
        if (tacticalSmoke)
            allowed = shouldSpawnTacticalSmoke(x, y, z);
        else
            allowed = range > DEFAULT_PARTICLE_RANGE ? shouldSpawnLandmark(x, y, z, range) : shouldSpawn(x, y, z);
        if (!allowed)
            return null;

        Optional<LegacyResourceRequest> legacyRequest = LegacyResourceRequest.parse(normalized, false);
        if (legacyRequest.isPresent())
        {
            Particle particle = spawnLegacyResourceParticle(legacyRequest.get(), BlockPos.containing(x, y, z), x, y, z, vx, vy, vz, scale, lifetimeScale);
            if (particle == null)
                warnCouldNotParse(s);
            return particle;
        }

        // Legacy entity-effect particles take their colour from the velocity, so they are not cached by name.
        Optional<ParticleOptions> opt = switch (normalized)
        {
            case FlanParticles.MOB_SPELL -> Optional.of(ParticlePlatform.entityEffect(false, vx, vy, vz));
            case FlanParticles.MOB_SPELL_AMBIENT -> Optional.of(ParticlePlatform.entityEffect(true, vx, vy, vz));
            default -> PARTICLE_OPTIONS_CACHE.computeIfAbsent(FlanParticles.withoutColour(normalized), ParticleHelper::toNamedOptions);
        };
        if (opt.isEmpty())
        {
            warnCouldNotParse(s);
            return null;
        }

        Particle particle = Minecraft.getInstance().particleEngine.createParticle(opt.get(), x, y, z, vx, vy, vz);
        if (particle == null)
            return null;

        FlanParticles.colour(normalized).ifPresent(colour -> particle.setColor(((colour >> 16) & 0xFF) / 255F, ((colour >> 8) & 0xFF) / 255F, (colour & 0xFF) / 255F));
        scaleParticle(particle, scale);
        scaleLifetime(particle, lifetimeScale);
        return particle;
    }

    /**
     * Emits {@code burstSize} particles now and then keeps topping them up for {@code durationTicks},
     * so the effect stays on screen for the whole duration while each individual particle still runs
     * its own animation at its own natural speed. Stretching one particle's lifetime instead would
     * slow its animation to a crawl; replacing it as it expires keeps the motion looking right.
     */
    public static void spawnSustained(String particleType, double x, double y, double z, double spread, double drift, float scale, int burstSize, int durationTicks, float lifetimeScale)
    {
        spawnSustained(particleType, particleType, 0, x, y, z, spread, drift, scale, burstSize, durationTicks, lifetimeScale);
    }

    /**
     * As {@link #spawnSustained(String, double, double, double, double, double, float, int, int, float)},
     * but waves emitted before {@code hotTicks} use {@code hotParticleType}. That is how a fireball
     * burns as fire first and then cools to smoke without either sprite being stretched.
     */
    public static void spawnSustained(String hotParticleType, String particleType, int hotTicks, double x, double y, double z, double spread, double drift, float scale, int burstSize,
        int durationTicks, float lifetimeScale)
    {
        String opening = hotTicks > 0 ? hotParticleType : particleType;
        int puffLifetime = emitWave(opening, x, y, z, spread, drift, scale, burstSize, lifetimeScale);
        if (ACTIVE_EMISSIONS.get().size() >= MAX_ACTIVE_EMITTERS)
            return;

        // Each wave replaces the one before it as its puffs die, so the interval is the lifetime
        // the particles actually got rather than an assumed one. The vanilla explosion puff lives
        // well under ten ticks, so pacing waves against a guess either thins the fireball out to
        // nothing or piles particles up; asking the particle itself cannot drift either way.
        int waveInterval = puffLifetime > 0 ? puffLifetime : FALLBACK_WAVE_INTERVAL_TICKS;
        if (durationTicks <= waveInterval)
            return;

        ACTIVE_EMISSIONS.get().add(new SustainedEmission(hotParticleType, particleType, hotTicks, x, y, z, spread, drift, scale, burstSize, durationTicks, waveInterval, lifetimeScale));
    }

    /**
     * Fires a vehicle smoke-launcher shell. It trails smoke as it flies and bursts into a cloud
     * once its fuse runs out, all simulated here from the single launch the server sends.
     */
    public static void launchSmokeShell(double x, double y, double z, double vx, double vy, double vz, int fuseTicks)
    {
        if (SMOKE_SHELLS.get().size() < MAX_SMOKE_SHELLS)
            SMOKE_SHELLS.get().add(new SmokeShell(x, y, z, vx, vy, vz, fuseTicks));
    }

    /** Advances every sustained emission, smoke shell and staged explosion. Driven from the client tick. */
    @SuppressWarnings("java:S2696") // Simulations belong to the active client level.
    public static void tick()
    {
        ClientLevel activeLevel = Minecraft.getInstance().level;
        if (EMISSION_LEVEL.get().get() != activeLevel)
        {
            ACTIVE_EMISSIONS.get().clear();
            SMOKE_SHELLS.get().clear();
            OWNED_COLUMNS.get().values().forEach(particles -> particles.forEach(Particle::remove));
            OWNED_COLUMNS.get().clear();
            particleBudgetTick = Long.MIN_VALUE;
            particlesCreatedThisTick = 0;
            EMISSION_LEVEL.get().set(activeLevel);
        }
        OWNED_COLUMNS.get().values().forEach(particles -> particles.removeIf(particle -> !particle.isAlive()));
        OWNED_COLUMNS.get().entrySet().removeIf(entry -> entry.getValue().isEmpty());
        if (!OutsideScene.isActive())
            LockOnMarkers.tick();
        LegacyEffectParticle.useLevel(Minecraft.getInstance().level);
        ParticleWind.tick();
        SmokeClouds.tick();
        ExplosionSpectacle.tick();
        if (ACTIVE_EMISSIONS.get().isEmpty() && SMOKE_SHELLS.get().isEmpty())
            return;

        if (Minecraft.getInstance().level == null)
        {
            ACTIVE_EMISSIONS.get().clear();
            SMOKE_SHELLS.get().clear();
            return;
        }

        ACTIVE_EMISSIONS.get().removeIf(SustainedEmission::tick);
        SMOKE_SHELLS.get().removeIf(SmokeShell::tick);
    }

    /** @return the longest lifetime any particle of this wave got, or {@link #NO_PARTICLE} if none spawned */
    private static int emitWave(String particleType, double x, double y, double z, double spread, double drift, float scale, int count, float lifetimeScale)
    {
        RandomSource random = Minecraft.getInstance().level == null ? RandomSource.create() : Minecraft.getInstance().level.random;

        int longestLifetime = NO_PARTICLE;
        for (int i = 0; i < count; i++)
        {
            double ox = x + random.nextGaussian() * spread;
            double oy = y + random.nextGaussian() * spread * 0.6D;
            double oz = z + random.nextGaussian() * spread;

            double vx = random.nextGaussian() * drift;
            double vy = Math.abs(random.nextGaussian()) * drift;
            double vz = random.nextGaussian() * drift;

            longestLifetime = Math.max(longestLifetime, spawnMeasured(particleType, ox, oy, oz, vx, vy, vz, scale, lifetimeScale));
        }
        return longestLifetime;
    }

    /** The flight the server used to simulate for each shell: gravity, drag, a puff every third tick. */
    private static final class SmokeShell
    {
        private static final double GRAVITY = 0.04D;
        private static final double DRAG = 0.99D;
        private static final int TRAIL_INTERVAL_TICKS = 3;

        private double x;
        private double y;
        private double z;
        private double vx;
        private double vy;
        private double vz;
        private int ticks;

        private SmokeShell(double x, double y, double z, double vx, double vy, double vz, int ticks)
        {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.ticks = ticks;
        }

        /** @return true once the shell has burst and should be dropped */
        private boolean tick()
        {
            x += vx;
            y += vy;
            z += vz;
            vx *= DRAG;
            vy = (vy - GRAVITY) * DRAG;
            vz *= DRAG;
            if (--ticks > 0)
            {
                if (ticks % TRAIL_INTERVAL_TICKS == 0)
                    spawnFromString(FlanParticles.FM_SMOKE, x, y, z, 0D, 0D, 0D, 1F);
                return false;
            }
            createTacticalSmoke(FlanParticles.FM_SMOKE_SHELL, x, y, z, 0D, 0.01D, 0D, 1F);
            createTacticalSmoke(FlanParticles.FM_SMOKE_BURST, x, y, z, 0D, 0D, 0D, 1F);
            createTacticalSmoke(FlanParticles.FM_BIG_SMOKE, x, y, z, 0D, 0D, 0D, 1F);
            return true;
        }
    }

    private static final class SustainedEmission
    {
        private final String hotParticleType;
        private final String particleType;
        private final int hotTicks;
        private final double x;
        private final double y;
        private final double z;
        private final double spread;
        private final double drift;
        private final float scale;
        private final int waveSize;
        private final int durationTicks;
        private final float lifetimeScale;
        private int nextWaveAge;
        private int age;

        private SustainedEmission(String hotParticleType, String particleType, int hotTicks, double x, double y, double z, double spread, double drift, float scale, int waveSize, int durationTicks,
            int firstWaveInterval, float lifetimeScale)
        {
            this.hotParticleType = hotParticleType;
            this.particleType = particleType;
            this.hotTicks = hotTicks;
            this.x = x;
            this.y = y;
            this.z = z;
            this.spread = spread;
            this.drift = drift;
            this.scale = scale;
            this.waveSize = waveSize;
            this.durationTicks = durationTicks;
            this.nextWaveAge = firstWaveInterval;
            this.lifetimeScale = lifetimeScale;
        }

        /** @return true once this emission is finished and should be dropped */
        private boolean tick()
        {
            age++;
            if (age >= nextWaveAge && age < durationTicks)
            {
                // Paced by each wave's own particles, since the hot and cool sprites live for
                // different lengths of time and one fixed interval would leave gaps or pile-ups.
                String type = age < hotTicks ? hotParticleType : particleType;
                int lifetime = emitWave(type, x, y, z, spread, drift, scale, waveSize, lifetimeScale);
                nextWaveAge = age + (lifetime > 0 ? lifetime : FALLBACK_WAVE_INTERVAL_TICKS);
            }
            return age >= durationTicks;
        }
    }

    public static void spawnFromString(String s, BlockState state, BlockPos sourcePos, double x, double y, double z, double vx, double vy, double vz, float scale)
    {
        if (!shouldSpawn(x, y, z))
            return;

        String normalized = normalize(s);
        if (normalized == null)
        {
            warnCouldNotParse(s);
            return;
        }

        Optional<LegacyResourceRequest> request = LegacyResourceRequest.parse(normalized, true);
        if (request.isEmpty() || request.get().kind() == LegacyResourceKind.ICON_CRACK)
        {
            warnCouldNotParse(s);
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
            return;

        LegacyBlockParticle.Variant variant = request.get().kind() == LegacyResourceKind.BLOCK_DUST ? LegacyBlockParticle.Variant.DUST : LegacyBlockParticle.Variant.CRACK;
        addParticle(LegacyBlockParticle.create(minecraft.level, state, sourcePos, variant, x, y, z, vx, vy, vz), scale, 1.0F);
    }

    @Nullable
    private static Particle spawnLegacyResourceParticle(LegacyResourceRequest request, BlockPos sourcePos, double x, double y, double z, double vx, double vy, double vz, float scale,
        float lifetimeScale)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
            return null;

        ClientLevel level = minecraft.level;
        switch (request.kind())
        {
            case ICON_CRACK :
            {
                return getLegacyItemStack(request.resourceId()).map(stack -> addParticle(new LegacyItemParticle(level, stack, x, y, z, vx, vy, vz), scale, lifetimeScale)).orElse(null);
            }
            case BLOCK_CRACK, BLOCK_DUST :
            {
                Optional<BlockState> state = ModUtils.getBlockState(request.resourceId());
                if (state.isEmpty())
                    return null;
                LegacyBlockParticle.Variant variant = request.kind() == LegacyResourceKind.BLOCK_DUST ? LegacyBlockParticle.Variant.DUST : LegacyBlockParticle.Variant.CRACK;
                return addParticle(LegacyBlockParticle.create(level, state.get(), sourcePos, variant, x, y, z, vx, vy, vz), scale, lifetimeScale);
            }
        }
        return null;
    }

    @Nullable
    private static Particle addParticle(Particle particle, float scale, float lifetimeScale)
    {
        if (particle == null)
            return null;
        scaleParticle(particle, scale);
        scaleLifetime(particle, lifetimeScale);
        Minecraft.getInstance().particleEngine.add(particle);
        return particle;
    }

    private static void scaleParticle(Particle particle, float scale)
    {
        if (particle != null && scale != 1.0F)
            particle.scale(scale);
    }

    /**
     * Shortens or extends how long a particle lives without touching how fast it animates. A sprite
     * told to live ten times longer by stretching its own animation just crawls; cutting its
     * lifetime short instead simply ends it early, which is exactly how a brief detonation should
     * clear. The floor of one tick keeps a heavily shortened particle visible for a frame rather
     * than having it vanish before it is ever drawn.
     */
    private static void scaleLifetime(Particle particle, float lifetimeScale)
    {
        if (Float.isFinite(lifetimeScale) && lifetimeScale > 0F && lifetimeScale != 1.0F)
            particle.setLifetime(Math.max(1, Math.round(particle.getLifetime() * lifetimeScale)));
    }

    /**
     * How far an ordinary Flan's Mod particle is drawn at a {@code particleDistanceScale} of one.
     * Larger effects declare their own, longer natural distance; the config scales every one of
     * them alike rather than capping them all at one number.
     */
    public static final double DEFAULT_PARTICLE_RANGE = 128.0D;

    private static boolean shouldSpawn(double x, double y, double z)
    {
        return shouldSpawn(x, y, z, DEFAULT_PARTICLE_RANGE, true);
    }

    /**
     * As {@link #shouldSpawn}, for a particle large enough to be a landmark: an explosion's rising
     * column or mushroom cap is meant to be seen from across the map, which is exactly the range at
     * which ordinary particles are dropped. Such a particle has {@code landmarkRange} as its natural
     * distance, never less than an ordinary particle's, and is not thinned with distance - a handful
     * of puffs tens of blocks wide is not the swarm of distant specks that thinning exists to remove,
     * and thinning it leaves a column with holes in it. The per-tick budget still applies.
     */
    public static boolean shouldSpawnLandmark(double x, double y, double z, double landmarkRange)
    {
        return shouldSpawn(x, y, z, Math.max(DEFAULT_PARTICLE_RANGE, landmarkRange), false);
    }

    /**
     * As {@link #shouldSpawnLandmark}, for an ordinary effect with its own natural distance: it thins with distance
     * toward the edge of that range like any other particle.
     */
    public static boolean shouldSpawnEffect(double x, double y, double z, double naturalRange)
    {
        return shouldSpawn(x, y, z, naturalRange, true);
    }

    /**
     * Whether a particle at this position should be created.
     *
     * @param naturalRange
     *            how far this kind of effect is drawn at a distance scale of one
     * @param thinWithDistance
     *            whether the effect loses density toward the edge of its range
     */
    private static boolean shouldSpawn(double x, double y, double z, double naturalRange, boolean thinWithDistance)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null)
            return false;

        ModClientConfig config = ModClientConfig.get();
        double scale = config == null ? 1.0D : config.particleDistanceScale;
        double fullDensityShare = config == null ? 0.25D : config.fullParticleDensityShare;
        double distantDensity = config == null ? 0.25D : config.distantParticleDensity;

        double range = naturalRange * scale;
        double distanceSquared = distanceSquaredToCamera(minecraft, x, y, z);
        if (distanceSquared > range * range)
            return false;

        double fullDensityDistance = range * fullDensityShare;
        if (thinWithDistance && distanceSquared > fullDensityDistance * fullDensityDistance && range > fullDensityDistance)
        {
            double distance = Math.sqrt(distanceSquared);
            double progress = (distance - fullDensityDistance) / (range - fullDensityDistance);
            double density = 1D + (distantDensity - 1D) * progress;
            if (level.random.nextDouble() > density)
                return false;
        }

        return takeFromBudget(level, config);
    }

    private static double distanceSquaredToCamera(Minecraft minecraft, double x, double y, double z)
    {
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        double dx = x - camera.x;
        double dy = y - camera.y;
        double dz = z - camera.z;
        return dx * dx + dy * dy + dz * dz;
    }

    private static boolean takeFromBudget(ClientLevel level, @Nullable ModClientConfig config)
    {
        int tickBudget = config == null ? 128 : config.maxFlansParticlesPerTick;
        long gameTime = level.getGameTime();
        if (particleBudgetTick != gameTime)
        {
            particleBudgetTick = gameTime;
            particlesCreatedThisTick = 0;
        }
        if (particlesCreatedThisTick >= tickBudget)
            return false;

        particlesCreatedThisTick++;
        return true;
    }

    private static Optional<ItemStack> getLegacyItemStack(String resourceId)
    {
        Optional<ItemStack> exact = ModUtils.getItemStack(resourceId);
        if (exact.isPresent())
            return exact;

        // Legacy syntax optionally appended a numeric damage/metadata value.
        // Trying the complete ID first keeps modern IDs containing underscores
        // unambiguous (for example minecraft:iron_sword).
        int separator = resourceId.lastIndexOf('_');
        if (separator <= 0 || separator == resourceId.length() - 1)
            return Optional.empty();

        try
        {
            int damage = Integer.parseInt(resourceId.substring(separator + 1));
            return ModUtils.getItemStack(resourceId.substring(0, separator)).map(stack ->
            {
                stack.setDamageValue(damage);
                return stack;
            });
        }
        catch (NumberFormatException ignored)
        {
            return Optional.empty();
        }
    }

    /**
     * Accepts both the full content pack name and its short form, so "flare" spawns
     * the same particle as "flansmod.flare".
     */
    @Nullable
    private static String normalize(String raw)
    {
        return FlanParticles.resolve(raw).orElse(null);
    }

    private static void warnCouldNotParse(String s)
    {
        FlansLog.log.warn("Could not parse particle options from string: '{}'", s);
    }

    private enum LegacyResourceKind
    {
        ICON_CRACK(FlanParticles.ICON_CRACK), BLOCK_CRACK(FlanParticles.BLOCK_CRACK), BLOCK_DUST(FlanParticles.BLOCK_DUST);

        private final String commandName;

        LegacyResourceKind(String commandName)
        {
            this.commandName = commandName;
        }
    }

    private record LegacyResourceRequest(LegacyResourceKind kind, String resourceId)
    {
        private static Optional<LegacyResourceRequest> parse(String s, boolean allowBareName)
        {
            for (LegacyResourceKind kind : LegacyResourceKind.values())
            {
                if (allowBareName && s.equals(kind.commandName))
                    return Optional.of(new LegacyResourceRequest(kind, ""));

                String prefix = kind.commandName + "_";
                if (s.startsWith(prefix) && s.length() > prefix.length())
                    return Optional.of(new LegacyResourceRequest(kind, s.substring(prefix.length())));
            }
            return Optional.empty();
        }
    }

    // A flat table of legacy particle names is clearer than splitting it up.
    @SuppressWarnings("java:S1479")
    private static Optional<ParticleOptions> toNamedOptions(String s)
    {
        return switch (s)
        {
            case FlanParticles.FM_BLOOD -> Optional.of(FlansModParticles.legacyBloodParticle.get());
            case FlanParticles.FM_OVERKILL -> Optional.of(FlansModParticles.legacyOverkillParticle.get());
            case FlanParticles.FM_TANK_DEATH -> Optional.of(FlansModParticles.legacyTankDeathParticle.get());
            case FlanParticles.FM_SHIP_DEATH -> Optional.of(FlansModParticles.legacyShipDeathParticle.get());
            case FlanParticles.FM_NUKE -> Optional.of(FlansModParticles.legacyNukeParticle.get());
            case FlanParticles.FM_SMOKE_SHELL -> Optional.of(FlansModParticles.legacySmokeShellParticle.get());
            case FlanParticles.FM_MUSTARD -> Optional.of(FlansModParticles.legacyMustardParticle.get());
            case FlanParticles.FM_CHLORINE -> Optional.of(FlansModParticles.legacyChlorineParticle.get());
            case FlanParticles.FM_WATER -> Optional.of(FlansModParticles.legacyWaterParticle.get());
            case FlanParticles.FM_WATER_MINI -> Optional.of(FlansModParticles.legacyWaterMiniParticle.get());
            case FlanParticles.FM_SHIP_SMOKE -> Optional.of(FlansModParticles.legacyShipSmokeParticle.get());
            case FlanParticles.FM_GUN_SMOKE -> Optional.of(FlansModParticles.legacyGunSmokeParticle.get());
            case FlanParticles.FM_POWDER_SMOKE -> Optional.of(FlansModParticles.powderSmokeParticle.get());
            case FlanParticles.FM_LOCKED -> Optional.of(FlansModParticles.legacyLockedParticle.get());
            case FlanParticles.FM_FLASHER -> Optional.of(FlansModParticles.legacyFlasherParticle.get());
            case FlanParticles.FM_NU_FLASH -> Optional.of(FlansModParticles.legacyNuFlashParticle.get());
            case FlanParticles.FM_NU_MUZZLE -> Optional.of(FlansModParticles.legacyNuMuzzleParticle.get());
            case FlanParticles.FM_NU_SPARK -> Optional.of(FlansModParticles.legacyNuSparkParticle.get());
            case FlanParticles.FM_CASING -> Optional.of(FlansModParticles.legacyCasingParticle.get());
            case FlanParticles.FM_TURRET_TEST -> Optional.of(FlansModParticles.legacyTurretTestParticle.get());
            case FlanParticles.FM_CLASSIC_MUZZLE -> Optional.of(FlansModParticles.classicMuzzleParticle.get());
            case FlanParticles.FM_GROUND_BLOOD -> Optional.of(FlansModParticles.groundBloodParticle.get());
            case FlanParticles.FM_GROUND_DUST -> Optional.of(FlansModParticles.groundDustParticle.get());
            case FlanParticles.FM_GLINT -> Optional.of(FlansModParticles.glintParticle.get());
            case FlanParticles.FM_MIST -> Optional.of(FlansModParticles.mistParticle.get());
            case FlanParticles.FM_ARC -> Optional.of(FlansModParticles.arcParticle.get());
            case FlanParticles.FM_AFTERBURN -> Optional.of(FlansModParticles.afterburnParticle.get());
            case FlanParticles.FM_BIG_SMOKE -> Optional.of(FlansModParticles.bigSmokeParticle.get());
            case FlanParticles.FM_DEBRIS_1 -> Optional.of(FlansModParticles.debris1Particle.get());
            case FlanParticles.FM_FIRE_EXPLOSION -> Optional.of(FlansModParticles.fireExplosionParticle.get());
            case FlanParticles.FM_FLARE -> Optional.of(FlansModParticles.flareParticle.get());
            case FlanParticles.FM_FLASH -> Optional.of(FlansModParticles.flashParticle.get());
            case FlanParticles.FM_FLAME -> Optional.of(FlansModParticles.fmFlameParticle.get());
            case FlanParticles.FM_TRACER -> Optional.of(FlansModParticles.fmTracerParticle.get());
            case FlanParticles.FM_TRACER_GREEN -> Optional.of(FlansModParticles.fmTracerGreenParticle.get());
            case FlanParticles.FM_TRACER_RED -> Optional.of(FlansModParticles.fmTracerRedParticle.get());
            case FlanParticles.FM_MUZZLE_FLASH -> Optional.of(FlansModParticles.fmMuzzleFlashParticle.get());
            case FlanParticles.FM_ROCKET_EXHAUST -> Optional.of(FlansModParticles.rocketExhaustParticle.get());
            case FlanParticles.FM_SMOKE -> Optional.of(FlansModParticles.fmSmokeParticle.get());
            case FlanParticles.FM_SMOKE_BURST -> Optional.of(FlansModParticles.smokeBurstParticle.get());
            case FlanParticles.FM_SMOKER, FlanParticles.FM_SMOKER_1 -> Optional.of(FlansModParticles.smokeGrenadeParticle.get());
            case FlanParticles.EXPLODE -> Optional.of(FlansModParticles.explodeParticle.get());
            case FlanParticles.RED_DUST -> Optional.of(new DustParticleOptions(DustParticleOptions.REDSTONE_PARTICLE_COLOR, 1.0F));
            case FlanParticles.HUGE_EXPLOSION -> Optional.of(ParticleTypes.EXPLOSION_EMITTER);
            case FlanParticles.LARGE_EXPLODE -> Optional.of(ParticleTypes.EXPLOSION);
            case FlanParticles.FIREWORKS_SPARK -> Optional.of(ParticleTypes.FIREWORK);
            case FlanParticles.BUBBLE -> Optional.of(ParticleTypes.BUBBLE);
            case FlanParticles.SPLASH -> Optional.of(ParticleTypes.SPLASH);
            case FlanParticles.WAKE -> Optional.of(ParticleTypes.FISHING);
            case FlanParticles.DROP -> Optional.of(ParticleTypes.FALLING_WATER); // or RAIN?
            case FlanParticles.DRIP_WATER -> Optional.of(ParticleTypes.DRIPPING_WATER);
            case FlanParticles.SUSPENDED -> Optional.of(ParticleTypes.UNDERWATER);
            case FlanParticles.DEPTH_SUSPEND -> Optional.of(ParticleTypes.UNDERWATER); // actually removed, no true equivalent
            case FlanParticles.TOWN_AURA -> Optional.of(ParticleTypes.ASH); // or MYCELIUM?
            case FlanParticles.CRIT -> Optional.of(ParticleTypes.CRIT);
            case FlanParticles.MAGIC_CRIT -> Optional.of(ParticleTypes.ENCHANTED_HIT);
            case FlanParticles.SMOKE -> Optional.of(ParticleTypes.SMOKE);
            case FlanParticles.LARGE_SMOKE -> Optional.of(ParticleTypes.LARGE_SMOKE);
            case FlanParticles.SPELL -> Optional.of(ParticleTypes.EFFECT);
            case FlanParticles.INSTANT_SPELL -> Optional.of(ParticleTypes.INSTANT_EFFECT);
            case FlanParticles.WITCH_MAGIC -> Optional.of(ParticleTypes.WITCH);
            case FlanParticles.DRIP_LAVA -> Optional.of(ParticleTypes.DRIPPING_LAVA);
            case FlanParticles.ANGRY_VILLAGER -> Optional.of(ParticleTypes.ANGRY_VILLAGER);
            case FlanParticles.HAPPY_VILLAGER -> Optional.of(ParticleTypes.HAPPY_VILLAGER);
            case FlanParticles.NOTE -> Optional.of(ParticleTypes.NOTE);
            case FlanParticles.PORTAL -> Optional.of(ParticleTypes.PORTAL);
            case FlanParticles.ENCHANTMENT_TABLE -> Optional.of(ParticleTypes.ENCHANT);
            case FlanParticles.FLAME -> Optional.of(ParticleTypes.FLAME);
            case FlanParticles.LAVA -> Optional.of(ParticleTypes.LAVA);
            case FlanParticles.CLOUD -> Optional.of(ParticleTypes.CLOUD);
            case FlanParticles.SNOWBALL_POOF -> Optional.of(ParticleTypes.ITEM_SNOWBALL);
            case FlanParticles.SNOW_SHOVEL -> Optional.of(ParticleTypes.POOF);
            case FlanParticles.SLIME -> Optional.of(ParticleTypes.ITEM_SLIME);
            case FlanParticles.HEART -> Optional.of(ParticleTypes.HEART);
            case FlanParticles.BARRIER -> Optional.of(new BlockParticleOption(ParticleTypes.BLOCK_MARKER, Blocks.BARRIER.defaultBlockState()));
            case FlanParticles.DROPLET -> Optional.of(ParticleTypes.FALLING_WATER);
            case FlanParticles.MOB_APPEARANCE -> Optional.of(ParticleTypes.ELDER_GUARDIAN);
            case FlanParticles.DRAGON_BREATH -> Optional.of(ParticleTypes.DRAGON_BREATH);
            case FlanParticles.END_ROD -> Optional.of(ParticleTypes.END_ROD);
            case FlanParticles.DAMAGE_INDICATOR -> Optional.of(ParticleTypes.DAMAGE_INDICATOR);
            case FlanParticles.SWEEP_ATTACK -> Optional.of(ParticleTypes.SWEEP_ATTACK);
            case FlanParticles.FALLING_DUST -> Optional.of(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()));
            case FlanParticles.SPIT -> Optional.of(ParticleTypes.SPIT);
            case FlanParticles.TOTEM -> Optional.of(ParticleTypes.TOTEM_OF_UNDYING);
            default -> toRegisteredParticleOptions(s);
        };
    }

    private static Optional<ParticleOptions> toRegisteredParticleOptions(String s)
    {
        // Registered particle IDs
        if (s.contains(":"))
        {
            return Optional.ofNullable(ResourceLocation.tryParse(s)).map(BuiltInRegistries.PARTICLE_TYPE::get).filter(ParticleOptions.class::isInstance).map(ParticleOptions.class::cast);
        }

        return Optional.of(ResourceLocation.fromNamespaceAndPath("minecraft", s)).map(BuiltInRegistries.PARTICLE_TYPE::get).filter(ParticleOptions.class::isInstance).map(ParticleOptions.class::cast);
    }
}
