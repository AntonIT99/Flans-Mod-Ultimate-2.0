package com.flansmodultimate.platform;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.util.thread.EffectiveSide;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.MinecraftServer;

/** Loader boundary for runtime side, production, loaded-mod, and current-server queries. */
public final class PlatformEnvironment
{
    private PlatformEnvironment()
    {}

    public static boolean isClient()
    {
        return FMLEnvironment.dist == Dist.CLIENT;
    }

    /** Logical thread side, including the integrated server in a physical client. */
    public static boolean isServerThread()
    {
        return EffectiveSide.get().isServer();
    }

    public static boolean isProduction()
    {
        return FMLEnvironment.production;
    }

    /** A class from the loader's own jar, for building compile classpaths that include the loader. */
    public static Class<?> loaderClass()
    {
        return ModList.class;
    }

    public static boolean isModLoaded(String modId)
    {
        return ModList.get().isLoaded(modId);
    }

    /** The version an installed mod names in its metadata, or {@code null} when it is not installed. */
    @Nullable
    public static String modVersion(String modId)
    {
        return ModList.get().getModContainerById(modId).map(container -> container.getModInfo().getVersion().toString()).orElse(null);
    }

    /** The name an installed mod is listed under, or {@code null} when it is not installed. */
    @Nullable
    public static String modDisplayName(String modId)
    {
        return ModList.get().getModContainerById(modId).map(container -> container.getModInfo().getDisplayName()).orElse(null);
    }

    /** The running integrated or dedicated server, or {@code null} when none is running. */
    @Nullable
    public static MinecraftServer currentServer()
    {
        return ServerLifecycleHooks.getCurrentServer();
    }
}
