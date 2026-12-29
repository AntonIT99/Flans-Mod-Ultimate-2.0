package com.flansmodultimate.client.render.effects;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.guns.parts.BladeShape;
import com.flansmodultimate.common.guns.parts.WeaponAssembly;
import com.flansmodultimate.common.types.BladeEffects;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PartBladeRendererTest
{
    private static final BladeEffects.Colour SHELL = new BladeEffects.Colour(0.1F, 0.2F, 1F);
    private static final BladeEffects.Colour BRIGHT = new BladeEffects.Colour(1F, 1F, 0.9F);
    private static final BladeEffects.Colour DARK = new BladeEffects.Colour(0.02F, 0.02F, 0.04F);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    /** The shell is see-through and stands in front of the core, so a core drawn before it would take on its colour. */
    @ParameterizedTest
    @EnumSource(BladeShape.class)
    void theCoreIsDrawnOverTheShell(BladeShape shape)
    {
        assertEquals(List.of(SHELL.blue(), BRIGHT.blue()), blueOfPasses(shape, BRIGHT));
        assertEquals(List.of(SHELL.blue(), DARK.blue()), blueOfPasses(shape, DARK));
    }

    /** @return the blue channel of every pass, in the order they are drawn */
    private static List<Float> blueOfPasses(BladeShape shape, BladeEffects.Colour core)
    {
        List<Float> drawn = new ArrayList<>();
        VertexConsumer sink = colourSink(drawn);
        WeaponAssembly.Blade blade = new WeaponAssembly.Blade(new Vector3f(0F, 0F, 0F), new Vector3f(0F, 1F, 0F), shape, new Matrix4f(), 16F);
        PartBladeRenderer.render(blade, new BladeEffects.Tint(SHELL, core), 1F, false, ResourceLocation.fromNamespaceAndPath("flansmodultimate", "white"), new PoseStack(), type -> sink, 0);
        return new ArrayList<>(new LinkedHashSet<>(drawn));
    }

    /** Notes the blue channel of every colour call, whose name differs between the Minecraft versions: it alone takes four decimal numbers. */
    private static VertexConsumer colourSink(List<Float> blue)
    {
        Class<?>[] colour = {float.class, float.class, float.class, float.class};
        return (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class}, (sink, method, arguments) -> {
            if (Arrays.equals(method.getParameterTypes(), colour))
                blue.add((Float) arguments[2]);
            return method.getReturnType() == void.class ? null : sink;
        });
    }
}
