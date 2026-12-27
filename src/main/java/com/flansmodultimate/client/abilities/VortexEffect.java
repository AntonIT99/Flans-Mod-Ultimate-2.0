package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A pull from all directions: a whirl of light over the ground and through the air that winds up quicker and quicker while domes close
 * in on the caster, and goes out in a flash with a last ring once everything has arrived.
 */
final class VortexEffect extends AbilityEffect
{
    /** Tick at which the whirl has closed; the sound is made for it. */
    static final int CLOSE_TICKS = 20;
    private static final int AFTER_TICKS = 16;
    private static final int ARMS = 6;
    private static final int ARM_POINTS = 26;
    private static final int DOMES = 3;
    private static final int DOME_SEGMENTS = 32;
    private static final int SWIRLS = 70;
    private static final int SWIRL_POINTS = 7;
    private static final int GROUND_SEGMENTS = 48;
    private static final int CRACKLES = 7;
    /** How far an arm is wound from its inner to its outer end. */
    private static final double WINDING = 2.6D;

    private final Vec3 origin;
    private final double feet;
    private final float range;
    private final Light colour;
    private final float power;
    private final Shapes.Ground ground;
    private final List<Swirl> swirls = new ArrayList<>();

    /** A streak that circles inwards: its place around the caster, height, farthest distance, start and thickness. */
    private record Swirl(double around, double height, float from, float start, float width)
    {}

    VortexEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, double feet, float power)
    {
        super(world, seed);
        this.origin = origin;
        this.feet = feet;
        this.power = power;
        range = type.getRange(level);
        colour = Light.of(type.getColour());
        ground = new Shapes.Ground(world, origin, feet);
        for (int i = 0; i < SWIRLS; i++)
            swirls.add(new Swirl(random.nextDouble() * Mth.TWO_PI, random.nextDouble() * random.nextDouble() * 7D + 0.2D, range * (0.5F + 0.5F * random.nextFloat()), random.nextFloat() * 8F, 0.03F + random.nextFloat() * 0.05F));
    }

    @Override
    int duration()
    {
        return CLOSE_TICKS + AFTER_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return origin;
    }

    /** Share of the range that is left at a time, from 1 to 0: slow at first and then all at once. */
    private static float left(float time)
    {
        float run = Mth.clamp(time / CLOSE_TICKS, 0F, 1F);
        return 1F - run * run * (0.4F + 0.6F * run);
    }

    /** How far the whirl has turned. */
    private static double turn(float time)
    {
        float run = Mth.clamp(time / CLOSE_TICKS, 0F, 1.2F);
        return 2.2D * run + 6.5D * run * run * run;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float whirl = power * rise(time, 0F, 4F) * fade(time, CLOSE_TICKS - 1F, CLOSE_TICKS + 4F);
        if (whirl > 0.01F)
        {
            int segments = Math.max(14, Math.round(DOME_SEGMENTS * detail));
            for (int dome = 0; dome < DOMES; dome++)
            {
                // Each closes later than the one inside it, so that there is always one on its way in.
                float left = left(time - dome * 3F + 3F);
                Shapes.dome(canvas, origin, colour, range * left * (0.55F + 0.225F * dome), -time * 1.6F + dome * 30F, segments, whirl * (0.35F + 0.4F * (1F - left)));
            }
            arms(canvas, time, whirl);
            for (Swirl swirl : swirls)
                swirl(canvas, swirl, time, whirl);
        }
        float core = power * rise(time, 2F, CLOSE_TICKS) * fade(time, CLOSE_TICKS, CLOSE_TICKS + 9F);
        float near = Mth.clamp((float) canvas.getCameraPosition().distanceTo(origin) / 3F, 0.12F, 1F);
        double burst = time < CLOSE_TICKS ? 0D : time - CLOSE_TICKS;
        canvas.spot(origin, 1.6D + burst * 1.3D, colour.times(core * near));
        canvas.spot(origin, 0.7D + burst * 0.5D, colour.whiter(0.8F).times(core * near));
        after(canvas, time - CLOSE_TICKS, detail);
    }

    /** The arms of the whirl, drawn on the ground from the caster outwards. */
    private void arms(GlowCanvas canvas, float time, float strength)
    {
        double outer = range * left(time);
        double turn = turn(time);
        for (int arm = 0; arm < ARMS; arm++)
        {
            List<Vec3> line = new ArrayList<>(ARM_POINTS);
            for (int i = 0; i < ARM_POINTS; i++)
            {
                double share = (double) i / (ARM_POINTS - 1);
                double radius = 0.5D + (outer - 0.5D) * share;
                double around = (double) arm / ARMS * Mth.TWO_PI + turn - share * WINDING;
                Vec3 at = ground.at(Math.cos(around) * radius, Math.sin(around) * radius);
                // Where the ground drops away the arm crosses the gap in the air.
                line.add(at != null ? at : new Vec3(origin.x + Math.cos(around) * radius, line.isEmpty() ? feet : line.get(i - 1).y, origin.z + Math.sin(around) * radius));
            }
            canvas.taper(line, 0.75D, 0.25D, colour.times(strength * 0.75F), colour.times(0F));
            canvas.taper(line, 0.16D, 0.05D, colour.whiter(0.7F).times(strength), colour.times(strength * 0.1F));
        }
    }

    private void swirl(GlowCanvas canvas, Swirl swirl, float time, float strength)
    {
        if (time <= swirl.start)
            return;
        List<Vec3> line = new ArrayList<>(SWIRL_POINTS);
        for (int i = 0; i < SWIRL_POINTS; i++)
        {
            float then = Math.max(0F, time - (SWIRL_POINTS - 1 - i) * 0.45F);
            double left = left(then);
            double radius = 0.4D + swirl.from * left;
            double around = swirl.around + turn(then) * 1.25D;
            line.add(new Vec3(origin.x + Math.cos(around) * radius, Mth.lerp(left, origin.y, feet + swirl.height), origin.z + Math.sin(around) * radius));
        }
        canvas.taper(line, swirl.width * 0.2D, swirl.width, colour.times(0F), colour.whiter(0.55F).times(strength * 0.9F));
    }

    /** What is left once all has arrived: a ring that runs outwards and a few last sparks over the ground. */
    private void after(GlowCanvas canvas, float time, float detail)
    {
        if (time <= 0F)
            return;
        ground.wall(canvas, colour, range * 0.75F * (1F - (float) Math.exp(-time / 5F)), time, Math.max(24, Math.round(GROUND_SEGMENTS * detail)), power * fade(time, 1F, 12F), 1.8F);
        float strength = power * fade(time, 0F, AFTER_TICKS);
        Random chance = new Random(seed * 31L + (int) (time / 2F));
        for (int i = 0; i < CRACKLES; i++)
        {
            double around = chance.nextDouble() * Mth.TWO_PI;
            double from = 0.5D + chance.nextDouble() * 2D;
            Vec3 start = ground.at(Math.cos(around) * from, Math.sin(around) * from);
            if (start == null)
                continue;
            List<Vec3> bolt = GlowCanvas.bolt(chance, start, origin.add(chance.nextGaussian() * 0.5D, chance.nextGaussian() * 0.4D, chance.nextGaussian() * 0.5D), 3, 0.25D);
            canvas.path(bolt, false, 0.1D, colour.times(strength * 0.7F));
            canvas.path(bolt, false, 0.03D, Light.WHITE.times(strength));
        }
    }

    @Override
    void tick()
    {
        if (age == CLOSE_TICKS)
            AbilityEffects.shake(origin, range * 0.6F, 1.2F);
        if (age > CLOSE_TICKS)
            return;
        double radius = Math.max(1D, range * left(age));
        int places = Math.min(28, 8 + (int) (radius * 1.5D));
        double turn = turn(age);
        for (int i = 0; i < places; i++)
        {
            double around = turn + (double) i / places * Mth.TWO_PI;
            Vec3 outwards = new Vec3(Math.cos(around), 0D, Math.sin(around));
            Vec3 along = new Vec3(-outwards.z, 0D, outwards.x);
            AbilityGround.stir(world, new Vec3(origin.x, feet, origin.z).add(outwards.scale(radius)), outwards.scale(-0.3D).add(along.scale(0.25D)).add(0D, 0.15D, 0D), 3, i % 2 == 0);
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(origin, Math.round(15F * rise(age, 0F, CLOSE_TICKS * 0.6F) * fade(age, CLOSE_TICKS, duration())));
    }
}
