package com.wolffsmod.npcs.sim;

import com.flansmodultimate.api.teams.ClassAbility;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.List;

/** The abilities an NPC has from its class, as it keeps them in its persistent data, which clones and respawned NPCs share. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcAbilitySettings
{
    /** The level of each ability by its short name. */
    private static final String NBT_ABILITIES = "WolffsModAbilities";

    static boolean present(EntityNPCInterface npc)
    {
        return npc.getPersistentData().contains(NBT_ABILITIES, Tag.TAG_COMPOUND);
    }

    static List<ClassAbility> read(EntityNPCInterface npc)
    {
        return decode(npc.getPersistentData().getCompound(NBT_ABILITIES));
    }

    /** Gives the NPC these abilities in place of those it has. */
    public static void write(EntityNPCInterface npc, List<ClassAbility> abilities)
    {
        if (abilities.isEmpty())
            npc.getPersistentData().remove(NBT_ABILITIES);
        else
            npc.getPersistentData().put(NBT_ABILITIES, encode(abilities));
    }

    static CompoundTag encode(List<ClassAbility> abilities)
    {
        CompoundTag tag = new CompoundTag();
        for (ClassAbility ability : abilities)
            tag.putInt(ability.ability(), ability.level());
        return tag;
    }

    static List<ClassAbility> decode(CompoundTag tag)
    {
        return tag.getAllKeys().stream().sorted().map(name -> new ClassAbility(name, tag.getInt(name))).filter(ability -> ability.level() > 0).toList();
    }
}
