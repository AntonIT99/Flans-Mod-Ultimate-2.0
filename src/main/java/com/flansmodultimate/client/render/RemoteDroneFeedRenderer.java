package com.flansmodultimate.client.render;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.RemoteDroneClient;
import com.flansmodultimate.client.render.thermal.ThermalVision;
import com.flansmodultimate.mixin.PostChainAccessor;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;

/**
 * The look of a Labjac remote drone feed, drawn over the level as the fork's post shaders were: static for a moment once the feed is
 * lost, and a faint CRT picture over a quadcopter's first-person feed. A thermal image takes precedence over both, as in the fork.
 */
public final class RemoteDroneFeedRenderer
{
    private static final ResourceLocation STATIC = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "shaders/post/drone_static.json");
    private static final ResourceLocation CRT = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "shaders/post/drone_crt.json");

    @Nullable
    private static PostChain chain;
    @Nullable
    private static ResourceLocation loaded;
    private static boolean failed;
    private static int width;
    private static int height;

    private RemoteDroneFeedRenderer()
    {}

    public static void reset()
    {
        close();
        failed = false;
    }

    private static void close()
    {
        if (chain != null)
            chain.close();
        chain = null;
        loaded = null;
    }

    /** Once the level is drawn, after any thermal image. */
    // The post chain is cached between frames and closed on reset, not per call.
    @SuppressWarnings("java:S2093")
    public static void render(float partialTick)
    {
        ResourceLocation effect = effect();
        if (effect == null)
        {
            close();
            return;
        }
        if (failed)
            return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        try
        {
            if (chain == null || !effect.equals(loaded))
            {
                close();
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, effect);
                loaded = effect;
                width = -1;
            }
            if (width != main.width || height != main.height)
            {
                chain.resize(main.width, main.height);
                width = main.width;
                height = main.height;
            }
            float time = (Util.getMillis() % 1_000_000L) / 1000F;
            for (PostPass pass : ((PostChainAccessor) chain).flansmodultimatePasses())
                pass.getEffect().safeGetUniform("FeedTime").set(time);
            // Post passes clear their output; keep the world depth for whatever is drawn after the level.
            RenderTarget depth = chain.getTempTarget("depth");
            depth.copyDepthFrom(main);
            chain.process(partialTick);
            main.copyDepthFrom(depth);
        }
        catch (Exception ex)
        {
            close();
            failed = true;
            FlansLog.log.error("Could not render the remote drone feed; reload resources to retry", ex);
        }
        finally
        {
            main.bindWrite(false);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
        }
    }

    @Nullable
    private static ResourceLocation effect()
    {
        if (ThermalVision.active())
            return null;
        if (RemoteDroneClient.isFeedStatic())
            return STATIC;
        return RemoteDroneClient.isQuadcopterFeed() ? CRT : null;
    }
}
