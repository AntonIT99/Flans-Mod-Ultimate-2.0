package com.wolffsmod.npcs.mounts;

import com.flansmodultimate.api.teams.ClassHorse;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.horse.Markings;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Optional;

/**
 * The horse an NPC rides, as the NPC keeps it in its persistent data: a description each new horse is made from, not the
 * animal, so that a clone or a respawned NPC gets a horse of its own.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NpcHorseSettings
{
    private static final String NBT_HORSE = "WolffsModHorse";
    private static final String NBT_COLOUR = "colour";
    private static final String NBT_MARKINGS = "markings";
    private static final String NBT_ARMOUR = "armour";
    private static final String NBT_HEALTH = "health";
    private static final String NBT_SPEED = "speed";
    private static final String NBT_JUMP = "jump";
    /** Whether the NPC gets one horse a life, as a player does, rather than another once it has lost it. */
    private static final String NBT_SINGLE = "single";
    /** The NPC that has had a horse in this life; a copy of it, which carries the same data, has not. */
    private static final String NBT_GIVEN = "given";

    static boolean present(EntityNPCInterface npc)
    {
        return npc.getPersistentData().contains(NBT_HORSE, Tag.TAG_COMPOUND);
    }

    static Optional<ClassHorse> read(EntityNPCInterface npc)
    {
        return present(npc) ? Optional.of(decode(npc.getPersistentData().getCompound(NBT_HORSE))) : Optional.empty();
    }

    /** @param horse the horse the NPC rides from now on, or null for none */
    static void write(EntityNPCInterface npc, @Nullable ClassHorse horse, boolean single)
    {
        if (horse == null)
        {
            npc.getPersistentData().remove(NBT_HORSE);
            return;
        }
        CompoundTag tag = encode(horse);
        tag.putBoolean(NBT_SINGLE, single);
        npc.getPersistentData().put(NBT_HORSE, tag);
    }

    static boolean single(EntityNPCInterface npc)
    {
        return npc.getPersistentData().getCompound(NBT_HORSE).getBoolean(NBT_SINGLE);
    }

    static boolean given(EntityNPCInterface npc)
    {
        CompoundTag tag = npc.getPersistentData().getCompound(NBT_HORSE);
        return tag.hasUUID(NBT_GIVEN) && tag.getUUID(NBT_GIVEN).equals(npc.getUUID());
    }

    static void given(EntityNPCInterface npc, boolean given)
    {
        if (!present(npc))
            return;
        CompoundTag tag = npc.getPersistentData().getCompound(NBT_HORSE);
        if (given)
            tag.putUUID(NBT_GIVEN, npc.getUUID());
        else
            tag.remove(NBT_GIVEN);
    }

    static CompoundTag encode(ClassHorse horse)
    {
        CompoundTag tag = new CompoundTag();
        if (horse.colour() != null)
            tag.putString(NBT_COLOUR, horse.colour().name());
        if (horse.markings() != null)
            tag.putString(NBT_MARKINGS, horse.markings().name());
        if (!horse.armour().isEmpty())
            tag.putString(NBT_ARMOUR, BuiltInRegistries.ITEM.getKey(horse.armour().getItem()).toString());
        tag.putDouble(NBT_HEALTH, horse.health());
        tag.putDouble(NBT_SPEED, horse.speed());
        tag.putDouble(NBT_JUMP, horse.jumpHeight());
        return tag;
    }

    /** An unknown colour or marking is random again, and armour that is no longer installed is left out. */
    static ClassHorse decode(CompoundTag tag)
    {
        ResourceLocation armour = tag.contains(NBT_ARMOUR, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(NBT_ARMOUR)) : null;
        ItemStack stack = armour == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(armour).map(ItemStack::new).orElse(ItemStack.EMPTY);
        return new ClassHorse(named(Variant.values(), tag.getString(NBT_COLOUR)), named(Markings.values(), tag.getString(NBT_MARKINGS)), stack, tag.getDouble(NBT_HEALTH), tag.getDouble(NBT_SPEED),
            tag.getDouble(NBT_JUMP));
    }

    @Nullable
    private static <E extends Enum<E>> E named(E[] values, String name)
    {
        return Arrays.stream(values).filter(value -> value.name().equals(name)).findFirst().orElse(null);
    }
}
