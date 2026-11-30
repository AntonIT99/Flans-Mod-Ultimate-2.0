package com.flansmodultimate.client.distant;

import com.flansmodultimate.client.distant.dh.DhDistantTerrain;
import com.flansmodultimate.common.distant.DistantRenderRange;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.driveable.PacketDistantSubscription;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Entry point of what the client shows beyond the entity render distance, and of the optional Distant Horizons
 * integration that carries it onto the far terrain. Distant Horizons is only touched through
 * {@link IDistantTerrain}, whose implementation is loaded once the mod is known to be present, so everything here
 * runs unchanged without it: distant driveables are then drawn by the mod alone. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DistantHorizonsClient
{
    public static final String MOD_ID = "distanthorizons";
    /** Driveables stay entities to this far short of the render distance, which keeps them on the vanilla terrain on every side. */
    private static final double HANDOFF_MARGIN = 16D;
    private static final double MIN_HANDOFF_DISTANCE = 64D;

    private static IDistantTerrain terrain = IDistantTerrain.NONE;
    /** What the server was last asked to send on this connection, or null before asking. */
    @Nullable
    private static Boolean subscribedContacts;
    @Nullable
    private static Boolean subscribedExplosions;

    /** Looks for Distant Horizons once, during client setup. */
    public static void init()
    {
        if (!PlatformEnvironment.isModLoaded(MOD_ID))
            return;
        try
        {
            terrain = DhDistantTerrain.create();
        }
        catch (LinkageError | RuntimeException exception)
        {
            FlansLog.log.warn("Could not hook into Distant Horizons; Flan's Mod far-terrain integration stays off", exception);
            terrain = IDistantTerrain.NONE;
        }
        try
        {
            terrain.setImpostorPass(DistantImpostorPass.INSTANCE);
        }
        catch (LinkageError | RuntimeException exception)
        {
            // The rest of the integration does without impostors
            FlansLog.log.warn("Could not set up distant driveable impostors; they are drawn as boxes", exception);
        }
    }

    /** Whether Distant Horizons is installed, compatible and enabled in the client settings. */
    public static boolean enabled()
    {
        ModClientConfig config = ModClientConfig.get();
        return terrain != IDistantTerrain.NONE && config != null && config.distantHorizonsIntegration;
    }

    /** The far-terrain renderer to use, or {@link IDistantTerrain#NONE} while the integration is off. */
    public static IDistantTerrain terrain()
    {
        return enabled() ? terrain : IDistantTerrain.NONE;
    }

    public static boolean rangefinderEnabled()
    {
        return enabled() && ModClientConfig.get().distantHorizonsRangefinder;
    }

    /**
     * Whether distant driveables are shown. They need no far-terrain renderer; with Distant Horizons installed they
     * follow its integration switch like the rest of what is drawn with it.
     */
    public static boolean contactsEnabled()
    {
        ModClientConfig config = ModClientConfig.get();
        return config != null && config.distantHorizonsContacts && (terrain == IDistantTerrain.NONE || config.distantHorizonsIntegration);
    }

    /** How far away aircraft in flight are drawn beyond the vanilla chunks without a far-terrain renderer, in blocks; 0 for none. */
    public static double aircraftRange()
    {
        ModClientConfig config = ModClientConfig.get();
        return config == null ? 0D : config.distantAircraftRange;
    }

    /** Whether distant planes and vehicles are drawn as impostors of their models rather than as boxes. */
    public static boolean impostorsEnabled()
    {
        return contactsEnabled() && ModClientConfig.get().distantHorizonsImpostors;
    }

    public static boolean explosionsEnabled()
    {
        return enabled() && ModClientConfig.get().distantHorizonsExplosions;
    }

    /**
     * Camera distance in blocks within which driveables are drawn as entities and distant shapes always by the
     * mod. Beyond it, {@link DistantHandoff} leaves a shape to the far-terrain renderer once it lies past the
     * vanilla terrain, which would otherwise be drawn over it.
     */
    public static double handoffDistance()
    {
        Minecraft minecraft = Minecraft.getInstance();
        return Math.max(MIN_HANDOFF_DISTANCE, minecraft.options.getEffectiveRenderDistance() * 16D - HANDOFF_MARGIN);
    }

    /** Runs at the end of every client tick. */
    public static void tick()
    {
        terrain.tick();
        Minecraft minecraft = Minecraft.getInstance();
        updateSubscription(minecraft);

        IDistantTerrain active = terrain();
        ModClientConfig config = ModClientConfig.get();
        boolean extend = active.drawsBoxes() && config != null && config.distantHorizonsDriveableRendering;
        double handoff = handoffDistance();
        DistantRenderRange.setDriveableRenderDistance(extend ? handoff : 0D);

        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null)
            return;
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        DistantHandoff near = DistantHandoff.of(minecraft, level, camera, handoff);
        DistantContactsClient.tick(level, camera, active, contactsEnabled(), near, aircraftRange());
        DistantExplosionCues.tick(active, explosionsEnabled(), near);
        DistantRangefinder.poll();
    }

    /** Tells the server what to send whenever that changes, and once on every new connection. */
    private static void updateSubscription(Minecraft minecraft)
    {
        if (minecraft.getConnection() == null || minecraft.player == null)
            return;

        // Without far terrain, the only driveables beyond the tracking range worth asking for are aircraft against the sky
        boolean contacts = contactsEnabled() && (terrain() != IDistantTerrain.NONE || aircraftRange() > 0D);
        boolean explosions = explosionsEnabled();
        // With nothing to ask for there is no reason to send anything
        if (subscribedContacts == null && !contacts && !explosions)
            return;
        if (Boolean.valueOf(contacts).equals(subscribedContacts) && Boolean.valueOf(explosions).equals(subscribedExplosions))
            return;

        PacketHandler.sendToServer(new PacketDistantSubscription(contacts, explosions));
        subscribedContacts = contacts;
        subscribedExplosions = explosions;
    }

    /** Forgets the world on disconnecting. */
    public static void reset()
    {
        subscribedContacts = null;
        subscribedExplosions = null;
        DistantRenderRange.setDriveableRenderDistance(0D);
        DistantContactsClient.reset();
        DistantExplosionCues.reset();
        DistantRangefinder.reset();
        DistantTextureColors.clear();
        DistantVoxelCache.clear();
        terrain.reset();
    }
}
