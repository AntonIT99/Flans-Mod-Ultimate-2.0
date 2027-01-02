package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.api.driveables.IControlTakeover;
import com.flansmodultimate.common.entity.Driveable;

import net.minecraft.world.entity.Entity;

/** Watches for an addon whether the pilot takes over. */
public final class PilotWatch implements IControlTakeover
{
    private final ControlTakeover takeover;

    public PilotWatch(Driveable driveable)
    {
        takeover = new ControlTakeover(driveable.getInputMask(), driveable.getFlightPitchControl(), driveable.getFlightRollControl());
    }

    @Override
    public boolean isTakenOver(Entity aircraft)
    {
        return aircraft instanceof Driveable driveable
            && takeover.takes(driveable.getInputMask(), driveable.getFlightPitchControl(), driveable.getFlightRollControl(), driveable.isMouseControlEnabled());
    }
}
