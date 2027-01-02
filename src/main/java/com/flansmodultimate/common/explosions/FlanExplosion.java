package com.flansmodultimate.common.explosions;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.parts.IFlanPartTarget;
import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.ForeignBlast;
import com.flansmodultimate.common.abilities.AbilityBarrier;
import com.flansmodultimate.common.blockfront.BlockFrontVehicles;
import com.flansmodultimate.common.distant.DistantSync;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.armor.*;
import com.flansmodultimate.common.driveables.damage.DriveableDeflector;
import com.flansmodultimate.common.driveables.parts.PartBodies;
import com.flansmodultimate.common.driveables.parts.PartBody;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.outside.OutsideViews;
import com.flansmodultimate.common.tracksrivets.TankHits;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.common.world.ProtectedBlocks;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketFlanExplosionBlockParticles;
import com.flansmodultimate.network.client.effects.PacketFlanExplosionParticles;
import com.flansmodultimate.network.client.gun.PacketHitMarker;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.entity.EntityPlatform;
import com.flansmodultimate.util.ModUtils;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.*;

import java.util.*;

public class FlanExplosion extends Explosion
{
    protected static final double EXPLOSION_PARTICLE_RANGE = 256;
    protected static final float KNOCKBACK_MULTIPLAYER = 1F;
    /**
     * Largest crater carved in the same tick as the explosion. Anything bigger is handed to
     * {@link CraterCarver} to be carved over the following ticks.
     */
    protected static final float MAX_IMMEDIATE_CRATER_RADIUS = 24F;
    /** Upper bound on per-block burst particles in {@link #finalizeExplosion(boolean)}, independent of blocks destroyed. */
    protected static final int MAX_BLOCK_BURST_PARTICLES = 40;

    // Config
    protected final boolean causesFire;
    /** Whether the client draws this as a fire explosion; true for anything that ignites, and for burning vehicles. */
    protected final boolean fieryVisuals;
    protected final boolean breaksBlocks;
    protected final boolean canDamageSelf;

    // Core Context
    protected final Level level;
    protected final Vec3 center;
    protected final int smokeCount;
    protected final int debrisCount;
    protected final Stats stats;

    @Nullable
    protected final LivingEntity causingEntity;
    protected final Entity explosive;

    protected final ExplosionDamageCalculator damageCalculator;
    protected final List<BlockPos> affectedBlockPositions;
    protected final Map<Player, Vec3> hitPlayers = Maps.newHashMap();
    /** Set when the crater is too big for one tick; {@link #affectedBlockPositions} then only holds a sample of it. */
    @Nullable
    protected ExplosionCrater deferredCrater;
    @Nullable
    protected ExplosionCrater crater;

    /** How far an explosion is heard per block of blast radius. */
    public static final float SOUND_RANGE_PER_BLAST_BLOCK = 6F;
    /** Hearing distance of the smallest charges, and of detonations that do not explode at all. */
    public static final float MIN_SOUND_RANGE = 48F;

    /**
     * How far an explosion is heard, growing with its blast radius up to the configured
     * {@code explosionSoundRange}. Minecraft caps loudness at the source, so a sound's volume only
     * sets how far it carries: without this a hand grenade carried as far as a 10 t bomb.
     */
    public static float soundRange(Stats stats)
    {
        float maxRange = ModCommonConfig.get().explosionSoundRange();
        float reach = Math.max(stats.blastRadius(), stats.explosionRadius());
        float range = Float.isFinite(reach) ? Math.max(MIN_SOUND_RANGE, reach * SOUND_RANGE_PER_BLAST_BLOCK) : maxRange;
        return Math.min(range, maxRange);
    }

