package com.flansmodultimate.platform.render;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.render.light.ColouredLight;
import com.flansmodultimate.client.render.light.ColouredLights;
import com.flansmodultimate.client.render.thermal.ThermalVision;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.util.List;

/**
 * Adds coloured light to the finished level: from a copy of the picture and its depth it works out where each pixel is,
 * and adds what each light throws there. The light engine and the chunks are not involved. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ColouredLightRenderer
{
    @Nullable
    private static ShaderInstance shader;
    /** What the level looked like before the lights, as a picture cannot be read while it is drawn to. */
    @Nullable
    private static RenderTarget copy;

    public static void register(RegisterShadersEvent event)
    {
        shader = null;
        try
        {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "coloured_light"), DefaultVertexFormat.POSITION),
                value -> shader = value);
        }
        catch (IOException | RuntimeException exception)
        {
            FlansLog.log.warn("Coloured light shader unavailable; bolts, blades and flashlights keep their white light", exception);
        }
    }

    /** Shader mods replace the world's pipeline and light it themselves; thermal sights show heat, not light. */
    private static boolean usable()
    {
        return shader != null && ModClientConfig.get().colouredLights && !ShaderPlatform.isShaderPackInUse() && !ShaderPlatform.isOptiFineLoaded() && !ThermalVision.active();
    }

    /** Draws the lights once the solid world, water and particles are on screen. */
    public static void render(RenderLevelStageEvent event)
    {
        Minecraft mc = Minecraft.getInstance();
        boolean usable = usable() && mc.level != null;
        ColouredLights.setActive(usable);
        if (!usable)
            return;
        float partialTick = ClientPlatform.partialTick(event);
        Matrix4f view = event.getPoseStack().last().pose();
        List<ColouredLight> lights = ColouredLights.collect(mc.level, event.getCamera().getPosition(), new Matrix3f(view).invert(), partialTick);
        if (lights.isEmpty())
            return;

        RenderTarget main = mc.getMainRenderTarget();
        Matrix4f viewProjection = new Matrix4f(event.getProjectionMatrix()).mul(view);
        try
        {
            copyPicture(main);
            main.bindWrite(true);
            draw(lights, viewProjection, main.width, main.height);
        }
        finally
        {
            RenderSystem.disableScissor();
            main.bindWrite(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private static void copyPicture(RenderTarget main)
    {
        if (copy == null)
            copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        // Depth can only be copied between buffers of the same format
        if (main.isStencilEnabled() && !copy.isStencilEnabled())
            copy.enableStencil();
        if (copy.width != main.width || copy.height != main.height)
            copy.resize(main.width, main.height, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    private static void draw(List<ColouredLight> lights, Matrix4f viewProjection, int width, int height)
    {
        ShaderInstance program = shader;
        RenderTarget picture = copy;
        if (program == null || picture == null)
            return;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        program.setSampler("Picture", picture.getColorTextureId());
        program.setSampler("Depth", picture.getDepthTextureId());
        program.safeGetUniform("InverseViewProjection").set(new Matrix4f(viewProjection).invert());
        program.safeGetUniform("PixelSize").set(1F / width, 1F / height);
        for (ColouredLight light : lights)
        {
            int[] bounds = light.screenBounds(viewProjection, width, height);
            if (bounds == null)
                continue;
            RenderSystem.enableScissor(bounds[0], bounds[1], bounds[2], bounds[3]);
            set(program, "LightFrom", light.from());
            set(program, "LightTo", light.to());
            set(program, "ConeDirection", light.direction());
            program.safeGetUniform("LightShape").set(light.radius(), light.innerCos(), light.outerCos());
            if (light.tint() > 0F)
                drawQuad(program, light, 1F, light.tint());
            drawQuad(program, light, light.strength(), 0F);
        }
        program.clear();
    }

    private static void drawQuad(ShaderInstance program, ColouredLight light, float strength, float tint)
    {
        program.safeGetUniform("LightColour").set(light.red() * strength, light.green() * strength, light.blue() * strength);
        program.safeGetUniform("Tint").set(tint);
        program.apply();
        // Set by hand after the shader: it only switches blending where it differs from the shader before it
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(tint > 0F ? GlStateManager.SourceFactor.DST_COLOR : GlStateManager.SourceFactor.ONE, tint > 0F ? GlStateManager.DestFactor.ZERO : GlStateManager.DestFactor.ONE,
            GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        builder.vertex(-1D, -1D, 0D).endVertex();
        builder.vertex(1D, -1D, 0D).endVertex();
        builder.vertex(1D, 1D, 0D).endVertex();
        builder.vertex(-1D, 1D, 0D).endVertex();
        BufferUploader.draw(builder.end());
    }

    private static void set(ShaderInstance program, String uniform, Vector3f value)
    {
        program.safeGetUniform(uniform).set(value.x, value.y, value.z);
    }
}