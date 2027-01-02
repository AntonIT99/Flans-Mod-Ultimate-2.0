package com.flansmodultimate.platform.render;

import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.*;

/**
 * Version boundary for shader mods. Forge 1.20.1 uses Oculus, the Forge port of Iris, which keeps Iris's public
 * {@code net.irisshaders.iris.api.v0} API. That API is resolved reflectively, so the shader mod is neither a compile
 * nor a runtime dependency. OptiFine also exists for Forge 1.20.1 but has no public shader API. Client-only.
 */
public final class ShaderPlatform
{
    static final String IRIS_API = "net.irisshaders.iris.api.v0.IrisApi";
    /** Mod ids and names of Iris-compatible shader mods on this loader; Oculus also declares that it provides Iris. */
    private static final String[][] SHADER_MODS = {{"oculus", "Oculus"}, {"iris", "Iris"}};
    private static final MethodHandle FALSE = MethodHandles.constant(boolean.class, false);
    private static final MethodHandle NO_TILT = MethodHandles.constant(float.class, 0F);

    private ShaderPlatform()
    {}

    /**
     * Whether a shader pack currently replaces the vanilla world pipeline. While one is active, the shader mod
     * substitutes the pack's programs for the vanilla {@code GameRenderer} shaders, extends the vanilla entity vertex
     * formats, and masks colour and depth writes from shaders it does not know during world rendering.
     */
    public static boolean isShaderPackInUse()
    {
        try
        {
            return (boolean) ShaderMod.SHADER_PACK_IN_USE.invokeExact();
        }
        catch (Throwable ex)
        {
            return false;
        }
    }

    /**
     * Whether the shader pack's shadow map is being rendered. Entity renderers then run again from the sun's view:
     * the shadow programs are bound, the pose stack holds the sun's view and {@code RenderSystem}'s projection is the
     * shadow map's, so neither measures what the camera sees.
     */
    public static boolean isRenderingShadowPass()
    {
        try
        {
            return (boolean) ShaderMod.RENDERING_SHADOW_PASS.invokeExact();
        }
        catch (Throwable ex)
        {
            return false;
        }
    }

    /**
     * How far the active shader pack tilts the way of the sun and moon to the side, in degrees, or 0. Packs light the
     * world from there, so a sky of our own has to draw its sun at the same place.
     */
    public static float sunPathTilt()
    {
        try
        {
            return (float) ShaderMod.SUN_PATH_TILT.invokeExact();
        }
        catch (Throwable ex)
        {
            return 0F;
        }
    }

    /**
     * Oculus draws solid and translucent particles at different times of a frame, and leaves the particle engine at the last of them. This
     * lets it draw all kinds again, until the next frame begins.
     */
    public static void drawAllParticles(Object particleEngine)
    {
        try
        {
            ShaderMod.ALL_PARTICLES.invokeExact(particleEngine);
        }
        catch (Throwable ex)
        {
            // Solid particles are missing then, which is no reason to stop drawing.
        }
    }

    /** OptiFine changes the whole render pipeline even without a shader pack, and offers no API to query it. */
    public static boolean isOptiFineLoaded()
    {
        return ShaderMod.OPTIFINE_LOADED;
    }

    /** Display name of the loaded shader mod, or {@code null} when there is none. */
    @Nullable
    public static String shaderModName()
    {
        String optiFineName = ShaderMod.OPTIFINE_LOADED ? "OptiFine" : null;
        return ShaderMod.NAME != null ? ShaderMod.NAME : optiFineName;
    }

    /** A handle without parameters bound to a query on the live Iris API instance. */
    static MethodHandle irisApiQuery(String method, Class<?> result) throws ReflectiveOperationException
    {
        Class<?> api = Class.forName(IRIS_API, true, ShaderPlatform.class.getClassLoader());
        Object instance = api.getMethod("getInstance").invoke(null);
        return MethodHandles.publicLookup().findVirtual(api, method, MethodType.methodType(result)).bindTo(instance);
    }

    /** Resolved on first query, once the mod list is complete. */
    private static final class ShaderMod
    {
        private static final MethodHandle SHADER_PACK_IN_USE;
        private static final MethodHandle RENDERING_SHADOW_PASS;
        private static final MethodHandle SUN_PATH_TILT;
        @Nullable
        private static final String NAME;
        private static final MethodHandle NO_PARTICLE_PHASES = MethodHandles.empty(MethodType.methodType(void.class, Object.class));
        private static final MethodHandle ALL_PARTICLES;
        private static final boolean OPTIFINE_LOADED = classExists("net.optifine.Config");

        static
        {
            MethodHandle inUse = FALSE;
            MethodHandle shadowPass = FALSE;
            MethodHandle sunPathTilt = NO_TILT;
            String name = null;
            for (String[] mod : SHADER_MODS)
            {
                if (!isModLoaded(mod[0]))
                    continue;
                try
                {
                    inUse = irisApiQuery("isShaderPackInUse", boolean.class);
                    shadowPass = irisApiQuery("isRenderingShadowPass", boolean.class);
                    sunPathTilt = irisApiQuery("getSunPathRotation", float.class);
                    name = mod[1];
                }
                catch (ReflectiveOperationException | LinkageError | RuntimeException ex)
                {
                    inUse = shadowPass = FALSE;
                    sunPathTilt = NO_TILT;
                    FlansLog.log.warn("{} is loaded, but its shader API is unavailable; assuming no shader pack is active", mod[1], ex);
                }
                break;
            }
            SHADER_PACK_IN_USE = inUse;
            RENDERING_SHADOW_PASS = shadowPass;
            SUN_PATH_TILT = sunPathTilt;
            NAME = name;
            ALL_PARTICLES = name == null ? NO_PARTICLE_PHASES : allParticles(name);
        }

        /** Not part of the public API of the shader mod. */
        private static MethodHandle allParticles(String name)
        {
            try
            {
                Class<?> engine = Class.forName("net.irisshaders.iris.fantastic.PhasedParticleEngine");
                Class<?> phase = Class.forName("net.irisshaders.iris.fantastic.ParticleRenderingPhase");
                Object everything = phase.getField("EVERYTHING").get(null);
                MethodHandle set = MethodHandles.publicLookup().findVirtual(engine, "setParticleRenderingPhase", MethodType.methodType(void.class, phase));
                return MethodHandles.insertArguments(set, 1, everything).asType(MethodType.methodType(void.class, Object.class));
            }
            catch (ReflectiveOperationException | LinkageError | RuntimeException ex)
            {
                FlansLog.log.warn("Solid particles behind the windows of ships may be missing with {}", name, ex);
                return NO_PARTICLE_PHASES;
            }
        }

        private static boolean isModLoaded(String modId)
        {
            try
            {
                return PlatformEnvironment.isModLoaded(modId);
            }
            catch (RuntimeException ex)
            {
                // There is no mod list outside a running game, such as in unit tests.
                return false;
            }
        }

        private static boolean classExists(String name)
        {
            try
            {
                Class.forName(name, false, ShaderPlatform.class.getClassLoader());
                return true;
            }
            catch (ClassNotFoundException | LinkageError ex)
            {
                return false;
            }
        }
    }
}
