package com.flansmodultimate.content;

import com.flansmodultimate.FlansMod;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.flag.FeatureFlagSet;

/** Supplies the block tags of content-pack blocks, which are registered before data packs load. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PackBlockTagSource
{
    private static final String DESCRIPTION = "Flan block tags";
    private static final String ID = FlansMod.MOD_ID + ":block_tags";
    private static final String TAG_FOLDER = "tags/blocks";

    public static RepositorySource create()
    {
        return acceptor ->
        {
            int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
            Pack.Info info = new Pack.Info(Component.literal(DESCRIPTION), format, format, FeatureFlagSet.of(), false);
            acceptor.accept(Pack.create(ID, Component.literal(DESCRIPTION), true, id -> new Tags(), info, PackType.SERVER_DATA, Pack.Position.TOP, false, PackSource.BUILT_IN));
        };
    }

    private static final class Tags extends GeneratedDataPack
    {
        private Tags()
        {
            super(PackBlockTags.ofRegisteredBlocks(TAG_FOLDER));
        }

        @Override
        @NotNull
        public String packId()
        {
            return ID;
        }

        @Override
        public boolean isBuiltin()
        {
            return true;
        }
    }
}
