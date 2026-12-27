package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.guns.DeployedGunPlacement;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Where a deployable gun may stand, and how its operator mans it there. The gun faces south, so its operator is to the north. */
class DeployedGunPlacementTest
{
    private static final BlockPos SUPPORT = new BlockPos(0, 0, 0);

    private EntityTestWorld world;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void open()
    {
        world = new EntityTestWorld();
        when(world.level.noCollision(any(), any())).thenAnswer(call -> isFree(call.getArgument(1)));
    }

    @AfterEach
    void close()
    {
        world.close();
    }

    @Test
    void aGunStandsOnOpenGround()
    {
        floor(0);
        assertEquals(new Vec3(0.5D, 1D, 0.5D), find().base());
    }

    @Test
    void aGunStandsOnTheRealSurfaceOfItsBlock()
    {
        assertEquals(0.5D, heightOn(Blocks.STONE_SLAB), 1.0E-6D);
        assertEquals(1D / 16D, heightOn(Blocks.WHITE_CARPET), 1.0E-6D);
        assertEquals(1D, heightOn(Blocks.OAK_FENCE), 1.0E-6D);
        assertEquals(1D, heightOn(Blocks.OAK_LEAVES), 1.0E-6D);
    }

    @Test
    void theVisibleTopOfABlockIsAimedAtEvenWhereItsCollisionIsHigher()
    {
        put(0, 0, 0, Blocks.OAK_FENCE);
        assertTrue(isOnTop(new Vec3(0.5D, 1D, 0.5D)));
        assertFalse(isOnTop(new Vec3(0.5D, 0.6D, 0.4D)));
        assertFalse(isOnTop(new Vec3(3D, 1D, 0.5D)));
        put(0, 0, 0, Blocks.STONE);
        assertTrue(isOnTop(new Vec3(0.5D, 1D, 0.5D)));
        assertFalse(isOnTop(new Vec3(0.5D, 0.6D, 0D)));
    }

    @Test
    void aGunNeedsASurfaceAndRoomForItselfAndItsBarrel()
    {
        assertTrue(DeployedGunPlacement.find(world.level, SUPPORT, Direction.SOUTH).isEmpty());
        floor(0);
        put(0, 1, 1, Blocks.WHITE_CARPET);
        put(1, 1, 0, Blocks.OAK_FENCE);
        assertNotNull(find());
        put(0, 1, 1, Blocks.STONE);
        assertTrue(DeployedGunPlacement.find(world.level, SUPPORT, Direction.SOUTH).isEmpty());
        assertTrue(DeployedGunPlacement.find(world.level, SUPPORT, Direction.NORTH).isPresent());
        put(0, 1, 0, Blocks.STONE);
        assertTrue(DeployedGunPlacement.find(world.level, SUPPORT, Direction.NORTH).isEmpty());
    }

    @Test
    void aSecondGunDoesNotFitOnTheSameBlock()
    {
        floor(0);
        when(world.level.getEntitiesOfClass(eq(DeployedGun.class), any(AABB.class))).thenReturn(List.of(mock(DeployedGun.class)));
        assertTrue(DeployedGunPlacement.find(world.level, SUPPORT, Direction.SOUTH).isEmpty());
    }

    @Test
    void theOperatorLiesBehindAGunOnTheGroundAndStandsUpWhenLeaving()
    {
        floor(0);
        DeployedGun gun = gun(1D);
        Player operator = operator(Player.class, new Vec3(0.5D, 1D, -1D));
        doReturn(operator).when(gun).getFirstPassenger();
        assertEquals(new Vec3(0.5D, 1D, 0.5D - 1.5D - 0.6D), position(gun, operator));
        assertTrue(gun.isEmplacementOperatorProne(operator));
        verify(operator).setForcedPose(Pose.SWIMMING);

        when(operator.getForcedPose()).thenReturn(Pose.SWIMMING);
        position(gun, operator);
        verify(operator, times(1)).setForcedPose(Pose.SWIMMING);
        gun.removePassenger(operator);
        verify(operator).setForcedPose(null);
        assertFalse(gun.isEmplacementOperatorProne(operator));
    }

    @Test
    void aLyingOperatorMovesCloserInFrontOfAnObstacle()
    {
        floor(0);
        // The post stands right behind the feet of an operator who lies as close to the gun as possible.
        put(0, 1, -2, Blocks.OAK_FENCE);
        LivingEntity operator = operator(LivingEntity.class, new Vec3(0.5D, 1D, -1D));
        DeployedGun gun = gun(1D);
        assertEquals(-1D, position(gun, operator).z, 1.0E-6D);
        put(0, 1, -2, Blocks.STONE);
        assertTrue(gun.getEmplacementOperatorPosition(operator).isEmpty());
    }

