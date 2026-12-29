package com.flansmodultimate.common.block;

import com.flansmodultimate.common.block.entity.PropBlockEntity;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PropBlockTest
{
    /** Two blocks wide to the right of the placer and thin against the far side of the block. */
    private static final float[] HITBOX = {0F, 0F, 0F, 32F, 8F, 4F};

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void theHitboxTurnsWithThePlacer()
    {
        assertEquals(new AABB(0D, 0D, 0D, 2D, 0.5D, 0.25D), bounds(Direction.NORTH));
        assertEquals(new AABB(0.75D, 0D, 0D, 1D, 0.5D, 2D), bounds(Direction.EAST));
        assertEquals(new AABB(-1D, 0D, 0.75D, 1D, 0.5D, 1D), bounds(Direction.SOUTH));
        assertEquals(new AABB(0D, 0D, -1D, 0.25D, 0.5D, 1D), bounds(Direction.WEST));
    }

    @Test
    void particlesTurnWithTheHitbox()
    {
        Vec3 centre = new Vec3(0.5D, 0D, 0.5D);
        for (Direction facing : Direction.Plane.HORIZONTAL)
        {
            Vec3 middleOfHitbox = new Vec3(1D, 0.25D, 0.125D);
            assertEquals(bounds(facing).getCenter(), PropBlockEntity.turn(middleOfHitbox.subtract(centre), facing).add(centre), facing.getName());
        }
    }

    /** The door is two blocks wide, so it is watched over that width, but only in front and behind. */
    @Test
    void anAutomaticDoorWatchesInFrontAndBehind()
    {
        assertEquals(new AABB(0D, 0D, -3D, 2D, 0.5D, 3.25D), PropDoorBlock.watchedArea(bounds(Direction.NORTH), Direction.NORTH, 3D));
        assertEquals(new AABB(-2.25D, 0D, 0D, 4D, 0.5D, 2D), PropDoorBlock.watchedArea(bounds(Direction.EAST), Direction.EAST, 3D));
    }

    @Test
    void aDoorAgainstAWallStaysShut()
    {
        BlockGetter level = mock(BlockGetter.class);
        when(level.getBlockState(any())).thenReturn(Blocks.AIR.defaultBlockState());
        assertFalse(PropDoorBlock.isWalledUp(level, BlockPos.ZERO, Direction.EAST));

        when(level.getBlockState(BlockPos.ZERO.west())).thenReturn(Blocks.STONE.defaultBlockState());
        assertTrue(PropDoorBlock.isWalledUp(level, BlockPos.ZERO, Direction.EAST));
        assertFalse(PropDoorBlock.isWalledUp(level, BlockPos.ZERO, Direction.NORTH));
    }

    @Test
    void dropsItselfWithoutALootTable()
    {
        List<ItemStack> drops = drops(1, Items.DIAMOND_PICKAXE);

        assertEquals(1, drops.size());
        assertTrue(drops.get(0).is(Items.STONE));
        assertEquals(1, drops.get(0).getCount());
    }

    /** The chorus plant has the same six connections and, other than a block of a pack, a state without being registered here. */
    @Test
    void connectionsFollowTheNeighboursAndTurnWithTheBlock() throws ReflectiveOperationException
    {
        PackConnectedBlock block = mock(PackConnectedBlock.class, CALLS_REAL_METHODS);
        Field configType = PackCubeBlock.class.getDeclaredField("configType");
        configType.setAccessible(true);
        configType.set(block, type());
        BlockState glass = mock(BlockState.class);
        when(glass.is(block)).thenReturn(true);
        BlockState alone = Blocks.CHORUS_PLANT.defaultBlockState();
        LevelAccessor level = mock(LevelAccessor.class);

        BlockState connected = block.updateShape(alone, Direction.NORTH, glass, level, BlockPos.ZERO, BlockPos.ZERO.north());
        assertEquals(alone.setValue(PipeBlock.NORTH, true), connected);
        assertEquals(alone, block.updateShape(connected, Direction.NORTH, Blocks.GLASS.defaultBlockState(), level, BlockPos.ZERO, BlockPos.ZERO.north()));

        BlockState corner = connected.setValue(PipeBlock.UP, true);
        assertEquals(alone.setValue(PipeBlock.EAST, true).setValue(PipeBlock.UP, true), block.rotate(corner, Rotation.CLOCKWISE_90));
        assertEquals(alone.setValue(PipeBlock.SOUTH, true).setValue(PipeBlock.UP, true), block.mirror(corner, Mirror.LEFT_RIGHT));
        assertEquals(corner, block.mirror(corner, Mirror.FRONT_BACK));
    }

    @Test
    void aDoubleSlabDropsBothSlabs() throws ReflectiveOperationException
    {
        PackSlabBlock block = mock(PackSlabBlock.class);
        Field configType = PackSlabBlock.class.getDeclaredField("configType");
        configType.setAccessible(true);
        configType.set(block, type());
        when(block.asItem()).thenReturn(Items.STONE);
        when(block.getDrops(any(), any())).thenCallRealMethod();

        for (SlabType type : SlabType.values())
        {
            BlockState state = mock(BlockState.class);
            when(state.getValue(SlabBlock.TYPE)).thenReturn(type);

            List<ItemStack> drops = block.getDrops(state, params(Items.AIR));

            assertEquals(1, drops.size());
            assertEquals(type == SlabType.DOUBLE ? 2 : 1, drops.get(0).getCount(), type.getSerializedName());
        }
    }

    @Test
    void dropsAnotherItemInStacks()
    {
        List<ItemStack> drops = drops(1, Items.AIR, "Drops minecraft:iron_nugget 70");

        assertEquals(List.of(64, 6), drops.stream().map(ItemStack::getCount).toList());
        assertTrue(drops.stream().allMatch(stack -> stack.is(Items.IRON_NUGGET)));
        assertTrue(drops(1, Items.AIR, "Drops None").isEmpty());
        assertTrue(drops(1, Items.AIR, "Drops minecraft:no_such_item").get(0).is(Items.STONE));
    }

    @Test
    void aBouncyBlockThrowsBackWhoeverDoesNotSneak()
    {
        Entity entity = mock(Entity.class);
        when(entity.getDeltaMovement()).thenReturn(new Vec3(1D, -2D, 0D));

        assertFalse(PackBlockBehaviour.bounce(type(), entity));
        assertTrue(PackBlockBehaviour.bounce(type("Bounciness 0.5"), entity));
        verify(entity).setDeltaMovement(1D, 0.8D, 0D);
        when(entity.isSuppressingBounce()).thenReturn(true);
        assertFalse(PackBlockBehaviour.bounce(type("Bounciness 0.5"), entity));
    }

    @Test
    void propertiesOfEveryKindOfBlockCanBeBuilt()
    {
        for (PackBlockType.Material material : PackBlockType.Material.values())
            assertNotNull(PackBlockBehaviour.properties(type("Material " + material)));
        for (PackBlockType.Piston piston : PackBlockType.Piston.values())
            assertNotNull(PackBlockBehaviour.properties(type("Piston " + piston, "RenderLayer Cutout", "ToolTier Iron", "Flammability 5", "Emissive True", "Sounds bamboo", "MapColour red_wool")));
    }

    private static List<ItemStack> drops(int blocks, Item tool, String... lines)
    {
        Block block = mock(Block.class);
        when(block.asItem()).thenReturn(Items.STONE);
        return PackBlockBehaviour.drops(block, type(lines), params(tool), blocks);
    }

    private static LootParams.Builder params(Item tool)
    {
        ServerLevel level = mock(ServerLevel.class);
        when(level.getRandom()).thenReturn(RandomSource.create(1L));
        LootParams.Builder params = mock(LootParams.Builder.class);
        when(params.getLevel()).thenReturn(level);
        when(params.getOptionalParameter(LootContextParams.TOOL)).thenReturn(new ItemStack(tool));
        return params;
    }

    private static PackBlockType type(String... lines)
    {
        List<String> definition = new ArrayList<>(List.of("ShortName testblock"));
        definition.addAll(List.of(lines));
        PackBlockType type = new PackBlockType();
        type.load(new TypeFile("block", EnumType.BLOCK, new ContentPack("test", Path.of("build", "test-packs", "blocks")), definition));
        return type;
    }

    private static AABB bounds(Direction facing)
    {
        return PropBlock.shape(HITBOX, facing).bounds();
    }
}
