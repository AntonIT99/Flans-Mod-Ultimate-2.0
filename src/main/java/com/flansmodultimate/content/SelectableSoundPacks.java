package com.flansmodultimate.content;

import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.packs.PackResources;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Alternative sounds a content mod ships in {@code resourcepacks/<name>}, which players turn on in the resource pack screen.
 * The sound priority overlay lies above every pack of that screen, so it asks here which of them are on and lets their audio win.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SelectableSoundPacks
{
    static final String FOLDER = "resourcepacks";

    private static final AtomicReference<Supplier<Collection<String>>> selection = new AtomicReference<>(List::of);

    /** One pack as the resource pack screen lists it, titled like its folder. */
    record SoundPack(String id, String title, Path root)
    {
        PackResources open()
        {
            return new SoundPriority.Source(id, root, null).open();
        }
    }

    /** The client names the IDs of its selected resource packs, lowest first. */
    public static void setSelection(Supplier<Collection<String>> selectedIds)
    {
        selection.set(selectedIds);
    }

    static List<SoundPack> find(String modId, Path resourceRoot)
    {
        Path folder = resourceRoot.resolve(FOLDER);
        if (!Files.isDirectory(folder))
            return List.of();
        try (Stream<Path> packs = Files.list(folder))
        {
            return packs.filter(pack -> Files.isRegularFile(pack.resolve("pack.mcmeta"))).map(pack -> create(modId, pack)).sorted((a, b) -> a.id().compareTo(b.id())).toList();
        }
        catch (IOException exception)
        {
            FlansLog.log.error("Could not list the resource packs of '{}'", modId, exception);
            return List.of();
        }
    }

    private static SoundPack create(String modId, Path root)
    {
        // Folders inside an archive may be listed with a trailing separator.
        String name = root.getFileName().toString().replace("/", "");
        return new SoundPack(modId + ":" + FOLDER + "/" + name, name, root);
    }

    /** The packs that are turned on, highest first. */
    static List<SoundPack> selected()
    {
        List<SoundPack> available = new ArrayList<>();
        for (PackagedContentLoader.RegisteredModule module : PackagedContentLoader.getRegisteredModules())
            available.addAll(find(module.modId(), module.resourceRoot()));
        return available.isEmpty() ? available : selected(available, selection.get().get());
    }

    static List<SoundPack> selected(List<SoundPack> available, Collection<String> selectedIds)
    {
        List<SoundPack> packs = new ArrayList<>();
        for (String id : selectedIds)
            available.stream().filter(pack -> pack.id().equals(id)).forEach(pack -> packs.add(0, pack));
        return packs;
    }
}
