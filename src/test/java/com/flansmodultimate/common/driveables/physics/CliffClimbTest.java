package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.function.DoubleUnaryOperator;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class CliffClimbTest
{
    private static final double FRONT = 6.2D;
    private static final double REAR = 4.4D;
    private static final double SPEED = 0.083D;

    private static Stream<Arguments> cliffs()
    {
        return Stream.of(Arguments.of("wall", (DoubleUnaryOperator) x -> x < 0D ? 0D : 12D, 12D),
            Arguments.of("steps", (DoubleUnaryOperator) x -> x < 0D ? 0D : Math.min(12D, 2D + 3D * Math.floor(x)), 12D),
            Arguments.of("rough", (DoubleUnaryOperator) x -> x < 0D ? 0D : x < 2D ? 6D : x < 3D ? 9D : 14D, 14D));
    }

    private static double clip(DoubleUnaryOperator ground, double fromX, double fromY, double toX, double toY)
    {
        for (int step = 0; step <= 400; step++)
        {
            double share = step / 400D;
            if (fromY + (toY - fromY) * share < ground.applyAsDouble(fromX + (toX - fromX) * share))
                return share;
        }
        return 2D;
    }

    private static CliffClimb atAWall()
    {
        CliffClimb climb = new CliffClimb();
        for (int tick = 0; tick < 5; tick++)
            assertFalse(climb.meetWall(true, true));
        assertTrue(climb.meetWall(true, true));
        return climb;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cliffs")
    void itGetsToTheTop(String name, DoubleUnaryOperator ground, double top)
    {
        CliffClimb climb = atAWall();
        double x = -5.8D;
        double y = 0D;
        float pitch = 0F;
        int ticks = 0;
        for (; ticks < 600 && climb.isClimbing(); ticks++)
        {
            double originX = x;
            double originY = y;
            CliffClimb.Step step = climb.step((fromX, fromY, toX, toY) -> clip(ground, originX + fromX, originY + fromY, originX + toX, originY + toY), pitch, FRONT, REAR, SPEED, 90F);
            x += step.x();
            y += step.y();
            pitch = step.pitch();
            float slope = (float) Math.toDegrees(Math.atan2(ground.applyAsDouble(x + FRONT) - ground.applyAsDouble(x - REAR), FRONT + REAR));
            climb.finish(pitch, slope, Math.abs(y - ground.applyAsDouble(x)) < 1D);
        }
        assertFalse(climb.isClimbing(), name + " is not finished");
        assertEquals(top, y, 2D, name);
        assertTrue(pitch < CliffClimb.GROUND_ANGLE, name);
    }

    @Test
    void itOnlyStartsAgainstAWallThatHoldsItUp()
    {
        CliffClimb climb = new CliffClimb();
        for (int tick = 0; tick < 50; tick++)
        {
            assertFalse(climb.meetWall(true, tick % 4 != 0));
            assertFalse(climb.meetWall(false, true));
        }
        assertFalse(climb.isClimbing());
    }

    @Test
    void itLetsGoWithoutRock()
    {
        CliffClimb climb = atAWall();
        for (int tick = 0; tick < 30; tick++)
        {
            climb.step((fromX, fromY, toX, toY) -> 2D, 45F, FRONT, REAR, SPEED, 90F);
            climb.finish(45F, 90F, false);
        }
        assertFalse(climb.isClimbing());
    }

    @Test
    void aSavedClimbGoesOn()
    {
        CliffClimb climb = new CliffClimb();
        climb.resume(20F, 90F);
        assertFalse(climb.isClimbing());
        climb.resume(80F, 0F);
        assertFalse(climb.isClimbing(), "cannot climb");
        climb.resume(80F, 90F);
        assertTrue(climb.isClimbing());
    }
}
