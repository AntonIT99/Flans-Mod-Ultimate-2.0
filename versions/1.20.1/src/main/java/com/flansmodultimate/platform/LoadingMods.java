package com.flansmodultimate.platform;

import net.minecraftforge.fml.loading.LoadingModList;
import org.jetbrains.annotations.Nullable;

/** Loader boundary for questions about installed mods while the game's classes are still being prepared, before any mod runs. */
final class LoadingMods
{
    private LoadingMods()
    {}

    /** The version a mod names in its metadata, or {@code null} when it is not installed. */
    @Nullable
    static String version(String modId)
    {
        LoadingModList mods = LoadingModList.get();
        return mods == null ? null
            : mods.getMods().stream().filter(mod -> mod.getModId().equals(modId)).map(mod -> mod.getVersion().toString()).findFirst().orElse(null);
    }
}
