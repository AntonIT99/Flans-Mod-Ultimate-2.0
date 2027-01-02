package com.flansmodultimate.common.world;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LightHeightsTest
{
    private static final int X = -37;
    private static final int Z = 21;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @ParameterizedTest
    @ValueSource(ints = {-2048, -64, 0, 319, 2047})
    void placesThatCanBePackedStayAsTheyAre(int height)
    {
        BlockPos pos = new BlockPos(X, height, Z);

        assertEquals(pos, BlockPos.of(LightHeights.packed(pos, pos.asLong())));
    }

    @ParameterizedTest
    @ValueSource(ints = {2048, 3000, 4096, 4160, 20000})
    void higherPlacesHaveTheSkyLightOfTheGreatestHeight(int height)
    {
        LevelLightEngine light = darkGround();
        BlockPos pos = new BlockPos(X, height, Z);
        BlockPos lookedUp = BlockPos.of(LightHeights.packed(pos, pos.asLong()));

        assertEquals(new BlockPos(X, LightHeights.TOP, Z), lookedUp);
        assertEquals(15, sky(light, lookedUp));
    }

    /** The reason for the class. If this fails, Minecraft no longer needs it. */
    @Test
    void minecraftItselfFindsNoLightAboveTheGreatestHeight()
    {
        LevelLightEngine light = darkGround();

        assertEquals(15, sky(light, new BlockPos(X, LightHeights.TOP, Z)));
        assertEquals(0, sky(light, new BlockPos(X, LightHeights.TOP + 1, Z)));
        assertEquals(0, sky(light, new BlockPos(X, 3000, Z)));
    }

    private static int sky(LevelLightEngine light, BlockPos pos)
    {
        return light.getLayerListener(LightLayer.SKY).getLightValue(pos);
    }

    /** A world with one dark section at the place, as in the rock above the bedrock. */
    private static LevelLightEngine darkGround()
    {
        LevelLightEngine light = new LevelLightEngine(new LightChunkGetter()
        {
            @Override
            public LightChunk getChunkForLighting(int chunkX, int chunkZ)
            {
                return null;
            }

            @Override
            public BlockGetter getLevel()
            {
                return EmptyBlockGetter.INSTANCE;
            }
        }, false, true);
        SectionPos ground = SectionPos.of(new BlockPos(X, -64, Z));
        light.queueSectionData(LightLayer.SKY, ground, new DataLayer());
        light.updateSectionStatus(ground, false);
        light.runLightUpdates();
        return light;
    }
}
