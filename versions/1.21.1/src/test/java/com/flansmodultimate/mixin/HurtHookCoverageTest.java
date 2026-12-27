package com.flansmodultimate.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Flan's damage modifiers hang on {@code actuallyHurt}, which players replace instead of extending. */
class HurtHookCoverageTest
{
    private static final String HURT = "actuallyHurt";

    @Test
    void livingEntitiesAndPlayersAreBothHooked() throws IOException
    {
        assertTrue(hooksHurt("com/flansmodultimate/mixin/LivingEntityWaterWalkingMixin"));
        assertTrue(hooksHurt("com/flansmodultimate/mixin/PlayerDriveableEdgeMixin"));
    }

    @Test
    void playersDoNotReachTheHookOfLivingEntities() throws IOException
    {
        MethodNode hurt = read("net/minecraft/world/entity/player/Player").methods.stream().filter(method -> method.name.equals(HURT)).findFirst().orElseThrow();
        for (var instruction : hurt.instructions)
        {
            // If this ever fails, players run both hooks and take every modifier twice.
            assertFalse(instruction instanceof MethodInsnNode call && call.name.equals(HURT), "Player.actuallyHurt calls its superclass");
        }
    }

    private static boolean hooksHurt(String mixin) throws IOException
    {
        return read(mixin).methods.stream().filter(method -> method.visibleAnnotations != null).flatMap(method -> method.visibleAnnotations.stream())
            .anyMatch(annotation -> annotation.desc.endsWith("/Inject;") && targetsHurt(annotation));
    }

    private static boolean targetsHurt(AnnotationNode annotation)
    {
        int index = annotation.values.indexOf("method");
        return index >= 0 && annotation.values.get(index + 1) instanceof List<?> methods && methods.contains(HURT);
    }

    private static ClassNode read(String name) throws IOException
    {
        try (InputStream input = HurtHookCoverageTest.class.getClassLoader().getResourceAsStream(name + ".class"))
        {
            assertNotNull(input, name);
            ClassNode node = new ClassNode();
            new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG);
            return node;
        }
    }
}
