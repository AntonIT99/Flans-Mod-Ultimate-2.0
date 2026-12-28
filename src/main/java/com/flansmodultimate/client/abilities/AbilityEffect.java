package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.common.types.AbilityType;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;

/** Something an ability shows in the world for a while. All clients draw it alike, as its chance comes from the seed they were sent. */
abstract class AbilityEffect
{
    private static final double FULL_DETAIL_DISTANCE = 40D;

    protected final ClientLevel world;
    protected final int seed;
    protected final Random random;
    protected int age;

    /** A light an effect casts on its surroundings, 0 for none. */
    record Glow(Vec3 at, int level)
    {}

    protected AbilityEffect(ClientLevel world, int seed)
    {
        this.world = world;
        this.seed = seed;
        random = new Random(seed);
    }

    /** Ticks after which nothing is left of it. */
    abstract int duration();

    /** Where it is, to leave out what is far away. */
    abstract Vec3 centre();

    /** Draws it. The time is in ticks since it began; the detail falls from 1 with the distance. */
    abstract void render(GlowCanvas canvas, float time, float detail);

    /** Whether it also shows things that are not made of light. */
    boolean hasSolids()
    {
        return false;
    }

    /** Draws them, before the light of all effects. */
    void renderSolids(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float time)
    {}

    /** Once per tick, for particles; the age is that of the tick. */
    void tick()
    {}

    /** The ability lets go of somebody or something before its time. */
    void freed(Entity entity, AbilityType type)
    {}

    /** A friend took somebody out of whatever holds them. */
    void rescued(Entity entity)
    {}

    /** It makes room for others before its time. */
    void dropped()
    {}

    Glow glow()
    {
        return new Glow(centre(), 0);
    }

    /** All lights of an effect that casts more than one. */
    List<Glow> glows()
    {
        return List.of(glow());
    }

    /** The point beside a middle that lies just above the ground, or at the height of the middle where there is no ground. */
    final Vec3 onGround(Vec3 middle, double x, double z)
    {
        double ground = AbilityGround.height(world, middle.x + x, middle.y, middle.z + z, 2, 2);
        return new Vec3(middle.x + x, (Double.isNaN(ground) ? middle.y : ground) + 0.07D, middle.z + z);
    }

    static float detail(double distance)
    {
        return (float) Mth.clamp(FULL_DETAIL_DISTANCE / Math.max(1D, distance), 0.35D, 1D);
    }

    /** Falls from 1 to 0 between two times, quickly at first. */
    static float fade(float time, float from, float to)
    {
        float left = 1F - Mth.clamp((time - from) / (to - from), 0F, 1F);
        return left * left;
    }

    /** Rises from 0 to 1 between two times. */
    static float rise(float time, float from, float to)
    {
        return Mth.clamp((time - from) / (to - from), 0F, 1F);
    }
}
