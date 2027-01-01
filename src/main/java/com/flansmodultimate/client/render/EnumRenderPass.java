package com.flansmodultimate.client.render;

import com.flansmodultimate.config.ModClientConfig;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public enum EnumRenderPass
{
    DEFAULT, GLOW_ALPHA_NO_DEPTH_WRITE, GLOW_ALPHA, GLOW_ADDITIVE;

    public static final List<EnumRenderPass> ORDER = List.of(GLOW_ALPHA_NO_DEPTH_WRITE, GLOW_ALPHA, GLOW_ADDITIVE, DEFAULT);
    /** For models whose see-through parts stand in front of their own solid parts, such as the fluid of a tank or the windows of a cockpit. */
    public static final List<EnumRenderPass> SOLID_FIRST = List.of(DEFAULT, GLOW_ALPHA, GLOW_ALPHA_NO_DEPTH_WRITE, GLOW_ADDITIVE);

    /** Additive glow and glow that writes no depth add light rather than block it, so they cast no shadow. */
    public boolean castsShadow()
    {
        return this == DEFAULT || this == GLOW_ALPHA;
    }

    public RenderType getRenderType(ResourceLocation texture, boolean translucent, boolean cull)
    {
        return switch (this)
        {
            case GLOW_ALPHA_NO_DEPTH_WRITE -> CustomRenderType.entityEmissiveAlphaNoDepthWrite(texture, cull);
            case GLOW_ALPHA -> CustomRenderType.entityEmissiveAlpha(texture, cull);
            case GLOW_ADDITIVE -> CustomRenderType.entityEmissiveAdditive(texture, cull);
            default -> {
                if (translucent)
                {
                    if (ModClientConfig.get().enableFastTranslucentRendering)
                        yield CustomRenderType.entityTranslucentUnsorted(texture, cull);
                    yield cull ? RenderType.entityTranslucentCull(texture) : RenderType.entityTranslucent(texture);
                }
                if (cull)
                    yield RenderType.entityCutout(texture);

                yield RenderType.entityCutoutNoCull(texture);
            }
        };
    }

    public RenderType getArmorRenderType(ResourceLocation texture, boolean translucent, boolean cull)
    {
        return switch (this)
        {
            case GLOW_ALPHA_NO_DEPTH_WRITE -> CustomRenderType.entityEmissiveAlphaNoDepthWrite(texture, cull);
            case GLOW_ALPHA -> CustomRenderType.entityEmissiveAlpha(texture, cull);
            case GLOW_ADDITIVE -> CustomRenderType.entityEmissiveAdditive(texture, cull);
            default -> {
                if (!translucent)
                    yield CustomRenderType.armorCutout(texture, cull);
                yield ModClientConfig.get().enableFastTranslucentRendering ? CustomRenderType.armorTranslucentUnsorted(texture, cull) : CustomRenderType.armorTranslucent(texture, cull);
            }
        };
    }
}
