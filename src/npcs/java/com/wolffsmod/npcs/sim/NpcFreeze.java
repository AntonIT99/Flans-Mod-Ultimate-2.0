package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.combat.NpcEquipment;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.platform.CustomNpcsPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

/**
 * Holds NPCs still: every one of them while Custom NPCs' freeze switch is on, and a single one by its own setting, which works
 * the same way. A frozen NPC neither moves, thinks nor fights and takes no damage; it goes on where it stopped once it is let
 * go. CNPC-plus-Fix's wand freezes a single NPC with a mark of its own; an NPC is held while either says so.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcFreeze
{
    private static final int UPDATE_INTERVAL = 20;

    /** @return whether the NPC is held still, by the switch for every NPC or its own */
    public static boolean frozen(EntityNPCInterface npc)
    {
        return CustomNpcsPlatform.frozen() || own(npc);
    }

    /** @return whether the NPC's own setting holds it still */
    public static boolean own(EntityNPCInterface npc)
    {
        return NpcEquipment.enabled(npc, Feature.FROZEN);
    }

    /** Sends players the changes made to a frozen NPC, which Custom NPCs sends from the part of its tick that freezing leaves out. */
    public static void tick(EntityNPCInterface npc)
    {
        if (npc.updateClient && npc.tickCount % UPDATE_INTERVAL == 0)
            npc.updateClient();
    }
}
