package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.abilities.AbilitySense.Kind;
import com.flansmodultimate.common.abilities.AbilitySense.Sign;
import com.flansmodultimate.common.types.AbilityType;
import com.mojang.blaze3d.vertex.PoseStack;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * What a player sees who senses the living: the world loses its light, and in it stand the figures of all that lives, through walls too,
 * brighter with every beat of a heart. Only for the player themself.
 */
final class SenseEffect extends SelfEffect
{
    private static final int FADE_TICKS = 16;
    private static final String CHANNEL = "ability_sense";
    private static final int LEASE_TICKS = 4;
    /** Figures drawn in full; all others are spots of light. */
    private static final int MAX_FIGURES = 24;
    /** The nearest ones, whose light is finer. */
    private static final int FINE_FIGURES = 5;
    private static final int PULSE_TICKS = 34;
    /** Ticks for which a warning stays after the last word of it */
    private static final int WARNING_TICKS = 9;
    private static final float BEAT_TICKS = 24F;
    private static final double PULSE_TALL = 1.8D;
    private static final Light ENEMY = Light.of(0xFF3A28);
    private static final Light ALLY = Light.of(0x4AA8FF);
    private static final Light NEUTRAL = Light.of(0xD8E4F0);
    private static final Light IMAGE = Light.of(0xB48CFF);
    private static final Light WARNING = Light.of(0xFFA030);

    private final Vec3 from;
    private final List<Trace> pulses = new ArrayList<>();
    private final List<Trace> warnings = new ArrayList<>();
    private List<Sign> signs = List.of();
    private boolean warnedBefore;

    /** Something that was sensed at a time and fades from then on. */
    private record Trace(Sign sign, int at)
    {}

    SenseEffect(ClientLevel world, int seed, AbilityType type, int level, LivingEntity viewer, float power)
    {
        super(world, seed, type, level, viewer, FADE_TICKS, power);
        from = viewer.position();
    }

    void sense(List<Sign> now)
    {
        List<Sign> figures = new ArrayList<>();
        warnings.clear();
        boolean warned = false;
        for (Sign sign : now)
            switch (sign.kind())
            {
                case PULSE -> pulses.add(new Trace(sign, age));
                case THREAT, AIM ->
                {
                    warnings.add(new Trace(sign, age));
                    warned = true;
                }
                default -> figures.add(sign);
            }
        figures.sort(Comparator.comparingDouble(sign ->
        {
            Entity entity = world.getEntity(sign.entity());
            return entity == null ? Double.MAX_VALUE : entity.distanceToSqr(caster);
        }));
        signs = figures;
        if (warned && !warnedBefore && StringUtils.isNotBlank(type.getStrikeSound(0)))
            SoundHelper.playSound(type.getStrikeSound(age), caster.getEyePosition(), type.getSoundRange(), true, false, false, UUID.randomUUID(), null);
        warnedBefore = warned;
    }

    @Override
    void tick()
    {
        super.tick();
        pulses.removeIf(pulse -> age - pulse.at > PULSE_TICKS);
        warnings.removeIf(warning -> age - warning.at > WARNING_TICKS);
        String loop = type.getLoopSound(level);
        if (isRunning() && StringUtils.isNotBlank(loop))
            SoundHelper.leaseLoopingEntitySound(caster, CHANNEL, loop, type.getSoundRange(), LEASE_TICKS);
    }

    /** Two beats and a pause, like those of a heart. */
    private static float beat(float time)
    {
        float at = time % BEAT_TICKS;
        return Math.max(0F, 1F - Math.abs(at - 2F) / 2.5F) + 0.6F * Math.max(0F, 1F - Math.abs(at - 8F) / 2.5F);
    }

    @Override
    boolean hasSolids()
    {
        return true;
    }

    @Override
    void renderSolids(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float time)
    {
        float strength = rise(time, 0F, 8F) * (isRunning() ? 1F : fade(over(time), 0F, FADE_TICKS));
        if (strength > 0.01F)
            Shapes.dim(poseStack, buffers, camera, strength * (0.34F - 0.05F * beat(time)));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = strength(time, FADE_TICKS);
        if (strength < 0.01F)
            return;
        float partial = partial(time);
        GlowCanvas through = canvas.seeThrough();
        for (int i = 0; i < signs.size(); i++)
            if (world.getEntity(signs.get(i).entity()) instanceof LivingEntity entity && entity != caster)
                figure(through, signs.get(i).kind(), entity, i, time, strength, partial);
        for (Trace pulse : pulses)
            pulse(through, pulse, time, strength);
        for (Trace warning : warnings)
            warn(through, warning, time, strength, partial);
        if (AbilityPoses.isOwnView(caster))
            Shapes.veil(canvas, caster, partial, time * 0.02F, halo.times(strength * (0.22F + 0.2F * beat(time))));
    }

    /** How brightly the wave that runs out from the viewer lights somebody up as it passes, and whether it reached them yet. */
    private float lit(double distance, float time)
    {
        float arrival = (float) distance / SenseWaveEffect.SPEED;
        if (time < arrival)
            return -1F;
        float since = level >= 5 ? (time - arrival) % SenseWaveEffect.AGAIN_TICKS : time - arrival;
        return fade(since, 0F, 12F);
    }

