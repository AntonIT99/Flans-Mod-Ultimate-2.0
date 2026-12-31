package com.flansmodultimate.common.factions;

import com.flansmodultimate.api.factions.FactionRelation;
import com.flansmodultimate.api.factions.IFactionsListener;
import com.flansmodultimate.api.factions.IFlansFaction;
import com.flansmodultimate.util.FlansLog;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** The factions of the data packs with what operators changed about them in this world. Changes belong on the server thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Factions
{
    /** Folder in the data packs. Not "factions", which other mods may read in every namespace. */
    static final String FOLDER = "flan_factions";

    /** What the files say, waiting for the running server to take it over. */
    private static final AtomicReference<List<Faction>> READ = new AtomicReference<>();
    /** What the files said when the server took them over last. */
    private static final AtomicReference<List<Faction>> FILES = new AtomicReference<>(List.of());
    private static final AtomicReference<SortedMap<ResourceLocation, IFlansFaction>> KNOWN = new AtomicReference<>(Collections.emptySortedMap());
    private static final List<IFactionsListener> LISTENERS = new CopyOnWriteArrayList<>();

    /** Reads the files whenever the data packs are loaded. */
    public static final class Loader extends SimpleJsonResourceReloadListener
    {
        public Loader()
        {
            super(new Gson(), FOLDER);
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler)
        {
            READ.set(read(files));
        }
    }

    /** The factions of these files, without those that cannot be read. */
    static List<Faction> read(Map<ResourceLocation, JsonElement> files)
    {
        List<Faction> factions = new ArrayList<>();
        new TreeMap<>(files).forEach((id, file) ->
        {
            try
            {
                factions.add(Faction.read(id, GsonHelper.convertToJsonObject(file, FOLDER)));
            }
            catch (JsonParseException exception)
            {
                FlansLog.log.warn("The faction {} is left out: {}", id, exception.getMessage());
            }
        });
        return List.copyOf(factions);
    }

    /** Takes over what has been read since the last time: once the server has started, and after each reload. */
    public static void update(MinecraftServer server)
    {
        List<Faction> read = READ.getAndSet(null);
        if (read == null)
            return;
        FILES.set(read);
        refresh(server);
    }

    /** Forgets the factions of a server that stops. */
    public static void clear()
    {
        FILES.set(List.of());
        KNOWN.set(Collections.emptySortedMap());
    }

    private static void refresh(MinecraftServer server)
    {
        SortedMap<ResourceLocation, IFlansFaction> before = KNOWN.get();
        KNOWN.set(FactionRules.resolve(FILES.get(), FactionSavedData.get(server).changes()));
        tell(listener -> listener.factionsChanged(server));
        FactionAllegiance.warnOfNewWars(server, before);
    }

    // --- Reading ---

    public static List<IFlansFaction> all()
    {
        return List.copyOf(KNOWN.get().values());
    }

    public static Optional<IFlansFaction> find(ResourceLocation id)
    {
        return Optional.ofNullable(KNOWN.get().get(id));
    }

    static boolean isKnown(ResourceLocation id)
    {
        return KNOWN.get().containsKey(id);
    }

    // --- Changes by operators. What equals the files is not kept, so that a later version of them counts. ---

    public static void setRelation(MinecraftServer server, ResourceLocation faction, ResourceLocation other, FactionRelation relation)
    {
        IFlansFaction one = known(faction);
        IFlansFaction two = known(other);
        if (faction.equals(other) || one.getRelation(other) == relation)
            return;
        FactionRelation declared = FactionRules.declared(file(one), file(two));
        FactionSavedData.get(server).setRelation(FactionPair.of(faction, other), relation == declared ? null : relation);
        refresh(server);
    }

    public static void setColour(MinecraftServer server, ResourceLocation faction, int colour)
    {
        IFlansFaction known = known(faction);
        int wanted = colour & 0xFFFFFF;
        if (known.getColour() == wanted)
            return;
        FactionSavedData.get(server).setColour(faction, wanted == file(known).getColour() ? null : wanted);
        refresh(server);
    }

    public static void setRejoinMinutes(MinecraftServer server, ResourceLocation faction, int minutes)
    {
        IFlansFaction known = known(faction);
        int wanted = Math.max(0, minutes);
        if (known.getRejoinMinutes() == wanted)
            return;
        FactionSavedData.get(server).setRejoinMinutes(faction, wanted == file(known).getRejoinMinutes() ? null : wanted);
        refresh(server);
    }

    static IFlansFaction known(ResourceLocation id)
    {
        return find(id).orElseThrow(() -> new IllegalArgumentException("There is no faction " + id));
    }

    private static Faction file(IFlansFaction faction)
    {
        return FILES.get().stream().filter(file -> file.getId().equals(faction.getId())).findFirst().orElseThrow();
    }

    // --- Listeners ---

    public static void addListener(IFactionsListener listener)
    {
        LISTENERS.add(listener);
    }

    static List<IFactionsListener> listeners()
    {
        return LISTENERS;
    }

    static void tell(Consumer<IFactionsListener> event)
    {
        for (IFactionsListener listener : LISTENERS)
        {
            try
            {
                event.accept(listener);
            }
            catch (RuntimeException exception)
            {
                FlansLog.log.error("A listener for factions failed", exception);
            }
        }
    }
}
