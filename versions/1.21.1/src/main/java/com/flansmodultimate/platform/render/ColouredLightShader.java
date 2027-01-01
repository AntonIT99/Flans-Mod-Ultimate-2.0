package com.flansmodultimate.platform.render;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.render.light.ColouredLightRenderer;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;

/** Loads the shader of {@link ColouredLightRenderer}. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ColouredLightShader
{
    public static void register(RegisterShadersEvent event)
    {
        ColouredLightRenderer.setShader(null);
        try
        {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "coloured_light"), DefaultVertexFormat.POSITION),
                ColouredLightRenderer::setShader);
        }
        catch (IOException | RuntimeException exception)
        {
            FlansLog.log.warn("Coloured light shader unavailable; everything keeps its white light", exception);
        }
    }
}
