package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.api.client.commandcentre.CommandCentreRow;
import com.flansmodultimate.client.model.ChosenSkins;
import com.flansmodultimate.client.model.SkinCatalogue;
import com.flansmodultimate.common.species.SkinTexture;
import com.flansmodultimate.common.species.SpeciesChanges;
import com.flansmodultimate.common.species.SpeciesLook;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The lines of a skin list that stand for the skins of classes and other mods, and for one from the web, whose address is typed into the
 * search. Client only.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class SkinChoices
{
    private static final String KEY = "gui.flansmodultimate.species.";
    /** What the keys of these lines begin with, which no skin of a species is named. */
    private static final String MARK = "texture=";
    /** The submenu of the skins of the species itself. */
    private static final String OWN = "own";

    /** Whether a line is one of these. */
    static boolean isTexture(String key)
    {
        return key.startsWith(MARK);
    }

    /** Whether a species can have a skin that is not its own. */
    static boolean isOffered(@Nullable SpeciesType species)
    {
        return species != null && species.isHumanoidBody();
    }

    /** Whether a line with this name is found by what was typed. */
    private static boolean matches(String name, String query)
    {
        return name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT).trim());
    }

    /**
     * The lines of a skin list: what the menu has open, or what the search finds in all of it.
     *
     * @param own
     *            the lines for the skins of the species itself, and with an empty key for the one the player brings along
     * @param look
     *            the look with the skin that is picked now
     * @param worn
     *            the look the player has
     */
    static List<CommandCentreRow> rows(SkinMenu menu, SpeciesType species, List<CommandCentreRow> own, SpeciesLook look, SpeciesLook worn, String query)
    {
        if (!query.isBlank())
        {
            List<CommandCentreRow> rows = own.stream().filter(row -> matches(row.title().getString(), query)).collect(Collectors.toCollection(ArrayList::new));
            if (isOffered(species))
                rows.addAll(search(species, look, worn, query));
            return menu.flat(rows);
        }
        List<CommandCentreRow> loose = new ArrayList<>(own.stream().filter(row -> row.key().isEmpty()).toList());
        // One from the web, or of a pack that is missing here, is in no submenu.
        if (!look.texture().isEmpty() && SkinCatalogue.find(species, look.texture()) == null)
            loose.add(row(look.texture(), name(species, look.texture()), Component.literal(SkinTexture.host(look.texture())), look, worn));
        List<CommandCentreRow> skins = own.stream().filter(row -> !row.key().isEmpty()).toList();
        List<SkinMenu.Submenu> submenus = submenus(species, look, worn);
        if (submenus.isEmpty())
        {
            loose.addAll(skins);
            return menu.flat(loose);
        }
        if (!skins.isEmpty())
            submenus.add(0, new SkinMenu.Submenu(OWN, species.getNameComponent(), tr("skin_count", skins.size()), skins));
        return menu.rows(loose, submenus);
    }

    private static List<CommandCentreRow> search(SpeciesType species, SpeciesLook look, SpeciesLook worn, String query)
    {
        if (SkinTexture.isUrl(query.trim()))
        {
            String address = SkinTexture.of(query);
            return List.of(row(address, tr("skin_from_address"), Component.literal(SkinTexture.host(address)), look, worn));
        }
        return SkinCatalogue.of(species).stream().filter(entry -> matches(entry.name() + ' ' + entry.source(), query)).map(entry -> row(entry, look, worn)).toList();
    }

    /** One submenu for every content pack or mod, or for its men and women where it tells them apart. */
    private static List<SkinMenu.Submenu> submenus(SpeciesType species, SpeciesLook look, SpeciesLook worn)
    {
        Map<String, List<SkinCatalogue.Entry>> origins = new LinkedHashMap<>();
        SkinCatalogue.of(species).forEach(entry -> origins.computeIfAbsent(entry.source() + '/' + entry.gender(), ignored -> new ArrayList<>()).add(entry));
        List<SkinMenu.Submenu> submenus = new ArrayList<>();
        origins.forEach((origin, entries) ->
        {
            SkinCatalogue.Entry first = entries.get(0);
            Component count = tr("skin_count", entries.size());
            Component detail = first.gender().isEmpty() ? count : Component.empty().append(tr(first.gender())).append(", ").append(count);
            submenus.add(new SkinMenu.Submenu(origin, Component.literal(first.source()), detail, entries.stream().map(entry -> row(entry, look, worn)).toList()));
        });
        return submenus;
    }

    private static CommandCentreRow row(SkinCatalogue.Entry entry, SpeciesLook look, SpeciesLook worn)
    {
        return row(entry.texture(), Component.literal(entry.name()), Component.literal(entry.source()), look, worn);
    }

    private static CommandCentreRow row(String texture, Component name, Component source, SpeciesLook look, SpeciesLook worn)
    {
        Component reason = obstacle(texture);
        boolean picked = !texture.isEmpty() && texture.equals(look.texture());
        CommandCentreRow row = CommandCentreRow.of(MARK + texture, reason == null ? name : name.copy().withStyle(style -> style.withColor(CentreStyle.MUTED & 0xFFFFFF)), reason == null ? source : reason)
            .withColour(reason == null ? SpeciesScreen.AVAILABLE : SpeciesScreen.UNAVAILABLE).selected(picked);
        if (picked && reason == null && SkinTexture.isUrl(texture) && ChosenSkins.state(texture) != ChosenSkins.State.READY)
            return ChosenSkins.state(texture) == ChosenSkins.State.LOADING ? row.withBadge(tr("skin_loading"), CommandCentreRow.WARNING) : row.withBadge(tr("skin_failed"), CommandCentreRow.BAD);
        return !texture.isEmpty() && texture.equals(worn.texture()) ? row.withBadge(tr("now"), CommandCentreRow.GOOD) : row;
    }

    /** Why the skin of a line cannot be picked, or null when it can. */
    @Nullable
    static Component obstacleOf(String key)
    {
        return obstacle(key.substring(MARK.length()));
    }

    @Nullable
    private static Component obstacle(String texture)
    {
        if (texture.isEmpty())
            return tr("skin_address_invalid");
        if (!SkinTexture.isAllowed(texture, ModCommonConfig.skinHosts()))
            return SpeciesChanges.blockedSite(texture);
        return SkinTexture.isUrl(texture) && !ModClientConfig.get().loadSkinsFromUrls ? tr("skin_urls_off") : null;
    }

    /** The look with the skin of a line. One known to be that of a woman comes with her body. */
    static SpeciesLook pick(SpeciesType species, SpeciesLook look, String key)
    {
        String texture = key.substring(MARK.length());
        SkinCatalogue.Entry entry = SkinCatalogue.find(species, texture);
        SpeciesLook picked = look.withTexture(texture);
        return entry != null && entry.female() && species.hasFemaleBody() ? picked.withFemale(true) : picked;
    }

    /** What a picked skin is called. */
    static Component name(SpeciesType species, String texture)
    {
        SkinCatalogue.Entry entry = SkinCatalogue.find(species, texture);
        if (entry != null)
            return Component.literal(entry.name());
        return tr(SkinTexture.isUrl(texture) ? "skin_from_web" : "skin_of_other");
    }

    /** Whether the picked skin is there, so that a screen notices when a download has ended. */
    static ChosenSkins.State state(SpeciesLook look)
    {
        return look.texture().isEmpty() ? ChosenSkins.State.READY : ChosenSkins.state(look.texture());
    }

    /** The longest text the search takes, so that an address fits. */
    static int maxQuery()
    {
        return SkinTexture.MAX_LENGTH;
    }

    static Component hint()
    {
        return tr("search_skins");
    }

    private static Component tr(String key, Object... args)
    {
        return Component.translatable(KEY + key, args);
    }
}
