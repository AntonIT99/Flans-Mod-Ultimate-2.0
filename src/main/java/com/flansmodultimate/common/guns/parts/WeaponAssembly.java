package com.flansmodultimate.common.guns.parts;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.types.BladeEffects;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * What a weapon looks like with the parts it has: where each part sits, and where its blades begin and end. Shared by every weapon with the same parts.
 *
 * @param parts
 *            the fitted parts, in the order of the slots
 * @param placedParts
 *            what is drawn; a double-bladed weapon has its upper parts twice
 * @param effects
 *            the blade effects of the weapon with the colours its parts bring
 * @param missing
 *            the first required slot without a part, which keeps the weapon switched off
 * @param preset
 *            the preset of the weapon that has these very parts
 */
public record WeaponAssembly(List<FittedPart> parts, List<PlacedPart> placedParts, List<Blade> blades, BladeEffects effects, @Nullable PartSlot missing, @Nullable WeaponPreset preset)
{
    private static final float MODEL_UNIT = 1F / 16F;
    private static final float SIDE_BLADE_WIDTH = 0.6F;

    /** A part and the way from its own model, which stands on its joint, to the model of the weapon in blocks. The matrix is for reading only. */
    public record PlacedPart(FittedPart part, Matrix4f placement)
    {
    }

    /**
     * A blade in the model of the weapon, in blocks. Its vectors and its matrix are for reading only.
     *
     * @param placement
     *            the way from a blade that stands upright on the origin
     * @param length
     *            in model units
     * @param side
     *            whether it is a thin one beside the blade of the weapon
     */
    public record Blade(Vector3f base, Vector3f tip, BladeShape shape, Matrix4f placement, float length, boolean side)
    {
        private static Blade straight(PartShape shape, Matrix4f partPlacement, float length)
        {
            return of(shape.bladeShape(), new Matrix4f(partPlacement).translate(0F, shape.bladeStart() * MODEL_UNIT, 0F), length, false);
        }

        /** Points along the x axis of the part, in the plane in which the weapon is swung, like the guard of a sword. */
        private static Blade side(PartShape.SideBlades blades, Matrix4f partPlacement, float length, float angle)
        {
            Matrix4f placement = new Matrix4f(partPlacement).translate(0F, blades.height() * MODEL_UNIT, 0F).rotateZ(angle).translate(0F, blades.distance() * MODEL_UNIT, 0F);
            return of(BladeShape.ROUND, placement, length, true);
        }

        private static Blade of(BladeShape shape, Matrix4f placement, float length, boolean side)
        {
            org.joml.Vector3f base = placement.transformPosition(new org.joml.Vector3f());
            org.joml.Vector3f tip = placement.transformPosition(new org.joml.Vector3f(0F, length * MODEL_UNIT, 0F));
            return new Blade(new Vector3f(base.x, base.y, base.z), new Vector3f(tip.x, tip.y, tip.z), shape, placement, length, side);
        }

        /** Compared with a usual blade. */
        public float width()
        {
            return side ? SIDE_BLADE_WIDTH : 1F;
        }
    }

    /** A weapon that is not put together from parts. */
    static WeaponAssembly plain(BladeEffects effects)
    {
        return new WeaponAssembly(List.of(), List.of(), List.of(), effects, null, null);
    }

    static WeaponAssembly of(WeaponParts weapon, List<FittedPart> parts, BladeEffects weaponEffects, @Nullable WeaponPreset preset)
    {
        PartShape middle = parts.stream().filter(part -> part.slot().position() == PartSlot.Position.MIDDLE).map(part -> part.type().getPartShape()).filter(PartShape::hasJoints).findFirst()
            .orElse(weapon.getOwnShape());
        List<PlacedPart> placedParts = new ArrayList<>();
        List<Blade> blades = new ArrayList<>();
        BladeEffects effects = weaponEffects;
        for (FittedPart part : parts)
        {
            PartSlot.Position position = part.slot().position();
            float height = switch (position)
            {
                case MIDDLE -> 0F;
                case TOP -> middle.top();
                case BOTTOM -> middle.bottom();
            };
            float angle = switch (position)
            {
                case MIDDLE -> 0F;
                case TOP -> middle.jointAngle();
                case BOTTOM -> middle.jointBottomAngle();
            };
            boolean top = position == PartSlot.Position.TOP;
            place(weapon, part, placement(weapon, height, angle, false), placedParts, blades);
            if (top && weapon.isDoubleBladed())
                place(weapon, part, placement(weapon, -middle.bottom(), middle.jointAngle(), true), placedParts, blades);
            effects = part.type().getBladeOverlay().applyTo(effects);
        }
        PartSlot missing = weapon.getSlots().stream().filter(PartSlot::required).filter(slot -> parts.stream().noneMatch(part -> part.slot().equals(slot))).findFirst().orElse(null);
        return new WeaponAssembly(List.copyOf(parts), List.copyOf(placedParts), List.copyOf(blades), effects, missing, preset);
    }

    private static void place(WeaponParts weapon, FittedPart part, Matrix4f placement, List<PlacedPart> placedParts, List<Blade> blades)
    {
        placedParts.add(new PlacedPart(part, placement));
        PartShape shape = part.type().getPartShape();
        float length = shape.bladeLength() * weapon.getBladeLengthFactor();
        if (length > 0F)
            blades.add(Blade.straight(shape, placement, length));
        float sideLength = shape.sideBlades().length() * weapon.getBladeLengthFactor();
        if (sideLength > 0F)
        {
            blades.add(Blade.side(shape.sideBlades(), placement, sideLength, Mth.HALF_PI));
            blades.add(Blade.side(shape.sideBlades(), placement, sideLength, -Mth.HALF_PI));
        }
    }

    /** Upside down means turned over and not mirrored, so that the faces of the model still look outwards. */
    private static Matrix4f placement(WeaponParts weapon, float height, float angle, boolean upsideDown)
    {
        Matrix4f placement = new Matrix4f().translation(weapon.getAxisX() * MODEL_UNIT, 0F, weapon.getAxisZ() * MODEL_UNIT);
        if (upsideDown)
            placement.rotateX(Mth.PI);
        return placement.translate(0F, height * MODEL_UNIT, 0F).rotateZ(angle * Mth.DEG_TO_RAD);
    }

    @Nullable
    public FittedPart getPart(PartSlot slot)
    {
        return parts.stream().filter(part -> part.slot().equals(slot)).findFirst().orElse(null);
    }

    static boolean looksLike(List<FittedPart> first, List<FittedPart> second)
    {
        if (first.size() != second.size())
            return false;
        for (int i = 0; i < first.size(); i++)
            if (!first.get(i).looksLike(second.get(i)))
                return false;
        return true;
    }
}
