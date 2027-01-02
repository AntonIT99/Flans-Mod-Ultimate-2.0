package com.flansmodultimate.platform.render;

import net.irisshaders.iris.api.v0.IrisApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.invoke.MethodHandle;

import static org.junit.jupiter.api.Assertions.*;

class ShaderPlatformTest
{
    @AfterEach
    void resetStub()
    {
        IrisApi.Stub.INSTANCE.shaderPackInUse = false;
        IrisApi.Stub.INSTANCE.renderingShadowPass = false;
        IrisApi.Stub.INSTANCE.sunPathRotation = 0F;
    }

    @Test
    void queriesBindToTheLiveApiInstanceWithAnExactBooleanType() throws Throwable
    {
        MethodHandle inUse = ShaderPlatform.irisApiQuery("isShaderPackInUse", boolean.class);
        MethodHandle shadowPass = ShaderPlatform.irisApiQuery("isRenderingShadowPass", boolean.class);

        // invokeExact is what the hot path uses; any other handle type would throw here.
        assertFalse((boolean)inUse.invokeExact());
        assertFalse((boolean)shadowPass.invokeExact());

        IrisApi.Stub.INSTANCE.shaderPackInUse = true;
        assertTrue((boolean)inUse.invokeExact());
        assertFalse((boolean)shadowPass.invokeExact());

        IrisApi.Stub.INSTANCE.renderingShadowPass = true;
        assertTrue((boolean)shadowPass.invokeExact());
    }

    @Test
    void tiltOfTheSunIsReadWithAnExactFloatType() throws Throwable
    {
        MethodHandle tilt = ShaderPlatform.irisApiQuery("getSunPathRotation", float.class);
        assertEquals(0F, (float)tilt.invokeExact());

        IrisApi.Stub.INSTANCE.sunPathRotation = -35F;
        assertEquals(-35F, (float)tilt.invokeExact());
    }

    @Test
    void skyIsNotTiltedWithoutAShaderMod()
    {
        IrisApi.Stub.INSTANCE.sunPathRotation = -35F;
        assertEquals(0F, ShaderPlatform.sunPathTilt());
    }

    @Test
    void absentQueryFailsToResolve()
    {
        assertThrows(NoSuchMethodException.class, () -> ShaderPlatform.irisApiQuery("getMoonPathRotation", float.class));
    }
}
