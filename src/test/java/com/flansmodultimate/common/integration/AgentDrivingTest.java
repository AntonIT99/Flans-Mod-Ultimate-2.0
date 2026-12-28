package com.flansmodultimate.common.integration;

import com.flansmodultimate.api.driveables.DriveControl;
import com.flansmodultimate.api.equipment.WeaponBallistics;
import com.flansmodultimate.common.integration.AgentDriving.Situation;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AgentDrivingTest
{
    private static Set<DriveControl> drive(float off, double remaining, double speed, boolean tracked)
    {
        return AgentDriving.drive(new Situation(off, remaining, speed, tracked, false));
    }

    @Test
    void drivesStraightAtAGoalAheadAndBrakesOnceThere()
    {
        assertEquals(EnumSet.of(DriveControl.FORWARD), drive(0F, 50D, 0.3D, false));
        assertEquals(EnumSet.of(DriveControl.BRAKE), drive(0F, 0D, 0.3D, false));
        assertEquals(Set.of(), drive(0F, 0D, 0D, false));
    }

    @Test
    void onlyATrackedVehicleTurnsOnTheSpot()
    {
        assertEquals(EnumSet.of(DriveControl.RIGHT), drive(90F, 50D, 0D, true));
        assertEquals(EnumSet.of(DriveControl.RIGHT, DriveControl.FORWARD), drive(90F, 50D, 0D, false));
        assertEquals(EnumSet.of(DriveControl.LEFT), drive(-90F, 50D, 0.5D, false));
    }

    @Test
    void aWheeledVehicleSteersTheOtherWayInReverse()
    {
        assertEquals(EnumSet.of(DriveControl.LEFT, DriveControl.BACKWARD), AgentDriving.backAway(40F, -0.2D, false));
        assertEquals(EnumSet.of(DriveControl.RIGHT, DriveControl.BACKWARD), AgentDriving.backAway(40F, -0.2D, true));
    }

    @Test
    void aShipCoastsLongBeforeItsGoal()
    {
        assertFalse(AgentDriving.drive(new Situation(0F, 30D, 0.5D, false, true)).contains(DriveControl.FORWARD));
        assertTrue(drive(0F, 30D, 0.5D, false).contains(DriveControl.FORWARD));
    }

    @Test
    void aMechaStepsAsideWithoutTurning()
    {
        assertEquals(EnumSet.of(DriveControl.RIGHT), AgentDriving.walk(90F, 5D));
        assertEquals(EnumSet.of(DriveControl.LEFT, DriveControl.BACKWARD), AgentDriving.walk(-135F, 5D));
        assertEquals(Set.of(), AgentDriving.walk(0F, 0D));
    }

    @Test
    void anglesGrowToTheRightAsYawDoes()
    {
        // Facing south, west is to the right.
        assertEquals(90F, AgentDriving.off(new Vec3(0D, 0D, 1D), new Vec3(-1D, 0D, 0D)), 0.01F);
        assertEquals(-90F, AgentDriving.off(new Vec3(0D, 0D, 1D), new Vec3(1D, 0D, 0D)), 0.01F);
    }

    @Test
    void aimsAboveATargetByWhatTheRoundFalls()
    {
        Vec3 target = new Vec3(60D, 0D, 0D);
        // Moves 3 blocks a tick for 20 ticks, falling 0.05 more each: 0.05 * (0 + 1 + ... + 19).
        Vec3 aim = AgentDriving.aimPoint(Vec3.ZERO, target, new WeaponBallistics(3D, 0.05D, 1D, false));
        assertEquals(9.5D, aim.y, 0.01D);
        assertEquals(target, AgentDriving.aimPoint(Vec3.ZERO, target, new WeaponBallistics(0D, 0.05D, 1D, false)));
    }
}
