package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.driveables.FlansDriveables;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.wolffsmod.npcs.model.FlanModelEntity;
import com.wolffsmod.npcs.platform.CustomNpcsPlatform;
import com.wolffsmod.npcs.sim.NpcModels;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.controllers.data.Faction;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

import java.util.Optional;

/**
 * Evil machines, the crewless AI driveables of content packs, and the NPCs: they side with Custom NPCs' default aggressive
 * faction. A vehicle NPC drawn as an evil machine joins that faction once when its model is chosen, so that it fights as
 * the machine would; a faction the builder gives it afterwards is kept. Evil machines spare the aggressive faction and those
 * riding its vehicle NPCs, which in turn never target them, while every other NPC counts them and their hidden crew as
 * enemies. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EvilMachines
{
    /** Persistent data of a vehicle NPC: the short name of the evil definition it was last given the aggressive faction for. */
    static final String NBT_FACTION_FOR = "wolffsmodnpcs_evil_faction";
    /** Ticks between checks whether a vehicle NPC was newly drawn as an evil machine. */
    private static final int INTERVAL = 20;

    /** Has evil machines spare the aggressive faction. While the mod loads. */
    public static void register()
    {
        FlansDriveables.addEvilSparedRule(EvilMachines::spared);
    }

    /** @return whether the NPC belongs to Custom NPCs' default aggressive faction, which sides with evil machines */
    public static boolean sides(EntityNPCInterface npc)
    {
        Faction faction = npc.faction;
        return faction != null && CustomNpcsPlatform.aggressiveFaction().map(aggressive -> aggressive.id == faction.id).orElse(false);
    }

    /** @return whether evil machines leave an entity be: an NPC of the aggressive faction, or a rider of a vehicle NPC of it */
    static boolean spared(Entity entity)
    {
        if (entity instanceof EntityNPCInterface npc && sides(npc))
            return true;
        return entity.getRootVehicle() instanceof EntityNPCInterface vehicle && vehicle != entity && NpcModels.flan(vehicle) != null && sides(vehicle);
    }

    /**
     * @return whether the NPC and another entity are enemies because the other is an evil machine, one of its seats or its
     *         crew: always, unless the NPC sides with evil machines; empty for anything else
     */
    public static Optional<Boolean> hostile(EntityNPCInterface npc, Entity other)
    {
        return FlansDriveables.isEvil(other) ? Optional.of(!sides(npc)) : Optional.empty();
    }

    /**
     * Gives a vehicle NPC newly drawn as an evil machine the aggressive faction, once for each evil definition it is drawn as,
     * after any faction its builder's own override gave it. Teams bots keep the faction of their side. Runs on the NPC's
     * server tick.
     */
    public static void tick(EntityNPCInterface npc)
    {
        if (npc.tickCount % INTERVAL != 0)
            return;
        FlanModelEntity model = NpcModels.flan(npc);
        if (model == null || !(model.getInfoType() instanceof IDriveableType type) || !type.isEvil() || BotTag.isBot(npc))
            return;
        CompoundTag data = npc.getPersistentData();
        if (!firstTime(data.getString(NBT_FACTION_FOR), type.getShortName()))
            return;
        data.putString(NBT_FACTION_FOR, type.getShortName());
        CustomNpcsPlatform.aggressiveFaction().ifPresent(faction ->
        {
            npc.setFaction(faction.id);
            npc.faction = faction;
            npc.updateClient = true;
        });
    }

    /**
     * @param recorded
     *            the evil definition the NPC was last given the faction for, empty for none
     * @return whether an NPC drawn as an evil definition is due the aggressive faction: not yet given it for that definition
     */
    static boolean firstTime(String recorded, String definition)
    {
        return !recorded.equals(definition);
    }
}
