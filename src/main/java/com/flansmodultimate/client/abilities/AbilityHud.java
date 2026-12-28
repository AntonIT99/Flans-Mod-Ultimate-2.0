package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.input.AbilityKeys;
import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.abilities.AbilityEnergy;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.common.abilities.AbilityRules;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.client.HudOverlayPlatform;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** The abilities in the player's slots with their keys and levels at the left edge of the screen, beside a bar with the energy. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityHud
{
    private static final int EARNED_WIDTH = 18;
    private static final int SLOT_SIZE = 20;
    private static final int SLOT_SPACING = 22;
    private static final int BAR_LEFT = 3;
    private static final int BAR_WIDTH = 4;
    private static final int SLOTS_LEFT = 11;
    private static final int TEXT_LEFT = SLOTS_LEFT + SLOT_SIZE + 3;
    private static final int BACKGROUND = 0x80000000;
    private static final int BORDER = 0x60FFFFFF;
    private static final int SHADE = 0xB0000000;
    private static final int LACKING = 0x60FF2020;
    private static final int BAR_TOP_COLOUR = 0xFFB9E4FF;
    private static final int BAR_BOTTOM_COLOUR = 0xFF3C86E0;
    private static final int BAR_LOW_COLOUR = 0xFFFF6A5A;
    private static final int KEY_COLOUR = 0xFFFFFFFF;
    private static final int LEVEL_COLOUR = 0xFFB8C4D4;
    private static final int COST_COLOUR = 0xFFFFD27A;
    /** In front of the icons of items, which stand out towards the viewer. */
    private static final float ABOVE_ICONS = 200F;

    /** A slot that holds an ability; empty ones are left out. */
    private record Row(int slot, AbilityType type)
    {}

    public static final HudOverlayPlatform.HudLayer LAYER = (g, partialTick, sw, sh) -> render(g, sh);

    private static void render(GuiGraphics g, int screenHeight)
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator() || mc.player.getVehicle() instanceof Seat || !ModClientConfig.get().showAbilityHud)
            return;
        AbilityProgress progress = AbilityClient.progress();
        List<Row> rows = new ArrayList<>();
        for (int slot = 0; slot < AbilityRules.slotCount(); slot++)
        {
            AbilityType type = progress.getSlot(slot, AbilityRules.slotCount());
            if (type != null)
                rows.add(new Row(slot, type));
        }
        if (rows.isEmpty())
            return;

        int height = Math.max(rows.size() * SLOT_SPACING - 2, SLOT_SPACING * 2 - 2);
        int top = (screenHeight - height) / 2;
        renderEnergy(g, progress.getEnergy(), top, height);
        int y = top;
        for (Row row : rows)
        {
            renderSlot(g, mc.font, progress, row, y);
            y += SLOT_SPACING;
        }
    }

    private static void renderEnergy(GuiGraphics g, AbilityEnergy energy, int top, int height)
    {
        g.fill(BAR_LEFT - 1, top - 1, BAR_LEFT + BAR_WIDTH + 1, top + height + 1, BACKGROUND);
        int filled = Mth.ceil(height * energy.getEnergy() / AbilityEnergy.MAX_ENERGY);
        int level = top + height - filled;
        if (energy.isExhausted())
            g.fill(BAR_LEFT, level, BAR_LEFT + BAR_WIDTH, top + height, BAR_LOW_COLOUR);
        else
            g.fillGradient(BAR_LEFT, level, BAR_LEFT + BAR_WIDTH, top + height, BAR_TOP_COLOUR, BAR_BOTTOM_COLOUR);
    }

    private static void renderSlot(GuiGraphics g, Font font, AbilityProgress progress, Row row, int y)
    {
        AbilityType type = row.type;
        int chosen = progress.getChosenLevel(type);
        boolean scrolled = AbilityClient.isChoosingLevel() && type == AbilityClient.scrolled();
        g.fill(SLOTS_LEFT, y, SLOTS_LEFT + SLOT_SIZE, y + SLOT_SIZE, BACKGROUND);
        g.renderOutline(SLOTS_LEFT, y, SLOT_SIZE, SLOT_SIZE, scrolled ? COST_COLOUR : BORDER);
        if (AbilityRules.hasStorms() && type.hasStorm(chosen))
            renderStorm(g, progress.getEnergy(), type, y);
        int mark = type.getBehaviour() == AbilityBehaviour.PHASE_WALK ? AbilityEffects.markOf(Minecraft.getInstance().player, type) : -1;
        if (mark >= 0)
            renderMark(g, type, chosen, mark, y);
        ModUtils.getItemStack(type).ifPresent(stack -> g.renderItem(stack, SLOTS_LEFT + 2, y + 2));

        g.pose().pushPose();
        g.pose().translate(0F, 0F, ABOVE_ICONS);
        renderShade(g, font, progress.getEnergy(), type, chosen, y);
        int refused = AbilityClient.refusedTicks(row.slot);
        if (refused > 0)
            g.renderOutline(SLOTS_LEFT - 1, y - 1, SLOT_SIZE + 2, SLOT_SIZE + 2, (0xFF * refused / AbilityClient.REFUSED_TICKS) << 24 | 0xFF4040);
        g.pose().popPose();

        if (AbilityKeys.isBound(row.slot))
            g.drawString(font, AbilityKeys.slotKeyName(row.slot), TEXT_LEFT, y + 2, KEY_COLOUR);
        if (AbilityClient.isChoosingLevel())
            g.drawString(font, Component.translatable("hud.flansmodultimate.ability.cost", Mth.ceil(AbilityClient.cost(type, chosen))), TEXT_LEFT + 24, y + 11, COST_COLOUR);
        g.drawString(font, chosen + "/" + progress.getLevel(type), TEXT_LEFT, y + 11, LEVEL_COLOUR);
        if (AbilityClient.isRound() && progress.getLevel(type) < type.getMaxLevel())
            renderEarned(g, progress, type, y + SLOT_SIZE);
    }

    /** In a round, how much of the next level the ability has earned. */
    private static void renderEarned(GuiGraphics g, AbilityProgress progress, AbilityType type, int y)
    {
        double share = progress.getEarned(type) / Math.max(1, type.getRoundUpgradeCost(progress.getLevel(type)));
        g.fill(TEXT_LEFT, y, TEXT_LEFT + EARNED_WIDTH, y + 1, BACKGROUND);
        g.fill(TEXT_LEFT, y, TEXT_LEFT + Mth.clamp((int) (EARNED_WIDTH * share), 0, EARNED_WIDTH), y + 1, 0xFF000000 | type.getColour());
    }

    /** A line below the icon grows until the next storm is ready, and then the frame glows. */
    private static void renderStorm(GuiGraphics g, AbilityEnergy energy, AbilityType type, int y)
    {
        int left = energy.cooldown(type.getStormCooldownKey());
        int whole = Math.max(1, Math.max(left, AbilityRules.cooldownTicks(type.getStormCooldownTicks())));
        int colour = type.getColour() & 0xFFFFFF;
        g.fill(SLOTS_LEFT + 1, y + SLOT_SIZE - 2, SLOTS_LEFT + 1 + (SLOT_SIZE - 2) * (whole - left) / whole, y + SLOT_SIZE - 1, 0xFF000000 | colour);
        if (left > 0)
            return;
        int alpha = 150 + Math.round(90F * Mth.sin(Util.getMillis() % 2000L / 2000F * Mth.TWO_PI));
        g.renderOutline(SLOTS_LEFT, y, SLOT_SIZE, SLOT_SIZE, alpha << 24 | colour);
    }

    /** While a mark stands, the frame glows and a line below the icon shrinks with its time. */
    private static void renderMark(GuiGraphics g, AbilityType type, int level, int left, int y)
    {
        int colour = type.getColour() & 0xFFFFFF;
        int whole = Math.max(1, Math.max(left, type.getMarkTicks(level)));
        g.fill(SLOTS_LEFT + 1, y + SLOT_SIZE - 2, SLOTS_LEFT + 1 + (SLOT_SIZE - 2) * left / whole, y + SLOT_SIZE - 1, 0xFF000000 | colour);
        g.renderOutline(SLOTS_LEFT, y, SLOT_SIZE, SLOT_SIZE, 0xC0000000 | colour);
    }

    /** The cooldown sinks from the top of the icon; what the energy does not suffice for is tinted red. */
    private static void renderShade(GuiGraphics g, Font font, AbilityEnergy energy, AbilityType type, int level, int y)
    {
        int cooldown = AbilityRules.waitTicks(energy, type);
        if (cooldown > 0)
        {
            int whole = Math.max(cooldown, AbilityRules.cooldownTicks(type.getCooldownTicks(level)));
            g.fill(SLOTS_LEFT + 1, y + 1, SLOTS_LEFT + SLOT_SIZE - 1, y + 1 + Mth.ceil((SLOT_SIZE - 2F) * cooldown / whole), SHADE);
            String seconds = Integer.toString(Mth.ceil(cooldown / 20F));
            g.drawString(font, seconds, SLOTS_LEFT + (SLOT_SIZE - font.width(seconds)) / 2 + 1, y + 6, KEY_COLOUR);
        }
        else if (AbilityClient.lacksEnergy(type))
            g.fill(SLOTS_LEFT + 1, y + 1, SLOTS_LEFT + SLOT_SIZE - 1, y + SLOT_SIZE - 1, LACKING);
    }
}