    /**
     * Stats of the Explosion
     *
     * @param explosionRadius
     *            radius of main explosion visuals (particles) and block breaking
     * @param explosionPower
     *            power of breaking blocks within explosion radius
     * @param blastRadius
     *            radius of overpressure hurting entities (blast)
     * @param fragRadius
     *            practical fragment query reach before the server cap
     * @param fragIntensity
     *            visual spark density
     * @param blastDamage
     *            max damage dealt to entities within blast radius
     * @param fragDamage
     *            peak damage before hit probability and energy loss
     * @param fragmentation
     *            casing-derived fragment count, energy retention and pattern
     */
    public record Stats(float explosionRadius, float explosionPower, float blastRadius, DamageStats blastDamage, float fragRadius, float fragIntensity, DamageStats fragDamage, float explosiveMassKg,
        FragmentationModel.Burst fragmentation)
    {
        public Stats(float explosionRadius, float explosionPower, float blastRadius, DamageStats blastDamage, float fragRadius, float fragIntensity, DamageStats fragDamage, float explosiveMassKg)
        {
            this(explosionRadius, explosionPower, blastRadius, blastDamage, fragRadius, fragIntensity, fragDamage, explosiveMassKg, FragmentationModel.Burst.NONE);
        }

        public Stats(float explosionRadius, float explosionPower, float blastRadius, DamageStats blastDamage, float fragRadius, float fragIntensity, DamageStats fragDamage)
        {
            this(explosionRadius, explosionPower, blastRadius, blastDamage, fragRadius, fragIntensity, fragDamage, 0F);
        }

        public Stats
        {
            if (!Float.isFinite(explosiveMassKg) || explosiveMassKg < 0F)
                explosiveMassKg = 0F;

            // Every radius is capped here, the one place all explosion statistics pass
            // through, so an extreme charge cannot ask the server to iterate a radius of
            // tens of thousands of blocks. The caps are a performance ceiling, not a
            // balance decision: the authored explosive mass stays honest, and a server
            // with the hardware for a larger detonation simply raises the config value.
            //
            // The two ceilings are deliberately separate because the work they bound is
            // not comparable. The crater radius drives the block-breaking ray march, which
            // is the expensive loop, so it gets the tighter maxExplosionRadius. The blast
            // and fragmentation radii only size an entity query, so they get the far more
            // generous maxBlastRadius and keep their full reach on conventional charges.
            float maxCraterRadius = (float) ModCommonConfig.maxExplosionRadius();
            if (Float.isFinite(maxCraterRadius) && maxCraterRadius > 0F)
                explosionRadius = Math.min(explosionRadius, maxCraterRadius);

            // How these radii grow with the charge, including the flattening that keeps a heavy
            // charge's damage radius plausible on Minecraft's scale, is ExplosionScaling's job:
            // it is applied where the radii are derived, so an authored legacy radius is taken
            // literally and only the caps below apply to it.
            float maxDamageRadius = (float) ModCommonConfig.maxBlastRadius();
            if (Float.isFinite(maxDamageRadius) && maxDamageRadius > 0F)
            {
                blastRadius = Math.min(blastRadius, maxDamageRadius);
                fragRadius = Math.min(fragRadius, maxDamageRadius);
            }
            if (fragmentation == null)
                fragmentation = FragmentationModel.Burst.NONE;
            // Ensure blastRadius >= explosionRadius
            if (blastRadius < explosionRadius)
                blastRadius = explosionRadius;
        }
    }

    public FlanExplosion(Level level, @Nullable Entity explosive, @Nullable LivingEntity causingEntity, ShootableType type, double x, double y, double z, boolean canDamageSelf)
    {
        this(level, explosive, causingEntity, type, x, y, z, type.getExplosionStats(explosive), canDamageSelf);
    }

    private FlanExplosion(Level level, @Nullable Entity explosive, @Nullable LivingEntity causingEntity, ShootableType type, double x, double y, double z, Stats stats, boolean canDamageSelf)
    {
        this(level, explosive, causingEntity, x, y, z, stats, type.getFireRadius() > 0, type.getFireRadius() > 0, shouldBreakBlocks(type, stats), type.getSmokeParticleCount(),
            type.getDebrisParticleCount(), canDamageSelf);
    }

    private static boolean shouldBreakBlocks(ShootableType type, Stats stats)
    {
        boolean globallyAllowed = FlansMod.teamsManager.isExplosionsBreakBlocks() && ModCommonConfig.get().explosionsBreakBlocks();
        boolean forcedNewExplosion = ModCommonConfig.get().forceNewExplosionsBreakBlocks() && stats.explosiveMassKg() > 0F;
        return globallyAllowed && (type.isExplosionBreaksBlocks() || forcedNewExplosion);
    }

    public FlanExplosion(Level level, @Nullable Entity explosive, @Nullable LivingEntity causingEntity, double x, double y, double z, Stats stats, boolean causesFire, boolean fieryVisuals,
        boolean breaksBlocks, int smokeCount, int debrisCount, boolean canDamageSelf)
    {
        super(level, explosive, x, y, z, stats.explosionRadius, causesFire, breaksBlocks ? Explosion.BlockInteraction.DESTROY : Explosion.BlockInteraction.KEEP);

        this.level = level;
        this.explosive = explosive;
        this.causingEntity = causingEntity;

        center = new Vec3(x, y, z);
        this.stats = stats;

        this.causesFire = causesFire;
        this.fieryVisuals = fieryVisuals || causesFire;
        this.breaksBlocks = breaksBlocks;
        this.smokeCount = smokeCount;
        this.debrisCount = debrisCount;
        this.canDamageSelf = canDamageSelf;

        affectedBlockPositions = Lists.newArrayList();
        damageCalculator = (explosive == null) ? new ExplosionDamageCalculator() : new EntityBasedExplosionDamageCalculator(explosive);

        if (!PlatformEvents.onExplosionStart(level, this))
        {
            explode();
            finalizeExplosion(true);
        }
    }

