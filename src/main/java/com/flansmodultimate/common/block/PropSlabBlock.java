package com.flansmodultimate.common.block;

import com.flansmodultimate.common.types.PropType;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;

/** A prop that is a slab, placed low, high or as a full block of two like Minecraft's slabs. */
@SuppressWarnings("java:S110") // The class extends Minecraft's existing block hierarchy.
public class PropSlabBlock extends SlabBlock implements IFlanBlock<PropType>
{
    @Getter
    protected final PropType configType;

    public PropSlabBlock(PropType type)
    {
        super(PropBlock.properties(type));
        configType = type;
    }

    @Override
    @NotNull
    public PropSlabBlock asBlock()
    {
        return this;
    }

    /** Content packs define these blocks, so no loot table exists for them. */
    @Override
    @NotNull
    @SuppressWarnings("deprecation") // Supported 1.20.1 hook.
    public List<ItemStack> getDrops(@NotNull BlockState state, @NotNull LootParams.Builder params)
    {
        return List.of(new ItemStack(this, state.getValue(TYPE) == SlabType.DOUBLE ? 2 : 1));
    }
}
