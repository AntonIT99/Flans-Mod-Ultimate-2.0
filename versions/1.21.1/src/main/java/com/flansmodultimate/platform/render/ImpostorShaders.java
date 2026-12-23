package com.flansmodultimate.platform.render;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;

/**
 * The shaders that light a driveable impostor as its model is turned now: one writes which way each texel of a
 * picture faces while it is captured, the other draws the picture with the level's lights from that. Without them,
 * pictures keep the light they were captured under. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ImpostorShaders
{
    @Nullable
    private static ShaderInstance normals;
    @Nullable
    private static ShaderInstance lit;

    public static void register(RegisterShadersEvent event)
    {
        normals = null;
        lit = null;
        try
        {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "impostor_normal"), DefaultVertexFormat.NEW_ENTITY),
                value -> normals = value);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "impostor_lit"), DefaultVertexFormat.NEW_ENTITY),
                value -> lit = value);
        }
        catch (IOException | RuntimeException exception)
        {
            FlansLog.log.warn("Impostor lighting shaders unavailable; driveable impostors keep the light they were captured under", exception);
        }
    }

    /**
     * Whether pictures can be lit as their models are turned: both shaders loaded, and no shader mod in charge of the
     * world's pipeline, which masks what shaders it does not know draw there.
     */
    public static boolean usable()
    {
        return normals != null && lit != null && !ShaderPlatform.isShaderPackInUse() && !ShaderPlatform.isOptiFineLoaded();
    }

    /** Writes the normals of a model in place of its colours. Null until loaded. */
    @Nullable
    public static ShaderInstance normals()
    {
        return normals;
    }

    /** Draws a picture lit from its normals. Null until loaded. */
    @Nullable
    public static ShaderInstance lit()
    {
        return lit;
    }
}
