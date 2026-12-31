package com.wolffsmod.npcs.platform;

import com.wolffsmod.npcs.model.FlanModelEntities;
import com.wolffsmod.npcs.model.HiddenMapIcons;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.jetbrains.annotations.NotNull;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;

import java.util.List;
import java.util.Optional;

/** Adds the {@link HiddenMapIcons} to the client's resource packs when Chunk Pregenerator is there to read them. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HiddenMapIconsSource
{
    public static void register(AddPackFindersEvent event)
    {
        if (event.getPackType() != PackType.CLIENT_RESOURCES || !ModList.get().isLoaded(HiddenMapIcons.CHUNK_PREGENERATOR))
            return;
        Component title = Component.literal(HiddenMapIcons.DESCRIPTION);
        PackLocationInfo location = new PackLocationInfo(HiddenMapIcons.PACK_ID, title, PackSource.BUILT_IN, Optional.empty());
        Pack.Metadata metadata = new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of(), true);
        PackSelectionConfig selection = new PackSelectionConfig(true, Pack.Position.BOTTOM, false);
        event.addRepositorySource(acceptor -> acceptor.accept(new Pack(location, new Resources(), metadata, selection)));
    }

    private static final class Resources implements Pack.ResourcesSupplier
    {
        @Override
        @NotNull
        public PackResources openPrimary(@NotNull PackLocationInfo location)
        {
            return new Icons(location);
        }

        @Override
        @NotNull
        public PackResources openFull(@NotNull PackLocationInfo location, @NotNull Pack.Metadata metadata)
        {
            return new Icons(location);
        }
    }

    private static final class Icons extends HiddenMapIcons
    {
        private final PackLocationInfo location;

        private Icons(PackLocationInfo location)
        {
            super(FlanModelEntities::getIds);
            this.location = location;
        }

        @Override
        @NotNull
        public PackLocationInfo location()
        {
            return location;
        }
    }
}
