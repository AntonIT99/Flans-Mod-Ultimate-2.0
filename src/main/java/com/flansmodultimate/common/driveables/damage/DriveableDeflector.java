package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.guns.FiredShot;
import com.flansmodultimate.common.guns.ShootingHelper;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.HullDeflectorType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketDeflectorHit;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** The deflector shield on the hull of one driveable: meets shots and blasts, recharges, and shows both to the players near it. */
public final class DriveableDeflector
{
    private static final String NBT_STATE = "deflector";
    private static final int MAX_EFFECTS_PER_TICK = 8;
    private static final int TICKS_BETWEEN_HIT_SOUNDS = 2;
    /** Radius of the light in blocks per square root of the damage: about 1 for a hand blaster and 12 for a turbolaser. */
    private static final float EFFECT_SCALE = 0.25F;
    private static final float MIN_EFFECT = 0.6F;
    private static final float MAX_EFFECT = 20F;
    private static final double EFFECT_RANGE = 96D;
    private static final double EFFECT_RANGE_PER_BLOCK = 24D;
    private static final double HIT_SOUND_RANGE = 32D;
    private static final double SOUND_RANGE_PER_BLOCK = 10D;
    private static final double MIN_BREAK_SOUND_RANGE = 96D;
    private static final double MAX_BREAK_SOUND_RANGE = 512D;

    private final Driveable driveable;
    private final DriveableType owner;
    private final HullDeflectorType type;
    /** Bounds of all parts in the frame armour facings are named in. */
    private final AABB hull;
    private final HullDeflector state;
    private int effectTick;
    private int effects;
    private int lastHitSound = -TICKS_BETWEEN_HIT_SOUNDS;

    private DriveableDeflector(Driveable driveable, DriveableType owner, HullDeflectorType type)
    {
        this.driveable = driveable;
        this.owner = owner;
        this.type = type;
        AABB bounds = hull(owner);
        hull = new AABB(driveable.armorFrameToModelLocal(new Vec3(bounds.minX, bounds.minY, bounds.minZ)),
            driveable.armorFrameToModelLocal(new Vec3(bounds.maxX, bounds.maxY, bounds.maxZ)));
        state = new HullDeflector(type.getRegions());
    }

    /** @return the shield of a driveable of this type, or null when it has none */
    @Nullable
    public static DriveableDeflector of(Driveable driveable, DriveableType owner)
    {
        return owner.getHullDeflector() == null ? null : new DriveableDeflector(driveable, owner, owner.getHullDeflector());
    }

    private static AABB hull(DriveableType owner)
    {
        List<AABB> boxes = owner.getHealth().values().stream().filter(Objects::nonNull).map(Driveable::partBoxToModelLocal).toList();
        return boxes.stream().reduce(AABB::minmax).orElse(new AABB(Vec3.ZERO, Vec3.ZERO));
    }

    public HullDeflectorType getType()
    {
        return type;
    }

    public HullDeflector getState()
    {
        return state;
    }

    /** @return the side a point in the world belongs to */
    public int regionAt(Vec3 point)
    {
        return HullDeflector.region(state.regions(), hull, driveable.armorFrameToModelLocal(driveable.worldToModelLocal(point)));
    }

    /**
     * A shot meets the hull. Call it before the armour is asked. Shots that already went into the hull pass, as they are inside, and so do
     * those of the ship itself.
     */
    public HullDeflector.Outcome meet(VehicleProjectileImpact.Target<DriveableHit> target, @Nullable FiredShot shot, BulletType bullet, DriveableHit hit, ShootingHelper.HitData data)
    {
        if (!target.active(hit.getPart()) || shot != null && shot.getOwnerEntities().contains(driveable)
            || !Collections.disjoint(data.resolvedDriveableParts(), driveable.getDriveableData().getParts().values()))
            return HullDeflector.Outcome.UNSHIELDED;
        float damage = VehicleProjectileImpact.unarmouredDamage(target, shot, bullet, hit, data);
        return take(load(damage, bullet), hit.getHitPosition(), hit.getFacing().outwardNormal());
    }

