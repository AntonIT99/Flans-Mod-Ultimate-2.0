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
import java.util.List;
import java.util.Locale;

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
    static boolean matches(String name, String query)
    {
        return name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT).trim());
    }

    /**
     * @param look
     *            the look with the skin that is picked now
     * @param worn
     *            the look the player has
     */
    static List<CommandCentreRow> rows(SpeciesType species, SpeciesLook look, SpeciesLook worn, String query)
    {
        List<CommandCentreRow> rows = new ArrayList<>();
        if (SkinTexture.isUrl(query.trim()))
        {
            String address = SkinTexture.of(query);
            rows.add(row(address, tr("skin_from_address"), Component.literal(SkinTexture.host(address)), look, worn));
            return rows;
        }
        // One from the web, or of a pack that is missing here, is in no list.
        if (!look.texture().isEmpty() && query.isBlank() && SkinCatalogue.find(species, look.texture()) == null)
            rows.add(row(look.texture(), name(species, look.texture()), Component.literal(SkinTexture.host(look.texture())), look, worn));
        for (SkinCatalogue.Entry entry : SkinCatalogue.of(species))
            if (matches(entry.name() + ' ' + entry.source(), query))
                rows.add(row(entry.texture(), Component.literal(entry.name()), Component.literal(entry.source()), look, worn));
        return rows;
    }

    private static CommandCentreRow row(String texture, Component name, Component source, SpeciesLook look, SpeciesLook worn)
    {
        Component reason = obstacle(texture);
        boolean picked = !texture.isEmpty() && texture.equals(look.texture());
        CommandCentreRow row = CommandCentreRow.of(MARK + texture, reason == null ? name : name.copy().withStyle(style -> style.withColor(CentreStyle.MUTED & 0xFFFFFF)), reason == null ? source : reason)
            .selected(picked);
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

    private static Component tr(String key)
    {
        return Component.translatable(KEY + key);
    }
}
