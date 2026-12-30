package com.flansmodultimate.client.render.effects;

import com.flansmod.client.model.ModelGun;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.guns.parts.WeaponAssembly;
import com.flansmodultimate.common.guns.parts.WeaponParts;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the blades of a weapon begin and end: those its parts make, else those its own model names.
 *
 * @param tipHeight
 *            height of the uppermost tip above the grip, in model units
 * @param staff
 *            whether there is a blade at either end
 */
public record HeldBlades(List<Ends> blades, float tipHeight, boolean staff)
{
    /**
     * Both ends of a blade in the model of the weapon, in blocks.
     *
     * @param width
     *            compared with a usual blade
     * @param side
     *            whether it is a short one beside the blade of the weapon
     */
    public record Ends(Vector3f base, Vector3f tip, float width, boolean side)
    {
    }

    public static HeldBlades of(ModelGun model, ItemStack stack)
    {
        WeaponParts parts = model.getType().getWeaponParts();
        List<WeaponAssembly.Blade> assembled = parts.of(stack).blades();
        if (!assembled.isEmpty())
        {
            List<Ends> blades = assembled.stream().map(blade -> new Ends(blade.base(), blade.tip(), blade.width(), blade.side())).toList();
            return new HeldBlades(blades, (float) assembled.stream().mapToDouble(blade -> blade.tip().y * 16D).max().orElse(0D), parts.isDoubleBladed());
        }
        List<Ends> blades = new ArrayList<>(2);
        add(blades, model.getBladeBase(), model.getBladeTip());
        add(blades, model.getSecondBladeBase(), model.getSecondBladeTip());
        return new HeldBlades(blades, model.getTipHeight(), model.getSecondBladeTip() != null);
    }

    private static void add(List<Ends> blades, @Nullable Vector3f base, @Nullable Vector3f tip)
    {
        if (base != null && tip != null)
            blades.add(new Ends(base, tip, 1F, false));
    }
}
