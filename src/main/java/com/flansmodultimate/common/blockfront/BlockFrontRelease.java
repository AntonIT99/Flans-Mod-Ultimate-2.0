package com.flansmodultimate.common.blockfront;

import org.jetbrains.annotations.Nullable;

/**
 * The releases of BlockFront the vehicle hooks were made for. That mod ships obfuscated and offers no interface to
 * others, so its classes carry new names in every release; with any other one the hooks stay off. Loaded before
 * Minecraft's own classes, which it therefore must not name.
 */
public enum BlockFrontRelease
{
    /** Minecraft 1.21.1. Its vehicles have a precise shape, and a dedicated server checks every reported hit against its own trace. */
    V0_9_1_1B("0.9.1.1b", new VehicleNames("Yn", "Yu", "ayU"), new ShapeNames("YD", "d"), new HitNames("afj", 4, "wk", "T"), new ServerNames("Dm", "akx")),
    /** Minecraft 1.20.1. */
    V0_2_0_19A("0.2.0.19a", new VehicleNames("ka", "kg", "dQ"), null, new HitNames("pO", 2, "aK", "j"), null);

    /** The base class of the vehicles, the class of their statistics and the maximum health among these. */
    record VehicleNames(String type, String statistics, String maxHealth)
    {}

    /** The precise shape of a vehicle and the getter for the position where a segment meets it. */
    record ShapeNames(String type, String position)
    {}

    /** A reported bullet hit: its class, how many flags it has, and the getters for the entity's id and the position. */
    record HitNames(String type, int flags, String entityId, String position)
    {}

    /** The mod's main class and the server side that verifies hits itself. */
    record ServerNames(String mod, String verifyingServer)
    {}

    public static final String MOD_ID = "bf";
    private static final String PACKAGE = "com.boehmod.blockfront.";

    private final String version;
    final VehicleNames vehicle;
    @Nullable
    final ShapeNames shape;
    final HitNames hit;
    @Nullable
    final ServerNames server;

    BlockFrontRelease(String version, VehicleNames vehicle, @Nullable ShapeNames shape, HitNames hit, @Nullable ServerNames server)
    {
        this.version = version;
        this.vehicle = vehicle;
        this.shape = shape;
        this.hit = hit;
        this.server = server;
    }

    /** @return the known release of this version, or null when the mod is missing or another release */
    @Nullable
    public static BlockFrontRelease of(@Nullable String version)
    {
        for (BlockFrontRelease release : values())
        {
            if (release.version.equals(version))
                return release;
        }
        return null;
    }

    /** Whether a class belongs to BlockFront, in whichever release. */
    public static boolean owns(Class<?> type)
    {
        return type.getName().startsWith(PACKAGE);
    }

    static String className(String name)
    {
        return PACKAGE + name;
    }
}