    /**
     * Does the first part of the explosion (destroy blocks)
     */
    @Override
    public void explode()
    {
        doBreakBlocks();
        doHurtEntities();
    }

    /**
     * Does the second part of the explosion (sound, particles, drop spawn)
     */
    @Override
    public void finalizeExplosion(boolean spawnParticles)
    {
        if (level.isClientSide)
            return;

        ServerLevel sl = (ServerLevel) level;
        // The light of the shield shows such a hit, and a fireball would hide it.
        boolean visible = spawnParticles && !(explosive instanceof Bullet bullet && bullet.getFiredShot() != null && bullet.getFiredShot().isSpentOnShield());

        // Game event
        level.gameEvent(GameEvent.EXPLODE, BlockPos.containing(center), GameEvent.Context.of(explosive != null ? explosive : causingEntity));

        // Sound broadcast (server-side playSound with null player broadcasts)
        level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, soundRange(stats) / 16F,
            (1.0F + (level.random.nextFloat() - level.random.nextFloat()) * 0.2F) * 0.7F);

        // The vanilla emitter is a fixed size whatever the charge, so it only helps where the
        // explosion is at least as big as the puffs it scatters. Below that it was the single
        // loudest thing on screen for a round that carries a few grams of filler, and it drowned
        // out the scaled flash and fireball that PacketFlanExplosionParticles now sends instead.
        // A fire explosion skips it too: its fireball is fire throughout, and grey puffs would undo that.
        if (visible && stats.explosionRadius >= 2.0F && !fieryVisuals)
            OutsideViews.showParticles(sl, ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1, 0, 0, 0, 0.0);

        // While the blocks still count towards the structure they are torn from.
        if (crater != null)
            crater.pushStructures(getToBlow());
        if (interactsWithBlocks())
        {
            for (BlockPos pos : getToBlow())
                blowUpBlock(pos);
            for (BlockPos pos : getToBlow())
                maybeIgnite(pos);

            // An explosion event handler that emptied the block list vetoed the whole crater.
            if (deferredCrater != null && !getToBlow().isEmpty())
                CraterCarver.start(this, deferredCrater, deferredCrater.chunksRefusedBy(getToBlow()));
        }

