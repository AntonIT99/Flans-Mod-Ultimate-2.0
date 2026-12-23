package com.flansmodultimate.mixin;

import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SuppressWarnings("ReferenceToMixin") // Exercise the injector metadata and handler without starting the game.
class DriveableCameraMixinTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void adjustsTheZoomArgumentWithoutClaimingTheCameraDistanceConstant() throws NoSuchMethodException
    {
        ModifyArg injection = distanceHandler().getAnnotation(ModifyArg.class);
        assertNotNull(injection);
        assertArrayEquals(new String[]{"setup"}, injection.method());
        assertEquals("INVOKE", injection.at().value());
        assertEquals("Lnet/minecraft/client/Camera;getMaxZoom(D)D", injection.at().target());
        assertEquals(0, injection.index());
    }

    @Test
    @SuppressWarnings({"java:S3011", "IgnoreResultOfCall"}) // Invoke the private handler and stub Minecraft's singleton lookup.
    void preservesAnUpstreamZoomUnlessAFlanVehicleSuppliesADistance() throws ReflectiveOperationException
    {
        DriveableCameraMixin mixin = new DriveableCameraMixin()
        {
            @Override
            protected void setPosition(Vec3 position)
            {}

            @Override
            protected void setRotation(float yaw, float pitch)
            {}
        };
        Method handler = distanceHandler();
        handler.setAccessible(true);
        Minecraft minecraft = mock(Minecraft.class);
        LocalPlayer player = mock(LocalPlayer.class);
        Entity otherMount = mock(Entity.class);
        Vehicle vehicle = mock(Vehicle.class);
        minecraft.player = player;
        double upstreamDistance = 11D;

        try (var client = mockStatic(Minecraft.class))
        {
            client.when(Minecraft::getInstance).thenReturn(minecraft);
            when(player.getVehicle()).thenReturn(otherMount);
            assertEquals(upstreamDistance, handler.invoke(mixin, upstreamDistance));

            when(player.getVehicle()).thenReturn(vehicle);
            when(vehicle.getCameraDistance()).thenReturn(18F, 80F, Float.NaN);
            assertEquals(18D, handler.invoke(mixin, upstreamDistance));
            assertEquals(64D, handler.invoke(mixin, upstreamDistance));
            assertEquals(upstreamDistance, handler.invoke(mixin, upstreamDistance));
        }
    }

    private static Method distanceHandler() throws NoSuchMethodException
    {
        return DriveableCameraMixin.class.getDeclaredMethod("flansmodultimateDriveableCameraDistance", double.class);
    }
}
