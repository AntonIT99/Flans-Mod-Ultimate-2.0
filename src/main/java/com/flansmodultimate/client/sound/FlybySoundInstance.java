package com.flansmodultimate.client.sound;

import com.flansmodultimate.common.driveables.physics.FlybyWatch;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** An aircraft heard passing. It plays to its end even if the aircraft is out of sight by then. */
public class FlybySoundInstance extends EntitySoundInstance
{
    private final Entity aircraft;
    private final double passDistance;
    private Vec3 position;
    private Vec3 motion = Vec3.ZERO;

    public FlybySoundInstance(SoundEvent soundEvent, Entity aircraft, float range, double passDistance)
    {
        super(soundEvent, aircraft, SoundHelper.getVolumeFromRange(range, false), 1F, RandomSource.create());
        this.aircraft = aircraft;
        this.passDistance = passDistance;
        position = aircraft.position();
        placeAroundListener();
    }

    @Override
    public boolean isSourceGone()
    {
        Entity listener = Minecraft.getInstance().getCameraEntity();
        return listener == null || listener.level() != aircraft.level();
    }

    @Override
    protected void followSource()
    {
        // The constructor of the superclass gets here before there is a position.
        if (position == null)
            return;
        if (aircraft.isRemoved())
            position = position.add(motion);
        else
        {
            motion = aircraft.position().subtract(position);
            position = aircraft.position();
        }
        placeAroundListener();
    }

    private void placeAroundListener()
    {
        Entity listener = Minecraft.getInstance().getCameraEntity();
        if (listener == null)
            return;
        Vec3 heardAt = FlybyWatch.heardAt(position, listener.getEyePosition(), passDistance);
        x = heardAt.x;
        y = heardAt.y;
        z = heardAt.z;
    }
}
