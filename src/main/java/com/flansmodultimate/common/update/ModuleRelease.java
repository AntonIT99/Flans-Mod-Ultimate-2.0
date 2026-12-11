package com.flansmodultimate.common.update;

import org.jetbrains.annotations.Nullable;

/**
 * One published release, as the repository's tags name it: {@code <module>-<minecraft version>-<version>},
 * such as {@code flansmodultimate-1.20.1-2.4}. The module is the mod id of the jar the release carries, so a
 * release only ever concerns the Minecraft version in its own tag.
 */
public record ModuleRelease(String module, String minecraftVersion, ReleaseVersion version, String pageUrl)
{
    /** The release {@code tag} names, or null when the tag does not follow the module, Minecraft version and version pattern. */
    @Nullable
    public static ModuleRelease fromTag(String tag, String pageUrl)
    {
        int versionAt = tag.lastIndexOf('-');
        if (versionAt <= 0)
            return null;
        int minecraftAt = tag.lastIndexOf('-', versionAt - 1);
        if (minecraftAt <= 0)
            return null;

        ReleaseVersion version = ReleaseVersion.parse(tag.substring(versionAt + 1));
        String minecraftVersion = tag.substring(minecraftAt + 1, versionAt);
        if (version == null || ReleaseVersion.parse(minecraftVersion) == null)
            return null;
        return new ModuleRelease(tag.substring(0, minecraftAt), minecraftVersion, version, pageUrl);
    }
}
