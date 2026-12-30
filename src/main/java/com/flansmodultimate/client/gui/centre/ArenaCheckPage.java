package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.api.client.commandcentre.CommandCentreRow;
import com.flansmodultimate.api.client.commandcentre.ICommandCentreView;
import com.flansmodultimate.common.teams.centre.ArenaCheck;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The page that lists what is missing or left over in the maps and rounds, how to put it right and where it is. */
final class ArenaCheckPage extends TeamsPage
{
    static final String ID = "flansmodultimate:check";
    private static final String TEXT = "check.";

    private String selected = "";
    private int listWidth;

    ArenaCheckPage()
    {
        super("check", Items.SPYGLASS, 310);
    }

    @Override
    public void init(ICommandCentreView view)
    {
        List<ArenaCheck.Finding> findings = data().findings();
        listWidth = Math.max(150, view.getWidth() * 55 / 100);
        if (selected(findings).isEmpty())
            selected = findings.isEmpty() ? "" : key(findings.get(0));
        List<CommandCentreRow> rows = new ArrayList<>();
        for (ArenaCheck.Finding finding : findings)
        {
            boolean serious = finding.problem().isSerious();
            rows.add(CommandCentreRow.of(key(finding), title(finding), where(finding)).withColour(serious ? CommandCentreRow.BAD : CommandCentreRow.WARNING).selected(key(finding).equals(selected)));
        }
        view.addList("check", new ScreenRectangle(view.getLeft(), view.getTop(), listWidth, view.getHeight()), rows, tr("check_empty"), key ->
        {
            selected = key;
            view.rebuild();
        });
        selected(findings).ifPresent(finding -> addButtons(view, finding));
    }

    private void addButtons(ICommandCentreView view, ArenaCheck.Finding finding)
    {
        int x = view.getLeft() + listWidth + 12;
        int width = view.getWidth() - listWidth - 18;
        int y = view.getTop() + view.getHeight() - WIDGET_HEIGHT - 6;
        switch (finding.problem())
        {
            case NO_MAP -> button(view, tr("page.maps"), x, y, width, () -> view.showPage(MapsPage.ID));
            case NO_ROUND -> button(view, tr("set_up_round"), x, y, width, () -> RotationPage.openBuilder(view, ""));
            case ROUND_MAP, ROUND_GAME_TYPE, ROUND_TEAM, ROUND_ERA -> button(view, tr("page.rotation"), x, y, width, () -> view.showPage(RotationPage.ID));
            default -> button(view, tr("kit"), x, y, width, tr("kit.tip"), () -> run(view, "teams admin kit"));
        }
        ArenaCheck.Place place = finding.place();
        if (place != null)
            button(view, tr("go_there"), x, y - ROW, width, tr("go_there.tip"), () -> run(view, "teams admin goto", place.dimension(), coordinates(place.position())));
    }

    @Override
    public void render(ICommandCentreView view, GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        int left = view.getLeft() + listWidth + 6;
        int width = view.getWidth() - listWidth - 6;
        Optional<ArenaCheck.Finding> shown = selected(data().findings());
        view.drawPanel(graphics, left, view.getTop(), width, view.getHeight(), tr(shown.isPresent() ? "check_fix" : "page.check"));
        if (shown.isEmpty())
        {
            paragraph(view, graphics, tr("check_empty_detail"), left + 6, view.getTop() + 20, width - 12, CentreStyle.DIM);
            return;
        }
        ArenaCheck.Finding finding = shown.get();
        int y = view.getTop() + 20;
        y += paragraph(view, graphics, title(finding), left + 6, y, width - 12, CentreStyle.TEXT) + 6;
        paragraph(view, graphics, text(finding, ".fix"), left + 6, y, width - 12, CentreStyle.DIM);
    }

    private Optional<ArenaCheck.Finding> selected(List<ArenaCheck.Finding> findings)
    {
        return findings.stream().filter(finding -> key(finding).equals(selected)).findFirst();
    }

    /** Names a finding between updates, whatever else is found or put right in the meantime. */
    private static String key(ArenaCheck.Finding finding)
    {
        return finding.save().toString();
    }

    private static Component title(ArenaCheck.Finding finding)
    {
        return text(finding, "");
    }

    /** The texts of a finding may name, in this order, its map, the number of its round, its team and its detail. */
    private static Component text(ArenaCheck.Finding finding, String suffix)
    {
        Component team = finding.team().isEmpty() ? Component.empty() : data().teamName(finding.team());
        return tr(TEXT + finding.problem().id() + suffix, data().mapName(finding.map()), finding.round(), team, finding.detail());
    }

    private static Component where(ArenaCheck.Finding finding)
    {
        if (finding.place() != null)
            return Component.literal(coordinates(finding.place().position()) + " · " + finding.place().dimension());
        return finding.map().isEmpty() ? Component.empty() : Component.literal(data().mapName(finding.map()) + (finding.round() < 0 ? "" : " · #" + finding.round()));
    }

    private static String coordinates(BlockPos position)
    {
        return position.getX() + " " + position.getY() + " " + position.getZ();
    }
}
