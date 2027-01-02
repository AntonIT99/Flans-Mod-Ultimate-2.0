package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;

import java.util.function.DoubleUnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

class HoverDriveTest
{
    private static final HoverSpec SPEEDER = new HoverSpec(0.85F, 0.5F, 25F, 0.07F, 12F, 0.1D, 2D, 20, 40);
    private static final HoverSpec TANK = new HoverSpec(0.5F, 0.5F, 0.5F, 0.1F, 4F, 0.1D, 0D, 1, 1);

    private static HoverDrive hovering(HoverSpec spec)
    {
        HoverDrive drive = new HoverDrive();
        for (int tick = 0; tick < 100; tick++)
            drive.stepHeight(spec, true, 0);
        return drive;
    }

    /** Drives over a ground profile and returns the lowest and the highest clearance, and the fastest fall. */
    private static double[] drive(HoverDrive drive, DoubleUnaryOperator ground, double speed, int ticks)
    {
        double x = -10D;
        double y = ground.applyAsDouble(x) + drive.getRide();
        double vertical = 0D;
        double lowest = Double.MAX_VALUE;
        double highest = -Double.MAX_VALUE;
        double fall = 0D;
        for (int tick = 0; tick < ticks; tick++)
        {
            double sum = 0D;
            int grounded = 0;
            for (double wheel : new double[]{-1.5D, 1.5D})
            {
                double error = ground.applyAsDouble(x + wheel + speed) + drive.getRide() - y;
                if (error < -1.5D || error > 2.2D)
                    continue;
                sum += error;
                grounded++;
            }
            vertical = grounded > 0 ? drive.cushion(vertical, sum / grounded) : drive.sink(vertical, 0.08D);
            x += speed;
            y = Math.max(ground.applyAsDouble(x), y + vertical);
            fall = Math.max(fall, -vertical);
            lowest = Math.min(lowest, y - ground.applyAsDouble(x));
            highest = Math.max(highest, y - ground.applyAsDouble(x));
        }
        return new double[]{lowest, highest, fall, y - ground.applyAsDouble(x)};
    }

    @Test
    void itHoldsItsHeightOverLevelGround()
    {
        double[] result = drive(hovering(SPEEDER), x -> 0D, 0.5D, 100);
        assertEquals(0.85D, result[0], 0.01D);
        assertEquals(0.85D, result[1], 0.01D);
    }

    @Test
    void itCrossesANarrowGap()
    {
        assertEquals(0.85D, drive(hovering(SPEEDER), x -> x > 0D && x < 2D ? -0.001D : 0D, 0.8D, 60)[0], 0.05D);
        HoverDrive drive = hovering(SPEEDER);
        // One pair of wheels is always over ground
        assertTrue(drive(drive, x -> x > 0D && x < 2D ? -5D : 0D, 0.8D, 60)[0] > 0.7D);
    }

    @Test
    void itSinksOffALedgeInsteadOfFalling()
    {
        double[] result = drive(hovering(SPEEDER), x -> x < 0D ? 6D : 0D, 0.5D, 140);
        assertTrue(result[2] < 0.6D, "falls at " + result[2]);
        assertEquals(0.85D, result[3], 0.1D);
    }

    @Test
    void itSettlesWithoutPower()
    {
        HoverDrive drive = hovering(SPEEDER);
        assertEquals(0.85F, drive.getRide(), 1.0E-4F);
        for (int tick = 0; tick < 100; tick++)
            drive.stepHeight(SPEEDER, false, 1);
        assertEquals(0F, drive.getRide());
        assertEquals(0.85F, drive.lever(SPEEDER), 1.0E-4F, "the lever stays");
    }

    @Test
    void onlyAdjustableRepulsorsChangeTheirHeight()
    {
        HoverDrive tank = hovering(TANK);
        HoverDrive speeder = hovering(SPEEDER);
        for (int tick = 0; tick < 300; tick++)
        {
            tank.stepHeight(TANK, true, 1);
            speeder.stepHeight(SPEEDER, true, 1);
        }
        assertEquals(0.5F, tank.getRide(), 1.0E-4F);
        assertEquals(25F, speeder.getRide(), 1.0E-4F);
    }

    @Test
    void aBoostUsesItsEnergyAndRefills()
    {
        HoverDrive drive = hovering(SPEEDER);
        assertEquals(1D, drive.speedFactor(SPEEDER, 1D));
        drive.toggleBoost(SPEEDER);
        assertEquals(2D, drive.speedFactor(SPEEDER, 1D));
        for (int tick = 0; tick < 21; tick++)
            drive.stepBoost(SPEEDER, true);
        assertFalse(drive.isBoosting());
        drive.toggleBoost(SPEEDER);
        assertFalse(drive.isBoosting(), "the bar is empty");
        for (int tick = 0; tick < 40; tick++)
            drive.stepBoost(SPEEDER, true);
        assertEquals(1F, drive.getEnergy(), 0.03F);
    }

