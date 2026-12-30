package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.common.driveables.radar.RadarContact;
import com.flansmodultimate.common.driveables.radar.RadarStatus;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.config.EnumHudPosition;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.network.client.driveable.PacketRadarContacts;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.List;

/** The radar screen of a driveable, next to its readout at the right edge. The direction the player looks in is up. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class RadarHud
{
    private static final ResourceLocation SCREEN = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "textures/gui/radar_screen.png");
    private static final ResourceLocation SWEEP = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "textures/gui/radar_sweep.png");
    private static final ResourceLocation ICONS = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "textures/gui/radar_icons.png");
    private static final int SCREEN_TEXTURE = 256;
    private static final int ICON_CELL = 32;
    private static final int ICON_COUNT = 4;
    private static final int OWN_ICON = 0;
    private static final int ICON_SIZE = 7;

    /** Share of the texture's half width where contacts at full range go; the rim with the compass lies outside. */
    private static final float DISC_SHARE = 0.84F;
    private static final float RIM_SHARE = 0.93F;
    private static final float SMALL_TEXT = 0.5F;
    /** Contacts that get a number beside them, nearest first; more would cover the screen. */
    private static final int MAX_LABELS = 8;
    /** Ticks the beam takes for a turn. */
    private static final int SWEEP_TICKS = 60;
    private static final int BLINK_TICKS = 5;

    private static final int LINE_HEIGHT = 10;
    private static final int WHITE = 0xFFFFFF;
    private static final int GREEN = 0x55FF55;
    private static final int RED = 0xFF5555;
    private static final int AMBER = 0xFFD24A;
    private static final int COMPASS = 0x9FD8A8;
    private static final String[] COMPASS_LETTERS = {"S", "W", "N", "E"};

    /** @return whether the screen, which names the state of the radar itself, is shown for this driveable */
    static boolean isShown(Driveable driveable)
    {
        return driveable.hasRadar() && ModClientConfig.get().showFlansHud && ModClientConfig.vehicleHudShows(ModClientConfig.SHOW_RADAR_SCREEN);
    }

    /**
     * What the screen has to fit between.
     *
     * @param blockLeft
     *            left edge of the vehicle readout at the right
     * @param blockBottom
     *            its lower edge
     * @param right
     *            the right edge it keeps to
     * @param limit
     *            upper edge of the kill feed
     */
    record Space(float blockLeft, float blockBottom, float right, float limit)
    {}

    /**
     * @param driver
     *            whether the player can switch the radar
     * @param extended
     *            whether its readout is written out in full
     * @param hinting
     *            whether the short readout names the key that switches it
     */
    static void render(GuiGraphics g, Driveable driveable, Space space, boolean driver, boolean extended, boolean hinting)
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !isShown(driveable))
            return;

        Font font = mc.font;
        PacketRadarContacts sweep = RadarClient.sweep(driveable, mc.level.getGameTime());
        boolean emitting = driveable.isRadarEmitting();
        float range = sweep == null ? driveable.getConfigType().getRadarRange() : sweep.getRange();
        float shown = sweep == null ? range : RadarClient.shownRange(driveable, sweep);
        String reach = shown < range ? Math.round(shown) + "/" + Math.round(range) : Integer.toString(Math.round(range));
        int contacts = sweep == null ? 0 : sweep.getContacts().size();
        List<Component> lines = extended ? fullLines(contacts, reach, emitting, driver) : shortLines(contacts, reach, emitting, driver, hinting);

        float size = RadarLayout.size(g.guiHeight(), ModClientConfig.radarScreenScale());
        float textScale = VehicleHud.textScale();
        float textWidth = lines.stream().mapToInt(font::width).max().orElse(0) * textScale;
        float textHeight = lines.size() * LINE_HEIGHT * textScale;
        float height = size + 2F + textHeight;
        EnumHudPosition corner = ModClientConfig.vehicleHudPosition(ModClientConfig.RADAR_SCREEN_POSITION);
        RadarLayout.Position position = corner == EnumHudPosition.AUTOMATIC ? RadarLayout.place(space.blockLeft(), space.blockBottom(), space.right(), space.limit(), size, height)
            : VehicleHudLayout.corner(corner, ModClientConfig.vehicleHudOffset(ModClientConfig.RADAR_SCREEN_X), ModClientConfig.vehicleHudOffset(ModClientConfig.RADAR_SCREEN_Y), size, height, g.guiWidth(), g.guiHeight());

        g.pose().pushPose();
        g.pose().translate(position.x() + size / 2F, position.y() + size / 2F, 0F);
        renderScreen(g, font, driveable, sweep, shown, emitting, size);
        float y = size / 2F + 2F;
        // The screen keeps its place whatever the text says; text wider than it starts or ends at the edge that faces the side of the window.
        float overhang = Math.max(0F, (textWidth - size) / 2F);
        float middle = corner.isLeft() ? overhang : -overhang;
        for (int i = 0; i < lines.size(); i++)
        {
            float half = font.width(lines.get(i)) * textScale / 2F;
            float top = y + i * LINE_HEIGHT * textScale;
            g.fill(Mth.floor(middle - half) - 1, Mth.floor(top) - 1, Mth.ceil(middle + half) + 1, Mth.floor(top + LINE_HEIGHT * textScale) - 1, HudPanel.BACKGROUND);
            text(g, font, lines.get(i), middle, top, textScale, WHITE);
        }
        g.pose().popPose();
    }

    private static List<Component> fullLines(int contacts, String reach, boolean emitting, boolean driver)
    {
        Component summary = Component.translatable("hud.flansmodultimate.radar.summary", contacts, reach);
        if (!driver)
            return List.of(summary);
        String key = emitting ? "gui.flansmodultimate.radar.active" : "gui.flansmodultimate.radar.passive";
        return List.of(summary, coloured(Component.translatable(key, KeyInputHandler.getRadarKeyName()), emitting));
    }

    private static List<Component> shortLines(int contacts, String reach, boolean emitting, boolean driver, boolean hinting)
    {
        Component line = Component.translatable("hud.flansmodultimate.radar.compact", contacts, reach);
        if (!driver)
            return List.of(line);
        MutableComponent state = Component.translatable(emitting ? "hud.flansmodultimate.radar.active" : "hud.flansmodultimate.radar.passive");
        if (hinting)
            state.append(" (").append(KeyInputHandler.getRadarKeyName()).append(")");
        return List.of(line, coloured(state, emitting));
    }

    private static Component coloured(MutableComponent state, boolean emitting)
    {
        return state.withStyle(style -> style.withColor(emitting ? GREEN : RED));
    }

    /** Draws the disc around the current origin. */
    private static void renderScreen(GuiGraphics g, Font font, Driveable driveable, @Nullable PacketRadarContacts sweep, float shownRange, boolean emitting, float size)
    {
        Minecraft mc = Minecraft.getInstance();
        float viewYaw = mc.gameRenderer.getMainCamera().getYRot();
        long ticks = mc.level == null ? 0L : mc.level.getGameTime();
        RadarStatus status = sweep == null ? null : sweep.getStatus();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        disc(g, SCREEN, size, 0F);
        if (emitting && status == RadarStatus.WORKING)
            disc(g, SWEEP, size, (ticks % SWEEP_TICKS + ClientPlatform.partialTick()) * 360F / SWEEP_TICKS);

        float half = size / 2F;
        for (int i = 0; i < COMPASS_LETTERS.length; i++)
        {
            float direction = i * 90F * Mth.DEG_TO_RAD;
            RadarLayout.Blip letter = RadarLayout.project(-Mth.sin(direction), Mth.cos(direction), viewYaw, 1F);
            text(g, font, Component.literal(COMPASS_LETTERS[i]), letter.right() * half * RIM_SHARE, -letter.up() * half * RIM_SHARE - font.lineHeight * SMALL_TEXT / 2F, SMALL_TEXT, COMPASS);
        }

        if (sweep != null)
            renderContacts(g, font, driveable, sweep.getContacts(), shownRange, viewYaw, half * DISC_SHARE, ticks);
        icon(g, OWN_ICON, 0F, 0F, GREEN);
        if (status != null && status != RadarStatus.WORKING)
        {
            Component problem = Component.translatable(statusKey(status));
            text(g, font, problem, 0F, half * 0.3F, Math.min(0.75F, half * 1.5F / Math.max(1, font.width(problem))), RED);
        }
        g.setColor(1F, 1F, 1F, 1F);
    }

    private static void renderContacts(GuiGraphics g, Font font, Driveable driveable, List<RadarContact> contacts, float shownRange, float viewYaw, float radius, long ticks)
    {
        // The nearest come first and are drawn last, on top of the others.
        for (int i = contacts.size() - 1; i >= 0; i--)
        {
            RadarContact contact = contacts.get(i);
            boolean missile = contact.kind() == RadarContact.Kind.MISSILE;
            if (missile && ticks / BLINK_TICKS % 2L != 0L)
                continue;
            double dx = contact.x() - driveable.getX();
            double dz = contact.z() - driveable.getZ();
            RadarLayout.Blip blip = RadarLayout.project(dx, dz, viewYaw, shownRange);
            float x = blip.right() * radius;
            float y = -blip.up() * radius;
            int colour = colour(contact);
            icon(g, 1 + contact.kind().ordinal(), x, y, colour);
            if (!missile && i < MAX_LABELS)
            {
                // Height for what flies, distance for what does not.
                long label = Math.round(contact.kind() == RadarContact.Kind.AIRCRAFT ? contact.y() : Math.sqrt(dx * dx + dz * dz));
                text(g, font, Component.literal(Long.toString(label)), x, y + ICON_SIZE / 2F, SMALL_TEXT, colour);
            }
        }
    }

    private static int colour(RadarContact contact)
    {
        if (contact.kind() == RadarContact.Kind.MISSILE)
            return RED;
        return contact.friendly() ? GREEN : AMBER;
    }

    private static String statusKey(RadarStatus status)
    {
        return switch (status)
        {
            case TOO_LOW -> "hud.flansmodultimate.radar.too_low";
            case COVERED -> "hud.flansmodultimate.radar.covered";
            case WORKING, OFFLINE -> "hud.flansmodultimate.radar.offline";
        };
    }

    static void disc(GuiGraphics g, ResourceLocation texture, float size, float degrees)
    {
        g.pose().pushPose();
        g.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
        g.pose().scale(size / SCREEN_TEXTURE, size / SCREEN_TEXTURE, 1F);
        g.blit(texture, -SCREEN_TEXTURE / 2, -SCREEN_TEXTURE / 2, SCREEN_TEXTURE, SCREEN_TEXTURE, 0F, 0F, SCREEN_TEXTURE, SCREEN_TEXTURE, SCREEN_TEXTURE, SCREEN_TEXTURE);
        g.pose().popPose();
    }

    private static void icon(GuiGraphics g, int index, float x, float y, int colour)
    {
        g.pose().pushPose();
        g.pose().translate(x - ICON_SIZE / 2F, y - ICON_SIZE / 2F, 0F);
        g.setColor((colour >> 16 & 0xFF) / 255F, (colour >> 8 & 0xFF) / 255F, (colour & 0xFF) / 255F, 1F);
        g.blit(ICONS, 0, 0, ICON_SIZE, ICON_SIZE, (float) index * ICON_CELL, 0F, ICON_CELL, ICON_CELL, ICON_CELL * ICON_COUNT, ICON_CELL);
        g.setColor(1F, 1F, 1F, 1F);
        g.pose().popPose();
    }

    /** Text centred on {@code x} with its upper edge at {@code y}. */
    private static void text(GuiGraphics g, Font font, Component text, float x, float y, float scale, int colour)
    {
        g.pose().pushPose();
        g.pose().translate(x - font.width(text) * scale / 2F, y, 0F);
        g.pose().scale(scale, scale, 1F);
        g.drawString(font, text, 0, 0, colour, true);
        g.pose().popPose();
        // Drawn at once, so that text and icons keep the order they are drawn in.
        g.flush();
    }
}
