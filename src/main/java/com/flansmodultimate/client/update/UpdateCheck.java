package com.flansmodultimate.client.update;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.update.ModuleRelease;
import com.flansmodultimate.common.update.ReleaseCatalog;
import com.flansmodultimate.common.update.ReleaseVersion;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.util.FlansLog;

import net.minecraft.SharedConstants;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Looks once per launch for a newer release of the installed modules, so that a player who downloaded from
 * CurseForge also learns about a release that is already on GitHub. Only releases tagged for the Minecraft
 * version this game runs count, because every version has its own tags, releases and jars.
 * <p>
 * The check runs off the client thread and keeps its answer for the title screen to show. It never fails
 * loudly: no answer, an unreadable one or a version that is not a version at all simply means no notice.
 */
public final class UpdateCheck
{
    /** An installed module a newer release exists for. */
    public record Outdated(String modId, ReleaseVersion installed, ReleaseVersion latest, String pageUrl)
    {
        /** The module's short name, from the language file where it has one and from the mod list otherwise. */
        public Component displayName()
        {
            String key = NAME_KEY_PREFIX + modId;
            if (I18n.exists(key))
                return Component.translatable(key);
            String listed = PlatformEnvironment.modDisplayName(modId);
            return Component.literal(listed == null ? modId : listed);
        }
    }

    /** The page every notice falls back to, and the one it opens when several modules are out of date. */
    public static final String RELEASES_PAGE = "https://github.com/AntonIT99/Flans-Mod-Ultimate-2.0/releases";

    private static final String RELEASES_API = "https://api.github.com/repos/AntonIT99/Flans-Mod-Ultimate-2.0/releases?per_page=50";
    private static final String NAME_KEY_PREFIX = "gui." + FlansMod.MOD_ID + ".update.module.";
    /** The mod ids this repository releases; a release tag names its module by the same id. */
    private static final List<String> MODULES = List.of(FlansMod.MOD_ID, "wolffsmodnpcs");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static final AtomicBoolean started = new AtomicBoolean();
    private static final AtomicReference<List<Outdated>> outdated = new AtomicReference<>(List.of());

    private UpdateCheck()
    {}

    /** Starts this launch's one check, unless it already ran or the player turned it off. */
    public static void start()
    {
        ModClientConfig config = ModClientConfig.get();
        if (config == null || !config.checkForUpdates || !started.compareAndSet(false, true))
            return;

        // The repository, the Minecraft version and the installed versions are all this request carries
        HttpRequest request = HttpRequest.newBuilder(URI.create(RELEASES_API)).timeout(TIMEOUT).header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28").header("User-Agent", FlansMod.MOD_ID + "-update-check").GET().build();
        HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build().sendAsync(request, HttpResponse.BodyHandlers.ofString())
            .whenComplete(UpdateCheck::completed);
    }

    /** The modules a newer release exists for, empty while the check is still running or found nothing. */
    public static List<Outdated> outdated()
    {
        return outdated.get();
    }

    /** Where a notice sends the player: the one newer release, or the list of releases when there are several. */
    public static String pageUrl()
    {
        List<Outdated> found = outdated.get();
        return found.size() == 1 ? found.get(0).pageUrl() : RELEASES_PAGE;
    }

    private static void completed(HttpResponse<String> response, Throwable error)
    {
        if (error != null)
        {
            FlansLog.log.info("Could not check the GitHub releases for updates: {}", error.getMessage());
            return;
        }
        if (response.statusCode() != 200)
        {
            FlansLog.log.info("Could not check the GitHub releases for updates: HTTP {}", response.statusCode());
            return;
        }

        try
        {
            outdated.set(compare(ReleaseCatalog.parse(response.body())));
        }
        catch (RuntimeException e)
        {
            FlansLog.log.info("Could not read the GitHub releases for updates: {}", e.getMessage());
        }
    }

    private static List<Outdated> compare(List<ModuleRelease> releases)
    {
        String minecraftVersion = SharedConstants.getCurrentVersion().getName();
        List<Outdated> found = new ArrayList<>();
        for (String modId : MODULES)
        {
            // A development build names no version it could compare, so it never reports an update
            ReleaseVersion installed = ReleaseVersion.parse(PlatformEnvironment.modVersion(modId));
            ModuleRelease newest = ReleaseCatalog.newest(releases, modId, minecraftVersion);
            if (installed == null || newest == null || !newest.version().isNewerThan(installed))
                continue;

            found.add(new Outdated(modId, installed, newest.version(), newest.pageUrl().isEmpty() ? RELEASES_PAGE : newest.pageUrl()));
            FlansLog.log.info("{} {} is available for Minecraft {}; this game runs {}", modId, newest.version(), minecraftVersion, installed);
        }
        return List.copyOf(found);
    }
}
