package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.entity.ProjectedImage;
import com.flansmodultimate.common.types.AbilityType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Light that leaves the caster and becomes images of them: ribbons run out to the places, a figure of light rises there from the feet up and
 * turns solid. An image flickers now and then, and falls apart into light in the end.
 */
final class ProjectionEffect extends AbilityEffect
{
    private static final float RIBBON_TICKS = 16F;
    private static final float FLASH_TICKS = 18F;
    private static final int FADE_TICKS = 24;
    private static final int RIBBON_POINTS = 22;
    private static final double NEAR = 48D;

    private final int level;
    private final Vec3 origin;
    @Nullable
    private final LivingEntity caster;
    private final int[] targets;
    private final int lasting;
    private final float power;
    private final Light colour;
    private final Light halo;
    private final List<Remains> remains = new ArrayList<>();

    /** What is left of an image from the moment it went. */
    private record Remains(Afterimage shape, Vec3 feet, double height, int start)
    {}

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    ProjectionEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, @Nullable LivingEntity caster, int[] targets, float power)
    {
        super(world, seed);
        this.level = level;
        this.origin = origin;
        this.caster = caster;
        this.targets = targets;
        this.power = power;
        lasting = type.getDurationTicks(level);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
    }

    /** One of the images goes now. */
    @Override
    void freed(Entity entity, AbilityType ability)
    {
        if (!(entity instanceof ProjectedImage image) || !isMine(image.getId()))
            return;
        Afterimage shape = ImageFigure.outline(image, 1F);
        if (shape != null)
            remains.add(new Remains(shape, image.position(), image.getBbHeight(), age));
    }

    private boolean isMine(int id)
    {
        for (int target : targets)
            if (target == id)
                return true;
        return false;
    }

    @Override
    int duration()
    {
        return lasting + FADE_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return caster == null || caster.isRemoved() ? origin : caster.position();
    }

    @Override
    void tick()
    {
        remains.removeIf(left -> age - left.start > FADE_TICKS);
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        flash(canvas, time);
        for (int target : targets)
            if (world.getEntity(target) instanceof ProjectedImage image && image.isAlive())
                image(canvas, image, time);
        for (Remains left : remains)
        {
            float share = (time - left.start) / FADE_TICKS;
            left.shape.scatter(canvas, left.feet, left.height, share, colour.times(power * 0.5F));
            canvas.spot(left.feet.add(0D, left.height * (0.5D + 0.4D * share), 0D), 1.3D, halo.times(power * 0.6F * fade(share, 0F, 0.6F)));
            motes(canvas, left.feet, left.height, left.start, share);
        }
    }

    private float partial(float time)
    {
        return Mth.clamp(time - age, 0F, 1F);
    }

    /** The light that leaves the caster. */
    private void flash(GlowCanvas canvas, float time)
    {
        float strength = power * rise(time, 0F, 2F) * fade(time, 3F, FLASH_TICKS);
        if (strength < 0.01F)
            return;
        double spread = 0.6D + 0.1D * level + time * (0.12D + 0.05D * level);
        Vec3 feet = onGround(origin.subtract(0D, 1.6D, 0D), 0D, 0D);
        canvas.path(Shapes.ring(feet, spread * 1.4D, 0D, 0D, 40), true, 0.28D, halo.times(strength * 0.6F));
        canvas.path(Shapes.ring(feet, spread * 1.4D, 0D, 0D, 40), true, 0.06D, colour.whiter(0.5F).times(strength));
        if (AbilityPoses.isOwnView(caster))
            return;
        Vec3 chest = origin.subtract(0D, 0.4D, 0D);
        canvas.spot(chest, 1.1D + 0.25D * level, halo.times(strength * 0.7F));
        canvas.spot(chest, 0.5D + 0.1D * level, colour.whiter(0.5F).times(strength * 0.8F));
    }

    private void image(GlowCanvas canvas, ProjectedImage image, float time)
    {
        float partial = partial(time);
        Vec3 feet = image.getPosition(partial);
        double height = image.getBbHeight();
        ribbon(canvas, feet.add(0D, height * 0.55D, 0D), image.getId(), time);
        float grown = (image.tickCount + partial) / ImageFigure.FORM_TICKS;
        boolean near = feet.distanceTo(canvas.getCameraPosition()) < NEAR;
        // For a few ticks after it is solid, the light still runs off it.
        if (grown < 2.6F)
            form(canvas, image, feet, height, grown, near);
        else if (near && ImageFigure.isLight(image))
            flicker(canvas, image, time);
        // Only the caster needs to tell the images from themselves.
        if (caster != null && caster == Minecraft.getInstance().player)
        {
            float strength = power * rise(grown, 1F, 2F) * (0.35F + 0.1F * Mth.sin(time * 0.15F + image.getId()));
            canvas.path(Shapes.ring(feet.add(0D, 0.06D, 0D), 0.42D, 0D, 0D, 24), true, 0.05D, colour.times(strength));
        }
    }

    /** A figure of light that grows from the feet to the head. */
    private void form(GlowCanvas canvas, ProjectedImage image, Vec3 feet, double height, float grown, boolean near)
    {
        float left = power * fade(grown, 1F, 2.6F);
        double edge = feet.y + height * 1.1D * Math.min(1F, grown);
        Afterimage shape = near ? ImageFigure.outline(image, 1F) : null;
        if (shape != null)
            shape.render(canvas, (at, rim) ->
            {
                if (at.y > edge)
                    return colour.times(0F);
                float fresh = grown < 1F ? (float) Mth.clamp(1D - (edge - at.y) / 0.35D, 0D, 1D) : 0F;
                return colour.whiter(0.7F * fresh).times(left * (0.06F + 0.3F * rim + 0.5F * fresh));
            });
        // A pillar of light around it, wide at first and gone when the image stands
        float pillar = power * rise(grown, 0F, 0.3F) * fade(grown, 0.6F, 2F);
        double wide = 0.75D - 0.2D * Math.min(1F, grown);
        Vec3 top = feet.add(0D, height * (1.2D + 0.25D * level), 0D);
        canvas.line(feet, top, wide, wide * 0.6D, halo.times(pillar * 0.45F), halo.times(0F));
        canvas.line(feet, top, wide * 0.3D, wide * 0.1D, colour.times(pillar * 0.5F), colour.times(0F));
        double ring = 0.35D + grown * (0.5D + 0.12D * level);
        canvas.path(Shapes.ring(feet.add(0D, 0.07D, 0D), ring, 0D, 0D, 32), true, 0.2D, halo.times(pillar * 0.6F));
        canvas.path(Shapes.ring(feet.add(0D, 0.07D, 0D), ring, 0D, 0D, 32), true, 0.045D, colour.whiter(0.5F).times(pillar));
        if (grown < 1F)
            canvas.path(Shapes.ring(new Vec3(feet.x, edge, feet.z), 0.48D, 0.03D, grown * 8D, 28), true, 0.06D, colour.whiter(0.6F).times(power));
    }

    /** For a moment it is only light, torn apart sideways. */
    private void flicker(GlowCanvas canvas, ProjectedImage image, float time)
    {
        Afterimage shape = ImageFigure.outline(image, partial(time));
        if (shape == null)
            return;
        Random chance = new Random(Arcs.mix(seed, image.getId(), (long) time));
        Vec3 aside = new Vec3(chance.nextGaussian() * 0.05D, 0D, chance.nextGaussian() * 0.05D);
        shape.render(canvas, aside, colour.times(power * 0.32F));
        shape.render(canvas, aside.scale(-1.6D), halo.times(power * 0.22F));
    }

    /** Light that runs from the caster to where an image rises. */
    private void ribbon(GlowCanvas canvas, Vec3 to, int id, float time)
    {
        float strength = power * fade(time, RIBBON_TICKS * 0.4F, RIBBON_TICKS);
        if (strength < 0.01F)
            return;
        Vec3 from = origin.subtract(0D, 0.45D, 0D);
        Vec3 way = to.subtract(from);
        Vec3 side = way.cross(new Vec3(0D, 1D, 0D));
        side = side.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : side.normalize();
        double run = Mth.clamp(time / 7F, 0F, 1F);
        double end = Mth.clamp((time - 4F) / 9F, 0F, 1F);
        for (int strand = 0; strand < 2 + level / 2; strand++)
        {
            List<Vec3> line = new ArrayList<>(RIBBON_POINTS);
            for (int i = 0; i < RIBBON_POINTS; i++)
            {
                double share = end + (run - end) * i / (RIBBON_POINTS - 1);
                double bow = Math.sin(share * Math.PI) * (0.35D + 0.05D * way.length());
                double turn = share * 5D + strand * 2.4D + id;
                line.add(from.add(way.scale(share)).add(side.scale(Math.cos(turn) * bow)).add(0D, Math.sin(turn) * bow * 0.7D, 0D));
            }
            canvas.taper(line, 0.05D, 0.26D, halo.times(0F), halo.times(strength * 0.6F));
            canvas.taper(line, 0.01D, 0.055D, colour.times(strength * 0.1F), colour.whiter(0.5F).times(strength));
        }
    }

    /** Sparks that rise from an image that falls apart. */
    private void motes(GlowCanvas canvas, Vec3 feet, double height, int start, float share)
    {
        for (int i = 0; i < 10 + 3 * level; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, start));
            double turn = chance.nextDouble() * Mth.TWO_PI + share * 2D;
            double out = 0.25D + chance.nextDouble() * 0.5D * (0.4D + share);
            double high = height * chance.nextDouble() + share * (0.6D + 1.4D * chance.nextDouble());
            canvas.spot(feet.add(Math.cos(turn) * out, high, Math.sin(turn) * out), 0.05D, colour.whiter(0.5F).times(power * fade(share, 0.2F, 1F)));
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(origin, Math.round((7F + level) * power * fade(age, 3F, FLASH_TICKS)));
    }
}
