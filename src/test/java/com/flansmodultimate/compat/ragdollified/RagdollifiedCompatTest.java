package com.flansmodultimate.compat.ragdollified;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RagdollifiedCompatTest
{
    @Test
    void anglesTurnAPartAsItsRotationDoes()
    {
        Random random = new Random(1L);
        for (int i = 0; i < 10_000; i++)
        {
            Quaternionf rotation = new Quaternionf((float) random.nextGaussian(), (float) random.nextGaussian(), (float) random.nextGaussian(), (float) random.nextGaussian()).normalize();
            // Smoothed rotations are not exactly of length one.
            Vector3f angles = RagdollifiedCompat.partAngles(new Quaternionf(rotation).mul(0.9F), new Vector3f());

            // A model part turns by its angles in this order.
            Quaternionf turned = new Quaternionf().rotationZYX(angles.z, angles.y, angles.x);
            assertEquals(1F, Math.abs(turned.dot(rotation)), 1.0E-4F, () -> "rotation " + rotation);
        }
    }
}