    @Test
    void aBoostNeedsDriveAndRepulsors()
    {
        HoverDrive parked = new HoverDrive();
        parked.toggleBoost(SPEEDER);
        assertFalse(parked.isBoosting());
        HoverDrive tank = hovering(TANK);
        tank.toggleBoost(TANK);
        assertFalse(tank.isBoosting(), "has no boost");
        HoverDrive drive = hovering(SPEEDER);
        drive.toggleBoost(SPEEDER);
        drive.stepBoost(SPEEDER, false);
        assertFalse(drive.isBoosting());
    }

    @Test
    void itLeansIntoTurnsAndDipsUnderBrakes()
    {
        HoverDrive drive = hovering(SPEEDER);
        for (int tick = 0; tick < 60; tick++)
            drive.stepLean(SPEEDER, 1F, 1F, 1F);
        assertEquals(12F, drive.getLeanRoll(), 0.1F, "a right turn leans to the right");
        assertEquals(-6F, drive.getLeanPitch(), 0.1F);
        for (int tick = 0; tick < 60; tick++)
            drive.stepLean(SPEEDER, 1F, 0F, 1F);
        assertEquals(0F, drive.getLeanRoll(), 0.1F, "stands still");
    }

    /** Holds a turn at full drive, as the vehicle does it, and returns its largest slip in degrees, its lowest speed and how far it turned. */
    private static double[] turn(float yawPerTick, double grip, double topSpeed, int ticks)
    {
        double yaw = 0D;
        double x = topSpeed;
        double z = 0D;
        double slip = 0D;
        double slowest = topSpeed;
        for (int tick = 0; tick < ticks; tick++)
        {
            double forward = x * Math.cos(yaw) + z * Math.sin(yaw);
            double side = z * Math.cos(yaw) - x * Math.sin(yaw);
            yaw += Math.toRadians(yawPerTick * HoverDrive.steeringShare(forward, side, yawPerTick));
            forward = x * Math.cos(yaw) + z * Math.sin(yaw);
            side = z * Math.cos(yaw) - x * Math.sin(yaw);
            double driven = Math.min(topSpeed, forward + 0.01D + HoverDrive.carvedSpeed(forward, side, grip));
            double slid = side * (1D - grip);
            x = driven * Math.cos(yaw) - slid * Math.sin(yaw);
            z = driven * Math.sin(yaw) + slid * Math.cos(yaw);
            slip = Math.max(slip, Math.toDegrees(Math.atan2(Math.abs(slid), driven)));
            slowest = Math.min(slowest, Math.hypot(x, z));
        }
        return new double[]{slip, slowest, Math.toDegrees(yaw)};
    }

    @Test
    void aFastTurnDriftsButDoesNotSpinOut()
    {
        double[] result = turn(5.25F, 0.11D, 1.5D, 60);
        assertTrue(result[0] > 20D && result[0] < 50D, "slips " + result[0]);
        assertTrue(result[1] > 0.6D, "slows to " + result[1]);
        assertTrue(result[2] > 120D, "turns " + result[2]);
    }

    @Test
    void itTurnsFreelyWhenSlowAndTowardsItsPath()
    {
        assertEquals(1F, HoverDrive.steeringShare(0D, 0D, 5F));
        assertEquals(1F, HoverDrive.steeringShare(0D, -0.3D, 5F), "strafes");
        assertEquals(0F, HoverDrive.steeringShare(0.5D, -1D, 5F));
        assertEquals(1F, HoverDrive.steeringShare(0.5D, 1D, 5F));
    }

    @Test
    void aSlideNeverAddsEnergy()
    {
        for (double side = -1D; side <= 1D; side += 0.1D)
        {
            double carved = HoverDrive.carvedSpeed(0.8D, side, 0.1D);
            assertTrue(carved >= 0D);
            assertTrue(Math.hypot(0.8D + carved, side * 0.9D) <= Math.hypot(0.8D, side) + 1.0E-9D);
        }
        assertEquals(0D, HoverDrive.carvedSpeed(-0.8D, 0.5D, 0.1D), "reversing");
    }

    @Test
    void itRisesInTimeForALedge()
    {
        assertEquals(0.1D, HoverDrive.clearLedges(0.1D, ticks -> 0D));
        assertEquals(0.3D, HoverDrive.clearLedges(0D, ticks -> ticks >= 4 ? 1.2D : 0D), 1.0E-9D);
        assertEquals(0.6D, HoverDrive.clearLedges(0D, ticks -> 2D), 1.0E-9D);
        assertEquals(0.7D, HoverDrive.clearLedges(0.7D, ticks -> 1D), "it rises already");
    }
}
