package com.flansmodultimate.common.entity.geometry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Block hit position and grenade model angles in the supporting structure's local coordinates. */
public record DeckAttachment(UUID deck, BlockPos support, Vec3 position, Vec3 angles)
{
    public static final Codec<DeckAttachment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        UUIDUtil.CODEC.fieldOf("deck").forGetter(DeckAttachment::deck),
        BlockPos.CODEC.fieldOf("support").forGetter(DeckAttachment::support),
        Vec3.CODEC.fieldOf("position").forGetter(DeckAttachment::position),
        Vec3.CODEC.fieldOf("angles").forGetter(DeckAttachment::angles)).apply(instance, DeckAttachment::new));
}
