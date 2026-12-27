package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.equipment.EquippedWeaponProperties;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.parts.PartArmor;
import com.flansmodultimate.api.projectiles.AmmunitionArmor;
import com.flansmodultimate.api.projectiles.FlansProjectiles;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.mounts.NpcMounts;
import com.wolffsmod.npcs.tactics.NpcTacticState;
import com.wolffsmod.npcs.tactics.NpcInfantryAirDefense;
import com.wolffsmod.npcs.tactics.NpcVehicleThreats;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Target-aware choices from real carried items. Unknown protection is never treated as immunity. Server thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcWeaponChoice
{
    /** What a round that beats the plate is worth, so that any such round is preferred to one that does not. */
    private static final double THROUGH_PLATE = 100D;
    /** The most a round that stays out of the plate is worth, approached as its penetration nears the plate's thickness. */
    private static final double SHORT_OF_PLATE = 40D;
    /** The most a round's blast adds, which decides between two rounds that both go through. */
    private static final double BLAST_WORTH = 12D;
    /** The most penetration beyond what the plate needs costs, and the millimetres of it that cost one point. */
    private static final double OVERKILL_WORTH = 30D;
    private static final double OVERKILL_MILLIMETRES = 10D;
    /** Blocks from a vehicle's centre at which its flank and rear plates are probed. */
    private static final double FLANK_PROBE = 12D;

    public enum Effectiveness
    {
        EFFECTIVE, INEFFECTIVE, UNKNOWN
    }

    public static Effectiveness effectiveness(EntityNPCInterface npc, LivingEntity target)
    {
        return effectiveness(npc, target, npc.position());
    }

    /** What the NPC's weapons would do to the target's armour from a point beside it, rather than from where it stands. */
    public static Effectiveness effectiveness(EntityNPCInterface npc, LivingEntity target, Vec3 observer)
    {
        if (!NpcVehicleThreats.groundVehicle(target))
            return Effectiveness.EFFECTIVE;
        Optional<PartArmor> armor = NpcVehicleThreats.protection(target, observer);
        if (armor.isEmpty())
            return Effectiveness.UNKNOWN;
        boolean known = false;
        for (ItemStack weapon : NpcAmmunition.supplies(npc))
        {
            if (unusable(npc, weapon))
                continue;
            ItemStack ammunition = ammunition(npc, weapon);
            var penetration = FlansEquipment.getArmorPenetration(weapon, ammunition);
            if (penetration.isPresent())
            {
                known = true;
                boolean heat = FlansProjectiles.getArmorPerformance(ammunition, 0).map(AmmunitionArmor::shapedCharge).orElse(false);
                if (penetration.getAsDouble() >= (heat ? armor.get().heatThicknessMm() : armor.get().thicknessMm()))
                    return Effectiveness.EFFECTIVE;
            }
        }
        return known ? Effectiveness.INEFFECTIVE : Effectiveness.UNKNOWN;
    }

    public static boolean antiArmor(EntityNPCInterface npc, ItemStack weapon)
    {
        ItemStack ammunition = ammunition(npc, weapon);
        return FlansEquipment.getArmorPenetration(weapon, ammunition).orElse(0D) >= 40D;
    }

    /** @return whether the NPC carries an anti-armour weapon it can fire, in hand or in its inventory */
    public static boolean carriesAntiArmor(EntityNPCInterface npc)
    {
        for (ItemStack weapon : NpcAmmunition.supplies(npc))
            if (!unusable(npc, weapon) && antiArmor(npc, weapon))
                return true;
        return false;
    }

    /**
     * Whether the NPC's weapons would go through the vehicle's flank or rear plate, which it can reach by going round, though
     * they stay out of the plate it faces now.
     */
    public static boolean beatsFromFlank(EntityNPCInterface npc, LivingEntity target)
    {
        Entity vehicle = NpcVehicleThreats.platform(target);
        Vec3 front = NpcVehicleThreats.front(target);
        Vec3 side = front.yRot((float) (Math.PI / 2D));
        for (Vec3 direction : new Vec3[]{side, side.scale(-1D), front.scale(-1D)})
            if (effectiveness(npc, target, vehicle.position().add(direction.scale(FLANK_PROBE))) == Effectiveness.EFFECTIVE)
                return true;
        return false;
    }

    /** The hardest-hitting round a weapon has, which tells what the NPC could do to armour rather than what it fires now. */
    public static ItemStack ammunition(EntityNPCInterface npc, ItemStack weapon)
    {
        return FlansEquipment.getLoadedAmmunition(weapon).or(() -> hardest(NpcAmmunition.supplies(npc).stream().filter(ammo -> FlansEquipment.acceptsAmmunition(weapon, ammo)).toList()))
            .or(() -> hardest(FlansEquipment.createDefaultAmmunitionChoices(weapon).stream().filter(ammo -> FlansEquipment.acceptsAmmunition(weapon, ammo)).toList())).orElse(ItemStack.EMPTY);
    }

    private static Optional<ItemStack> hardest(List<ItemStack> rounds)
    {
        return rounds.stream().max(Comparator.comparingDouble(ammo -> FlansProjectiles.getArmorPerformance(ammo, 0).map(AmmunitionArmor::penetrationMm).orElse(0D)));
    }

    /**
     * Scores compatible ammunition only; callers remain responsible for compatibility and actual supply.
     *
     * <p>
     * Against protection the NPC can read, the round that goes through wins, and no more penetration than the plate needs is
     * asked for: an armour-piercing shell beats a high-explosive one on a tank, while the same shell loses to it on an
     * unarmoured lorry, whose crew the blast reaches and whose hull the shot would pass through. A round that stays out of
     * the plate scores by how near it comes, as it can still break tracks and hurt exposed crew. Against anything else the
     * blast decides, as before. Unknown protection is never treated as immunity and keeps preferring penetration.
     * </p>
     */
    public static double ammunitionScore(EntityNPCInterface npc, LivingEntity target, ItemStack ammunition)
    {
        double reach = NpcBlastSafety.reach(ammunition);
        if (reach > 0D && npc.distanceTo(target) < reach + 2D)
            return -1000D;
        Optional<AmmunitionArmor> round = FlansProjectiles.getArmorPerformance(ammunition, 0);
        double penetration = round.map(AmmunitionArmor::penetrationMm).orElse(0D);
        if (!NpcVehicleThreats.groundVehicle(target))
            return Math.min(20D, reach * 4D) - Math.min(5D, penetration / 100D);
        Optional<PartArmor> armor = NpcVehicleThreats.protection(target, npc.position());
        if (armor.isEmpty())
            return penetration;
        double thickness = round.map(AmmunitionArmor::shapedCharge).orElse(false) ? armor.get().heatThicknessMm() : armor.get().thicknessMm();
        double blast = Math.min(BLAST_WORTH, reach * 2D);
        if (penetration < thickness)
            return Math.min(SHORT_OF_PLATE, SHORT_OF_PLATE * penetration / thickness) + blast;
        return THROUGH_PLATE + blast - Math.min(OVERKILL_WORTH, (penetration - thickness) / OVERKILL_MILLIMETRES);
    }

    private static boolean unusable(EntityNPCInterface npc, ItemStack weapon)
    {
        return !NpcEquipment.ranged(weapon) || FlansEquipment.isDeployable(weapon) || NpcEquipment.shield(weapon) || !(FlansEquipment.hasLoadedRound(weapon) || supplied(npc, weapon));
    }

    private static boolean supplied(EntityNPCInterface npc, ItemStack weapon)
    {
        if (NpcEquipment.enabled(npc, Feature.CONSUME_AMMO))
            return NpcAmmunition.supplies(npc).stream().anyMatch(ammo -> FlansEquipment.acceptsAmmunition(weapon, ammo));
        return !ammunition(npc, weapon).isEmpty();
    }

    static double score(EntityNPCInterface npc, LivingEntity target, ItemStack weapon)
    {
        if (unusable(npc, weapon))
            return -1D;
        if (NpcInfantryAirDefense.holdsFire(npc, target, weapon))
            return 0D;
        ItemStack ammunition = ammunition(npc, weapon);
        Optional<EquippedWeaponProperties> properties = FlansEquipment.getWeaponProperties(weapon, ammunition);
        if (properties.isEmpty())
            return 1D;
        double blast = NpcBlastSafety.reach(ammunition);
        if (blast > 0D && npc.distanceTo(target) < blast + 2D)
            return 0D;
        double penetration = FlansEquipment.getArmorPenetration(weapon, ammunition).orElse(0D);
        if (NpcVehicleThreats.groundVehicle(target))
            return 2D + Math.min(300D, penetration) + Math.min(12D, blast);
        double delay = Math.max(1D, properties.get().shotDelay());
        return 10D + Math.min(30D, properties.get().damage() / delay) - Math.min(9D, blast * 2D);
    }

    /** Exchanges actual inventory entries only when the new choice is materially better, with a switch cooldown. */
    public static boolean select(EntityNPCInterface npc, LivingEntity target)
    {
        if (!(npc instanceof NpcTacticState.Holder) || !NpcEquipment.enabled(npc, Feature.TACTICAL_WEAPON_SWITCH) || NpcMounts.seated(npc) || !NpcEquipment.enabled(npc, Feature.ITEM_WEAPONS))
            return false;
        long now = npc.level().getGameTime();
        var state = NpcTacticState.of(npc).getSafety();
        if (now - state.getWeaponChangedAt() < 40L)
            return false;
        ItemStack held = npc.getMainHandItem();
        // Do not put another two-handed gun beside a shield or a different weapon.
        if (!npc.getOffhandItem().isEmpty())
            return false;
        var items = NpcAmmunition.inventory(npc);
        double current = score(npc, target, held);
        int slot = NpcAmmunition.best(items, item -> score(npc, target, item), Math.max(1D, current * 1.25D));
        if (slot < 0)
            return false;
        NpcAmmunition.swap(npc, 0, slot);
        state.setWeaponChangedAt(now);
        state.setSelectedWeapon(npc.getMainHandItem());
        npc.updateClient = true;
        return true;
    }
}