    // What there is to know about a figure
    @SuppressWarnings("java:S107")
    private void figure(GlowCanvas canvas, Kind kind, LivingEntity entity, int index, float time, float strength, float partial)
    {
        Vec3 feet = entity.getPosition(partial);
        float wave = lit(feet.distanceTo(from), time);
        if (wave < 0F)
            return;
        Light light = switch (kind)
        {
            case ENEMY -> ENEMY;
            case ALLY -> ALLY;
            case IMAGE -> IMAGE;
            default -> NEUTRAL;
        };
        double tall = entity.getBbHeight();
        Vec3 heart = feet.add(0D, tall * 0.68D, 0D);
        float bright = strength * (0.5F + 0.25F * beat(time + entity.getId() * 5F) + 0.6F * wave) * (kind == Kind.NEUTRAL ? 0.55F : 1F);
        canvas.spot(feet.add(0D, tall * 0.5D, 0D), tall * 0.85D, light.times(bright * 0.22F));
        // An image has no heart that beats.
        if (kind != Kind.IMAGE)
        {
            canvas.spot(heart, 0.2D + 0.08D * beat(time + entity.getId() * 5F), light.whiter(0.3F).times(bright * 0.8F));
            canvas.spot(heart, 0.07D, light.whiter(0.8F).times(bright));
        }
        if (index >= MAX_FIGURES)
            return;
        Afterimage shape = entity.isInvisible() ? Afterimage.unveiled(entity, partial) : Afterimage.of(entity, partial);
        if (kind == Kind.IMAGE)
            shape.render(canvas, (at, rim) -> light.times(rim > 0.9F ? bright * 0.45F * (0.6F + 0.4F * Mth.sin((float) at.y * 14F - time * 0.5F)) : 0F));
        else if (index < FINE_FIGURES)
            shape.render(canvas, (at, rim) -> light.times(bright * (0.2F + 0.3F * rim + 0.12F * Mth.sin((float) (at.y - feet.y) * 7F - time * 0.35F))));
        else
            shape.render(canvas, Vec3.ZERO, light.times(bright * 0.32F));
    }

    /** Where an enemy was a moment ago: a figure without a face, and rings that run away from it. */
    private void pulse(GlowCanvas canvas, Trace pulse, float time, float strength)
    {
        float since = time - pulse.at;
        float bright = strength * fade(since, 0F, PULSE_TICKS);
        if (bright < 0.01F)
            return;
        Vec3 feet = pulse.sign.place();
        Vec3 head = feet.add(0D, PULSE_TALL * 0.9D, 0D);
        Vec3 hips = feet.add(0D, PULSE_TALL * 0.45D, 0D);
        canvas.line(hips, feet.add(0D, PULSE_TALL * 0.78D, 0D), 0.2D, 0.34D, ENEMY.times(bright), ENEMY.times(bright));
        canvas.line(feet, hips, 0.14D, 0.22D, ENEMY.times(bright * 0.3F), ENEMY.times(bright));
        canvas.spot(head, 0.24D, ENEMY.whiter(0.3F).times(bright));
        canvas.spot(hips.add(0D, 0.4D, 0D), 1.5D, ENEMY.times(bright * 0.4F));
        for (int ring = 0; ring < 3; ring++)
        {
            float run = since - ring * 4F;
            if (run > 0F)
                canvas.path(Shapes.ring(feet.add(0D, 0.1D, 0D), 0.3D + run * 0.13D, 0D, 0D, 30), true, 0.06D, ENEMY.times(bright * 0.8F));
        }
    }

    /** The way of what flies at the viewer glows, and a sign at the edge of the view points to it. */
    private void warn(GlowCanvas canvas, Trace warning, float time, float strength, float partial)
    {
        float bright = strength * fade(time, warning.at + 3F, (float) warning.at + WARNING_TICKS + 1F) * (0.75F + 0.25F * Mth.sin(time * 1.2F));
        Vec3 place = warning.sign.place();
        if (warning.sign.kind() == Kind.THREAT)
        {
            Entity threat = world.getEntity(warning.sign.entity());
            if (threat == null)
                return;
            place = threat.getPosition(partial);
            canvas.spot(place, 0.55D, WARNING.times(bright));
            canvas.spot(place, 0.2D, WARNING.whiter(0.7F).times(bright));
            canvas.line(place, caster.position().add(0D, caster.getBbHeight() * 0.5D, 0D), 0.06D, 0.02D, WARNING.times(bright * 0.7F), WARNING.times(0F));
        }
        if (AbilityPoses.isOwnView(caster))
            point(canvas, place, warning.sign.kind() == Kind.AIM ? ENEMY : WARNING, bright, partial);
    }

    /** A bow of light where the place would be in the view, or at the edge nearest to it. */
    private void point(GlowCanvas canvas, Vec3 place, Light light, float bright, float partial)
    {
        Vec3 eye = caster.getEyePosition(partial);
        Vec3 view = caster.getViewVector(partial);
        Vec3 to = place.subtract(eye).normalize();
        Vec3 aside = to.subtract(view.scale(to.dot(view)));
        Vec3 right = view.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        // Straight behind somebody there is no nearest edge, so it stands below.
        aside = aside.lengthSqr() < 1.0E-4D ? right.cross(view).reverse() : aside.normalize();
        double edge = Math.tan(Math.toRadians(Minecraft.getInstance().options.fov().get() * 0.5D)) * 0.72D;
        double off = to.dot(view) <= 0.05D ? edge : Math.min(edge, Math.tan(Math.acos(Mth.clamp(to.dot(view), -1D, 1D))));
        Vec3 middle = eye.add(view);
        Vec3 along = aside.cross(view);
        List<Vec3> bow = new ArrayList<>(11);
        for (int i = -5; i <= 5; i++)
            bow.add(middle.add(aside.scale(off + 0.06D - 0.003D * i * i)).add(along.scale(0.035D * i)));
        canvas.path(bow, false, 0.035D, light.times(bright * 0.6F));
        canvas.path(bow, false, 0.01D, light.whiter(0.6F).times(bright));
        canvas.spot(middle.add(aside.scale(off + 0.1D)), 0.07D, light.times(bright * 0.7F));
    }
}
