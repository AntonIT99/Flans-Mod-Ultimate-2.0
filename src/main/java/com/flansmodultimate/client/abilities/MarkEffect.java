package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;
import lombok.Getter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The mark of a phase walk: rings of light that turn on the ground, and above them the pale figure of whoever set it. */
final class MarkEffect extends AbilityEffect
{
    private static final int FADE_TICKS = 16;
    /** Ticks without word from the server after which it is gone. */
    private static final int PATIENCE = 100;
    private static final int RING_POINTS = 40;
    private static final int SIGNS = 8;
    /** Ticks before its end in which it flickers. */
    private static final float WARNING_TICKS = 100F;

    @Getter
    private final int owner;
    private final AbilityType type;
    private final int level;
    private final Vec3 place;
    private final Light colour;
    private final Light halo;
    private final float power;
    private Afterimage figure;
    private int endsAt;
    private int heardAt;
    private int overAt = -1;

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    MarkEffect(ClientLevel world, int seed, int owner, AbilityType type, int level, Vec3 place, int ticks, float power)
    {
        super(world, seed);
        this.owner = owner;
        this.type = type;
        this.level = level;
        this.place = place;
        this.power = power;
        endsAt = ticks;
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        capture();
    }

    /** The figure is taken as soon as its owner can be seen. */
    private void capture()
    {
        if (figure == null && world.getEntity(owner) instanceof LivingEntity caster && caster.position().distanceTo(place) < 3D)
            figure = Afterimage.of(caster, place, 1F);
    }

    boolean isAt(Vec3 at)
    {
        return overAt < 0 && place.distanceToSqr(at) < 0.01D;
    }

    /** Whether the mark can still be returned to with the ability. */
    boolean isOf(int entity, AbilityType ability)
    {
        return overAt < 0 && owner == entity && type == ability;
    }

    int left()
    {
        return Math.max(0, endsAt - age);
    }

    /** The server says that it still stands. */
    void renew(int ticks)
    {
        heardAt = age;
        endsAt = age + ticks;
    }

    void end()
    {
        if (overAt < 0)
            overAt = age;
    }

    @Override
    int duration()
    {
        return overAt < 0 ? Integer.MAX_VALUE : overAt + FADE_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return place;
    }

    @Override
    void tick()
    {
        if (age <= 3)
            capture();
        if (age - heardAt > PATIENCE || age > endsAt + 5)
            end();
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float gone = overAt < 0 ? 1F : fade(time, overAt, (float) overAt + FADE_TICKS);
        float strength = power * rise(time, 0F, 5F) * gone;
        if (strength < 0.01F)
            return;
        float left = endsAt - time;
        if (overAt < 0 && left < WARNING_TICKS)
            strength *= 0.6F + 0.4F * Mth.sin(time * (0.4F + 0.5F * (1F - left / WARNING_TICKS)));
        double opening = 1D + 1.6D * fade(time, 0F, 14F) + (overAt < 0 ? 0D : 1.8D * (1F - gone));
        float beat = 0.8F + 0.2F * Mth.sin(time * 0.12F);
        rings(canvas, time, strength * beat, opening);
        body(canvas, time, strength);
        motes(canvas, time, strength, detail);
    }

    private void rings(GlowCanvas canvas, float time, float strength, double opening)
    {
        Vec3 middle = place.add(0D, 0.06D, 0D);
        double radius = (0.75D + 0.05D * level) * opening;
        canvas.path(Shapes.ring(middle, radius, 0D, 0D, RING_POINTS), true, 0.2D, halo.times(strength * 0.55F));
        canvas.path(Shapes.ring(middle, radius, 0D, 0D, RING_POINTS), true, 0.035D, colour.whiter(0.5F).times(strength * 0.9F));
        canvas.path(Shapes.ring(middle, radius * 0.68D, 0.03D, time * 0.1D, RING_POINTS), true, 0.025D, colour.times(strength * 0.7F));
        // Signs between the two rings turn one way, and a broken ring outside them the other.
        for (int i = 0; i < SIGNS; i++)
        {
            double angle = (double) i / SIGNS * Mth.TWO_PI + time * 0.035D;
            Vec3 out = new Vec3(Math.cos(angle), 0D, Math.sin(angle));
            Vec3 side = new Vec3(-out.z, 0D, out.x);
            Vec3 at = middle.add(out.scale(radius * 0.84D));
            canvas.line(at.subtract(side.scale(0.08D)), at.add(out.scale(0.09D)), 0.02D, 0.02D, colour.times(strength * 0.5F), colour.whiter(0.5F).times(strength));
            canvas.line(at.add(out.scale(0.09D)), at.add(side.scale(0.08D)), 0.02D, 0.02D, colour.whiter(0.5F).times(strength), colour.times(strength * 0.5F));
            List<Vec3> arc = new ArrayList<>(6);
            for (int point = 0; point < 6; point++)
            {
                double turned = -time * 0.05D + (i + point / 9D) / SIGNS * Mth.TWO_PI;
                arc.add(middle.add(Math.cos(turned) * radius * 1.2D, 0D, Math.sin(turned) * radius * 1.2D));
            }
            canvas.taper(arc, 0.01D, 0.05D, halo.times(0F), halo.whiter(0.2F).times(strength * 0.7F));
        }
        canvas.spot(middle, radius * 1.3D, halo.times(strength * 0.25F));
    }

    /** The figure is only just there, with a band of light that runs up over it again and again. */
    private void body(GlowCanvas canvas, float time, float strength)
    {
        if (figure == null)
            return;
        double band = (time * 0.045D) % 3.2D;
        Light pale = colour.whiter(0.35F);
        figure.render(canvas, (at, rim) ->
        {
            double off = Math.abs(at.y - place.y - band);
            float lit = (float) Math.max(0D, 1D - off / 0.35D);
            float ghost = 0.05F + 0.1F * rim + 0.4F * lit * lit;
            return pale.times(strength * ghost);
        });
    }

    private void motes(GlowCanvas canvas, float time, float strength, float detail)
    {
        for (int i = 0; i < Math.round((8F + 4F * level) * detail); i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 5L));
            float life = (time / (34F + 20F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            double angle = chance.nextDouble() * Mth.TWO_PI + life * 3D;
            double out = 0.35D + 0.5D * chance.nextDouble();
            canvas.spot(place.add(Math.cos(angle) * out, life * 2.1D, Math.sin(angle) * out), 0.035D, colour.whiter(0.4F).times(strength * Mth.sin(life * Mth.PI)));
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(place.add(0D, 0.5D, 0D), overAt < 0 ? 5 : 0);
    }
}
