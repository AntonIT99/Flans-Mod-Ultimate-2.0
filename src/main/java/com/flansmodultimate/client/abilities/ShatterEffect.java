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

/** A barrier that breaks: a flash, and shards of light that fly apart, tumble and fade as they fall. */
final class ShatterEffect extends AbilityEffect
{
    private static final int DURATION = 26;
    private static final int SHARDS = 26;
    private static final int SHARDS_PER_LEVEL = 12;
    private static final double GRAVITY = 0.012D;

    private final Vec3 centre;
    private final double radius;
    private final Light colour;
    private final float power;
    private final List<Shard> pieces = new ArrayList<>();

    private record Shard(Vec3 start, Vec3 velocity, Vec3 axis, double size, double turn, float fades)
    {}

    ShatterEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 centre, Vec3 look, float power)
    {
        super(world, seed);
        this.centre = centre;
        this.power = power;
        radius = type.getRadius(level);
        colour = Light.of(type.getColour());
        double lowest = Math.cos(Math.toRadians(type.getAngle(level)));
        for (int i = 0; i < SHARDS + SHARDS_PER_LEVEL * level; i++)
        {
            Vec3 direction = Shapes.onDome(Math.acos(random.nextDouble() * 2D - 1D), random.nextDouble() * Mth.TWO_PI);
            // Turned over to the side the barrier stood on
            for (int tries = 0; tries < 12 && direction.dot(look) < lowest; tries++)
                direction = direction.add(look.scale(0.5D)).normalize();
            Vec3 drift = Shapes.onDome(Math.acos(random.nextDouble() * 2D - 1D), random.nextDouble() * Mth.TWO_PI).scale(0.05D);
            pieces.add(new Shard(centre.add(direction.scale(radius)), direction.scale(0.08D + 0.16D * random.nextDouble()).add(drift), drift.normalize(), 0.12D + 0.3D * random.nextDouble(),
                (random.nextDouble() - 0.5D) * 0.7D, 14F + 12F * random.nextFloat()));
        }
    }

    @Override
    int duration()
    {
        return DURATION;
    }

    @Override
    Vec3 centre()
    {
        return centre;
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float flash = power * fade(time, 0F, 7F);
        float near = Mth.clamp((float) (canvas.getCameraPosition().distanceTo(centre) / (radius * 2D)), 0.1F, 1F);
        canvas.spot(centre, radius * 1.7D, colour.times(flash * near * 0.8F));
        Shapes.dome(canvas, centre, colour.whiter(0.4F), (float) (radius * (1D + time * 0.05D)), time, Math.max(16, Math.round(28F * detail)), flash * 0.5F);
        for (Shard shard : pieces)
            shard(canvas, shard, time);
    }

    private void shard(GlowCanvas canvas, Shard shard, float time)
    {
        float strength = power * fade(time, 0F, shard.fades);
        if (strength < 0.01F)
            return;
        // Slowed by the air and pulled down
        Vec3 at = shard.start.add(shard.velocity.scale(9D * (1D - Math.exp(-time / 9D)))).add(0D, -GRAVITY * time * time * 0.5D, 0D);
        Vec3 first = shard.axis.cross(Math.abs(shard.axis.y) < 0.9D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D)).normalize();
        Vec3 second = shard.axis.cross(first);
        double angle = shard.turn * time;
        Vec3 length = first.scale(Math.cos(angle)).add(second.scale(Math.sin(angle))).scale(shard.size);
        Vec3 wide = shard.axis.scale(shard.size * 0.45D);
        List<Vec3> outline = List.of(at.add(length), at.add(wide), at.subtract(length.scale(0.7D)), at.subtract(wide.scale(0.8D)));
        Light pane = colour.times(strength * 0.6F);
        canvas.wisps(new Corner(outline.get(0), 0F, 0F, pane), new Corner(outline.get(1), 0.3F, 0F, pane), new Corner(outline.get(2), 0.3F, 0.3F, pane), new Corner(outline.get(3), 0F, 0.3F, pane));
        canvas.path(outline, true, 0.018D, colour.whiter(0.6F).times(strength));
    }

    @Override
    Glow glow()
    {
        return new Glow(centre, Math.round(13F * fade(age, 0F, DURATION * 0.6F)));
    }
}
