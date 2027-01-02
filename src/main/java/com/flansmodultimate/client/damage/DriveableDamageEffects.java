package com.flansmodultimate.client.damage;

import com.flansmodultimate.client.outside.SceneLocal;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.damage.DamageVisualCurves;
import com.flansmodultimate.common.driveables.parts.PartBodies;
import com.flansmodultimate.common.driveables.parts.PartBody;
import com.flansmodultimate.common.entity.Driveable;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * How damage and destruction look on everything drawn as a driveable: smoke, fire, steam and sparks from damaged
 * parts, the death each kind of machine dies, pieces thrown off, and wrecks burning out. Client only.
 *
 * <p>
 * Driveables report their own part changes and their wrecking. Entities that only wear a part body, such as NPCs drawn
 * as vehicles, are watched here instead: the body they carry on the client already holds the part state their server
 * sends, so their parts smoke, are thrown off and die exactly like a driveable's, with nothing more sent for it.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DriveableDamageEffects
{
    /** What was last seen of each entity wearing a part body. */
    private static final SceneLocal<Map<Entity, Watched>> WATCHED = new SceneLocal<>(WeakHashMap::new);
    /** Parts thrown off entities that are not driveables, which their models stop drawing. */
    private static final SceneLocal<Map<Entity, Set<EnumDriveablePart>>> DETACHED = new SceneLocal<>(WeakHashMap::new);
    /** The fire each burning wreck is playing. */
    private static final SceneLocal<Map<Driveable, FireLoops>> FIRE_SOUNDS = new SceneLocal<>(WeakHashMap::new);

    /** The layers one wreck's fire is played as: a roar that carries and a crackle heard close to. */
    private record FireLoops(WreckFireSound roar, WreckFireSound crackle)
    {
        private boolean isStopped()
        {
            return roar.isStopped() && crackle.isStopped();
        }
    }

    private static final class Watched
    {
        private final EnumSet<EnumDriveablePart> broken = EnumSet.noneOf(EnumDriveablePart.class);
        private boolean seen;
        private boolean dead;
        private long diedAt;
        private PartBodyEffectSource source;
    }

    /** Gives off the driveable's damage effects for this tick. */
    public static void tick(Driveable driveable)
    {
        DriveableEffectSource source = DriveableEffectSource.of(driveable);
        if (source != null)
        {
            VehicleAmbientEffects.tick(source);
            DamageEffectEmitter.tick(source);
            AircraftDistressEffects.tick(source);
            ShipDeathEffects.tick(source);
        }
        CrashSlideEffects.tick(driveable);
        if (driveable.isWreck())
            keepFireSound(driveable);
    }

    /** Shows parts shot off the driveable. */
    public static void partsDestroyed(Driveable driveable, List<EnumDriveablePart> parts)
    {
        DriveableEffectSource source = DriveableEffectSource.of(driveable);
        if (source != null)
            DestructionSequences.partsLost(source, parts);
    }

    /** Plays the driveable's death as it becomes a wreck. */
    public static void wrecked(Driveable driveable)
    {
        DriveableEffectSource source = DriveableEffectSource.of(driveable);
        if (source != null)
            DestructionSequences.start(source);
    }

    /** Shows a wreck blown apart by explosives, just before it is removed. */
    public static void brokenUp(Driveable driveable)
    {
        DriveableEffectSource source = DriveableEffectSource.of(driveable);
        if (source != null)
            DestructionSequences.breakUp(source);
    }

    /** Leaves a scorch mark on the ground below the point. */
    public static void scorch(Vec3 position, float radius)
    {
        DestructionSequences.scorch(position, radius);
    }

    /** Leaves a scorch mark that fades with the wreck that made it. */
    public static void scorch(Vec3 position, float radius, Driveable owner)
    {
        DestructionSequences.scorch(position, radius, owner);
    }

    /**
     * @return how hard the driveable's wreck burns now, for its sound, or 0 when it is no wreck; as its flames do, it
     *         burns less in the rain and not at all under water
     */
    public static float wreckFireStrength(Driveable driveable)
    {
        int age = driveable.getWreckAge();
        if (age < 0 || !driveable.hasWreckSmoke())
            return 0F;
        float fire = DamageVisualCurves.wreckFire(age, driveable.getWreckLifetimeTicks()) * driveable.getWreckLoad().fireStrength();
        DriveableEffectSource source = fire > 0F ? DriveableEffectSource.of(driveable) : null;
        return source == null ? fire : fire * DamageEffectEmitter.fireExposure(source);
    }

    /** @return how hot the driveable shows on a thermal sight, from 0 to 1 */
    public static float thermalHeat(Driveable driveable)
    {
        int age = driveable.getWreckAge();
        if (age < 0)
            return 1F;
        return Math.max(DamageVisualCurves.wreckHeat(age, driveable.getWreckLifetimeTicks()) * (0.5F + 0.5F * driveable.getWreckLoad().fireStrength()), DamageVisualCurves.MIN_WRECK_HEAT);
    }

    private static void keepFireSound(Driveable wreck)
    {
        FireLoops playing = FIRE_SOUNDS.get().get(wreck);
        if (playing != null && !playing.isStopped() || wreckFireStrength(wreck) <= 0F)
            return;
        FireLoops loops = new FireLoops(WreckFireSound.roar(wreck), WreckFireSound.crackle(wreck));
        FIRE_SOUNDS.get().put(wreck, loops);
        Minecraft.getInstance().getSoundManager().play(loops.roar());
        Minecraft.getInstance().getSoundManager().play(loops.crackle());
    }

    /** Advances deaths, pieces and the entities wearing part bodies. Client tick. */
    public static void tickClient()
    {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
        {
            clear();
            return;
        }
        DestructionSequences.tick();
        DetachedPieces.tick();
        watchPartBodies(level);
    }

    /** Draws the pieces thrown off. Render thread, after the entities. */
    public static void render(PoseStack poseStack, Camera camera, float partialTick)
    {
        DetachedPieces.render(poseStack, camera, partialTick);
    }

    /** @return whether a destruction effect has thrown the part off an entity that is not a driveable */
    public static boolean isCosmeticallyDetached(Entity entity, EnumDriveablePart part)
    {
        Set<EnumDriveablePart> parts = DETACHED.get().get(entity);
        return parts != null && parts.contains(part);
    }

    /** Stops drawing a part a destruction effect has thrown off the entity. */
    static void detach(Entity entity, EnumDriveablePart part)
    {
        if (entity instanceof Driveable driveable)
            driveable.detachCosmetically(part);
        else
            DETACHED.get().computeIfAbsent(entity, ignored -> EnumSet.noneOf(EnumDriveablePart.class)).add(part);
    }

    /** Forgets every effect in play, as when leaving a world. */
    public static void clear()
    {
        AircraftDistressEffects.clear();
        WATCHED.get().clear();
        DETACHED.get().clear();
        FIRE_SOUNDS.get().clear();
        DestructionSequences.clear();
        DetachedPieces.clear();
    }

    private static void watchPartBodies(ClientLevel level)
    {
        for (Entity wearer : PartBodies.wearers(level))
        {
            PartBody body = PartBodies.of(wearer);
            PartBodyEffectSource source = body == null ? null : PartBodyEffectSource.of(wearer, body);
            if (source != null)
                watch(wearer, source);
        }
        findDeaths(level);
    }

    /** Gives off the wearer's damage effects and shows what it has lost since the last tick. */
    private static void watch(Entity wearer, PartBodyEffectSource source)
    {
        Watched watched = prepareWatched(wearer, source);
        if (!watched.dead)
        {
            VehicleAmbientEffects.tick(source);
            DamageEffectEmitter.tick(source);
            AircraftDistressEffects.tick(source);
        }
        List<EnumDriveablePart> lost = new ArrayList<>();
        for (DriveablePart part : source.parts())
        {
            // What stays on a wreck has not come off, though it broke with the core.
            if (!part.isDestroyed() || part.getType() != EnumDriveablePart.CORE && source.body().isDrawn(part.getType()))
            {
                if (watched.broken.remove(part.getType()))
                    restore(wearer, part.getType());
            }
            else if (watched.broken.add(part.getType()))
                lost.add(part.getType());
        }
        // What the body showed when first seen is how it already was, not something happening now.
        if (watched.seen)
        {
            boolean coreLost = lost.remove(EnumDriveablePart.CORE);
            if (!lost.isEmpty())
                DestructionSequences.partsLost(source, lost);
            if (coreLost)
                die(watched);
        }
        watched.seen = true;
    }

    private static Watched prepareWatched(Entity wearer, PartBodyEffectSource source)
    {
        Watched watched = WATCHED.get().computeIfAbsent(wearer, ignored -> new Watched());
        if (watched.source != null && watched.source.body() != source.body())
        {
            DestructionSequences.cancel(wearer);
            watched = new Watched();
            WATCHED.get().put(wearer, watched);
            DETACHED.get().remove(wearer);
        }
        if (!watched.seen && wearer instanceof LivingEntity living && living.isDeadOrDying())
        {
            watched.dead = true;
            watched.diedAt = wearer.level().getGameTime() - PartBodyEffectSource.MAX_WRECK_EFFECT_TICKS;
        }
        watched.source = source;
        return watched;
    }

    /** The dying are no longer counted as wearers, so their deaths are found here. */
    private static void findDeaths(ClientLevel level)
    {
        Iterator<Map.Entry<Entity, Watched>> entries = WATCHED.get().entrySet().iterator();
        while (entries.hasNext())
        {
            Map.Entry<Entity, Watched> entry = entries.next();
            Entity entity = entry.getKey();
            Watched watched = entry.getValue();
            if (entity.isRemoved() || entity.level() != level || PartBodies.of(entity) != watched.source.body())
            {
                DestructionSequences.cancel(entity);
                entries.remove();
            }
            else if (entity instanceof LivingEntity living && living.isDeadOrDying())
            {
                die(watched);
                int age = (int) Math.min(PartBodyEffectSource.MAX_WRECK_EFFECT_TICKS, Math.max(0L, level.getGameTime() - watched.diedAt));
                DamageEffectEmitter.tick(watched.source.atAge(age));
            }
            else if (watched.dead && !watched.broken.contains(EnumDriveablePart.CORE))
            {
                // Brought back, as a respawned NPC is: whole again.
                watched.dead = false;
                DestructionSequences.cancel(entity);
                DETACHED.get().remove(entity);
            }
        }
    }

    private static void die(Watched watched)
    {
        if (watched.dead || watched.source == null)
            return;
        watched.dead = true;
        watched.diedAt = watched.source.entity().level().getGameTime();
        watched.source = watched.source.atAge(0);
        DestructionSequences.start(watched.source);
    }

    private static void restore(Entity entity, EnumDriveablePart part)
    {
        Set<EnumDriveablePart> parts = DETACHED.get().get(entity);
        if (parts != null)
            parts.remove(part);
    }
}
