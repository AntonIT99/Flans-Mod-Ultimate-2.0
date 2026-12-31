package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.types.DriveableType;

import net.minecraft.util.RandomSource;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Whether the ammunition of a dying machine throws its turret off, and when. Clients play it and the server takes the turret
 * off the wreck, so both draw the decision from the machine's identity and its load instead of sending it.
 *
 * @param cookOff
 *            whether there is ammunition aboard to go off, and the type lets it
 * @param throwsTurret
 *            whether a tank's turret goes, if it still stands
 * @param magazineTick
 *            ticks after the death at which a ship's magazine goes up
 * @param magazineBurstScale
 *            how hard it goes up; above 0 it throws a turret off
 */
public record TurretToss(DriveableDamageClass damageClass, boolean cookOff, boolean throwsTurret, int magazineTick, float magazineBurstScale)
{
    /** Ticks after its death at which a tank's turret flies off. */
    public static final int TANK_TICK = 4;
    /** Ticks the server waits after the clients' own effect, so that the turret is not gone before it is seen to fly. */
    private static final int SETTLE_TICKS = 6;
    private static final int MIN_MAGAZINE_TICK = 30;
    private static final int MAGAZINE_TICK_SPREAD = 40;
    /** Age after which no wreck loses its turret any more. */
    public static final int LAST_TICK = MIN_MAGAZINE_TICK + MAGAZINE_TICK_SPREAD + SETTLE_TICKS;
    /** Share of tank deaths in which the turret is thrown off, unless the type has its own. */
    private static final float DEFAULT_CHANCE = 0.35F;

    public static TurretToss of(DriveableType type, WreckLoad load, UUID identity)
    {
        boolean cookOff = type.isCookOff() && load.cooksOff();
        RandomSource fate = RandomSource.create(identity.getLeastSignificantBits() ^ identity.getMostSignificantBits());
        int magazineTick = MIN_MAGAZINE_TICK + fate.nextInt(MAGAZINE_TICK_SPREAD);
        DriveableDamageClass damageClass = DriveableDamageClass.of(type);
        boolean thrown = damageClass == DriveableDamageClass.TANK && cookOff && fate.nextFloat() < chance(type.getTurretTossChance(), load);
        float burst = damageClass == DriveableDamageClass.SHIP && cookOff ? DestructionAmmo.of(type).magazineBurstScale(load) : 0F;
        return new TurretToss(damageClass, cookOff, thrown, magazineTick, burst);
    }

    /** @return the chance the cook-off throws the turret: the type's own or the default, and less with fewer rounds aboard */
    static float chance(float authored, WreckLoad load)
    {
        return (authored >= 0F ? Math.min(authored, 1F) : DEFAULT_CHANCE) * Math.min(1F, 0.3F + load.ammunition());
    }

    /**
     * The parts the wreck loses for good at this age: the turret thrown off, with everything that turned with it.
     *
     * @param age
     *            ticks since the machine died
     * @param standing
     *            the parts still on the wreck, in the order the machine lists them
     */
    public Set<EnumDriveablePart> partsLost(DriveableType type, int age, Collection<DriveablePart> standing)
    {
        EnumDriveablePart thrown = null;
        if (throwsTurret && age == TANK_TICK + SETTLE_TICKS)
            thrown = EnumDriveablePart.TURRET;
        else if (magazineBurstScale > 0F && age == magazineTick + SETTLE_TICKS)
            thrown = standing.stream().map(DriveablePart::getType).filter(part -> type.getPartDamageKind(part) == PartDamageKind.TURRET).findFirst().orElse(null);
        Set<EnumDriveablePart> lost = EnumSet.noneOf(EnumDriveablePart.class);
        for (DriveablePart part : standing)
        {
            if (thrown != null && (part.getType() == thrown || thrown == EnumDriveablePart.TURRET && EnumDriveablePart.isTurretMounted(part.getType())))
                lost.add(part.getType());
        }
        // Without the turret itself there was nothing to throw.
        return lost.contains(thrown) ? lost : Set.of();
    }
}
