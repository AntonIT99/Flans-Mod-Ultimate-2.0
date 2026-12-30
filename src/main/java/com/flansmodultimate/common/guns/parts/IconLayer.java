package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.types.BladeEffects;
import com.flansmodultimate.util.ResourceUtils;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * One of the images that are laid over each other to make the icon of a weapon with the parts a player chose. All of them have the size of the whole icon.
 *
 * @param icon
 *            the image below the item textures, without its ending
 */
public record IconLayer(String icon, Tint tint)
{
    /** What colours the layer. The place in this list is the tint index of its faces. */
    public enum Tint
    {
        NONE,
        BLADE,
        BLADE_CORE;

        /** The colour as RGB, or white for a layer that keeps its own colours. */
        public int getColour(BladeEffects effects)
        {
            BladeEffects.Colour colour = switch (this)
            {
                case NONE -> BladeEffects.Colour.WHITE;
                case BLADE -> effects.tint().shell();
                case BLADE_CORE -> effects.tint().core();
            };
            return channel(colour.red()) << 16 | channel(colour.green()) << 8 | channel(colour.blue());
        }

        private static int channel(float value)
        {
            return Mth.clamp(Math.round(value * 255F), 0, 255);
        }
    }

    private static final String FOLDER = "layers/";

    /**
     * The layers from the lowest to the uppermost: the blade, the core of the weapon where nothing covers it, and the parts.
     *
     * @param icons
     *            tells whether there is an item texture of this name
     * @return nothing if the weapon shows a ready-made icon instead: that of its preset or its bare core, or because an image is missing
     */
    public static List<IconLayer> of(WeaponParts weapon, WeaponAssembly assembly, Predicate<String> icons)
    {
        String base = weapon.getIconLayers();
        if (base.isEmpty() || assembly.parts().isEmpty() || assembly.preset() != null && icons.test(assembly.preset().name()))
            return List.of();

        List<IconLayer> layers = new ArrayList<>();
        if (assembly.missing() == null && !assembly.blades().isEmpty())
        {
            String blade = assembly.parts().stream().map(part -> part.type().getPartShape()).filter(shape -> shape.bladeLength() > 0F).findFirst().map(PartShape::bladeIcon).orElse("");
            String ending = blade.isEmpty() ? "" : "_" + blade;
            layers.add(new IconLayer(FOLDER + base + "_blade" + ending, Tint.BLADE));
            layers.add(new IconLayer(FOLDER + base + "_bladecore" + ending, Tint.BLADE_CORE));
        }
        if (assembly.parts().stream().noneMatch(part -> part.slot().position() == PartSlot.Position.MIDDLE && isVisible(part)))
            layers.add(new IconLayer(FOLDER + base + "_inside", Tint.NONE));
        for (FittedPart part : assembly.parts())
            if (isVisible(part))
                layers.add(new IconLayer(FOLDER + ResourceUtils.sanitize(part.paintjob().getIcon()) + "_" + base, Tint.NONE));
        return layers.stream().allMatch(layer -> icons.test(layer.icon)) ? List.copyOf(layers) : List.of();
    }

    /** A part inside the weapon, such as its crystal, is not seen. */
    private static boolean isVisible(FittedPart part)
    {
        return part.slot().position() != PartSlot.Position.MIDDLE || part.type().getPartShape().hasJoints();
    }
}
