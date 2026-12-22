package com.wolffsmod.npcs.platform.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.client.gui.custom.components.CustomGuiEntityDisplay;
import noppes.npcs.shared.client.gui.components.GuiBasic;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Version boundary for the client screen and render calls the module's screens and labels make. Client side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcClientPlatform
{
    /**
     * Draws the dimmed background behind a screen on versions that need it. Minecraft 1.21's {@code Screen.render} draws it
     * itself, and a second, earlier draw would only blur twice.
     */
    @SuppressWarnings("java:S1172") // Part of the cross-version platform signature; other versions use the parameters.
    public static void renderBackground(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        // Screen.render draws the background on this version.
    }

    /**
     * Draws an NPC preview on a screen that is not one of Custom NPCs', standing at a screen position and turned to the
     * mouse, through the entity display Custom NPCs' own screens use.
     */
    public static void drawNpc(GuiGraphics graphics, LivingEntity entity, int x, int y, float zoom, int mouseX, int mouseY)
    {
        CustomGuiEntityDisplay.drawEntity(graphics, entity, x, y, zoom, 0, mouseX, mouseY, 0F, 0F, true);
    }

    /** Scales a label already turned to the camera so its text reads left to right, as name tags do. */
    public static void scaleCameraFacingLabel(PoseStack pose, float scale)
    {
        // Minecraft 1.21 turns the camera rotation half a turn further than 1.20.1, so the text keeps its X axis.
        pose.scale(scale, -scale, scale);
    }

    /** Puts a text field's cursor at the start of its text without selecting anything. */
    public static void moveCursorToStart(EditBox box)
    {
        box.moveCursorToStart(false);
    }

    /**
     * Draws an NPC preview on a Custom NPCs screen, turned to the mouse or kept at the given rotation. The installed
     * NeoForge build has no {@code drawNpc} overload with the switch, so this calls the entity display it would have used.
     */
    @SuppressWarnings("java:S107") // The Custom NPCs overload's seven arguments plus the screen that draws them.
    public static void drawNpc(GuiBasic screen, GuiGraphics graphics, LivingEntity entity, int x, int y, float zoom, int rotation, boolean followMouse)
    {
        CustomGuiEntityDisplay.drawEntity(graphics, entity, x, y, zoom, rotation, screen.wrapper.mouseX, screen.wrapper.mouseY, screen.guiLeft, screen.guiTop, followMouse);
    }

    /** Adds a line of the given ARGB colour to a buffer of the lines render type. */
    public static void line(PoseStack pose, VertexConsumer vertices, Vec3 from, Vec3 to, int colour)
    {
        PoseStack.Pose last = pose.last();
        Vec3 way = to.subtract(from).normalize();
        vertices.addVertex(last, (float) from.x, (float) from.y, (float) from.z).setColor(colour).setNormal(last, (float) way.x, (float) way.y, (float) way.z);
        vertices.addVertex(last, (float) to.x, (float) to.y, (float) to.z).setColor(colour).setNormal(last, (float) way.x, (float) way.y, (float) way.z);
    }
}
