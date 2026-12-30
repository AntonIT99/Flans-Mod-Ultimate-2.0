package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.client.distant.DistantRangefinder;
import com.flansmodultimate.client.gui.OpticsHudEditorScreen;
import com.flansmodultimate.common.driveables.optics.OpticsHud;
import com.flansmodultimate.common.entity.AAGun;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.driveables.optics.FcsReadout;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

import java.util.Locale;
import java.util.Optional;

/** Scope overlay plus range, speed, traverse, compass and elevation instruments. */
public final class VehicleOpticsHud
{
    private static double range = -1D;
    private static boolean rangeRequested;
    private static long lastRangeTick = Long.MIN_VALUE;
    private static boolean rangeCleared;
    /** Whether {@link #range} was measured on the simplified far terrain, and so is approximate. */
    private static boolean rangeApproximate;
    /** Count of far-terrain results after which the awaited one is ready, or -1 when none is awaited. */
    private static long awaitedFarResult = -1L;

    private VehicleOpticsHud()
    {}

    public static void requestRange()
    {
        rangeRequested = true;
        rangeCleared = false;
    }

    public static void resetRange()
    {
        range = -1D;
        rangeRequested = false;
        rangeCleared = true;
        lastRangeTick = Long.MIN_VALUE;
        rangeApproximate = false;
        awaitedFarResult = -1L;
    }

    /** Whether the player looks through a sight that shows a range. */
    public static boolean showsRange()
    {
        Seat seat = VehicleOpticsClient.activeSeat();
        return seat != null && seat.getOpticsHud() != null && seat.getOpticsHud().isEnabled();
    }

    public static void resetSession()
    {
        resetRange();
        rangeCleared = false;
    }

    public static void openEditor()
    {
        Seat seat = VehicleOpticsClient.activeSeat();
        if (seat != null && seat.getOpticsHud() != null && seat.getOpticsHud().isEdit())
            Minecraft.getInstance().setScreen(new OpticsHudEditorScreen(seat));
    }

    /** The lased range, and the fire control's label, where the Labjac fork drew them in the sight. */
    private static void drawFireControlReadout(GuiGraphics graphics, Seat seat, int sight, int width, int height)
    {
        if (FireControlClient.fireControlSeat() != seat || !(seat.getDriveable() instanceof Vehicle vehicle) || vehicle.getVehicleType() == null)
            return;
        FcsReadout readout = vehicle.getVehicleType().getFcsReadout();
        float screen = FcsReadout.screenScale(width, height);
        double range = FireControlClient.range();
        int[] rangePos = readout.rangePos(sight);
        drawCentred(graphics, range < 0D ? "----" : String.format(Locale.ROOT, "%.0f", range), width / 2F + rangePos[0] * screen, height / 2F + rangePos[1] * screen,
            readout.rangeScale(sight) * screen, readout.color(sight));
        int[] labelPos = readout.labelPos(sight);
        if (!readout.label().isBlank())
            drawCentred(graphics, readout.label(), width / 2F + labelPos[0] * screen, height / 2F + labelPos[1] * screen, readout.labelScale(sight) * screen, readout.color(sight));
    }

