package com.wolffsmod.npcs.soldier;

import com.flansmodultimate.api.species.FlansSpecies;
import com.wolffsmod.npcs.model.FlanModelEntity;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** Whether what an NPC shows is a living creature that needs air, which its own setting starts from. Either side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcBreathing
{
    /** @return false for an NPC that shows a machine, an undead or a species that needs no air, such as a droid, as its own body or as worn armour */
    public static boolean bodyNeedsAir(EntityNPCInterface npc)
    {
        if (npc instanceof EntityCustomNpc custom && custom.modelData != null)
        {
            LivingEntity shown = custom.modelData.getEntity(npc);
            // The models of other human layouts are NPCs themselves and say nothing about this one.
            if (shown instanceof FlanModelEntity || shown != null && !(shown instanceof EntityNPCInterface) && !FlansSpecies.needsAir(shown))
                return false;
        }
        return FlansSpecies.needsAir(FlansSpecies.get(npc));
    }

    /** @return false for the class of a droid, which most of them name only by the armour it is, whether or not the NPC was given that armour */
    public static boolean classNeedsAir(FlanSoldierSelection selection)
    {
        String named = selection.species();
        if (!named.isEmpty() && !FlansSpecies.needsAir(named))
            return false;
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            String worn = slot.isArmor() ? FlansSpecies.ofBody(FlanSoldierLoadout.classArmour(selection, slot)) : "";
            if (!worn.isEmpty() && !FlansSpecies.needsAir(worn))
                return false;
        }
        return true;
    }
}
