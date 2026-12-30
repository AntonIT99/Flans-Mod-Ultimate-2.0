package com.flansmodultimate.common;

import com.flansmodultimate.config.ForeignMappings;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Which plate of a mapped vehicle a blast has to defeat. */
class ForeignBlastTest
{
    private static final ForeignMappings.VehicleProfile TANK = new ForeignMappings.VehicleProfile(30000F, new ForeignMappings.Armor(80F, 30F, 20F, 15F, 10F),
        new ForeignMappings.Armor(90F, 50F, 40F, 25F, 0F));
    private static final AABB BOX = new AABB(-2D, 0D, -2D, 2D, 3D, 2D);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void theSideFacingTheBurstIsStruckAtItsAuthoredThickness()
    {
        // Yaw 0 looks along +Z.
        assertEquals(80F, ForeignBlast.plateMm(TANK, BOX, 0F, new Vec3(1D, 0.5D, 5D)), 0.01F);
        assertEquals(20F, ForeignBlast.plateMm(TANK, BOX, 0F, new Vec3(0D, 0.5D, -5D)), 0.01F);
        assertEquals(30F, ForeignBlast.plateMm(TANK, BOX, 0F, new Vec3(6D, 0.5D, 0.5D)), 0.01F);
        assertEquals(50F, ForeignBlast.plateMm(TANK, BOX, 0F, new Vec3(6D, 2.5D, 0.5D)), 0.01F, "the upper part counts as the turret");
        assertEquals(10F, ForeignBlast.plateMm(TANK, BOX, 0F, new Vec3(0D, -1D, 0D)), 0.01F, "a mine works on the floor");
    }

    @Test
    void aBurstOnTopOfTheHullWorksOnTheRoof()
    {
        assertEquals(15F, ForeignBlast.plateMm(TANK, BOX, 0F, new Vec3(0D, 1.2D, 1D)), 0.01F);
    }
}
