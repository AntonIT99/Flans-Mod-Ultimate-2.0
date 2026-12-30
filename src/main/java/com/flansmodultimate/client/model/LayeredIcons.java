package com.flansmodultimate.client.model;

import com.flansmodultimate.common.guns.parts.IconLayer;
import com.flansmodultimate.common.guns.parts.WeaponAssembly;
import com.flansmodultimate.common.guns.parts.WeaponParts;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The icons of one weapon that show the parts a stack has, each put together once per combination. They last as long as the baked model of the weapon. */
public final class LayeredIcons
{
    private static final int MAX_CACHED = 256;

    private final BakedModel flatModel;
    private final Map<IconLayer, List<BakedQuad>> layerQuads = new HashMap<>();
    /** Weak keys are compared by identity, which suits the assemblies: every weapon keeps one per combination. */
    private final Cache<WeaponAssembly, Optional<BakedModel>> models = CacheBuilder.newBuilder().weakKeys().maximumSize(MAX_CACHED).build();

    /**
     * @param flatModel
     *            the model of the ready-made icon, which gives the place and size of the icon
     */
    LayeredIcons(BakedModel flatModel)
    {
        this.flatModel = flatModel;
    }

    /** @return the model with the icon of these parts, or null if the stack shows a ready-made one */
    @Nullable
    BakedModel find(ItemStack stack)
    {
        WeaponParts weapon = WeaponParts.ofWeapon(stack);
        if (weapon == null)
            return null;
        return models.asMap().computeIfAbsent(weapon.of(stack), assembly -> Optional.ofNullable(build(IconLayer.of(weapon, assembly, icon -> ItemIconAtlas.findIcon(icon) != null)))).orElse(null);
    }

    @Nullable
    private BakedModel build(List<IconLayer> layers)
    {
        if (layers.isEmpty())
            return null;
        List<BakedQuad> quads = new ArrayList<>();
        for (IconLayer layer : layers)
            quads.addAll(layerQuads.computeIfAbsent(layer, key -> ClientPlatform.bakeIcon(ItemIconAtlas.findIcon(key.icon()), key.tint().ordinal())));
        Map<Direction, List<BakedQuad>> sides = new EnumMap<>(Direction.class);
        for (Direction side : Direction.values())
            sides.put(side, List.of());
        BakedModel model = new SimpleBakedModel(quads, sides, flatModel.useAmbientOcclusion(), flatModel.usesBlockLight(), flatModel.isGui3d(), flatModel.getParticleIcon(), flatModel.getTransforms(),
            ItemOverrides.EMPTY);
        return new ItemIconAtlasModel(model, true, false);
    }

    /** The colour of an icon's faces with this tint index: that of the blade for the layers of a blade, else that of the item. */
    public static int getColour(InfoType type, ItemStack stack, int tintIndex)
    {
        IconLayer.Tint[] tints = IconLayer.Tint.values();
        WeaponParts weapon = tintIndex > 0 && tintIndex < tints.length ? WeaponParts.ofWeapon(stack) : null;
        return weapon == null || weapon.getIconLayers().isEmpty() ? type.getColour() : tints[tintIndex].getColour(weapon.of(stack).effects());
    }
}
