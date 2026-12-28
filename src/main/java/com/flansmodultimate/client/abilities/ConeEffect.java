package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** An effect within a cone along a line of sight, with curved fronts of wisps and glowing rims at any distance in it. */
abstract class ConeEffect extends AbilityEffect
{
    private static final int RINGS = 7;

    protected final Vec3 origin;
    protected final Vec3 look;
    protected final int level;
    protected final float range;
    protected final double angle;
    protected final Light colour;
    protected final float power;
    private final Vec3 right;
    private final Vec3 up;

    protected ConeEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, float power)
    {
        this(world, seed, type, level, origin, look, type.getAngle(level), power);
    }

    // One argument per field
    @SuppressWarnings("java:S107")
    protected ConeEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, Vec3 look, float degrees, float power)
    {
        super(world, seed);
        this.origin = origin;
        this.look = look;
        this.level = level;
        this.power = power;
        range = type.getRange(level);
        // A wide cone would show its front only at the sides of the caster's view.
        angle = Math.toRadians(Mth.clamp(degrees, 9F, 60F));
        colour = Light.of(type.getColour());
        Vec3 flat = look.cross(new Vec3(0D, 1D, 0D));
        right = flat.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : flat.normalize();
        up = right.cross(look);
    }

    protected Vec3 direction(double fromLook, double around)
    {
        double side = Math.sin(fromLook);
        return look.scale(Math.cos(fromLook)).add(right.scale(Math.cos(around) * side)).add(up.scale(Math.sin(around) * side));
    }

    /** The curved front, brightest towards its rim and where one looks along it. */
    protected void shell(GlowCanvas canvas, float distance, float time, int segments, float strength)
    {
        if (strength < 0.01F)
            return;
        int turns = angle > 0.5D ? 3 : 2;
        Corner[] inner = null;
        for (int ring = 0; ring <= RINGS; ring++)
        {
            float share = (float) ring / RINGS;
            Corner[] outer = new Corner[segments + 1];
            for (int i = 0; i <= segments; i++)
            {
                float around = (float) i / segments;
                Vec3 normal = direction(angle * share, around * Mth.TWO_PI);
                Vec3 at = origin.add(normal.scale(distance));
                float edge = share * share * (1F - 0.75F * rise(share, 0.86F, 1F));
                float bright = strength * (0.10F + 0.75F * edge + 0.45F * canvas.outline(at, normal)) * rise(distance, 0.3F, 2F);
                outer[i] = new Corner(at, around * turns, share * 0.9F - time * 0.055F, colour.whiter(0.25F * share).times(bright));
            }
            if (inner != null)
                for (int i = 0; i < segments; i++)
                    canvas.wisps(inner[i], inner[i + 1], outer[i + 1], outer[i]);
            inner = outer;
        }
    }

    protected void rim(GlowCanvas canvas, float distance, float time, int segments, float strength)
    {
        if (distance < 0.5F)
            return;
        // More corners than the front has, as its waves would show them.
        int corners = segments * 2;
        List<Vec3> points = new ArrayList<>(corners);
        for (int i = 0; i < corners; i++)
        {
            double around = (double) i / corners * Mth.TWO_PI;
            double wave = 1D + 0.035D * Math.sin(around * 3D + seed + time * 0.8D) + 0.025D * Math.sin(around * 7D - time * 1.3D);
            points.add(origin.add(direction(angle * wave, around).scale(distance)));
        }
        double width = 0.09D + 0.035D * level;
        canvas.path(points, true, width * 2.6D, colour.times(strength * 0.55F));
        canvas.path(points, true, width, colour.whiter(0.6F).times(strength * 0.9F));
    }
}
