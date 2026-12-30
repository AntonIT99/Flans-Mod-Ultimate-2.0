package com.wolffsmod.npcs.soldier;

import com.flansmodultimate.api.species.FlansSpecies;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.api.NpcAPI;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;

/**
 * The playable species of an NPC. One of its own is part of the NPC's model, so Custom NPCs saves and synchronizes it and drops
 * it with the human body it changes; that of a droid is the armour in the NPC's slot instead.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcSpecies
{
    /** Key of the species in the model's extra data, as {@link FlansSpecies} writes it; missing for a human. */
    public static final String SPECIES_KEY = "WolffsModSpecies";
    /** Requested for an NPC that is to have no species of its own but keeps the armour it wears, a droid's included. */
    public static final String NONE = "";
    /** Persistent data: the species whose health and speed the editor was last given; missing for a human. */
    static final String NBT_FILLED = "WolffsModSpeciesFilled";

    /** Health and walking speed Custom NPCs gives a new NPC, which are those of a human. */
    static final int HUMAN_HEALTH = 20;
    static final int HUMAN_SPEED = 5;
    /** The fastest walking speed the editor offers. */
    private static final int FASTEST = 10;

    /** @return the species an NPC has of its own, or an empty string for a human and for an NPC with the body of another entity. Either side. */
    public static String of(EntityNPCInterface npc)
    {
        // Custom NPCs asks for the size of an NPC before it has its model.
        return npc instanceof EntityCustomNpc custom && custom.modelData != null && !custom.modelData.hasEntity() ? read(custom.modelData.extra) : "";
    }

    public static String read(CompoundTag extra)
    {
        return extra.getString(SPECIES_KEY);
    }

    /** Records a species in the extra data of a model. A human has none, nor has one whose species is the armour it wears. */
    public static void write(CompoundTag extra, String species)
    {
        if (FlansSpecies.isHuman(species) || isWorn(species))
            extra.remove(SPECIES_KEY);
        else
            extra.putString(SPECIES_KEY, species);
    }

    /** @return whether an NPC is the species by wearing an armour. */
    public static boolean isWorn(String species)
    {
        return !FlansSpecies.createBody(species).isEmpty();
    }

    /** Carries out a builder's pick, with the same rights as equipping the NPC takes. Server thread. */
    public static void request(ServerPlayer player, int entityId, String species)
    {
        EntityNPCInterface npc = FlanSoldierLoadout.editedNpc(player, entityId);
        if (npc == null)
            return;
        if (NONE.equals(species))
            dropOwn(npc);
        else
            become(npc, species);
    }

    /** Takes the species of its own from an NPC, whose health and speed then follow what it is without. Server thread. */
    static void dropOwn(EntityNPCInterface npc)
    {
        if (npc instanceof EntityCustomNpc custom)
            write(custom.modelData.extra, NONE);
        fillStatistics(npc);
        npc.updateClient = true;
    }

    /** Makes an NPC a species: the armour that is its body goes on or comes off, and the health and speed of the species are filled in. Server thread. */
    public static void become(EntityNPCInterface npc, String species)
    {
        npc.inventory.armor.values().removeIf(worn -> worn != null && FlansSpecies.isBody(worn.getMCItemStack()));
        ItemStack body = FlansSpecies.createBody(species);
        if (!body.isEmpty())
        {
            Equipable wearable = Equipable.get(body);
            npc.inventory.armor.put(FlanSoldierLoadout.armourIndex(wearable == null ? EquipmentSlot.HEAD : wearable.getEquipmentSlot()), NpcAPI.Instance().getIItemStack(body));
        }
        if (npc instanceof EntityCustomNpc custom)
            write(custom.modelData.extra, species);
        fillStatistics(npc);
        npc.updateClient = true;
    }

    /**
     * Gives the editor the health and speed of what the NPC is now, unless it was given those of that species before: they are a
     * starting point, and what the builder makes of them stays. Server thread.
     */
    public static void fillStatistics(EntityNPCInterface npc)
    {
        String species = FlansSpecies.get(npc);
        CompoundTag data = npc.getPersistentData();
        if (FlansSpecies.isSameSpecies(species, data.getString(NBT_FILLED)))
            return;
        if (FlansSpecies.isHuman(species))
            data.remove(NBT_FILLED);
        else
            data.putString(NBT_FILLED, species);
        npc.stats.setMaxHealth(Math.max(1, Math.round(HUMAN_HEALTH * FlansSpecies.getHealthFactor(npc))));
        npc.ais.setWalkingSpeed(Mth.clamp(Math.round(HUMAN_SPEED * FlansSpecies.getSpeedFactor(npc)), 1, FASTEST));
        npc.setHealth(npc.getMaxHealth());
        npc.updateAI = true;
    }
}
