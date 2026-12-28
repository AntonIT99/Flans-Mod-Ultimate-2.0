package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.BarrierShells;
import com.flansmodultimate.common.types.AbilityType;
import lombok.Getter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Energy that is caught by the open hand: a whirl before the palm that draws in every shot in a spiral, and a ball of light in it that
 * grows and crackles with all that was gathered.
 */
final class TutaminisEffect extends HeldEffect
{
    private static final int FADE_TICKS = 9;
    private static final float CATCH_TICKS = 13F;
    private static final int MOST_CATCHES = 14;
    private static final int ARM_POINTS = 18;
    private static final float OWN_VIEW = 0.6F;

    private final BarrierShells.Shell shell;
    private final Light colour;
    private final Light halo;
    private final Arcs arcs;
    private final List<Catch> catches = new ArrayList<>();
    /** Share of what the caster can take that was gathered */
    @Getter
    private float gathered;
    private float gatheredBefore;

    /** A hit on its way from where it was stopped into the hand. */
    private record Catch(Vec3 from, int start, int seed)
    {}

    TutaminisEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, float power)
    {
        super(caster, world, seed, type, level, FADE_TICKS, power);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        arcs = new Arcs(type);
        shell = BarrierShells.raise(caster, type.getRadius(level), type.getAngle(level), null);
    }

    @Override
    void stopped()
    {
        BarrierShells.lower(shell);
    }

    /** Something was caught at the place, after which this share of what the caster can take is gathered. */
    void caught(Vec3 at, float share)
    {
        gathered = share;
        if (catches.size() >= MOST_CATCHES)
            catches.remove(0);
        catches.add(new Catch(at, age, random.nextInt()));
    }

    @Override
    void tick()
    {
        super.tick();
        gatheredBefore += (gathered - gatheredBefore) * 0.35F;
        catches.removeIf(caught -> age - caught.start > CATCH_TICKS);
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        boolean own = AbilityPoses.isOwnView(caster);
        float strength = strength(time) * (own ? OWN_VIEW : 1F);
        if (strength < 0.01F)
            return;
        float partial = partial(time);
        Vec3 look = caster.getViewVector(partial);
        Vec3 palm = AbilityPoses.hands(caster, partial, false).get(0).add(look.scale(own ? 0.05D : 0.18D));
        double scale = own ? 0.5D : 1D;
        whirl(canvas, palm, look, time, strength, scale);
        ball(canvas, palm, time, strength, scale, detail);
        for (Catch caught : catches)
            draw(canvas, caught, palm, time, strength, detail);
    }

    /** Arms of light that wind into the palm, on a shallow funnel that opens to the front. */
    private void whirl(GlowCanvas canvas, Vec3 palm, Vec3 look, float time, float strength, double scale)
    {
        Vec3 right = look.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 up = right.cross(look);
        int arms = 3 + level;
        double reach = (0.38D + 0.1D * level) * scale * (1D + 0.25D * gatheredBefore);
        float quick = 0.24F + 0.3F * gatheredBefore;
        for (int arm = 0; arm < arms; arm++)
        {
            List<Vec3> points = new ArrayList<>(ARM_POINTS);
            for (int i = 0; i < ARM_POINTS; i++)
            {
                double share = 1D - (double) i / (ARM_POINTS - 1);
                double angle = (double) arm / arms * Mth.TWO_PI - time * quick + share * 2.6D;
                double out = reach * share;
                points.add(palm.add(right.scale(Math.cos(angle) * out)).add(up.scale(Math.sin(angle) * out)).add(look.scale(out * share * 0.45D)));
            }
            canvas.taper(points, 0.09D * scale, 0.05D * scale, halo.times(0F), halo.times(strength * 0.5F));
            canvas.taper(points, 0.022D * scale, 0.016D * scale, colour.times(strength * 0.15F), colour.whiter(0.6F).times(strength * 0.85F));
        }
        for (int ring = 0; ring < 2; ring++)
        {
            float life = 1F - (time * 0.06F + ring * 0.5F) % 1F;
            List<Vec3> points = new ArrayList<>(28);
            for (int i = 0; i < 28; i++)
            {
                double angle = i / 28D * Mth.TWO_PI;
                double out = reach * 1.15D * life;
                points.add(palm.add(right.scale(Math.cos(angle) * out)).add(up.scale(Math.sin(angle) * out)).add(look.scale(out * life * 0.45D)));
            }
            canvas.path(points, true, 0.03D * scale, colour.times(strength * 0.6F * Mth.sin(life * Mth.PI)));
        }
    }

    /** All that was gathered. */
    private void ball(GlowCanvas canvas, Vec3 palm, float time, float strength, double scale, float detail)
    {
        double size = (0.09D + (0.16D + 0.05D * level) * Math.sqrt(gatheredBefore)) * scale;
        float tremble = 1F + 0.08F * Mth.sin(time * 2.7F) * (1F + 2F * gatheredBefore);
        canvas.spot(palm, size * 4.2D * tremble, halo.times(strength * (0.4F + 0.5F * gatheredBefore)));
        canvas.spot(palm, size * 2D * tremble, colour.times(strength * (0.6F + 0.4F * gatheredBefore)));
        canvas.spot(palm, size, Light.WHITE.times(strength * (0.45F + 0.55F * gatheredBefore)));
        if (gatheredBefore < 0.05F)
            return;
        int count = 2 + Math.round((3F + level) * gatheredBefore);
        arcs.burst(canvas, Arcs.mix(seed, (long) (time / 2F), 5L), time, palm, count, size * (2.5D + 3D * gatheredBefore), strength * (0.4F + 0.6F * gatheredBefore), detail);
        if (gatheredBefore > 0.4F)
            arcs.crawl(canvas, Arcs.mix(seed, 3L, 9L), time, caster, 1 + Math.round(level * gatheredBefore * 0.6F), strength * gatheredBefore * 0.7F, detail);
    }

    /** What was caught winds its way into the hand. */
    private void draw(GlowCanvas canvas, Catch caught, Vec3 palm, float time, float strength, float detail)
    {
        float passed = time - caught.start;
        float light = strength * fade(passed, CATCH_TICKS * 0.35F, CATCH_TICKS);
        if (light < 0.01F)
            return;
        Random chance = new Random(caught.seed);
        Vec3 way = palm.subtract(caught.from);
        Vec3 bow = Arcs.aside(chance, Math.max(0.35D, way.length() * 0.45D));
        float run = Mth.clamp(passed / 6F, 0F, 1F);
        List<Vec3> points = new ArrayList<>(14);
        for (int i = 0; i < 14; i++)
        {
            double share = Math.max(0D, run - (13 - i) * 0.055D);
            points.add(caught.from.add(way.scale(share * share)).add(bow.scale(Math.sin(share * Math.PI) * (1D - share * 0.4D))));
        }
        canvas.taper(points, 0.04D, 0.2D, halo.times(0F), halo.times(light * 0.8F));
        canvas.taper(points, 0.01D, 0.06D, colour.times(light * 0.2F), Light.WHITE.times(light));
        canvas.spot(points.get(13), 0.35D, colour.whiter(0.5F).times(light));
        canvas.spot(caught.from, 0.9D, halo.times(strength * fade(passed, 0F, 6F)));
        if (passed < 6F)
            arcs.bolt(canvas, GlowCanvas.bolt(new Random(Arcs.mix(caught.seed, (long) passed, 1L)), caught.from, palm, 4, 0.2D), 0.035D, light, 0.6F, detail);
    }

    @Override
    Glow glow()
    {
        return new Glow(caster.getEyePosition(), isRunning() ? Math.min(15, 5 + level + Math.round(6F * gathered)) : 0);
    }
}
