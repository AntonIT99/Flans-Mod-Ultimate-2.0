package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.WeaponMount;
import com.flansmodultimate.api.driveables.WeaponMuzzle;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.parts.PartArmor;
import com.flansmodultimate.api.projectiles.AmmunitionArmor;
import com.flansmodultimate.api.projectiles.FlansProjectiles;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * The most armour the weapons of a vehicle or AA gun go through, judged by its kind alone: the rounds each weapon is issued
 * with, not what a particular one carries, which nobody outside it can see.
 *
 * @param armed
 *            whether it has any weapon with ammunition
 * @param unknown
 *            whether a weapon may go through armour though its rounds do not say, which is never read as harmless
 * @param kineticMm
 *            millimetres of armour its best solid round goes through at 100 metres
 * @param shapedChargeMm
 *            the same of its best shaped charge, which the plate's own protection against those is held against
 */
record NpcVehicleArmament(boolean armed, boolean unknown, double kineticMm, double shapedChargeMm)
{
    /** Millimetres from which a round counts as made to fight armour. */
    static final double ANTI_ARMOR_MM = 40D;
    /** Ticks a reading is kept, after which reloaded content or changed settings are noticed. */
    private static final long LIFETIME = 1200L;
    /** Server thread only. */
    private static final Map<IContentType, Reading> readings = new WeakHashMap<>();

    /**
     * One round a weapon is issued with.
     *
     * @param armor
     *            its performance against armour, or null when it states none
     * @param explosive
     *            whether it goes off
     */
    record Round(@Nullable AmmunitionArmor armor, boolean explosive)
    {}

    private record Reading(NpcVehicleArmament armament, long readAt)
    {}

    /** @return the armament of the vehicle or AA gun definition; server thread, after content loading */
    static NpcVehicleArmament of(IContentType type, long now)
    {
        Reading known = readings.get(type);
        if (known == null || now < known.readAt() || now - known.readAt() >= LIFETIME)
        {
            known = new Reading(read(weapons(type)), now);
            readings.put(type, known);
        }
        return known.armament();
    }

    /**
     * @param weapons
     *            the rounds of each weapon
     */
    static NpcVehicleArmament read(List<List<Round>> weapons)
    {
        boolean armed = false;
        boolean unknown = false;
        double kinetic = 0D;
        double shapedCharge = 0D;
        for (List<Round> rounds : weapons)
        {
            armed |= !rounds.isEmpty();
            boolean stated = false;
            boolean explosive = false;
            for (Round round : rounds)
            {
                explosive |= round.explosive();
                AmmunitionArmor armor = round.armor();
                if (armor == null || armor.penetrationMm() <= 0D)
                    continue;
                stated = true;
                if (armor.shapedCharge())
                    shapedCharge = Math.max(shapedCharge, armor.penetrationMm());
                else
                    kinetic = Math.max(kinetic, armor.penetrationMm());
            }
            unknown |= explosive && !stated;
        }
        return new NpcVehicleArmament(armed, unknown || armed && kinetic <= 0D && shapedCharge <= 0D, kinetic, shapedCharge);
    }

    /** @return whether it may go through the plate; true for an unknown plate or armament */
    @SuppressWarnings("OptionalUsedAsFieldOrParameterType") // An unknown plate must remain distinct from a known zero-thickness plate.
    boolean pierces(Optional<PartArmor> plate)
    {
        return unknown || plate.isEmpty() || kineticMm > 0D && kineticMm >= plate.get().thicknessMm() || shapedChargeMm > 0D && shapedChargeMm >= plate.get().heatThicknessMm();
    }

    /** @return whether any of its weapons is made to fight armour, or may be */
    boolean antiArmor()
    {
        return unknown || Math.max(kineticMm, shapedChargeMm) >= ANTI_ARMOR_MM;
    }

    private static List<List<Round>> weapons(IContentType type)
    {
        List<List<Round>> weapons = new ArrayList<>();
        for (boolean secondary : new boolean[]{false, true})
        {
            List<IContentType> guns = FlansProjectiles.getMuzzles(type, secondary, 0, false).stream().map(WeaponMuzzle::weapon).flatMap(Optional::stream).distinct().toList();
            if (guns.isEmpty())
                weapons.add(rounds(FlansEquipment.createDefaultAmmunitionChoices(type, secondary), null, type));
            for (IContentType gun : guns)
                weapons.add(rounds(FlansEquipment.createDefaultAmmunitionChoices(gun), gun, type));
        }
        for (WeaponMount mount : FlansEntityTypes.getMounts(type))
        {
            if (!mount.driver())
                mount.gun().ifPresent(gun -> weapons.add(rounds(FlansEquipment.createDefaultAmmunitionChoices(gun), gun, type)));
        }
        return weapons;
    }

    private static List<Round> rounds(List<ItemStack> ammunition, @Nullable IContentType gun, IContentType type)
    {
        return ammunition.stream().map(stack -> new Round(FlansProjectiles.getArmorPerformance(stack, 0, gun, type).orElse(null), NpcBlastSafety.reach(stack) > 0D)).toList();
    }
}
