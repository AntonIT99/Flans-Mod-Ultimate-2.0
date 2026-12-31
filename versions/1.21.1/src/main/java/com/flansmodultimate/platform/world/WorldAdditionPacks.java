package com.flansmodultimate.platform.world;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.content.WorldAdditionRegistry;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The built-in data packs of the {@linkplain WorldAddition world additions}, which each world has switched on or off.
 *
 * <p>
 * They hold the {@code dimension} files only. What those refer to, such as {@code dimension_type}, biomes and
 * {@code noise_settings}, is in the always-loaded data on purpose: Minecraft writes a world's whole {@code LEVEL_STEM} registry
 * into level.dat, and those entries are stored as plain registry keys. If the referenced definitions disappeared when a pack was
 * disabled, decoding level.dat would fail and the world would refuse to load.
 * </p>
 *
 * <p>
 * Minecraft switches a pack a world does not know yet on by itself if its source says so. That is how the default of an addition
 * reaches dedicated servers, and how a world from before it was optional gets dimensions added since.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorldAdditionPacks
{
    public static RepositorySource create()
    {
        return packs -> WorldAdditionRegistry.all().forEach(addition -> load(addition, packs));
    }

    private static void load(WorldAddition addition, Consumer<Pack> packs)
    {
        ResourceLocation id = addition.id();
        IModFileInfo mod = ModList.get().getModFileById(id.getNamespace());
        if (mod == null)
        {
            FlansLog.log.warn("Unable to register the data pack {}: there is no mod with the id {}", id, id.getNamespace());
            return;
        }

        Path root = mod.getFile().findResource("datapacks", id.getPath());
        PackSource source = PackSource.create(name -> Component.translatable("pack.nameAndSource", name, Component.translatable("pack.source.builtin")).withStyle(ChatFormatting.GRAY),
            addition.enabledByDefault());
        PackLocationInfo location = new PackLocationInfo(id.toString(), addition.title(), source, Optional.empty());
        PackSelectionConfig selection = new PackSelectionConfig(false, Pack.Position.TOP, false);
        Pack pack = Pack.readMetaAndCreate(location, new PathPackResources.PathResourcesSupplier(root), PackType.SERVER_DATA, selection);
        if (pack == null)
            FlansLog.log.warn("Unable to register the data pack {} from {}", id, root);
        else
            packs.accept(pack);
    }
}