        if (visible)
        {
            PacketHandler.sendToAllAround(new PacketFlanExplosionBlockParticles(center, stats.explosionRadius, sampleBlockBurstPositions(worldBlockPositions())), center,
                Math.max(EXPLOSION_PARTICLE_RANGE, stats.explosionRadius), level.dimension());
            float visualRadius = ExplosionVisuals.visualRadius(stats.explosionRadius, stats.explosiveMassKg);
            // Heavy charges are drawn as landmarks, so they are sent as far as they can be seen.
            double particleRange = Math.max(Math.max(EXPLOSION_PARTICLE_RANGE, stats.blastRadius), ExplosionVisuals.landmarkRange(visualRadius));
            PacketHandler.sendToAllAround(new PacketFlanExplosionParticles(center, smokeCount, debrisCount, stats.blastRadius, visualRadius, stats.fragRadius, stats.fragIntensity,
                stats.fragmentation().fragmentCount(), stats.fragmentation().pattern(), fragmentDirection(), fieryVisuals), center, particleRange, level.dimension());
            DistantSync.onExplosion(sl, center, stats.explosionRadius, visualRadius, stats.blastRadius, fieryVisuals, particleRange);
        }
    }

    /**
     * A huge explosion can destroy thousands of blocks; sending one particle burst per block
     * would flood the network and the client's particle engine and buys nothing visually once
     * the craters are already packed with debris. Bigger explosions instead get a bounded
     * number of bursts scaled up in size client-side (see {@link PacketFlanExplosionBlockParticles}),
     * which reads as "one bigger blast" rather than "the same tiny burst, just more of them".
     */
    protected List<BlockPos> sampleBlockBurstPositions(List<BlockPos> positions)
    {
        if (positions.size() <= MAX_BLOCK_BURST_PARTICLES)
            return positions;

        List<BlockPos> sampled = new ArrayList<>(MAX_BLOCK_BURST_PARTICLES);
        float stride = positions.size() / (float) MAX_BLOCK_BURST_PARTICLES;
        for (int i = 0; i < MAX_BLOCK_BURST_PARTICLES; i++)
            sampled.add(positions.get(Mth.floor(i * stride)));
        return sampled;
    }

    /** Bursts are placed by world position, which a block of a moving structure does not have. */
    private List<BlockPos> worldBlockPositions()
    {
        ExplosionCrater traced = crater;
        if (traced == null || affectedBlockPositions.stream().noneMatch(traced::inStructure))
            return affectedBlockPositions;
        return affectedBlockPositions.stream().map(traced::burstPosition).toList();
    }

    @Override
    @NotNull
    public Map<Player, Vec3> getHitPlayers()
    {
        return hitPlayers;
    }

    @Override
    public void clearToBlow()
    {
        affectedBlockPositions.clear();
    }

    @Override
    @NotNull
    public List<BlockPos> getToBlow()
    {
        if (!breaksBlocks)
            return Collections.emptyList();
        return affectedBlockPositions;
    }

    protected void blowUpBlock(BlockPos pos)
    {
        BlockState state = level.getBlockState(pos);
        if (state.isAir())
            return;

        if (ModCommonConfig.get().flanExplosionsDropBlocks() && state.canDropFromExplosion(level, pos, this))
        {
            BlockEntity be = level.getBlockEntity(pos);
            Entity attacker = getIndirectSourceEntity();
            Block.dropResources(state, level, pos, be, attacker, ItemStack.EMPTY);
        }

        state.onBlockExploded(level, pos, this);
    }

    protected void maybeIgnite(BlockPos pos)
    {
        if (causesFire && level.isEmptyBlock(pos) && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) && level.random.nextInt(3) == 0
            && !(level instanceof ServerLevel serverLevel && ProtectedBlocks.contains(serverLevel, pos)))
        {
            level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
        }
    }

    /**
     * Works out the crater; see {@link ExplosionCrater}. A crater small enough to carve at once
     * lists every block it breaks, as any explosion does. A bigger one lists only the first block
     * each ray hit, which still gives event handlers and the debris particles a fair picture of
     * it, and the rest is carved over the next ticks once the explosion is finalized.
     */
    protected void doBreakBlocks()
    {
        affectedBlockPositions.clear();
        deferredCrater = null;
        crater = null;
        if (!(level instanceof ServerLevel serverLevel) || stats.explosionRadius <= 0F)
            return;
        if (!breaksBlocks)
        {
            crater = ExplosionCrater.traceStructures(serverLevel, this, damageCalculator, center, stats.explosionRadius, stats.explosionPower);
            return;
        }

        crater = ExplosionCrater.trace(serverLevel, this, damageCalculator, center, stats.explosionRadius, stats.explosionPower);
        if (stats.explosionRadius <= MAX_IMMEDIATE_CRATER_RADIUS)
        {
            for (SectionPos section : crater.sectionsByDistance())
                crater.collectSection(section, affectedBlockPositions::add);
        }
        else
        {
            affectedBlockPositions.addAll(crater.firstHits());
            deferredCrater = crater;
        }
        crater.collectStructures(affectedBlockPositions::add);
    }

    protected void doHurtEntities()
    {
        hitPlayers.clear();

        List<Entity> entities = ModUtils.queryEntities(level, canDamageSelf ? null : explosive, getHurtEntitiesAabb(), e -> !EntityPlatform.ignoresExplosion(e, this));
        PlatformEvents.onExplosionDetonate(level, this, entities, stats.explosionRadius * 2F);

        hurtPartBodies();
        // Entities hit by the part have just been dealt with.
        entities.removeIf(e -> PartBodies.of(e) != null);

        Set<Driveable> handledDriveables = new HashSet<>();
        for (Entity e : entities)
        {
            Driveable driveable = driveableOf(e);
            if (driveable != null)
            {
                // A seat or wheel can put the blast's excluded source hull back into the query.
                if (!canDamageSelf && driveable == explosive)
                    continue;
                if (handledDriveables.add(driveable) && driveable.getConfigType() != null)
                    applyVehicleDamage(new DriveableBody(driveable, driveable.getConfigType()));
                continue;
            }
            double distance = e.getEyePosition().distanceTo(center);

            // occlusion
            double seen = Explosion.getSeenPercent(center, e);
            // blast falloff
            double blastFalloff = getBlastFalloff(distance, stats.blastRadius());
            // blast damage
            double blastDamage = distance <= stats.blastRadius() ? getBlastDamage(e, seen, blastFalloff) : 0.0;
            // frag damage
            double fragDamage = distance <= stats.fragRadius() ? getFragDamage(e, seen, distance) : 0.0;
            // final damage
            float explosionDamage = (float) (blastDamage + fragDamage);

            if (BlockFrontVehicles.isVehicle(e))
                applyBlockFrontDamage(e, seen);
            else
                applyDamage(e, explosionDamage);
            applyKnockback(e, seen, blastFalloff);
        }
        hurtCarriedEntities();
    }

    /** Damages the driveables in reach and nothing else, for a blast whose other effects someone else takes care of. */
    protected void hurtDriveables()
    {
        Set<Driveable> handledDriveables = new HashSet<>();
        for (Entity e : ModUtils.queryEntities(level, null, getHurtEntitiesAabb(), e -> driveableOf(e) != null))
        {
            Driveable driveable = driveableOf(e);
            if (driveable != null && handledDriveables.add(driveable) && driveable.getConfigType() != null)
                applyVehicleDamage(new DriveableBody(driveable, driveable.getConfigType()));
        }
    }

    /** Emplacements and other entities kept in a moving structure's grid, which a query around the blast in the world does not reach. */
    private void hurtCarriedEntities()
    {
        if (!(level instanceof ServerLevel serverLevel))
            return;
        float reach = Math.max(stats.blastRadius(), stats.fragRadius()) + 2F;
        for (CraterStructure structure : ExplosionCrater.structuresNear(serverLevel, center, reach))
        {
            Vec3 origin = structure.frame().localPosition(center);
            AABB grid = new AABB(origin, origin).inflate(reach + 1D);
            for (Entity e : ModUtils.queryEntities(level, canDamageSelf ? null : explosive, grid, e -> !EntityPlatform.ignoresExplosion(e, this)))
            {
                if (driveableOf(e) != null || PartBodies.of(e) != null)
                    continue;
                double distance = e.getEyePosition().distanceTo(origin);
                double seen = Explosion.getSeenPercent(origin, e);
                double blastDamage = distance <= stats.blastRadius() ? getBlastDamage(e, seen, getBlastFalloff(distance, stats.blastRadius())) : 0D;
                // The fragment pattern is laid out in the world.
                double fragDamage = distance <= stats.fragRadius() ? getFragDamage(e, seen, distance, structure.frame().worldPosition(e.getEyePosition())) : 0D;
                applyDamage(e, (float) (blastDamage + fragDamage));
            }
        }
    }

    /** Part boxes reach past the box of the entity wearing them, so those entities are not looked up by a box query. */
    private void hurtPartBodies()
    {
        for (Entity wearer : PartBodies.wearers(level))
        {
            PartBody body = PartBodies.of(wearer);
            if (body != null && (canDamageSelf || wearer != explosive) && !EntityPlatform.ignoresExplosion(wearer, this) && wearer instanceof IFlanPartTarget target
                && body.getPose().origin().distanceTo(center) <= body.reach() + Math.max(stats.blastRadius(), stats.fragRadius()) + 2D)
                applyVehicleDamage(new WornBody(wearer, target, body));
        }
    }

    /** Something a blast damages by the part: a driveable, or an entity wearing a driveable's part boxes. */
    private interface BlastBody
    {
        Entity entity();

        ArmorPlate plate(VehicleExplosionTarget target);

        List<VehicleExplosionTarget> targets(Vec3 detonation);

        @Nullable
        EnumDriveablePart penetratedByJet(Vec3 detonation);

        boolean intact(EnumDriveablePart part);

        /**
         * A deflector shield meets the blast first.
         *
         * @param damage
         *            what the blast would do to an unarmoured hull
         * @return share of the damage that reaches the hull
         */
        default float passedShield(float damage, VehicleExplosionTarget nearest, @Nullable BulletType round)
        {
            return 1F;
        }

        boolean damage(EnumDriveablePart part, float amount, DamageSource source);
    }

    private record DriveableBody(Driveable entity, DriveableType type) implements BlastBody
    {
        @Override
        public ArmorPlate plate(VehicleExplosionTarget target)
        {
            return entity.getResolvedArmor().plate(target.part(), target.facing(), entity::isDefinedAndDestroyed).authored();
        }

        @Override
        public List<VehicleExplosionTarget> targets(Vec3 detonation)
        {
            return entity.resolveExplosionTargets(detonation);
        }

        @Override
        public EnumDriveablePart penetratedByJet(Vec3 detonation)
        {
            return entity.consumeShapedChargeImpact(detonation);
        }

        @Override
        public boolean intact(EnumDriveablePart part)
        {
            // A wreck's hull is still there to take the blasts that break it up.
            return entity.isPartIntact(part) || entity.isWreckHull(part);
        }

        @Override
        public float passedShield(float damage, VehicleExplosionTarget nearest, @Nullable BulletType round)
        {
            DriveableDeflector deflector = entity.getDeflector();
            return deflector == null ? 1F : deflector.meetBlast(damage, nearest.surfaceWorldPosition(), nearest.facing().outwardNormal(), round);
        }

        @Override
        public boolean damage(EnumDriveablePart part, float amount, DamageSource source)
        {
            return entity.damagePart(part, amount * type.getExplosionResistance(), source);
        }
    }

    private record WornBody(Entity entity, IFlanPartTarget target, PartBody body) implements BlastBody
    {
        /** A wearer whose armour is switched off, or that takes no driveable's damage, meets a blast bare. */
        @Override
        public ArmorPlate plate(VehicleExplosionTarget struck)
        {
            if (target.flansmodultimateModelArmour() && target.flansmodultimateDamageModel().orElse(null) instanceof DriveableType)
                return body.armor().plate(struck.part(), struck.facing(), body::isShotOff).authored();
            return ResolvedArmorPlate.unarmoured(struck.facing()).authored();
        }

        @Override
        public List<VehicleExplosionTarget> targets(Vec3 detonation)
        {
            return body.explosionTargets(detonation);
        }

        @Override
        public EnumDriveablePart penetratedByJet(Vec3 detonation)
        {
            return body.consumeShapedCharge(detonation, entity.level().getGameTime());
        }

        @Override
        public boolean intact(EnumDriveablePart part)
        {
            return body.isIntact(part);
        }

        @Override
        public boolean damage(EnumDriveablePart part, float amount, DamageSource source)
        {
            return amount > 0F && target.flansmodultimateHurtPart(part.getShortName(), source, amount);
        }
    }

    private void applyVehicleDamage(BlastBody blasted)
    {
        Entity driveable = blasted.entity();
        List<VehicleExplosionTarget> targets = blasted.targets(center);
        if (targets.isEmpty())
            return;

        // A legacy explosive declares no explosive mass, so the pressure model has no charge to
        // work from and the vehicle would take nothing at all. Recover an equivalent charge from
        // the legacy crater radius and power so those definitions still threaten armour.
        float charge = chargeKg();
        Float explosiveMass = charge > 0F ? charge : null;
        // A HEAT warhead that has just penetrated a part already did its damage there through the jet.
        EnumDriveablePart penetratedByJet = blasted.penetratedByJet(center);
        List<VehicleExplosionTarget> affectedParts = new ArrayList<>();
        List<Float> rawDamage = new ArrayList<>();
        // What a deflector shield has to take: the blast as if the hull had no armour.
        List<Float> bareDamage = new ArrayList<>();
        double bareTotal = 0D;
        double knockbackExposure = 0D;
        double knockbackSeen = 0D;
        double knockbackFalloff = 0D;
        for (VehicleExplosionTarget target : targets)
        {
            double distance = target.distanceMeters();
            if (distance > stats.blastRadius() && distance > stats.fragRadius())
                continue;

            // Measure cover on the selected part rather than the driveable's small entity box.
            double seen = vehicleExposure(driveable, target);
            double blastFalloff = getBlastFalloff(distance, stats.blastRadius());
            float blast = distance <= stats.blastRadius() ? (float) getBlastDamage(driveable, seen, blastFalloff) : 0F;
            blast *= ExplosionVehicleDamageResolver.structuralBlastMultiplier(charge, distance, stats.blastRadius());
            float fragmentation = distance <= stats.fragRadius() ? (float) getFragDamage(driveable, seen, distance, target.surfaceWorldPosition()) : 0F;
            ArmorPlate plate = blasted.plate(target);
            ExplosionVehicleDamageResolver.DamageChannels channels = ExplosionVehicleDamageResolver.resolve(plate.thicknessMm(), explosiveMass, distance, blast, fragmentation,
                ModCommonConfig.armoredBlastResistanceKPaPerMm(), ModCommonConfig.minimumBlastDistanceMeters());
            affectedParts.add(target);
            rawDamage.add(target.part() == penetratedByJet ? 0F : channels.totalDamage());
            float bare = target.part() == penetratedByJet ? 0F : blast + fragmentation;
            bareDamage.add(bare);
            bareTotal += bare;
            if (seen * blastFalloff > knockbackExposure)
            {
                knockbackExposure = seen * blastFalloff;
                knockbackSeen = seen;
                knockbackFalloff = blastFalloff;
            }
        }

        float shieldLoad = (float) Math.min(bareTotal, VehicleExplosionDamageBudget.maximumTotal(bareDamage));
        if (shieldLoad > 0F)
        {
            float passed = blasted.passedShield(shieldLoad, affectedParts.get(0), explosive instanceof Bullet bullet ? bullet.getConfigType() : null);
            rawDamage.replaceAll(damage -> damage * passed);
        }
        double damageBudget = VehicleExplosionDamageBudget.maximumTotal(rawDamage);
        double committedDamage = 0D;
        DamageSource source = FlanDamageSources.createDamageSource(level, explosive, causingEntity, FlanDamageSources.EXPLOSION);
        boolean hurt = false;
        for (int index = 0; index < affectedParts.size(); index++)
        {
            VehicleExplosionTarget target = affectedParts.get(index);
            if (!blasted.intact(target.part()))
                continue;
            float amount;
            if (index == 0)
                amount = rawDamage.get(0);
            else
            {
                List<Float> remainingRaw = new ArrayList<>();
                for (int remaining = index; remaining < affectedParts.size(); remaining++)
                {
                    if (blasted.intact(affectedParts.get(remaining).part()))
                        remainingRaw.add(rawDamage.get(remaining));
                }
                amount = VehicleExplosionDamageBudget.allocateSecondaries(remainingRaw, damageBudget - committedDamage).get(0);
            }
            if (blasted.damage(target.part(), amount, source))
            {
                committedDamage += amount;
                hurt = true;
            }
        }
        if (hurt && causingEntity instanceof ServerPlayer player)
            PacketHandler.sendTo(new PacketHitMarker(false, 1.0F, true), player);
        float push = driveable instanceof Driveable blastedDriveable && blastedDriveable.getConfigType() != null ? blastedDriveable.getConfigType().getExplosionPushFactor() : 1F;
        applyKnockback(driveable, knockbackSeen * push, knockbackFalloff);
    }

    /** Fraction of short rays from the detonation that reach the exposed face of one part. */
    private double vehicleExposure(Entity driveable, VehicleExplosionTarget target)
    {
        int clear = 0;
        for (Vec3 sample : target.exposureSamples())
        {
            if (center.distanceToSqr(sample) < 1.0E-12D || level.clip(new ClipContext(center, sample, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, driveable)).getType() == HitResult.Type.MISS)
                clear++;
        }
        return target.exposureSamples().isEmpty() ? 0D : (double) clear / target.exposureSamples().size();
    }

    @Nullable
    private static Driveable driveableOf(Entity entity)
    {
        if (entity instanceof Driveable driveable)
            return driveable;
        if (entity instanceof Wheel wheel)
            return wheel.getDriveable();
        if (entity instanceof Seat seat)
            return seat.getDriveable();
        return null;
    }

    protected AABB getHurtEntitiesAabb()
    {
        float queryRadius = Math.max(stats.blastRadius, stats.fragRadius) + 2.0F;

        int minX = Mth.floor(center.x - queryRadius - 1.0D);
        int maxX = Mth.floor(center.x + queryRadius + 1.0D);
        int minY = Mth.floor(center.y - queryRadius - 1.0D);
        int maxY = Mth.floor(center.y + queryRadius + 1.0D);
        int minZ = Mth.floor(center.z - queryRadius - 1.0D);
        int maxZ = Mth.floor(center.z + queryRadius + 1.0D);

        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    protected double getBlastDamage(Entity e, double seen, double falloff)
    {
        return getBlastMaxDamage(e) * seen * Math.pow(falloff, 0.5);
    }

    protected static double getBlastFalloff(double distanceToEntity, double radius)
    {
        return ExplosionScaling.blastFalloff(distanceToEntity, radius, ModCommonConfig.get().newDamageSystemBlastFalloffSharpness());
    }

    protected double getBlastMaxDamage(Entity e)
    {
        Entity proxy = e;
        float extra = 1.0F;
        if (e instanceof Wheel wheel)
        {
            proxy = wheel.getDriveable();
            extra *= ModCommonConfig.get().vehicleWheelSeatExplosionModifier();
        }
        else if (e instanceof Seat seat)
        {
            proxy = seat.getDriveable();
            extra *= ModCommonConfig.get().vehicleWheelSeatExplosionModifier();
        }
        return stats.blastDamage.getDamageAgainstEntity(proxy) * extra;
    }

    protected double getFragDamage(Entity e, double seen, double distanceToEntity)
    {
        return getFragDamage(e, seen, distanceToEntity, e.getEyePosition());
    }

    protected double getFragDamage(Entity e, double seen, double distanceToEntity, Vec3 targetPosition)
    {
        Vec3 relative = targetPosition.subtract(center);
        Vec3 forward = fragmentDirection();
        double distribution = stats.fragmentation().pattern().distribution(relative.x, relative.y, relative.z, forward.x, forward.y, forward.z);
        return stats.fragmentation().damage(getFragMaxDamage(e), seen, distanceToEntity, distribution);
    }

    protected Vec3 fragmentDirection()
    {
        Vec3 forward;

        if (explosive instanceof Grenade grenade)
        {
            forward = grenade.getFragmentDirection();
        }
        else
        {
            if (explosive instanceof Bullet)
                forward = explosive.getDeltaMovement();
            else
                forward = Vec3.ZERO;
        }

        if (forward.lengthSqr() < 1.0E-9D && explosive != null)
            forward = explosive.getLookAngle();

        return forward;
    }

    protected double getFragMaxDamage(Entity e)
    {
        Entity proxy = e;
        if (e instanceof Wheel wheel)
            proxy = wheel.getDriveable();
        else if (e instanceof Seat seat)
            proxy = seat.getDriveable();
        return stats.fragDamage.getDamageAgainstEntity(proxy);
    }

    protected void applyDamage(Entity e, float damage)
    {
        if (damage < 0.1F || e instanceof LivingEntity guarded && AbilityBarrier.stopsBlast(guarded, center, damage, causingEntity))
            return;

        // A tank works out where the blast struck it from the source's position, which a hitscan warhead has none of.
        DamageSource src = TankHits.isTank(e)
            ? FlanDamageSources.explosionAt(level, center, explosive, causingEntity)
            : FlanDamageSources.createDamageSource(level, explosive, causingEntity, FlanDamageSources.EXPLOSION);
        boolean hurt = e.hurt(src, damage);
        if (hurt && causingEntity instanceof ServerPlayer sp)
            PacketHandler.sendTo(new PacketHitMarker(false, 1.0F, true), sp);
    }

    /** The vehicles of BlockFront ignore ordinary damage. Their hulls are long, so the distance is taken to the side facing the blast. */
    private void applyBlockFrontDamage(Entity vehicle, double seen)
    {
        double distance = ForeignBlast.distance(vehicle, center);
        float charge = chargeKg();
        double blast = distance <= stats.blastRadius()
            ? getBlastDamage(vehicle, seen, getBlastFalloff(distance, stats.blastRadius())) * ExplosionVehicleDamageResolver.structuralBlastMultiplier(charge, distance, stats.blastRadius())
            : 0D;
        double fragmentation = distance <= stats.fragRadius() ? getFragDamage(vehicle, seen, distance) : 0D;
        if (ForeignBlast.hurt(vehicle, causingEntity, center, charge, (float) blast, (float) fragmentation) && causingEntity instanceof ServerPlayer sp)
            PacketHandler.sendTo(new PacketHitMarker(false, 1.0F, true), sp);
    }

    /** The charge in kg TNT equivalent: the authored explosive mass, else the one implied by a legacy radius and power. */
    protected float chargeKg()
    {
        return stats.explosiveMassKg() > 0F
            ? stats.explosiveMassKg()
            : ExplosionVehicleDamageResolver.legacyTntEquivalentKg(stats.explosionRadius(), stats.explosionPower(), ModCommonConfig.get().newDamageSystemExplosiveRadiusReference());
    }

    protected void applyKnockback(Entity e, double seen, double falloff)
    {
        if (seen < 0.001 || falloff < 0.001 || e instanceof LivingEntity guarded && AbilityBarrier.isGuarded(guarded, center))
            return;
        // Rounds in flight keep their course. Otherwise the first round of a salvo to go off would push the others back before they land.
        if (e instanceof Bullet)
            return;

        // normalized direction (for knockback)
        Vec3 direction = e.getEyePosition().subtract(center).normalize();

        // Knockback: scaled-distance based, and stronger the heavier the charge
        double kb = falloff * seen * KNOCKBACK_MULTIPLAYER * ExplosionScaling.knockbackMultiplier(chargeKg());
        if (e instanceof LivingEntity living)
            kb = EntityPlatform.explosionKnockback(living, kb);

        // Knockback vector
        Vec3 kbVec = direction.scale(kb);

        e.setDeltaMovement(e.getDeltaMovement().add(kbVec));
        e.hurtMarked = true;

        if (e instanceof Player pl && !pl.isSpectator() && !(pl.getAbilities().flying && pl.getAbilities().instabuild))
            hitPlayers.put(pl, kbVec);
    }
}
