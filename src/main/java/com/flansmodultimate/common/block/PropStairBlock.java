package com.flansmodultimate.common.block;

import com.flansmodultimate.common.types.PropType;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;

/** A prop that is a stair block, with the corners and the upside-down placement of Minecraft's stairs. */
@SuppressWarnings("java:S110") // The class extends Minecraft's existing block hierarchy.
public class PropStairBlock extends StairBlock implements IFlanBlock<PropType>
{
    @Getter
    protected final PropType configType;

    public PropStairBlock(PropType type)
    {
        super(Blocks.STONE.defaultBlockState(), PropBlock.properties(type));
        configType = type;
    }

    @Override
    @NotNull
    public PropStairBlock asBlock()
    {
        return this;
    }

    /** Minecraft's stairs take the resistance of the block they are cut from. */
    @Override
    @SuppressWarnings("deprecation") // Supported on both versions.
    public float getExplosionResistance()
    {
        return configType.getBlastResistance();
    }

    /** Content packs define these blocks, so no loot table exists for them. */
    @Override
    @NotNull
    @SuppressWarnings("deprecation") // Supported 1.20.1 hook.
    public List<ItemStack> getDrops(@NotNull BlockState state, @NotNull LootParams.Builder params)
    {
        return List.of(new ItemStack(this));
    }
}