    private static void drawCentred(GuiGraphics graphics, String text, float x, float y, float scale, int color)
    {
        Minecraft mc = Minecraft.getInstance();
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0F);
        graphics.pose().scale(scale, scale, 1F);
        graphics.drawString(mc.font, text, -mc.font.width(text) / 2, 0, color | 0xFF000000, false);
        graphics.pose().popPose();
    }

    public static boolean render(GuiGraphics graphics, float partialTick, int width, int height)
    {
        Seat seat = VehicleOpticsClient.activeSeat();
        if (seat == null)
            return false;
        int sight = seat.getCurrentSight();
        ResourceLocation overlay = VehicleOpticsClient.texture(seat, seat.getOptics().overlay(sight));
        if (overlay != null)
        {
            // The reference draws gunsights over a 4:1 quad; gun scopes use a different layout.
            graphics.blit(overlay, width / 2 - height * 2, 0, height * 4, height, 0F, 0F, 1, 1, 1, 1);
        }
        Minecraft mc = Minecraft.getInstance();
        String channel = (seat.isThermalScoped() ? "FLIR" : "TV") + String.format(Locale.ROOT, "  %.1fx", seat.getScopeZoom());
        graphics.drawString(mc.font, channel, width - mc.font.width(channel) - 8, 8, 0xFFFFFF);
        drawFireControlReadout(graphics, seat, sight, width, height);
        OpticsHud hud = seat.getOpticsHud();
        if (hud == null || !hud.isEnabled())
            return true;

        long tick = seat.level().getGameTime();
        if (rangeRequested || !hud.isRequireRangeKey() && !rangeCleared && tick != lastRangeTick)
        {
            double measured = measureRange(seat, hud.getMaxRange());
            if (measured >= 0D)
                awaitedFarResult = -1L;
            // While a new far-terrain measurement runs, keep showing the last one rather than blinking to no range
            if (measured >= 0D || awaitedFarResult < 0L || !rangeApproximate)
            {
                range = measured;
                rangeApproximate = false;
            }
            rangeRequested = false;
            rangeCleared = false;
            lastRangeTick = tick;
        }
        DistantRangefinder.poll();
        if (awaitedFarResult >= 0L && DistantRangefinder.results() > awaitedFarResult)
        {
            awaitedFarResult = -1L;
            range = DistantRangefinder.latest();
            rangeApproximate = range >= 0D;
        }
        float bearing = Mth.positiveModulo(mc.gameRenderer.getMainCamera().getYRot() + 180F, 360F);
        double speed = seat.getDriveable().getDeltaMovement().horizontalDistance() * 72D;
        String rangeFormat = rangeApproximate ? "~%.0f" : "%.0f";
        String rangeText = range < 0 ? "----" : String.format(Locale.ROOT, rangeFormat, range);
        String[] values = {rangeCleared ? "0" : rangeText, String.format(Locale.ROOT, "%.0f km/h", speed), String.format(Locale.ROOT, "%.0f°", Mth.wrapDegrees(seat.getViewAimYaw(partialTick))),
            String.format(Locale.ROOT, "%03.0f°", bearing), String.format(Locale.ROOT, "%+.0f°", -seat.getViewAimPitch())};
        float scale = hud.scale(sight);
        int color = hud.color(sight) | 0xFF000000;
        for (int i = 0; i < OpticsHud.ELEMENT_NAMES.size(); i++)
        {
            if (i == 4 && !hud.isElevationIndicator())
                continue;
            OpticsHud.Element element = hud.getElements()[i];
            graphics.pose().pushPose();
            graphics.pose().translate(width / 2F + element.x(sight) * scale, height / 2F + element.y(sight) * scale, 0F);
            graphics.pose().scale(scale * element.scale(sight), scale * element.scale(sight), 1F);
            ResourceLocation texture = VehicleOpticsClient.texture(seat, element.texture(sight));
            if (texture != null)
                graphics.blit(texture, -element.getWidth() / 2, -element.getHeight() / 2, element.getWidth(), element.getHeight(), 0F, 0F, 1, 1, 1, 1);
            graphics.drawCenteredString(mc.font, values[i], 0, -4, color);
            if (i == 2)
            {
                graphics.fill(-40, 10, 41, 11, color);
                int x = Math.round(Mth.wrapDegrees(seat.getViewAimYaw(partialTick)) / 180F * 40F);
                graphics.fill(x, 7, x + 1, 14, color);
            }
            if (i == 3)
            {
                String[] cardinals = {"N", "E", "S", "W"};
                for (int direction = 0; direction < 4; direction++)
                {
                    float offset = Mth.wrapDegrees(direction * 90F - bearing);
                    if (Math.abs(offset) <= 90F)
                        graphics.drawCenteredString(mc.font, cardinals[direction], Math.round(offset), 12, color);
                }
                ResourceLocation marker = VehicleOpticsClient.texture(seat, hud.marker(sight));
                if (marker != null)
                    graphics.blit(marker, hud.getMarkerX() - hud.getMarkerWidth() / 2, hud.getMarkerY(), hud.getMarkerWidth(), hud.getMarkerHeight(), 0F, 0F, 1, 1, 1, 1);
                else
                    graphics.fill(-1, 8, 2, 12, color);
            }
            if (i == 4)
            {
                graphics.fill(12, -40, 13, 41, color);
                int y = Math.round(seat.getViewAimPitch() / 90F * 40F);
                graphics.fill(9, y, 16, y + 1, color);
            }
            graphics.pose().popPose();
        }
        if (hud.isEdit() && mc.screen == null)
            graphics.drawString(mc.font, Component.translatable("gui.flansmodultimate.optics.editor_hint"), 8, height - 30, color);
        return true;
    }

    private static double measureRange(Seat seat, double maximum)
    {
        Minecraft mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        Vec3 start = camera.getPosition();
        Vec3 direction = new Vec3(camera.getLookVector());
        // Never query or generate unloaded terrain to make an optical measurement.
        double loadedRange = maximum;
        for (double distance = 0D; distance < maximum; distance += 16D)
        {
            var point = net.minecraft.core.BlockPos.containing(start.add(direction.scale(distance)));
            if (!seat.level().hasChunkAt(point))
            {
                loadedRange = distance;
                break;
            }
        }
        Vec3 end = start.add(direction.scale(loadedRange));
        HitResult block = seat.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        Vec3 unloadedFrom = end;
        double nearest = block.getType() == HitResult.Type.MISS ? Double.POSITIVE_INFINITY : start.distanceTo(block.getLocation());
        for (Entity entity : seat.level().getEntities(mc.player, new AABB(start, end).inflate(1D),
            candidate -> candidate.isPickable() && !(candidate instanceof Seat) && candidate != seat.getDriveable() && !candidate.isPassengerOfSameVehicle(seat)))
        {
            Optional<Vec3> hit = entity instanceof AAGun gun ? Optional.ofNullable(gun.clipCollisionBox(start, end, 0D)) : entity.getBoundingBox().clip(start, end);
            if (hit.isPresent())
                nearest = Math.min(nearest, start.distanceTo(hit.get()));
        }
        if (Double.isFinite(nearest))
            return nearest;

        // Nothing within the loaded chunks: measure on the far terrain instead, which takes a moment
        if (loadedRange < maximum && DistantRangefinder.request(unloadedFrom, direction, loadedRange, maximum))
            awaitedFarResult = DistantRangefinder.results();
        return -1D;
    }
}
