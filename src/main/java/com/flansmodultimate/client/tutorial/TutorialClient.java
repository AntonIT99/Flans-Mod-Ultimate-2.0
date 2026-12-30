package com.flansmodultimate.client.tutorial;

import com.flansmodultimate.client.teams.ArenaGuideState;
import com.flansmodultimate.client.teams.TeamsClientState;
import com.flansmodultimate.common.teams.centre.ArenaGuide;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.network.client.teams.PacketTeamsState;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.client.HudOverlayPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Explains the mod to new players with small cards at the left edge of the screen, each the first time its situation arises. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TutorialClient
{
    /** Width of the text on the screen, whatever the size of the card. */
    private static final int TEXT_WIDTH = 190;
    private static final int MARGIN = 5;
    private static final int LINE_HEIGHT = 10;
    private static final int ACCENT_WIDTH = 2;
    private static final int SCREEN_MARGIN = 4;
    private static final int SLIDE_TICKS = 6;
    /** Size in a round and in a vehicle, where the readouts leave less room. */
    private static final float COMPACT_SCALE = 0.75F;
    /** Lines of the vehicle readout at the top left that the card stays below, those of a plane with everything. */
    private static final int VEHICLE_HUD_LINES = 12;
    /** Pixels between the chat and the lower edge of the screen. */
    private static final int CHAT_BOTTOM = 40;
    private static final int BACKGROUND_COLOUR = 0xB0101010;
    private static final int ACCENT_COLOUR = 0xFFFFAA00;
    private static final int TITLE_COLOUR = 0xFFFFAA00;
    private static final int TEXT_COLOUR = 0xFFE0E0E0;

    /** Not inside {@code config/flansmodultimate}, where every change to a file counts as a change of the content settings. */
    private static final TutorialProgress PROGRESS = new TutorialProgress(PlatformPaths.configDir().resolve("flansmodultimate-tutorial.txt"));
    private static final TutorialSequence SEQUENCE = new TutorialSequence(PROGRESS.load());
    private static final TutorialSituation SITUATION = new TutorialSituation();

    @Nullable
    private static TutorialHint cardHint;
    /** The step of setting up an arena the card is about, which comes back until it is done, or null for a hint. */
    @Nullable
    private static ArenaGuide.Step cardStep;
    @Nullable
    private static TutorialCard card;
    private static int cardTicks;

    /** On how many of the first cards the handbook is mentioned. */
    private static final int HANDBOOK_CARDS = 3;

    public static final HudOverlayPlatform.HudLayer LAYER = TutorialClient::render;

    public static void tick(LocalPlayer player)
    {
        ArenaGuide.Guide guide = ArenaGuideState.get(player);
        boolean settingUp = guide != null && guide.step() != null;
        if (!isEnabled() || SEQUENCE.isComplete() && !settingUp || player.isSpectator() && !isRoundRunning() || !player.isAlive())
        {
            stop();
            return;
        }
        // A card waits while a menu covers it.
        if (Minecraft.getInstance().screen != null)
            return;

        cardTicks++;
        if (settingUp)
        {
            showStep(guide, player);
            return;
        }
        if (cardStep != null)
            stop();

        SITUATION.update(player, hint -> !SEQUENCE.isSeen(hint));
        if (isRoundRunning())
            SITUATION.getRelevant().removeIf(hint -> !hint.isShownInRounds());
        if (SEQUENCE.update(SITUATION.getRelevant(), SITUATION.getDone()))
            PROGRESS.save(SEQUENCE.getSeen());

        if (SEQUENCE.getCurrent() != cardHint)
            showHint(SEQUENCE.getCurrent(), player);
    }

    private static void showHint(@Nullable TutorialHint hint, LocalPlayer player)
    {
        cardHint = hint;
        card = hint == null ? null : TutorialCard.create(hint, SITUATION, player);
        if (card != null && SEQUENCE.getSeen().size() < HANDBOOK_CARDS)
            card = card.withHandbook();
        cardTicks = 0;
    }

    private static void showStep(ArenaGuide.Guide guide, LocalPlayer player)
    {
        if (guide.step() != cardStep)
        {
            stop();
            cardStep = guide.step();
        }
        // What is left to do and the mode of the stick change while the card is open.
        card = TutorialCard.create(guide, player);
    }

    /** Whether any hint has been seen, so that showing them again changes something. */
    public static boolean canReset()
    {
        return !SEQUENCE.getSeen().isEmpty();
    }

    /** Lets every hint appear once more. */
    public static void reset()
    {
        SEQUENCE.reset();
        stop();
        PROGRESS.save(SEQUENCE.getSeen());
    }

    /** Takes the card away and forgets the situation, such as when the player leaves the world. */
    public static void stop()
    {
        SEQUENCE.close();
        SITUATION.clear();
        cardHint = null;
        cardStep = null;
        card = null;
        cardTicks = 0;
    }

    private static boolean isEnabled()
    {
        return ModClientConfig.get().showTutorialHints && ModClientConfig.get().showFlansHud;
    }

    private static boolean isRoundRunning()
    {
        PacketTeamsState state = TeamsClientState.get();
        return state != null && state.isEnabled() && state.isRoundRunning();
    }

    // The signature is that of a HUD layer.
    @SuppressWarnings("java:S1172")
    private static void render(GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight)
    {
        Minecraft mc = Minecraft.getInstance();
        TutorialCard shown = card;
        if (shown == null || mc.player == null || mc.options.hideGui || mc.screen != null || !isEnabled())
            return;

        Font font = mc.font;
        boolean riding = mc.player.isPassenger();
        float scale = riding || isRoundRunning() ? COMPACT_SCALE : 1F;
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component line : shown.lines())
            lines.addAll(font.split(line, Math.round(TEXT_WIDTH / scale)));
        int textWidth = Math.max(font.width(shown.title()), lines.stream().mapToInt(font::width).max().orElse(0));
        int width = ACCENT_WIDTH + textWidth + 2 * MARGIN;
        int height = (lines.size() + 1) * LINE_HEIGHT + 2 + 2 * MARGIN;

        scale = Math.min(scale, (screenWidth - 2F * SCREEN_MARGIN) / width);
        double chatHeight = ChatComponent.getHeight(mc.options.chatHeightUnfocused().get()) * mc.options.chatScale().get();
        float vehicleHudBottom = riding ? ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_LEFT_Y) + VEHICLE_HUD_LINES * LINE_HEIGHT * ModClientConfig.vehicleHudScale() : 0F;
        float top = TutorialPlacement.top(screenHeight, height * scale, vehicleHudBottom, CHAT_BOTTOM + (float) chatHeight);
        float hidden = 1F - Math.min(1F, (cardTicks + partialTick) / SLIDE_TICKS);
        graphics.pose().pushPose();
        graphics.pose().translate(SCREEN_MARGIN - hidden * hidden * (width * scale + SCREEN_MARGIN), top, 0F);
        graphics.pose().scale(scale, scale, 1F);
        graphics.fill(0, 0, width, height, BACKGROUND_COLOUR);
        graphics.fill(0, 0, ACCENT_WIDTH, height, ACCENT_COLOUR);
        int x = ACCENT_WIDTH + MARGIN;
        int y = MARGIN;
        graphics.drawString(font, shown.title(), x, y, TITLE_COLOUR, true);
        y += LINE_HEIGHT + 2;
        for (FormattedCharSequence line : lines)
        {
            graphics.drawString(font, line, x, y, TEXT_COLOUR, true);
            y += LINE_HEIGHT;
        }
        graphics.pose().popPose();
    }
}
