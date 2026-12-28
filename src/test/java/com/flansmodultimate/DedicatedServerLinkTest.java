package com.flansmodultimate;

import com.flansmodultimate.network.PacketHandler;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Links every class of the packages a dedicated server uses while Minecraft's client classes refuse to load, as they do there.
 * The Java verifier loads classes to check assignments, so {@code Minecraft.getInstance().setScreen(new SomeScreen(this))} in a
 * packet breaks the server as soon as it creates the packet, although it never runs that line. Call a static method of the
 * client class instead.
 */
class DedicatedServerLinkTest
{
    private static final List<String> SERVER_PACKAGES = List.of("com/flansmodultimate/network", "com/flansmodultimate/common");
    private static final List<String> CLIENT_PACKAGES = List.of("net.minecraft.client.", "com.mojang.blaze3d.");
    /** Classes in the server packages that only a client uses. */
    private static final Set<String> CLIENT_ONLY = Set.of("com.flansmodultimate.network.ClientPacketDispatcher");
    /** Optional mod that is not on the test class path; its integration loads only when the mod is present. */
    private static final String ABSENT_MOD = "dev/testbridge/";

    @Test
    void serverClassesLinkWithoutMinecraftClientClasses() throws Exception
    {
        Path classes = Path.of(PacketHandler.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        ServerClassLoader loader = new ServerClassLoader(getClass().getClassLoader());
        List<String> failures = new ArrayList<>();
        for (String serverPackage : SERVER_PACKAGES)
        {
            List<String> names = classNames(classes, serverPackage);
            assertFalse(names.isEmpty(), "No classes found in " + serverPackage);
            for (String name : names)
            {
                if (CLIENT_ONLY.contains(name))
                    continue;
                try
                {
                    // Reading the constructors links and so verifies the class without running its static initializer.
                    Class.forName(name, false, loader).getDeclaredConstructors();
                }
                catch (ClientClassException | LinkageError exception)
                {
                    if (!String.valueOf(exception.getMessage()).startsWith(ABSENT_MOD))
                        failures.add(name + " -> " + exception);
                }
            }
        }
        assertTrue(failures.isEmpty(), "Classes that fail to load on a dedicated server:\n" + String.join("\n", failures));
    }

    private static List<String> classNames(Path classes, String folder) throws IOException
    {
        try (Stream<Path> files = Files.walk(classes.resolve(folder)))
        {
            return files.map(file -> classes.relativize(file).toString().replace('\\', '/')).filter(file -> file.endsWith(".class"))
                .map(file -> file.substring(0, file.length() - ".class".length()).replace('/', '.')).sorted().toList();
        }
    }

    private static final class ClientClassException extends RuntimeException
    {
        private ClientClassException(String name)
        {
            super("client class " + name);
        }
    }

    /** Defines every class outside the JDK anew, so that Minecraft's own classes meet the same restriction. */
    private static final class ServerClassLoader extends ClassLoader
    {
        private final ClassLoader classPath;

        private ServerClassLoader(ClassLoader classPath)
        {
            super(ClassLoader.getPlatformClassLoader());
            this.classPath = classPath;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException
        {
            if (CLIENT_PACKAGES.stream().anyMatch(name::startsWith))
                throw new ClientClassException(name);
            try (InputStream stream = classPath.getResourceAsStream(name.replace('.', '/') + ".class"))
            {
                if (stream == null)
                    throw new ClassNotFoundException(name);
                byte[] bytes = stream.readAllBytes();
                return defineClass(name, bytes, 0, bytes.length);
            }
            catch (IOException exception)
            {
                throw new ClassNotFoundException(name, exception);
            }
        }
    }
}
