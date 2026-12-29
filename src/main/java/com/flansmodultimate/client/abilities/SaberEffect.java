package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.client.render.entity.ThrownSaberRenderer;
import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.abilities.AbilitySaberThrow;
import com.flansmodultimate.common.entity.ThrownSaber;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.common.types.BladeEffects;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/** The wheel of light a thrown blade draws into the air, and the trail it leaves behind, both in the colour of the blade. */
final class SaberEffect extends AbilityEffect
{
    /** Ticks to wait for the blade to show up, and those its trail outlasts it */
    private static final int PATIENCE = 20;
    private static final int FADE_TICKS = 9;
    private static final int LEASE_TICKS = 4;
    private static final int TRAIL_POINTS = 11;
    private static final int TRAIL_POINTS_PER_LEVEL = 3;
    /** Points the way is drawn with between two ticks, as the blade flies in curves */
    private static final int CURVE_POINTS = 5;
    private static final int ARC_POINTS = 22;
    /** Radians of its last turn that are still to be seen */
    private static final double ARC = 4.6D;
    private static final double TILT = Math.toRadians(9D);
    private static final String CHANNEL = "ability_blade";
    /** Level from which the trail is a wide band with sparks */
    private static final int SPARKS_FROM = 3;

    private final AbilityType type;
    private final int level;
    private final int bladeId;
    @Nullable
    private final LivingEntity caster;
    private final float power;
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private Vec3 at;
    private Light colour;
    private double reach = 1D;
    private boolean staff;
    @Nullable
    private ThrownSaber blade;
    private int overAt = -1;

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    SaberEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 from, int bladeId, @Nullable LivingEntity caster, float power)
    {
        super(world, seed);
        this.type = type;
        this.level = level;
        this.bladeId = bladeId;
        this.caster = caster;
        this.power = power;
        at = from;
        colour = Light.of(caster == null ? type.getColour() : colourOf(caster.getMainHandItem(), type));
    }

    /** The colour of the glow of the weapon, or that of the ability if it has none. */
    static int colourOf(ItemStack weapon, AbilityType type)
    {
        if (!(weapon.getItem() instanceof GunItem gun))
            return type.getColour();
        BladeEffects.Glow glow = gun.getConfigType().getBladeEffects(weapon).glow();
        if (glow.size() <= 0F)
            return type.getColour();
        return channel(glow.red()) << 16 | channel(glow.green()) << 8 | channel(glow.blue());
    }

    private static int channel(float share)
    {
        return Mth.clamp(Math.round(share * 255F), 0, 255);
    }

    @Override
    int duration()
    {
        return overAt < 0 ? Integer.MAX_VALUE : overAt + FADE_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return at;
    }

    @Override
    void tick()
    {
        if (overAt >= 0)
        {
            trail.pollLast();
            return;
        }
        if (blade == null && world.getEntity(bladeId) instanceof ThrownSaber found)
        {
            blade = found;
            colour = Light.of(colourOf(found.getWeapon(), type));
            reach = ThrownSaberRenderer.reach(found.getWeapon());
            staff = ThrownSaberRenderer.isStaff(found.getWeapon());
            if (caster != null)
                AbilitySaberThrow.follow(caster, found);
        }
        if (blade == null && age < PATIENCE)
            return;
        if (blade == null || blade.isRemoved())
        {
            overAt = age;
            if (caster != null)
                AbilityPoses.release(caster);
            return;
        }
        at = middle(1F);
        trail.addFirst(at);
        if (trail.size() > TRAIL_POINTS + TRAIL_POINTS_PER_LEVEL * level)
            trail.removeLast();
        String loop = type.getLoopSound(level);
        if (StringUtils.isNotBlank(loop))
            SoundHelper.leaseLoopingEntitySound(blade, CHANNEL, loop, type.getSoundRange(), LEASE_TICKS);
    }

    @Override
    void dropped()
    {
        if (caster != null && overAt < 0)
            AbilityPoses.release(caster);
    }

    private Vec3 middle(float partial)
    {
        return blade == null ? at : blade.getPosition(partial).add(0D, blade.getBbHeight() * 0.5D, 0D);
    }

    /** Where the blade points at an angle, tilted as its model is */
    private static Vec3 pointing(double angle)
    {
        double x = Math.cos(angle);
        return new Vec3(x * Math.cos(TILT), x * Math.sin(TILT), -Math.sin(angle));
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * (overAt < 0 ? 1F : fade(time, overAt, (float) overAt + FADE_TICKS));
        if (strength < 0.01F)
            return;
        boolean flying = overAt < 0 && blade != null;
        float partial = Mth.clamp(time - age, 0F, 1F);
        Vec3 middle = flying ? middle(partial) : at;
        trail(canvas, middle, time, strength);
        if (!flying)
            return;
        double spin = blade.getSpin(partial);
        wheel(canvas, middle, spin, strength);
        if (staff)
            wheel(canvas, middle, spin + Math.PI, strength);
        canvas.spot(middle, reach * 1.9D, colour.times(strength * 0.32F));
    }

    /** The turn the tip has just made, in bands that fade the farther back and the farther in they are. */
    private void wheel(GlowCanvas canvas, Vec3 middle, double spin, float strength)
    {
        double arc = staff ? ARC * 0.6D : ARC;
        for (int band = 0; band < 4; band++)
        {
            double out = reach * (1D - 0.21D * band);
            List<Vec3> points = new ArrayList<>(ARC_POINTS);
            for (int i = 0; i < ARC_POINTS; i++)
                points.add(middle.add(pointing(spin - arc * i / (ARC_POINTS - 1)).scale(out)));
            float bright = strength * (1F - 0.2F * band);
            canvas.taper(points, reach * 0.17D, reach * 0.1D, colour.times(bright * 0.55F), colour.times(0F));
            if (band < 2)
                canvas.taper(points, reach * 0.055D, 0.004D, colour.whiter(0.6F).times(bright * 0.8F), colour.times(0F));
        }
    }

    private void trail(GlowCanvas canvas, Vec3 middle, float time, float strength)
    {
        if (trail.size() < 2)
            return;
        List<Vec3> points = new ArrayList<>(trail);
        points.set(0, middle);
        double width = 0.2D + 0.07D * level;
        List<Vec3> way = Shapes.curve(points, CURVE_POINTS);
        canvas.taper(way, width * 1.9D, width * 0.3D, colour.times(strength * 0.4F), colour.times(0F));
        canvas.taper(way, width * 0.4D, 0.01D, colour.whiter(0.5F).times(strength * 0.75F), colour.times(0F));
        if (level < SPARKS_FROM)
            return;
        // The tips leave threads that wind around the way.
        for (int side = 0; side < 2; side++)
        {
            List<Vec3> thread = new ArrayList<>(way.size());
            for (int i = 0; i < way.size(); i++)
                thread.add(way.get(i).add(0D, Math.sin(i * 0.9D / CURVE_POINTS - time * 0.6D + side * Math.PI) * 0.22D, 0D));
            canvas.taper(thread, 0.05D, 0.01D, colour.whiter(0.3F).times(strength * 0.6F), colour.times(0F));
        }
        for (int i = 1; i < points.size(); i++)
        {
            float left = 1F - (float) i / points.size();
            Vec3 aside = Arcs.aside(new Random(Arcs.mix(seed, (long) age - i, 3L)), 0.45D);
            canvas.spot(points.get(i).add(aside).add(0D, -0.02D * i * i * 0.2D, 0D), 0.07D * left, colour.whiter(0.7F).times(strength * left));
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(at, overAt < 0 ? 12 : 0);
    }
}