    /**
     * A blast reaches the hull.
     *
     * @param damage
     *            what it would do to an unarmoured hull
     * @param round
     *            the round that burst, or null for any other explosive
     * @return share of the damage that reaches the hull
     */
    public float meetBlast(float damage, Vec3 surface, Vec3 outwardNormal, @Nullable BulletType round)
    {
        return take(round == null ? HullDeflector.Load.of(damage, 0F, 1F, type.getSolidShare(), 0F) : load(damage, round), surface, outwardNormal).passed();
    }

    private HullDeflector.Load load(float damage, BulletType bullet)
    {
        return HullDeflector.Load.of(damage, bullet.getDeflectorDamage(), bullet.getDeflectorDamageMultiplier(), bullet.isEnergyBolt() ? 1F : type.getSolidShare(), bullet.getDeflectorPierce());
    }

    private HullDeflector.Outcome take(HullDeflector.Load load, Vec3 position, Vec3 outwardNormal)
    {
        int region = regionAt(position);
        // The client only needs to know that the shot ends here; the server tells it what is left.
        if (driveable.level().isClientSide)
            return state.holds(region) && load.cost() > 0F ? new HullDeflector.Outcome(0F, true, false) : HullDeflector.Outcome.UNSHIELDED;
        HullDeflector.Outcome outcome = state.hit(region, load, type.regionStrength(owner.getTotalHp()));
        if (outcome.held())
            show(region, position, driveable.armorFrameToModelLocal(outwardNormal), load.cost(), outcome.broke());
        return outcome;
    }

    private void show(int region, Vec3 position, Vec3 localNormal, float cost, boolean broke)
    {
        float radius = effectRadius(cost);
        int now = driveable.tickCount;
        if (effectTick != now)
        {
            effectTick = now;
            effects = 0;
        }
        double reach = Math.max(hull.getXsize(), hull.getZsize());
        if (broke || effects++ < MAX_EFFECTS_PER_TICK)
        {
            float shown = broke ? (float) Math.max(radius, reach / 2D) : radius;
            PacketHandler.sendToAllAround(new PacketDeflectorHit(driveable.getId(), driveable.worldToModelLocal(position), localNormal, shown, state.strength(region), broke), position,
                EFFECT_RANGE + EFFECT_RANGE_PER_BLOCK * shown, driveable.level().dimension());
        }
        if (broke)
            play(type.getBreakSound(), position, Mth.clamp(reach * 4D, MIN_BREAK_SOUND_RANGE, MAX_BREAK_SOUND_RANGE));
        else if (now - lastHitSound >= TICKS_BETWEEN_HIT_SOUNDS)
        {
            lastHitSound = now;
            play(type.getHitSound(), position, HIT_SOUND_RANGE + SOUND_RANGE_PER_BLOCK * radius);
        }
    }

    static float effectRadius(float damage)
    {
        return Mth.clamp(EFFECT_SCALE * Mth.sqrt(damage), MIN_EFFECT, MAX_EFFECT);
    }

    private void play(String sound, Vec3 position, double range)
    {
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(position, range, driveable.level().dimension(), sound, true, null);
    }

    /** Server side, once per tick while the driveable is no wreck. */
    public void tick()
    {
        state.tick(type.rechargeTicks(), intactGenerators());
    }

    private float intactGenerators()
    {
        List<EnumDriveablePart> generators = type.getGenerators();
        if (generators.isEmpty())
            return 1F;
        long lost = generators.stream().filter(driveable::isDefinedAndDestroyed).count();
        return 1F - (float) lost / generators.size();
    }

    public void save(CompoundTag tag)
    {
        tag.putInt(NBT_STATE, state.pack());
    }

    /** A driveable from before it had a shield starts with a full one. */
    public void load(CompoundTag tag)
    {
        if (tag.contains(NBT_STATE))
            state.unpack(tag.getInt(NBT_STATE));
    }
}
