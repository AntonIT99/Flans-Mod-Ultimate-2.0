package com.flansmodultimate.mixin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Keeps every hook of the mod shareable. Mixin gives a call or constant to one {@code @Redirect} or {@code @ModifyConstant} only
 * and crashes the game for the other mod, while the hooks of MixinExtras apply on top of a foreign one.
 */
class SharedCallMixinTest
{
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final Set<String> EXCLUSIVE = Set.of("Lorg/spongepowered/asm/mixin/injection/Redirect;", "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;",
        "Lorg/spongepowered/asm/mixin/Overwrite;");
    private static final String WRAP_OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";

    /** Target class and call, each with a mod that redirects it: these must stay hooked by wrapping. */
    private static final Set<String> SHARED_CALLS = Set.of(
        // Star Wars: Blood & Beskar, Epic Fight
        "net/minecraft/client/MouseHandler Lnet/minecraft/client/player/LocalPlayer;turn(DD)V",
        // Sinew
        "net/minecraft/server/level/ServerPlayer Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z",
        // Frontline Combat Pack
        "net/minecraft/server/level/ChunkMap$TrackedEntity Lnet/minecraft/server/level/ServerPlayer;position()Lnet/minecraft/world/phys/Vec3;",
        "net/minecraft/server/level/ChunkMap Lnet/minecraft/core/SectionPos;of(Lnet/minecraft/world/level/entity/EntityAccess;)Lnet/minecraft/core/SectionPos;",
        "net/minecraft/server/level/ChunkMap Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;");

    @Test
    void everyHookCanBeSharedWithOtherMods() throws IOException
    {
        Set<String> exclusive = new TreeSet<>();
        Set<String> wrapped = new TreeSet<>();
        JsonObject config = JsonParser.parseString(new String(read("flansmodultimate.mixins.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        String packagePath = config.get("package").getAsString().replace('.', '/') + "/";
        for (String side : List.of("mixins", "client"))
        {
            JsonArray names = config.getAsJsonArray(side);
            for (JsonElement name : names)
            {
                ClassNode mixin = new ClassNode();
                new ClassReader(read(packagePath + name.getAsString().replace('.', '/') + ".class")).accept(mixin, ClassReader.SKIP_CODE);
                collectExclusive(mixin, exclusive);
                collect(mixin, WRAP_OPERATION, wrapped);
            }
        }
        assertEquals(Set.of(), exclusive, "Use @WrapOperation or @ModifyExpressionValue for these hooks");
        // Guards against a test that silently looks at nothing: only ServerPlayer.chunkPosition() differs per Minecraft version.
        wrapped.retainAll(SHARED_CALLS);
        assertTrue(wrapped.size() >= SHARED_CALLS.size() - 1, "wrapped " + wrapped);
    }

    /** {@code @Overwrite} is not kept in the same annotation list as the injectors, so both are searched. */
    private static void collectExclusive(ClassNode mixin, Set<String> hooks)
    {
        for (MethodNode method : mixin.methods)
        {
            for (Object annotation : Stream.of(list(method.visibleAnnotations), list(method.invisibleAnnotations)).flatMap(List::stream).toList())
            {
                if (EXCLUSIVE.contains(((AnnotationNode) annotation).desc))
                    hooks.add(mixin.name + "." + method.name);
            }
        }
    }

    private static void collect(ClassNode mixin, String injector, Set<String> calls)
    {
        List<String> targets = new ArrayList<>();
        for (AnnotationNode annotation : mixin.invisibleAnnotations)
        {
            if (!annotation.desc.equals(MIXIN))
                continue;
            for (Object type : list(value(annotation, "value")))
                targets.add(((Type) type).getInternalName());
            for (Object name : list(value(annotation, "targets")))
                targets.add(((String) name).replace('.', '/'));
        }
        for (MethodNode method : mixin.methods)
        {
            if (method.visibleAnnotations == null)
                continue;
            for (AnnotationNode annotation : method.visibleAnnotations)
            {
                if (!annotation.desc.equals(injector))
                    continue;
                for (Object point : list(value(annotation, "at")))
                    targets.forEach(target -> calls.add(target + " " + value((AnnotationNode) point, "target")));
            }
        }
    }

    private static Object value(AnnotationNode annotation, String name)
    {
        for (int index = 0; annotation.values != null && index < annotation.values.size(); index += 2)
        {
            if (annotation.values.get(index).equals(name))
                return annotation.values.get(index + 1);
        }
        return null;
    }

    private static List<?> list(Object value)
    {
        if (value == null)
            return List.of();
        return value instanceof List<?> values ? values : List.of(value);
    }

    private static byte[] read(String resource) throws IOException
    {
        try (InputStream input = SharedCallMixinTest.class.getClassLoader().getResourceAsStream(resource))
        {
            if (input == null)
                throw new IOException("Missing " + resource);
            return input.readAllBytes();
        }
    }
}
