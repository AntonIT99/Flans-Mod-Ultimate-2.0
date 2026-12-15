package com.flansmodultimate.client.update;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.update.ReleaseVersion;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Tells the title screen about a newer release of the installed modules, so that a player who downloaded from
 * CurseForge also learns about a release that is already on GitHub.
 * <p>
 * The loader's own update check does the request, once per launch and off the client thread: it reads the update
 * JSON each module names in its metadata, which the release workflow writes from the release tags and which lists
 * only releases for the Minecraft version this game runs. That file is served without the rate limit of the GitHub
 * API, however many players share an address. No answer, an unreadable one or a version that is not a version at
 * all simply means no notice.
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

    private static final String NAME_KEY_PREFIX = "gui." + FlansMod.MOD_ID + ".update.module.";
    /** The mod ids this repository releases with an update JSON. */
    private static final List<String> MODULES = List.of(FlansMod.MOD_ID, "wolffsmodnpcs");

    /** The answer once the loader finished checking every module; null until then. */
    private static final AtomicReference<List<Outdated>> finished = new AtomicReference<>();

    private UpdateCheck()
    {}

    /** The modules a newer release exists for, empty while the loader is still checking, when it found nothing or when the player turned notices off. */
    public static List<Outdated> outdated()
    {
        ModClientConfig config = ModClientConfig.get();
        if (config == null || !config.checkForUpdates)
            return List.of();

        List<Outdated> known = finished.get();
        if (known != null)
            return known;

        boolean allFinished = true;
        List<Outdated> found = new ArrayList<>();
        for (String modId : MODULES)
        {
            PlatformEnvironment.UpdateCheckResult result = PlatformEnvironment.updateCheckResult(modId);
            allFinished &= result.finished();
            Outdated entry = compare(modId, result);
            if (entry != null)
                found.add(entry);
        }
        if (!allFinished)
            return List.of();

        List<Outdated> answer = List.copyOf(found);
        if (finished.compareAndSet(null, answer))
            answer.forEach(entry -> FlansLog.log.info("{} {} is available; this game runs {}", entry.modId(), entry.latest(), entry.installed()));
        return finished.get();
    }

    /** Where a notice sends the player: the one newer release, or the list of releases when there are several. */
    public static String pageUrl()
    {
        List<Outdated> found = outdated();
        return found.size() == 1 ? found.get(0).pageUrl() : RELEASES_PAGE;
    }

    @Nullable
    private static Outdated compare(String modId, PlatformEnvironment.UpdateCheckResult result)
    {
        // A development build names no version it could compare, so it never reports an update
        ReleaseVersion installed = ReleaseVersion.parse(PlatformEnvironment.modVersion(modId));
        ReleaseVersion latest = ReleaseVersion.parse(result.newerVersion());
        if (installed == null || latest == null || !latest.isNewerThan(installed))
            return null;
        String pageUrl = result.pageUrl();
        return new Outdated(modId, installed, latest, pageUrl == null || !pageUrl.startsWith("https://") ? RELEASES_PAGE : pageUrl);
    }
}
