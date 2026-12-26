package com.flansmodultimate.client.render.effects;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Where a swung blade was during the last moments, sampled once per frame and smoothed into a strip. Render thread. */
public final class BladeTrail
{
    /** Longest age difference, in milliseconds, between two points of the strip; lower frame rates get points in between. */
    private static final float MAX_STEP_MILLIS = 12F;
    private static final int MAX_SUBDIVISIONS = 8;

    private final List<Sample> samples = new ArrayList<>();
    private boolean swinging;
    private boolean firstPerson;

    /** The blade's ends at a point in time, in the space of the view that recorded them. */
    public record Sample(long millis, Vec3 base, Vec3 tip)
    {
        private long ageAt(long now)
        {
            return now - millis;
        }
    }

    /** A cross-section of the strip; the age runs from 0 at the blade to 1 where the trail has faded out. */
    public record Section(Vec3 base, Vec3 tip, float age)
    {}

    /**
     * Adds the blade's current position while it is swung, and forgets what is older than the trail lasts. A new swing and
     * a change between the first and third person view start a new trail.
     */
    public void track(long millis, Vec3 base, Vec3 tip, boolean nowSwinging, boolean nowFirstPerson, long durationMillis)
    {
        if (nowFirstPerson != firstPerson || nowSwinging && !swinging)
            samples.clear();
        swinging = nowSwinging;
        firstPerson = nowFirstPerson;
        samples.removeIf(sample -> sample.ageAt(millis) > durationMillis || sample.millis > millis);
        if (!nowSwinging)
            return;
        // A second draw within the same millisecond replaces the first
        if (!samples.isEmpty() && samples.get(samples.size() - 1).millis == millis)
            samples.remove(samples.size() - 1);
        samples.add(new Sample(millis, base, tip));
    }

    public void clear()
    {
        samples.clear();
        swinging = false;
    }

    /** The strip from its oldest to its newest cross-section, empty with fewer than two samples. */
    public List<Section> sections(long millis, long durationMillis)
    {
        List<Section> sections = new ArrayList<>();
        if (samples.size() < 2 || durationMillis <= 0L)
            return sections;
        for (int i = 0; i + 1 < samples.size(); i++)
        {
            Sample from = samples.get(i);
            Sample to = samples.get(i + 1);
            Sample before = samples.get(Math.max(0, i - 1));
            Sample after = samples.get(Math.min(samples.size() - 1, i + 2));
            int steps = Mth.clamp(Mth.ceil((to.millis - from.millis) / MAX_STEP_MILLIS), 1, MAX_SUBDIVISIONS);
            for (int step = 0; step < steps; step++)
            {
                float t = (float) step / steps;
                sections.add(new Section(curve(before.base, from.base, to.base, after.base, t), curve(before.tip, from.tip, to.tip, after.tip, t),
                    age(Mth.lerp(t, from.ageAt(millis), to.ageAt(millis)), durationMillis)));
            }
        }
        Sample newest = samples.get(samples.size() - 1);
        sections.add(new Section(newest.base, newest.tip, age(newest.ageAt(millis), durationMillis)));
        return sections;
    }

    private static float age(float millisAgo, long durationMillis)
    {
        return Mth.clamp(millisAgo / durationMillis, 0F, 1F);
    }

    /** Catmull-Rom spline between b and c, so a fast swing bends instead of showing corners. */
    static Vec3 curve(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float t)
    {
        return new Vec3(Mth.catmullrom(t, (float) (a.x - b.x), 0F, (float) (c.x - b.x), (float) (d.x - b.x)) + b.x,
            Mth.catmullrom(t, (float) (a.y - b.y), 0F, (float) (c.y - b.y), (float) (d.y - b.y)) + b.y,
            Mth.catmullrom(t, (float) (a.z - b.z), 0F, (float) (c.z - b.z), (float) (d.z - b.z)) + b.z);
    }
}
