package com.flansmodultimate.platform;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.VersionChecker;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.util.thread.EffectiveSide;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.MinecraftServer;

/** Loader boundary for runtime side, production, loaded-mod, update-check and current-server queries. */
public final class PlatformEnvironment
{
    /**
     * What the loader's update check found for an installed mod. {@code finished} stays false while the check runs,
     * and for good when the loader's version check is turned off; {@code newerVersion} names a newer release, and
     * {@code pageUrl} the page the mod's update JSON lists for it.
     */
    public record UpdateCheckResult(boolean finished, @Nullable String newerVersion, @Nullable String pageUrl)
    {
        static final UpdateCheckResult PENDING = new UpdateCheckResult(false, null, null);
        static final UpdateCheckResult NOTHING_NEWER = new UpdateCheckResult(true, null, null);
    }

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

    /**
     * The result of the loader's update check for an installed mod, which reads the update JSON its metadata names.
     * A mod that is not installed has nothing newer.
     */
    public static UpdateCheckResult updateCheckResult(String modId)
    {
        return ModList.get().getModContainerById(modId).map(container -> updateCheckResult(VersionChecker.getResult(container.getModInfo())))
            .orElse(UpdateCheckResult.NOTHING_NEWER);
    }

    private static UpdateCheckResult updateCheckResult(VersionChecker.CheckResult result)
    {
        if (result.status() == VersionChecker.Status.PENDING)
            return UpdateCheckResult.PENDING;
        boolean outdated = result.status() == VersionChecker.Status.OUTDATED || result.status() == VersionChecker.Status.BETA_OUTDATED;
        if (!outdated || result.target() == null)
            return UpdateCheckResult.NOTHING_NEWER;
        // The update JSON lists each version's release page where the format has its changelog
        String pageUrl = result.changes() == null ? null : result.changes().get(result.target());
        return new UpdateCheckResult(true, result.target().toString(), pageUrl);
    }

    /** The running integrated or dedicated server, or {@code null} when none is running. */
    @Nullable
    public static MinecraftServer currentServer()
    {
        return ServerLifecycleHooks.getCurrentServer();
    }
}
