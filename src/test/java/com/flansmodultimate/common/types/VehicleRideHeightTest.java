package com.flansmodultimate.common.types;

import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end through the real parser: a vehicle rests on the lowest point its model
 * draws, scaled as the renderer scales it, and keeps the old {@code YOffset}
 * convention only while no model has been measured.
 */
class VehicleRideHeightTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @Test
    void anUnmeasuredVehicleKeepsTheLegacyConvention()
    {
        // Almost every pack authors just this: an eight pixel anchor and no YOffset.
        VehicleType type = vehicle("WheelPosition 0 20 -8 10", "WheelPosition 1 -20 -8 10");
        assertTrue(Float.isNaN(type.getMeasuredContactDepth()));
        assertEquals(0.625F, type.getRestingHeight(), 1.0E-6F, "the YOffset default, as before the measurement");
    }

    @Test
    void anAnchorBelowTheYOffsetStillCarriesTheVehicle()
    {
        VehicleType type = vehicle("WheelPosition 0 20 -16 10");
        assertEquals(1F, type.getRestingHeight(), 1.0E-6F);
    }

    @Test
    void aMeasuredModelRestsOnItsLowestDrawnPoint()
    {
        VehicleType type = vehicle("WheelPosition 0 20 -8 10");
        assertTrue(type.applyMeasuredModelDepth(22F));
        assertEquals(22F / 16F, type.getMeasuredContactDepth(), 1.0E-6F);
        assertEquals(22F / 16F, type.getRestingHeight(), 1.0E-6F, "deeper than the YOffset default, so it is no longer buried");
    }

    @Test
    void aMeasuredModelShallowerThanTheConventionStopsHovering()
    {
        VehicleType type = vehicle("WheelPosition 0 20 -8 10");
        assertTrue(type.applyMeasuredModelDepth(6F));
        assertEquals(6F / 16F, type.getRestingHeight(), 1.0E-6F);
    }

    @Test
    void modelScaleReachesAsFarBelowTheOriginAsItIsDrawn()
    {
        VehicleType type = vehicle("WheelPosition 0 20 -8 10", "ModelScale 1.6");
        assertTrue(type.applyMeasuredModelDepth(18F));
        assertEquals(18F / 16F * 1.6F, type.getRestingHeight(), 1.0E-6F);
    }

    @Test
    void theClearanceLeavesTheAnchorRestingAtTheMeasuredDepth()
    {
        VehicleType type = vehicle("WheelPosition 0 20 -8 10", "ModelScale 1.2");
        type.applyMeasuredModelDepth(20F);
        // The suspension holds the clearance above the surface and the anchor is unscaled, as in 1.7.10.
        assertEquals(type.getRestingHeight(), type.getWheelGroundClearance() - type.getLowestWheelAnchor(), 1.0E-6F);
    }

    @Test
    void anImplausibleMeasurementIsRefused()
    {
        VehicleType type = vehicle("WheelPosition 0 20 -8 10");
        assertFalse(type.applyMeasuredModelDepth(0F));
        assertFalse(type.applyMeasuredModelDepth(-4F));
        assertFalse(type.applyMeasuredModelDepth(Float.NaN));
        assertEquals(0.625F, type.getRestingHeight(), 1.0E-6F);
    }

    @Test
    void aMeasurementTooDeepToBeARideHeightIsIgnored()
    {
        VehicleType type = vehicle("WheelPosition 0 20 -8 10", "ModelScale 4");
        assertTrue(type.applyMeasuredModelDepth(40F), "the raw measurement is kept");
        assertTrue(Float.isNaN(type.getMeasuredContactDepth()), "but ten blocks deep is not a resting height");
        assertEquals(0.625F, type.getRestingHeight(), 1.0E-6F);
    }

    @Test
    void aVehicleWithoutAnchorsIsLeftToItsYOffset()
    {
        VehicleType type = vehicle("YOffset 0.5");
        type.applyMeasuredModelDepth(30F);
        assertEquals(0.5F, type.getRestingHeight(), 1.0E-6F);
    }

    @Test
    void aPlaneKeepsTheClearanceItsOwnBoxesMeasure()
    {
        PlaneType type = plane("WheelPosition 0 20 -8 10");
        type.applyMeasuredModelDepth(30F);
        assertEquals(0.375F, type.getWheelGroundClearance(), 1.0E-6F, "landing gear keeps the historical 6/16 block");
    }

    private static VehicleType vehicle(String... lines)
    {
        VehicleType type = new VehicleType();
        type.read(driveableFile(EnumType.VEHICLE, "testVehicle", lines));
        return type;
    }

    private static PlaneType plane(String... lines)
    {
        PlaneType type = new PlaneType();
        type.read(driveableFile(EnumType.PLANE, "testPlane", lines));
        return type;
    }

    /** A driver line keeps the parser off its logging path, as in the other type tests. */
    private static TypeFile driveableFile(EnumType type, String name, String... lines)
    {
        List<String> definition = new ArrayList<>(List.of("Driver 0 0 0"));
        definition.addAll(List.of(lines));
        return new TypeFile(name, type, PACK, definition);
    }
}