    @Test
    void theOperatorStandsBehindAGunOnARaisedBlock()
    {
        floor(-1);
        put(0, 0, 0, Blocks.STONE);
        LivingEntity operator = operator(LivingEntity.class, new Vec3(0.5D, 0D, -1D));
        DeployedGun gun = gun(1D);
        doReturn(operator).when(gun).getFirstPassenger();
        assertEquals(new Vec3(0.5D, 0D, -1D), position(gun, operator));
        assertFalse(gun.isEmplacementOperatorProne(operator));
    }

    @Test
    void anOperatorWhoTurnsAtARaisedGunStopsAtItsBlockInsteadOfClimbingIt()
    {
        floor(-1);
        put(0, 0, 0, Blocks.STONE);
        LivingEntity operator = operator(LivingEntity.class, new Vec3(0.5D, 0D, -0.5D));
        when(operator.getBoundingBox()).thenReturn(new AABB(0.2D, 0D, -0.8D, 0.8D, 1.8D, -0.2D));
        when(operator.getYRot()).thenReturn(40F);
        DeployedGun gun = gun(1D);
        gun.configType = new CloseGun();
        doReturn(operator).when(gun).getFirstPassenger();
        Vec3 position = position(gun, operator);
        assertEquals(0D, position.y, 1.0E-6D);
        assertTrue(position.x > 0.6D && position.z + 0.3D <= 1.0E-6D, "turns as far as the block allows");
        assertFalse(gun.isEmplacementOperatorProne(operator));
        assertEquals(40F, gun.getYRot(), 0.001F);
    }

    @Test
    void theOperatorStandsBehindAGunOnASlabAndLiesBehindOneOnACarpet()
    {
        floor(0);
        put(0, 1, 0, Blocks.STONE_SLAB);
        LivingEntity operator = operator(LivingEntity.class, new Vec3(0.5D, 1D, -1D));
        DeployedGun gun = gun(1.5D);
        assertEquals(new BlockPos(0, 1, 0), gun.assemblySupport());
        assertEquals(new Vec3(0.5D, 1D, -1D), position(gun, operator));
        assertEquals(1D, position(gun(1.0625D), operator).y, 1.0E-6D);
        assertEquals(-1.6D, position(gun(1.0625D), operator).z, 1.0E-6D);
    }

    private <T extends LivingEntity> T operator(Class<T> type, Vec3 feet)
    {
        T operator = world.target(type, feet);
        when(operator.getBbWidth()).thenReturn(0.6F);
        return operator;
    }

    private DeployedGun gun(double height)
    {
        DeployedGun gun = spy(new DeployedGun(EntityType.SNOWBALL, world.level));
        gun.configType = new GunType();
        gun.setPos(0.5D, height, 0.5D);
        gun.blockPos = BlockPos.containing(0.5D, height - 1.0E-4D, 0.5D).above();
        return gun;
    }

    private static Vec3 position(DeployedGun gun, LivingEntity operator)
    {
        Vec3[] position = new Vec3[1];
        gun.positionRider(operator, (entity, x, y, z) -> position[0] = new Vec3(x, y, z));
        assertNotNull(position[0]);
        return position[0];
    }

    /** @return whether a standing player north of the block aims at its top */
    private boolean isOnTop(Vec3 point)
    {
        Vec3 eyes = new Vec3(0.5D, 1.62D, -1.5D);
        Vec3 end = eyes.add(point.subtract(eyes).normalize().scale(5D));
        BlockHitResult hit = world.level.clip(new ClipContext(eyes, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, operator(LivingEntity.class, eyes)));
        return DeployedGunPlacement.isOnTop(world.level, hit, eyes, end);
    }

    private DeployedGunPlacement find()
    {
        return DeployedGunPlacement.find(world.level, SUPPORT, Direction.SOUTH).orElseThrow();
    }

    private double heightOn(Block block)
    {
        put(0, 0, 0, block);
        return find().base().y;
    }

    private void floor(int y)
    {
        for (int x = -4; x <= 4; x++)
            for (int z = -4; z <= 4; z++)
                put(x, y, z, Blocks.STONE);
    }

    private void put(int x, int y, int z, Block block)
    {
        world.blocks.put(new BlockPos(x, y, z), block.defaultBlockState());
    }

    /** Its operator stands so close that a full turn would take them into the block under the gun. */
    private static final class CloseGun extends GunType
    {
        private CloseGun()
        {
            standBackDist = 1F;
        }
    }

    private boolean isFree(AABB space)
    {
        return world.blocks.entrySet().stream().noneMatch(entry -> entry.getValue().getCollisionShape(world.level, entry.getKey()).toAabbs().stream()
            .anyMatch(box -> box.move(entry.getKey()).intersects(space.deflate(1.0E-6D))));
    }
}
