package com.flansmodultimate.client.damage;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GroundDustProviderTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    /** Ground of one kind up to and including height 63, so that its top lies at 64. */
    private static BlockGetter groundOf(Block block)
    {
        BlockGetter level = mock(BlockGetter.class);
        when(level.getBlockState(any())).thenAnswer(call -> ((BlockPos) call.getArgument(0)).getY() <= 63 ? block.defaultBlockState() : Blocks.AIR.defaultBlockState());
        return level;
    }

    @Test
    void dustRisesFromTheSurfaceEvenWhenTheEmitterLiesJustBelowIt()
    {
        BlockGetter stone = groundOf(Blocks.STONE);
        assertEquals(64D, GroundDustProvider.surface(stone, 0.5D, 64.3D, 0.5D));
        assertEquals(64D, GroundDustProvider.surface(stone, 0.5D, 63.5D, 0.5D));
        assertEquals(63.5D, GroundDustProvider.surface(groundOf(Blocks.STONE_SLAB), 0.5D, 64D, 0.5D));
    }

    @Test
    void nothingRisesInTheAirOrFromWater()
    {
        assertTrue(Double.isNaN(GroundDustProvider.surface(groundOf(Blocks.STONE), 0.5D, 66D, 0.5D)));
        assertTrue(Double.isNaN(GroundDustProvider.surface(groundOf(Blocks.WATER), 0.5D, 64.2D, 0.5D)));
    }
}
