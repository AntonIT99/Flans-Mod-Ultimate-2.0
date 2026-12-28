package com.flansmodultimate.common.block;

import com.flansmodultimate.common.types.PropType;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;

/** A prop that is an ordinary full block, such as a sandbag wall. */
public class PropCubeBlock extends Block implements IFlanBlock<PropType>
{
    @Getter
    protected final PropType configType;

    public PropCubeBlock(PropType type)
    {
        super(PropBlock.properties(type));
        configType = type;
    }

    @Override
    @NotNull
    public PropCubeBlock asBlock()
    {
        return this;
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
