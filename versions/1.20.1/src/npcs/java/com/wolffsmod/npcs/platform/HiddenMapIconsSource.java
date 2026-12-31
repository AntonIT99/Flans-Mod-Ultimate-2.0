package com.wolffsmod.npcs.platform;

import com.wolffsmod.npcs.model.FlanModelEntities;
import com.wolffsmod.npcs.model.HiddenMapIcons;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.NotNull;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;

/** Adds the {@link HiddenMapIcons} to the client's resource packs when Chunk Pregenerator is there to read them. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HiddenMapIconsSource
{
    public static void register(AddPackFindersEvent event)
    {
        if (event.getPackType() != PackType.CLIENT_RESOURCES || !ModList.get().isLoaded(HiddenMapIcons.CHUNK_PREGENERATOR))
            return;
        Component title = Component.literal(HiddenMapIcons.DESCRIPTION);
        int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
        Pack.Info info = new Pack.Info(title, format, format, FeatureFlagSet.of(), true);
        event.addRepositorySource(acceptor -> acceptor
            .accept(Pack.create(HiddenMapIcons.PACK_ID, title, true, id -> new Icons(), info, PackType.CLIENT_RESOURCES, Pack.Position.BOTTOM, false, PackSource.BUILT_IN)));
    }

    private static final class Icons extends HiddenMapIcons
    {
        private Icons()
        {
            super(FlanModelEntities::getIds);
        }

        @Override
        @NotNull
        public String packId()
        {
            return PACK_ID;
        }

        @Override
        public boolean isBuiltin()
        {
            return true;
        }
    }
}
