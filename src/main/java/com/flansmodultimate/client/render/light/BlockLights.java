package com.flansmodultimate.client.render.light;

import com.flansmodultimate.FlansMod;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Finds the glowing blocks of this mod and its packs around the camera. A few chunk sections are looked through each tick,
 * so a placed block lights up within a second. Blocks of one kind that stand together count as one light. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BlockLights
{
    private static final int SECTION_RADIUS = 2;
    private static final int SECTIONS_PER_TICK = 10;
    private static final int MAX_LIGHTS = 24;
    /** Blocks of one kind are merged within cells of 2 to this power blocks. */
    private static final int CELL_BITS = 2;
    private static final float RADIUS_PER_LEVEL = 0.95F;
    private static final float STRENGTH = 0.9F;
    private static final float TINT = 0.85F;
    /** Share of a block's light that is lost against full daylight */
    private static final float DAYLIGHT_LOSS = 0.9F;

    private record Source(Vec3 position, Vector3f colour, int level, BlockPos open)
    {}

    private record Cell(long cell, Block block)
    {}

    private static final Long2ObjectMap<List<Source>> sections = new Long2ObjectOpenHashMap<>();
    private static final Map<BlockState, Vector3f> colours = new IdentityHashMap<>();
    @Nullable
    private static ClientLevel scannedLevel;
    private static long scannedTick;
    private static int next;

    static List<ColouredLight> collect(ClientLevel level, Vec3 camera)
    {
        scan(level, SectionPos.of(BlockPos.containing(camera)));
        float daylight = Mth.clamp((level.getSkyDarken(1F) - 0.2F) / 0.8F, 0F, 1F);
        List<ColouredLight> lights = new ArrayList<>();
        for (List<Source> sources : sections.values())
        {
            for (Source source : sources)
            {
                float sun = daylight * level.getBrightness(LightLayer.SKY, source.open) / 15F;
                float share = 1F - DAYLIGHT_LOSS * sun;
                lights.add(ColouredLight.block(source.position.subtract(camera).toVector3f(), source.colour.x, source.colour.y, source.colour.z, source.level * RADIUS_PER_LEVEL, STRENGTH * share,
                    TINT * share));
            }
        }
        lights.sort(Comparator.comparingDouble(ColouredLight::distanceSquared));
        return lights.size() > MAX_LIGHTS ? lights.subList(0, MAX_LIGHTS) : lights;
    }

    private static void scan(ClientLevel level, SectionPos centre)
    {
        if (level != scannedLevel)
        {
            sections.clear();
            scannedLevel = level;
        }
        else if (level.getGameTime() == scannedTick)
        {
            return;
        }
        scannedTick = level.getGameTime();
        sections.keySet().removeIf(key -> Math.abs(SectionPos.x(key) - centre.x()) > SECTION_RADIUS || Math.abs(SectionPos.y(key) - centre.y()) > SECTION_RADIUS
            || Math.abs(SectionPos.z(key) - centre.z()) > SECTION_RADIUS);
        int width = 2 * SECTION_RADIUS + 1;
        for (int i = 0; i < SECTIONS_PER_TICK; i++)
        {
            next = (next + 1) % (width * width * width);
            SectionPos section = centre.offset(next % width - SECTION_RADIUS, next / width % width - SECTION_RADIUS, next / (width * width) - SECTION_RADIUS);
            List<Source> sources = scanSection(level, section);
            if (sources.isEmpty())
                sections.remove(section.asLong());
            else
                sections.put(section.asLong(), sources);
        }
    }

    private static List<Source> scanSection(ClientLevel level, SectionPos position)
    {
        LevelChunk chunk = level.getChunkSource().getChunkNow(position.x(), position.z());
        int index = level.getSectionIndexFromSectionY(position.y());
        if (chunk == null || index < 0 || index >= chunk.getSectionsCount())
            return List.of();
        LevelChunkSection section = chunk.getSection(index);
        // Asks the palette only, which rules out nearly every section
        if (section.hasOnlyAir() || !section.maybeHas(BlockLights::glows))
            return List.of();

        Map<Cell, List<BlockPos>> cells = new LinkedHashMap<>();
        for (int i = 0; i < 4096; i++)
        {
            int x = i & 15;
            int y = i >> 8;
            int z = i >> 4 & 15;
            BlockState state = section.getBlockState(x, y, z);
            if (glows(state))
                cells.computeIfAbsent(new Cell(BlockPos.asLong(x >> CELL_BITS, y >> CELL_BITS, z >> CELL_BITS), state.getBlock()), key -> new ArrayList<>())
                    .add(new BlockPos(position.minBlockX() + x, position.minBlockY() + y, position.minBlockZ() + z));
        }
        List<Source> sources = new ArrayList<>();
        cells.values().forEach(blocks -> sources.add(merge(level, blocks)));
        return sources;
    }

    private static Source merge(ClientLevel level, List<BlockPos> blocks)
    {
        Vec3 sum = Vec3.ZERO;
        for (BlockPos block : blocks)
            sum = sum.add(Vec3.atCenterOf(block));
        BlockState state = level.getBlockState(blocks.get(0));
        return new Source(sum.scale(1D / blocks.size()), colours.computeIfAbsent(state, BlockLights::colour), state.getLightEmission(), blocks.get(blocks.size() - 1).above());
    }

    private static boolean glows(BlockState state)
    {
        return state.getLightEmission() > 0 && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().startsWith(FlansMod.FLANSMOD_ID);
    }

    /** The colour of the block's texture, in which bright and colourful pixels count most: a lamp shines like its glass, not like its frame. */
    private static Vector3f colour(BlockState state)
    {
        TextureAtlasSprite sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
        Vector3f sum = new Vector3f();
        for (int x = 0; x < sprite.contents().width(); x++)
        {
            for (int y = 0; y < sprite.contents().height(); y++)
            {
                int abgr = sprite.getPixelRGBA(0, x, y);
                if (abgr >>> 24 < 128)
                    continue;
                Vector3f pixel = new Vector3f((abgr & 255) / 255F, (abgr >> 8 & 255) / 255F, (abgr >> 16 & 255) / 255F);
                sum.add(pixel.mul(weight(pixel)));
            }
        }
        return normalise(sum);
    }

    static float weight(Vector3f pixel)
    {
        float brightness = Math.max(pixel.x, Math.max(pixel.y, pixel.z));
        float saturation = brightness <= 0F ? 0F : 1F - Math.min(pixel.x, Math.min(pixel.y, pixel.z)) / brightness;
        return brightness * brightness * (0.05F + saturation * saturation);
    }

    /** Scales the colour to full brightness; without any, the light is white. */
    static Vector3f normalise(Vector3f colour)
    {
        float brightness = Math.max(colour.x, Math.max(colour.y, colour.z));
        return brightness <= 0F ? new Vector3f(1F) : new Vector3f(colour).div(brightness);
    }
}
