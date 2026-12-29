package com.flansmodultimate.content;

import com.flansmodultimate.FlansMod;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.flag.FeatureFlagSet;

import java.util.List;
import java.util.Optional;

/** Supplies the block tags of content-pack blocks, which are registered before data packs load. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PackBlockTagSource
{
    private static final String DESCRIPTION = "Flan block tags";
    private static final String ID = FlansMod.MOD_ID + ":block_tags";
    private static final String TAG_FOLDER = "tags/block";

    public static RepositorySource create()
    {
        return acceptor ->
        {
            PackLocationInfo location = new PackLocationInfo(ID, Component.literal(DESCRIPTION), PackSource.BUILT_IN, Optional.empty());
            Pack.ResourcesSupplier resources = new Pack.ResourcesSupplier()
            {
                @Override
                @NotNull
                public PackResources openPrimary(@NotNull PackLocationInfo info)
                {
                    return new Tags(info);
                }

                @Override
                @NotNull
                public PackResources openFull(@NotNull PackLocationInfo info, @NotNull Pack.Metadata metadata)
                {
                    return new Tags(info);
                }
            };
            Pack.Metadata metadata = new Pack.Metadata(Component.literal(DESCRIPTION), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of());
            acceptor.accept(new Pack(location, resources, metadata, new PackSelectionConfig(true, Pack.Position.TOP, false)));
        };
    }

    private static final class Tags extends GeneratedDataPack
    {
        private final PackLocationInfo location;

        private Tags(PackLocationInfo location)
        {
            super(PackBlockTags.ofRegisteredBlocks(TAG_FOLDER));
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
