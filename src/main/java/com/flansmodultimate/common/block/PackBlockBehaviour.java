package com.flansmodultimate.common.block;

import com.flansmodultimate.common.recipe.RecipeResolver;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.platform.item.ToolEnchantments;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What the blocks of content packs share, whatever their shape. Each shape extends another class of Minecraft, so they call this one. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PackBlockBehaviour
{
    /** Minecraft takes a factor of zero for no slowdown at all; this one is as slow as a cobweb. */
    private static final double MIN_CONTACT_SPEED = 0.05D;
    /** Share of the bounce that anything but a living entity keeps, as on a slime block. */
    private static final double OBJECT_BOUNCE = 0.8D;

    static BlockBehaviour.Properties properties(PackBlockType type)
    {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().mapColor(mapColour(type)).sound(sound(type)).instrument(instrument(type))
            .strength(type.getHardness(), type.getBlastResistance()).lightLevel(state -> type.getLightLevel()).friction(type.getSlipperiness()).speedFactor(type.getSpeedFactor())
            .jumpFactor(type.getJumpFactor()).pushReaction(pushReaction(type.getPiston()));
        if (!type.isSolid())
            properties.noCollission();
        if (type.isToolRequired())
            properties.requiresCorrectToolForDrops();
        if (type.getFlammability() > 0 || type.getFireSpread() > 0)
            properties.ignitedByLava();
        if (type.isEmissive())
            properties.emissiveRendering((state, level, pos) -> true);
        if (isSeeThrough(type))
            properties.noOcclusion().isValidSpawn((state, level, pos, entity) -> false).isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false);
        // Minecraft's block of redstone conducts no signal either.
        if (isSeeThrough(type) || type.getRedstonePower() > 0)
            properties.isRedstoneConductor((state, level, pos) -> false);
        return properties;
    }

    static boolean isSeeThrough(PackBlockType type)
    {
        return type.getRenderLayer() != PackBlockType.RenderLayer.SOLID;
    }

    private static SoundType sound(PackBlockType type)
    {
        if (type.getSoundSource() != null)
            return type.getSoundSource().defaultBlockState().getSoundType();
        return switch (type.getMaterial())
        {
            case STONE -> SoundType.STONE;
            case WOOD -> SoundType.WOOD;
            case METAL -> SoundType.METAL;
            case CLOTH -> SoundType.WOOL;
            case SAND -> SoundType.SAND;
            case GRAVEL -> SoundType.GRAVEL;
            case GLASS -> SoundType.GLASS;
            case GRASS -> SoundType.GRASS;
        };
    }

    private static MapColor mapColour(PackBlockType type)
    {
        if (type.getMapColourSource() != null)
            return type.getMapColourSource().defaultMapColor();
        return switch (type.getMaterial())
        {
            case STONE, GRAVEL -> MapColor.STONE;
            case WOOD -> MapColor.WOOD;
            case METAL -> MapColor.METAL;
            case CLOTH -> MapColor.WOOL;
            case SAND -> MapColor.SAND;
            case GLASS -> MapColor.NONE;
            case GRASS -> MapColor.GRASS;
        };
    }

    private static NoteBlockInstrument instrument(PackBlockType type)
    {
        if (type.getInstrument() != null)
            return type.getInstrument();
        return switch (type.getMaterial())
        {
            case STONE -> NoteBlockInstrument.BASEDRUM;
            case WOOD -> NoteBlockInstrument.BASS;
            case CLOTH -> NoteBlockInstrument.GUITAR;
            case SAND, GRAVEL -> NoteBlockInstrument.SNARE;
            case GLASS -> NoteBlockInstrument.HAT;
            case METAL, GRASS -> NoteBlockInstrument.HARP;
        };
    }

    private static PushReaction pushReaction(PackBlockType.Piston piston)
    {
        return switch (piston)
        {
            case MOVE -> PushReaction.NORMAL;
            case PUSH -> PushReaction.PUSH_ONLY;
            case BREAK -> PushReaction.DESTROY;
            case BLOCK -> PushReaction.BLOCK;
        };
    }

    /** Content packs define these blocks, so no loot table exists for them. {@code blocks} is the number of blocks that break at once. */
    static List<ItemStack> drops(Block block, PackBlockType type, LootParams.Builder params, int blocks)
    {
        ItemStack mined = params.getOptionalParameter(LootContextParams.TOOL);
        if (mined != null && ToolEnchantments.hasSilkTouch(mined))
            return List.of(new ItemStack(block, blocks));

        int count = 0;
        for (int i = 0; i < blocks; i++)
            count += type.rollDrops(params.getLevel().getRandom());
        ItemStack drop = new ItemStack(droppedItem(block, type));
        List<ItemStack> drops = new ArrayList<>();
        while (count > 0)
        {
            int size = Math.min(count, drop.getMaxStackSize());
            drops.add(drop.copyWithCount(size));
            count -= size;
        }
        return drops;
    }

    /** Looked up when the block breaks, because the item may belong to a pack that loads later. */
    private static Item droppedItem(Block block, PackBlockType type)
    {
        if (type.getDroppedItem() == null)
            return block.asItem();
        return RecipeResolver.resolveItemId(type.getDroppedItem(), type.getContentPack()).filter(BuiltInRegistries.ITEM::containsKey).map(BuiltInRegistries.ITEM::get).orElseGet(() ->
        {
            FlansLog.log.warn("Block {} drops itself, because its item '{}' does not exist.", type.getOriginalShortName(), type.getDroppedItem());
            return block.asItem();
        });
    }

    static void dropExperience(Block block, PackBlockType type, ServerLevel level, BlockPos pos, ItemStack tool)
    {
        int experience = ToolEnchantments.hasSilkTouch(tool) ? 0 : type.rollExperience(level.getRandom());
        if (experience > 0)
            block.popExperience(level, pos, experience);
    }

    /** Whether mining the block sets it off, which Silk Touch prevents. */
    static boolean isSetOff(PackBlockType type, RandomSource random, ItemStack tool)
    {
        return type.getVolatilePower() > 0F && random.nextFloat() < type.getVolatileChance() && !ToolEnchantments.hasSilkTouch(tool);
    }

    /** Explodes in the place of a volatile block, which is gone already. */
    static void goOff(PackBlockType type, Level level, BlockPos pos)
    {
        if (!level.isClientSide && type.getVolatilePower() > 0F)
            level.explode(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, type.getVolatilePower(), Level.ExplosionInteraction.BLOCK);
    }

    /** Someone stands in the space of the block: inside a prop without collision, or on a block lower than a full one. */
    static void touch(PackBlockType type, BlockState state, Level level, Entity entity)
    {
        if (!(entity instanceof LivingEntity))
            return;
        if (type.getContactSlowdown() > 0F)
        {
            double speed = Math.max(MIN_CONTACT_SPEED, 1D - type.getContactSlowdown());
            entity.makeStuckInBlock(state, new Vec3(speed, speed, speed));
        }
        hurt(type, level, entity);
    }

    /** Hurts whoever touches or stands on the block. */
    static void hurt(PackBlockType type, Level level, Entity entity)
    {
        if (type.getContactDamage() > 0F && !level.isClientSide && entity instanceof LivingEntity)
            entity.hurt(level.damageSources().cactus(), type.getContactDamage());
    }

    static void land(PackBlockType type, Level level, Entity entity, float distance)
    {
        // Sneaking keeps an entity from bouncing, and then it hits a hard floor, as on a slime block.
        float multiplier = type.getBounciness() > 0F && entity.isSuppressingBounce() ? 1F : type.getFallDamage();
        entity.causeFallDamage(distance, multiplier, level.damageSources().fall());
    }

    /** Throws a landing entity back up. Returns false if the block stops it like any other. */
    static boolean bounce(PackBlockType type, Entity entity)
    {
        if (type.getBounciness() <= 0F || entity.isSuppressingBounce())
            return false;
        Vec3 movement = entity.getDeltaMovement();
        if (movement.y < 0D)
            entity.setDeltaMovement(movement.x, -movement.y * type.getBounciness() * (entity instanceof LivingEntity ? 1D : OBJECT_BOUNCE), movement.z);
        return true;
    }
}
