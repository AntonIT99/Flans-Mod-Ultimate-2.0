package com.flansmodultimate.apocalyse.common.world;

import com.flansmodultimate.apocalyse.ApocalypseContent;
import com.flansmodultimate.apocalyse.common.entity.TeleporterEntity;
import com.flansmodultimate.config.ModApocalypseConfig;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Travel to a dimension nobody is in, whose chunks are therefore not loaded. */
class ApocalypsePortalManagerTest
{
    private static final int GROUND = 64;
    private static final int MIN_HEIGHT = -64;
    private static final BlockPos CENTER = new BlockPos(40, 70, -25);

    private final Set<ChunkPos> loaded = new HashSet<>();

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    /** A flat level that, like the real one, reports the bottom of the world as the height of an unloaded chunk. */
    private ServerLevel unloadedLevel(boolean flooded)
    {
        ServerLevel level = mock(ServerLevel.class);
        RandomSource random = RandomSource.create(42L);
        when(level.getRandom()).thenReturn(random);
        when(level.getWorldBorder()).thenReturn(new WorldBorder());
        when(level.getMinBuildHeight()).thenReturn(MIN_HEIGHT);
        when(level.hasChunkAt(any(BlockPos.class))).thenAnswer(call -> loaded.contains(new ChunkPos(call.<BlockPos>getArgument(0))));
        when(level.getChunkAt(any(BlockPos.class))).thenAnswer(call ->
        {
            loaded.add(new ChunkPos(call.<BlockPos>getArgument(0)));
            return null;
        });
        when(level.getHeight(any(), anyInt(), anyInt())).thenAnswer(call -> loaded.contains(new ChunkPos(new BlockPos(call.getArgument(1), 0, call.getArgument(2)))) ? GROUND : MIN_HEIGHT);
        when(level.getBlockState(any(BlockPos.class))).thenAnswer(call ->
        {
            if (call.<BlockPos>getArgument(0).getY() >= GROUND)
                return Blocks.AIR.defaultBlockState();
            return (flooded ? Blocks.WATER : Blocks.STONE).defaultBlockState();
        });
        return level;
    }

    @Test
    void aPortalFindsGroundInAnUnloadedDimension()
    {
        ServerLevel level = unloadedLevel(false);
        try (var manager = mockStatic(ApocalypsePortalManager.class, CALLS_REAL_METHODS))
        {
            manager.when(() -> ApocalypsePortalManager.createPortal(any(), any(), any())).thenReturn(true);
            Optional<BlockPos> corner = ApocalypsePortalManager.findOrCreatePortal(level, CENTER, null, 100);
            assertEquals(GROUND, corner.orElseThrow().getY());
            assertEquals(1, loaded.size(), "the first chunk already has room");
        }
    }

    @Test
    void aSearchWithoutGroundLoadsOnlyAFewChunks()
    {
        ServerLevel level = unloadedLevel(true);
        assertTrue(ApocalypsePortalManager.findOrCreatePortal(level, CENTER, null, 100).isEmpty());
        assertEquals(16, loaded.size());
    }

    @Test
    void anArrivalWithoutAPortalFindsGroundInAnUnloadedDimension()
    {
        ServerLevel level = unloadedLevel(false);
        Optional<BlockPos> arrival = ApocalypseWorldgen.findSafeSurface(level, CENTER, 32, RandomSource.create(42L));
        assertEquals(GROUND, arrival.orElseThrow().getY());
        assertEquals(1, loaded.size());
    }

    @Test
    void theReturnPortalIsUsedWhileItsChunkIsUnloadedAndDoesNotSendThePlayerStraightBack() throws ReflectiveOperationException
    {
        BlockPos home = new BlockPos(5000, 70, 5000);
        ServerLevel apocalypse = mock(ServerLevel.class);
        ServerLevel overworld = mock(ServerLevel.class);
        MinecraftServer server = mock(MinecraftServer.class);
        ServerPlayer player = playerOn(server);
        TeleporterEntity teleporter = mock(TeleporterEntity.class);
        ApocalypseSavedData data = mock(ApocalypseSavedData.class);
        when(apocalypse.dimension()).thenReturn(ApocalypseContent.APOCALYPSE_LEVEL);
        when(server.getLevel(Level.OVERWORLD)).thenReturn(overworld);
        when(player.serverLevel()).thenReturn(apocalypse);
        when(player.blockPosition()).thenReturn(CENTER);
        when(data.getEntryPoint(any())).thenReturn(Optional.of(home));
        when(teleporter.getTargetTeleporter()).thenReturn(Optional.of(home));
        try (var manager = mockStatic(ApocalypsePortalManager.class, CALLS_REAL_METHODS);
            var config = mockStatic(ModApocalypseConfig.class);
            var saved = mockStatic(ApocalypseSavedData.class))
        {
            config.when(ModApocalypseConfig::apocalypsePortalsEnabled).thenReturn(true);
            config.when(ModApocalypseConfig::apocalypseDimensionEnabled).thenReturn(true);
            saved.when(() -> ApocalypseSavedData.get(any())).thenReturn(data);
            manager.when(() -> ApocalypsePortalManager.isPortalFrame(overworld, home)).thenReturn(true);

            ApocalypsePortalManager.teleportPlayer(player, teleporter);

            verify(player).teleportTo(eq(overworld), eq(5002D), eq(71D), eq(5002D), anySet(), anyFloat(), anyFloat());
            verify(player).setPortalCooldown(200);
        }
    }

    @SuppressWarnings("java:S3011") // A mock has no constructor call to fill the final server field.
    private static ServerPlayer playerOn(MinecraftServer server) throws ReflectiveOperationException
    {
        ServerPlayer player = mock(ServerPlayer.class);
        var field = ServerPlayer.class.getField("server");
        field.setAccessible(true);
        field.set(player, server);
        return player;
    }
}
