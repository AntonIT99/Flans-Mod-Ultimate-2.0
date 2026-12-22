package com.wolffsmod.npcs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wolffsmod.npcs.NpcsCommonConfig;
import com.wolffsmod.npcs.client.NpcRouteLines.Line;
import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.platform.client.NpcClientPlatform;
import com.wolffsmod.npcs.sim.NpcRoute;
import com.wolffsmod.npcs.sim.NpcVehicleState;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.CustomItems;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * What a player editing NPCs sees around those nearby: the path each was given, while the player holds the NPC wand, the
 * cloner, the scripter or the pather, and what each can be hit by, while they hold one of the first three. Client side.
 *
 * <p>
 * CNPC-plus-Fix draws both paths and entity hitboxes for the same tools. Where the installed version has such an overlay, it
 * draws and this one does not; the part boxes of vehicle NPCs, which it does not know, are always outlined here.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcEditingOverlay
{
    /** Blocks from the player within which NPCs are marked. */
    private static final double RANGE = 32D;
    /** Blocks from the player within which a marked NPC's path is drawn. */
    private static final double ROUTE_RANGE = 64D;
    /** Client ticks between two looks at the paths and the ground under them. */
    private static final int INTERVAL = 10;
    /** Blocks above and below a point of a path within which the ground it lies on is looked for. */
    private static final double ABOVE = 1.5D;
    private static final double BELOW = 4D;
    /** Blocks a path is drawn above the ground. */
    private static final double LIFT = 0.06D;
    private static final int ROUTE_COLOUR = 0xFFFFD34D;
    /** A path the NPC does not follow, as its movement is set to something else. */
    private static final int UNUSED_COLOUR = 0xFF9A9A9A;
    private static final boolean ROUTES_ELSEWHERE = cnpcPlusDraws("WandPathOverlay");
    private static final boolean HITBOXES_ELSEWHERE = cnpcPlusDraws("WandHitboxOverlay");

    private record Drawn(List<Line> lines, int colour)
    {}

    private static final List<EntityNPCInterface> boxed = new ArrayList<>();
    private static final List<Drawn> routes = new ArrayList<>();
    private static int ticks;

    /** At the end of every client tick, after the NPCs' own. */
    public static void tick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null)
        {
            clear();
            return;
        }
        boolean hitboxes = NpcsCommonConfig.showNpcHitboxes() && (editsNpcs(player.getMainHandItem()) || editsNpcs(player.getOffhandItem()));
        boolean paths = !ROUTES_ELSEWHERE && NpcsCommonConfig.showNpcRoutes() && (showsRoutes(player.getMainHandItem()) || showsRoutes(player.getOffhandItem()));
        boxed.clear();
        if (!paths)
            routes.clear();
        if (!hitboxes && !paths)
        {
            // The next tool taken in hand shows the paths at once.
            ticks = 0;
            return;
        }
        boolean rebuild = paths && ticks++ % INTERVAL == 0;
        if (rebuild)
            routes.clear();
        for (Entity entity : level.entitiesForRendering())
        {
            if (!(entity instanceof EntityNPCInterface npc) || npc.distanceToSqr(player) > RANGE * RANGE)
                continue;
            if (hitboxes)
                outline(npc);
            if (rebuild)
                NpcRoute.of(npc).ifPresent(route -> routes.add(new Drawn(lines(route, npc, player), route.used() ? ROUTE_COLOUR : UNUSED_COLOUR)));
        }
    }

    public static void clear()
    {
        boxed.clear();
        routes.clear();
        ticks = 0;
    }

    /** Draws the overlay in the camera-relative pose of the level renderer. */
    public static void render(PoseStack pose, Camera camera, float partialTick)
    {
        if (boxed.isEmpty() && routes.isEmpty())
            return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        Vec3 eye = camera.getPosition();
        for (EntityNPCInterface npc : boxed)
        {
            Vec3 offset = npc.getPosition(partialTick).subtract(npc.position()).subtract(eye);
            LevelRenderer.renderLineBox(pose, lines, npc.getBoundingBox().move(offset), 0.25F, 0.85F, 1F, 1F);
        }
        for (Drawn route : routes)
            for (Line line : route.lines())
                NpcClientPlatform.line(pose, lines, line.from().subtract(eye), line.to().subtract(eye), route.colour());
        buffers.endBatch(RenderType.lines());
    }

    /** Part boxes are outlined by Flan's own renderer; the NPC's next tick takes the outline back to its own setting. */
    private static void outline(EntityNPCInterface npc)
    {
        NpcVehicleState.of(npc).getParts().body().ifPresent(body -> body.setOutlined(true));
        if (!HITBOXES_ELSEWHERE)
            boxed.add(npc);
    }

    private static List<Line> lines(NpcRoute route, EntityNPCInterface npc, LocalPlayer player)
    {
        return NpcRouteLines.of(route, point -> route.grounded() ? ground(npc, point) : point, point -> point.distanceToSqr(player.position()) <= ROUTE_RANGE * ROUTE_RANGE);
    }

    private static Vec3 ground(EntityNPCInterface npc, Vec3 point)
    {
        HitResult hit = npc.level().clip(new ClipContext(point.add(0D, ABOVE, 0D), point.subtract(0D, BELOW, 0D), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc));
        return (hit.getType() == HitResult.Type.MISS ? point : hit.getLocation()).add(0D, LIFT, 0D);
    }

    private static boolean editsNpcs(ItemStack stack)
    {
        Item item = stack.getItem();
        return !stack.isEmpty() && (item == CustomItems.wand || item == CustomItems.cloner || item == CustomItems.scripter);
    }

    private static boolean showsRoutes(ItemStack stack)
    {
        return editsNpcs(stack) || !stack.isEmpty() && stack.getItem() == CustomItems.moving;
    }

    /** Asked for the class rather than the version, since not every version of CNPC-plus-Fix has the overlays. */
    private static boolean cnpcPlusDraws(String overlay)
    {
        if (!NpcPlatform.hasCnpcPlus())
            return false;
        try
        {
            Class.forName("top.cnpcplus.wand.client." + overlay, false, NpcEditingOverlay.class.getClassLoader());
            return true;
        }
        catch (ClassNotFoundException | LinkageError e)
        {
            return false;
        }
    }
}
