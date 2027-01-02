package com.flansmodultimate.client.render;

import com.flansmodultimate.client.outside.OutsideScene;
import com.flansmodultimate.client.render.effects.GlowOverSky;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.client.render.light.ShaderPackLights;
import com.flansmodultimate.client.render.texture.PackTextures;
import com.flansmodultimate.platform.render.ImpostorShaders;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class CustomRenderType
{
    private record TexDepthCullKey(ResourceLocation texture, boolean depthWrite, boolean cull, boolean smooth, boolean shaderPack)
    {}
    private record TexCullKey(ResourceLocation texture, boolean cull)
    {}
    private static final LinkedHashMap<ResourceLocation, RenderType[]> GPU_MODELS = new LinkedHashMap<>(64, 0.75F, true);
    private static final LinkedHashMap<ResourceLocation, RenderType[]> GPU_ARMOR_MODELS = new LinkedHashMap<>(64, 0.75F, true);
    /** Textures each batched variant keeps a render type for; the least recently used one is dropped beyond it. */
    private static final int MAX_GPU_MODEL_TEXTURES = 256;

    /** One shared shard, so render types of the same kind compare and sort as one state. */
    private static final RenderStateShard.TransparencyStateShard GPU_OPAQUE_TRANSPARENCY = new RenderStateShard.TransparencyStateShard("gpu_opaque", RenderSystem::disableBlend, () ->
    {
    });

    public static RenderType gpuModel(ResourceLocation texture, boolean translucent, boolean cull)
    {
        return gpuModel(GPU_MODELS, texture, translucent, cull, false);
    }

    /**
     * The batched render type of a Flan armour model: {@link #gpuModel} plus the armour layer's view offset, so a batched
     * uniform wins the depth test against the body it is worn on exactly as the unbatched armour types do. The offset is
     * applied by the layering shard when the batch opens its draws, before the shader reads the model-view matrix.
     */
    public static RenderType gpuArmorModel(ResourceLocation texture, boolean translucent, boolean cull)
    {
        return gpuModel(GPU_ARMOR_MODELS, texture, translucent, cull, true);
    }

    private static RenderType gpuModel(LinkedHashMap<ResourceLocation, RenderType[]> cache, ResourceLocation texture, boolean translucent, boolean cull, boolean armor)
    {
        RenderType[] variants = cache.get(texture);
        if (variants == null)
        {
            if (cache.size() >= MAX_GPU_MODEL_TEXTURES)
            {
                var iterator = cache.keySet().iterator();
                iterator.next();
                iterator.remove();
            }
            variants = new RenderType[4];
            cache.put(texture, variants);
        }
        int variant = (translucent ? 2 : 0) + (cull ? 1 : 0);
        if (variants[variant] == null)
        {
            RenderType.CompositeState.CompositeStateBuilder builder = RenderType.CompositeState.builder().setShaderState(new RenderStateShard.ShaderStateShard(GpuModelCache::shader))
                .setTextureState(armor ? new ArmorTextureState(texture) : new RenderStateShard.TextureStateShard(texture, false, false)).setTransparencyState(translucent ? EMISSIVE_ALPHA_TRANSPARENCY : GPU_OPAQUE_TRANSPARENCY)
                .setCullState(new RenderStateShard.CullStateShard(cull)).setLightmapState(new RenderStateShard.LightmapStateShard(true)).setOverlayState(new RenderStateShard.OverlayStateShard(true));
            if (armor)
                builder.setLayeringState(ARMOR_VIEW_OFFSET_LAYERING);
            variants[variant] = RenderType.create(armor ? "rigid_armor_model" : "rigid_model", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false,
                builder.createCompositeState(false));
        }
        return variants[variant];
    }

    /** Standard alpha blending */
    private static final RenderStateShard.TransparencyStateShard EMISSIVE_ALPHA_TRANSPARENCY = new RenderStateShard.TransparencyStateShard("emissive_alpha_transparency", () ->
    {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
            GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        ShaderPackLights.startLitSurface();
    }, () ->
    {
        ShaderPackLights.endGlow();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });

    /** Additive blending */
    private static final RenderStateShard.TransparencyStateShard EMISSIVE_ADDITIVE_TRANSPARENCY = new RenderStateShard.TransparencyStateShard("emissive_additive_transparency", () ->
    {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        ShaderPackLights.startHalo();
    }, () ->
    {
        ShaderPackLights.endGlow();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });

    /** Every type made so far for glow that writes no depth but is hidden by what stands in front of it. */
    private static final Set<RenderType> WITHOUT_DEPTH = ConcurrentHashMap.newKeySet();

    private static final Function<TexDepthCullKey, RenderType> ENTITY_EMISSIVE_ALPHA = Util
        .memoize(key -> createEntityEmissive(key, EMISSIVE_ALPHA_TRANSPARENCY, key.depthWrite() ? "entity_emissive_alpha" : "entity_emissive_alpha_no_depth_write"));
    private static final Function<TexDepthCullKey, RenderType> ENTITY_EMISSIVE_ADDITIVE = Util
        .memoize(key -> createEntityEmissive(key, EMISSIVE_ADDITIVE_TRANSPARENCY, key.depthWrite() ? "entity_emissive_additive" : "entity_emissive_additive_no_depth_write"));
    private static final Function<TexDepthCullKey, RenderType> SMOOTH_GLOW_SEE_THROUGH = Util
        .memoize(key -> createEntityEmissive(key, EMISSIVE_ADDITIVE_TRANSPARENCY, "smooth_glow_see_through", new RenderStateShard.DepthTestStateShard("always", GL11C.GL_ALWAYS), null));
    private static final Function<TexCullKey, RenderType> ENTITY_TRANSLUCENT_UNSORTED = Util.memoize(key -> createEntityTranslucentUnsorted(key.texture(), key.cull()));
    private static final Function<ResourceLocation, RenderType> IMPOSTOR_NORMALS = Util.memoize(CustomRenderType::createImpostorNormals);
    /** Texture unit of the page that holds which way an impostor's texels face; the overlay and the lightmap take 1 and 2. */
    private static final int IMPOSTOR_NORMAL_SAMPLER = 3;
    private static final Function<TexCullKey, RenderType> ARMOR_CUTOUT = Util.memoize(key -> createArmorCutout(key.texture(), key.cull()));
    private static final Function<TexCullKey, RenderType> ARMOR_TRANSLUCENT = Util.memoize(key -> createArmorTranslucent(key.texture(), key.cull(), true));
    private static final Function<TexCullKey, RenderType> ARMOR_TRANSLUCENT_UNSORTED = Util.memoize(key -> createArmorTranslucent(key.texture(), key.cull(), false));

    private static final Function<TexDepthCullKey, RenderType> ARMOR_EMISSIVE = Util.memoize(CustomRenderType::createArmorEmissive);

    /** Vanilla view-offset scale, which pulls geometry towards a perspective camera at the origin */
    private static final float ARMOR_VIEW_OFFSET_SCALE = 0.99975586F;
    /** Orthographic armor offset in normalized device depth: 64 steps of a 24-bit depth buffer */
    private static final float ARMOR_ORTHOGRAPHIC_DEPTH_OFFSET = 1F / (1 << 17);

    private static final RenderStateShard.LayeringStateShard ARMOR_VIEW_OFFSET_LAYERING = new RenderStateShard.LayeringStateShard("armor_view_offset_layering", () ->
    {
        VertexPlatform.pushModelView();
        applyArmorViewOffset(RenderSystem.getProjectionMatrix(), VertexPlatform.modelView());
        RenderSystem.applyModelViewMatrix();
    }, () ->
    {
        VertexPlatform.popModelView();
        RenderSystem.applyModelViewMatrix();
    });

    /** Twice as far, for what lies flush with a piece that is offset itself. */
    private static final RenderStateShard.LayeringStateShard ARMOR_OVERLAY_LAYERING = new RenderStateShard.LayeringStateShard("armor_overlay_layering", () ->
    {
        VertexPlatform.pushModelView();
        applyArmorViewOffset(RenderSystem.getProjectionMatrix(), VertexPlatform.modelView());
        applyArmorViewOffset(RenderSystem.getProjectionMatrix(), VertexPlatform.modelView());
        RenderSystem.applyModelViewMatrix();
    }, () ->
    {
        VertexPlatform.popModelView();
        RenderSystem.applyModelViewMatrix();
    });

    /**
     * Moves armor slightly towards the viewer, so parts lying flush with the body they are worn on win the depth test.
     * The vanilla view-offset scale only does that for a perspective camera at the origin. Under an orthographic
     * projection, as in GUI entity previews, it shrinks the armor towards the screen origin and pushes it away from the
     * viewer, hiding thin parts inside the body; there the armor is shifted along the view axis by a fixed depth instead.
     */
    static void applyArmorViewOffset(Matrix4f projection, Matrix4f modelView)
    {
        boolean orthographic = Math.abs(projection.m23()) < 1.0E-6F && Math.abs(projection.m22()) > 1.0E-12F;
        if (orthographic)
            modelView.translateLocal(0F, 0F, -ARMOR_ORTHOGRAPHIC_DEPTH_OFFSET / projection.m22());
        else
            modelView.scale(ARMOR_VIEW_OFFSET_SCALE);
    }

    /**
     * Vanilla draws glow as texture times colour, ignoring light and fog. Shader mods map that shader to their text
     * program, which lights it like an ordinary surface, so glow would darken at night. With a pack active, the
     * translucent emissive entity shader selects the pack's glowing-entity program instead; it needs the entity
     * vertex format, which every glow renderer already writes in full.
     */
    private static RenderType createEntityEmissive(TexDepthCullKey key, RenderStateShard.TransparencyStateShard transparency, String debugName)
    {
        RenderType type = createEntityEmissive(key, transparency, debugName, new RenderStateShard.DepthTestStateShard("<=", GL11C.GL_LEQUAL), null);
        if (!key.depthWrite())
            WITHOUT_DEPTH.add(type);
        return type;
    }

    private static RenderType createEntityEmissive(TexDepthCullKey key, RenderStateShard.TransparencyStateShard transparency, String debugName, RenderStateShard.DepthTestStateShard depthTest,
        @Nullable RenderStateShard.LayeringStateShard layering)
    {
        RenderStateShard.WriteMaskStateShard writeMask = new RenderStateShard.WriteMaskStateShard(true, key.depthWrite());
        RenderType.CompositeState.CompositeStateBuilder builder = RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(key.shaderPack() ? GameRenderer::getRendertypeEntityTranslucentEmissiveShader : GameRenderer::getPositionColorTexLightmapShader))
            .setTextureState(new RenderStateShard.TextureStateShard(key.texture(), key.smooth(), false)).setTransparencyState(transparency).setCullState(new RenderStateShard.CullStateShard(key.cull()))
            .setLightmapState(new RenderStateShard.LightmapStateShard(true)).setOverlayState(new RenderStateShard.OverlayStateShard(true)).setWriteMaskState(writeMask)
            .setDepthTestState(depthTest);
        if (layering != null)
            builder.setLayeringState(layering);
        RenderType.CompositeState state = builder.createCompositeState(true);

        String name = (key.cull() ? debugName + "_cull" : debugName) + (key.shaderPack() ? "_shader_pack" : "");
        return RenderType.create(name, key.shaderPack() ? DefaultVertexFormat.NEW_ENTITY : DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS, 256, true, true, state);
    }

    /** Whether this is glow of this mod that leaves no depth where it is drawn, other than glow seen through walls. */
    public static boolean leavesNoDepth(RenderType type)
    {
        return WITHOUT_DEPTH.contains(type);
    }

    private static boolean forShaderPack()
    {
        return ShaderPlatform.isShaderPackInUse() && !GlowOverSky.isDrawing() && !OutsideScene.isActive();
    }

    private static RenderType createArmorEmissive(TexDepthCullKey key)
    {
        return createEntityEmissive(key, EMISSIVE_ALPHA_TRANSPARENCY, "armor_emissive", new RenderStateShard.DepthTestStateShard("<=", GL11C.GL_LEQUAL), ARMOR_OVERLAY_LAYERING);
    }

    private static TexDepthCullKey emissiveKey(ResourceLocation texture, boolean depthWrite, boolean cull)
    {
        return new TexDepthCullKey(texture, depthWrite, cull, false, forShaderPack());
    }

    /**
     * Draws a driveable impostor lit as its model is turned now, from the page of its picture and the page that holds
     * which way each texel faces. Not kept: the caller holds it for as long as it holds the two pages.
     */
    public static RenderType impostorLit(ResourceLocation picture, ResourceLocation normals)
    {
        RenderStateShard.EmptyTextureStateShard textures = new RenderStateShard.EmptyTextureStateShard(() ->
        {
            // As the vanilla texture state samples the picture, so that it looks no different lit this way
            Minecraft.getInstance().getTextureManager().getTexture(picture).setFilter(false, false);
            Minecraft.getInstance().getTextureManager().getTexture(normals).setFilter(false, false);
            RenderSystem.setShaderTexture(0, picture);
            RenderSystem.setShaderTexture(IMPOSTOR_NORMAL_SAMPLER, normals);
        }, () ->
        {
            // Nothing to put back: the next texture state sets its own
        });
        RenderType.CompositeState state = RenderType.CompositeState.builder().setShaderState(new RenderStateShard.ShaderStateShard(ImpostorShaders::lit)).setTextureState(textures)
            .setTransparencyState(EMISSIVE_ALPHA_TRANSPARENCY).setCullState(new RenderStateShard.CullStateShard(false)).setLightmapState(new RenderStateShard.LightmapStateShard(true))
            .setOverlayState(new RenderStateShard.OverlayStateShard(true)).createCompositeState(true);
        return RenderType.create("impostor_lit", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, false, state);
    }

    /** Writes which way a model's surface faces in place of its colour, cut out by its skin, while an impostor of it is captured. */
    public static RenderType impostorNormals(ResourceLocation skin)
    {
        return IMPOSTOR_NORMALS.apply(skin);
    }

    private static RenderType createImpostorNormals(ResourceLocation skin)
    {
        RenderType.CompositeState state = RenderType.CompositeState.builder().setShaderState(new RenderStateShard.ShaderStateShard(ImpostorShaders::normals))
            .setTextureState(new RenderStateShard.TextureStateShard(skin, false, false)).setCullState(new RenderStateShard.CullStateShard(false)).createCompositeState(false);
        return RenderType.create("impostor_normals", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false, state);
    }

    private static RenderType createEntityTranslucentUnsorted(ResourceLocation texture, boolean cull)
    {
        RenderType.CompositeState state = RenderType.CompositeState.builder().setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getRendertypeEntityTranslucentShader))
            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false)).setTransparencyState(EMISSIVE_ALPHA_TRANSPARENCY).setCullState(new RenderStateShard.CullStateShard(cull))
            .setLightmapState(new RenderStateShard.LightmapStateShard(true)).setOverlayState(new RenderStateShard.OverlayStateShard(true)).createCompositeState(true);

        // The final argument disables quad sorting on upload. High-poly legacy models
        // are mostly opaque and pay a disproportionate CPU cost for that sorting when
        // their complete texture is rendered through an alpha-blended layer.
        return RenderType.create(cull ? "entity_translucent_unsorted_cull" : "entity_translucent_unsorted", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, false, state);
    }

    private static RenderType createArmorCutout(ResourceLocation texture, boolean cull)
    {
        RenderType.CompositeState state = RenderType.CompositeState.builder().setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getRendertypeArmorCutoutNoCullShader))
            .setTextureState(new ArmorTextureState(texture)).setCullState(new RenderStateShard.CullStateShard(cull))
            .setLightmapState(new RenderStateShard.LightmapStateShard(true)).setOverlayState(new RenderStateShard.OverlayStateShard(true)).setLayeringState(ARMOR_VIEW_OFFSET_LAYERING)
            .createCompositeState(true);

        return RenderType.create(cull ? "armor_cutout_cull" : "armor_cutout_no_cull", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, false, state);
    }

    private static RenderType createArmorTranslucent(ResourceLocation texture, boolean cull, boolean sortOnUpload)
    {
        RenderType.CompositeState state = RenderType.CompositeState.builder().setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getRendertypeEntityTranslucentShader))
            .setTextureState(new ArmorTextureState(texture)).setTransparencyState(EMISSIVE_ALPHA_TRANSPARENCY).setCullState(new RenderStateShard.CullStateShard(cull))
            .setLightmapState(new RenderStateShard.LightmapStateShard(true)).setOverlayState(new RenderStateShard.OverlayStateShard(true)).setLayeringState(ARMOR_VIEW_OFFSET_LAYERING)
            .createCompositeState(true);

        String debugName = sortOnUpload ? "armor_translucent" : "armor_translucent_unsorted";
        return RenderType.create(cull ? debugName + "_cull" : debugName + "_no_cull", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, sortOnUpload, state);
    }

    /** Emissive alpha-blended layer (writes depth) */
    public static RenderType entityEmissiveAlpha(ResourceLocation tex)
    {
        return entityEmissiveAlpha(tex, false);
    }

    public static RenderType entityEmissiveAlpha(ResourceLocation tex, boolean cull)
    {
        return ENTITY_EMISSIVE_ALPHA.apply(emissiveKey(tex, true, cull));
    }

    /** Emissive alpha-blended layer (does NOT write depth) */
    public static RenderType entityEmissiveAlphaNoDepthWrite(ResourceLocation tex)
    {
        return entityEmissiveAlphaNoDepthWrite(tex, false);
    }

    public static RenderType entityEmissiveAlphaNoDepthWrite(ResourceLocation tex, boolean cull)
    {
        return ENTITY_EMISSIVE_ALPHA.apply(emissiveKey(tex, false, cull));
    }

    /** The same for what shines on a piece of armor, or on a part of a species drawn like one. */
    public static RenderType armorEmissiveAlpha(ResourceLocation tex, boolean cull)
    {
        return ARMOR_EMISSIVE.apply(emissiveKey(tex, false, cull));
    }

    /** Emissive additive layer (writes depth) */
    public static RenderType entityEmissiveAdditive(ResourceLocation tex)
    {
        return entityEmissiveAdditive(tex, false);
    }

    public static RenderType entityEmissiveAdditive(ResourceLocation tex, boolean cull)
    {
        return ENTITY_EMISSIVE_ADDITIVE.apply(emissiveKey(tex, true, cull));
    }

    /** Emissive additive layer (does NOT write depth) */
    public static RenderType entityEmissiveAdditiveNoDepthWrite(ResourceLocation tex)
    {
        return entityEmissiveAdditiveNoDepthWrite(tex, false);
    }

    public static RenderType entityEmissiveAdditiveNoDepthWrite(ResourceLocation tex, boolean cull)
    {
        return ENTITY_EMISSIVE_ADDITIVE.apply(emissiveKey(tex, false, cull));
    }

    /** Light added to what is behind it, from both sides and without depth, whose texture is smoothed instead of showing its texels. */
    public static RenderType smoothGlow(ResourceLocation tex)
    {
        return ENTITY_EMISSIVE_ADDITIVE.apply(new TexDepthCullKey(tex, false, false, true, forShaderPack()));
    }

    /** Like {@link #smoothGlow}, but through everything that stands in front of it. */
    public static RenderType smoothGlowSeeThrough(ResourceLocation tex)
    {
        return SMOOTH_GLOW_SEE_THROUGH.apply(new TexDepthCullKey(tex, false, false, true, forShaderPack()));
    }

    public static RenderType entityTranslucentUnsorted(ResourceLocation tex, boolean cull)
    {
        return ENTITY_TRANSLUCENT_UNSORTED.apply(new TexCullKey(tex, cull));
    }

    public static RenderType armorCutout(ResourceLocation tex, boolean cull)
    {
        return ARMOR_CUTOUT.apply(new TexCullKey(tex, cull));
    }

    public static RenderType armorTranslucent(ResourceLocation tex, boolean cull)
    {
        return ARMOR_TRANSLUCENT.apply(new TexCullKey(tex, cull));
    }

    public static RenderType armorTranslucentUnsorted(ResourceLocation tex, boolean cull)
    {
        return ARMOR_TRANSLUCENT_UNSORTED.apply(new TexCullKey(tex, cull));
    }

    /** Armor layer render type with armor z-offset and entity-style partial alpha blending */
    public static RenderType armorTranslucentNoCull(ResourceLocation tex)
    {
        return armorTranslucent(tex, false);
    }

    /** Debug lines drawn over all geometry, like the legacy debug boxes rendered with depth testing disabled */
    public static RenderType debugLinesSeeThrough()
    {
        return VanillaShardRenderTypes.DEBUG_LINES_SEE_THROUGH;
    }

    /** Vanilla debug filled box drawn over all geometry */
    public static RenderType debugFilledBoxSeeThrough()
    {
        return VanillaShardRenderTypes.DEBUG_FILLED_BOX_SEE_THROUGH;
    }

    /** Draws armor from the smaller copies of its texture when it is seen small. */
    private static final class ArmorTextureState extends RenderStateShard.TextureStateShard
    {
        private ArmorTextureState(ResourceLocation texture)
        {
            super(texture, false, true);
        }

        @Override
        public void setupRenderState()
        {
            super.setupRenderState();
            PackTextures.drawFromOneCopy();
        }
    }

    /** Never instantiated; extends RenderType only to reach the protected vanilla render state shards */
    private abstract static class VanillaShardRenderTypes extends RenderType
    {
        /** Vanilla lines without depth testing or depth writes */
        private static final RenderType DEBUG_LINES_SEE_THROUGH = RenderType.create("debug_lines_see_through", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 256, false, false,
            RenderType.CompositeState.builder().setShaderState(RENDERTYPE_LINES_SHADER).setLineState(DEFAULT_LINE).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL)
                .setWriteMaskState(COLOR_WRITE).setDepthTestState(NO_DEPTH_TEST).createCompositeState(false));

        /** Vanilla debug filled box without depth testing or depth writes */
        private static final RenderType DEBUG_FILLED_BOX_SEE_THROUGH = RenderType.create("debug_filled_box_see_through", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLE_STRIP, 131072,
            false, true, RenderType.CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setWriteMaskState(COLOR_WRITE)
                .setDepthTestState(NO_DEPTH_TEST).createCompositeState(false));

        // RenderType has no default constructor, so the subclass must declare one.
        @SuppressWarnings({"java:S1144", "java:S107"})
        private VanillaShardRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState,
            Runnable clearState)
        {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }
    }
}
