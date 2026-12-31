package com.flansmodultimate.common.species;

import com.flansmodultimate.common.teams.TeamFlagUrl;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The names of player skins that someone picked in place of what their species has: a texture of a content pack or another mod, or a web
 * address. Written so that they survive the places that separate a look by commas or put it in lower case.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SkinTexture
{
    /** How long the written name can be. */
    public static final int MAX_LENGTH = 512;
    /** The entry of the server's list that allows every site. */
    public static final String ANY_HOST = "*";

    private static final String FOLDER = "textures/";
    private static final String FILE_TYPE = ".png";
    private static final Pattern CAPITAL = Pattern.compile("[A-Z]");
    private static final Pattern WRITTEN_CAPITAL = Pattern.compile("%(4[1-9a-fA-F]|5[0-9aA])");
    private static final Pattern HOST = Pattern.compile("[a-z0-9]([a-z0-9.\\-]*[a-z0-9])?");
    private static final int HEXADECIMAL = 16;

    /** The name as it is kept, from what a player typed or {@link #write} has written; or an empty string when it names no skin or is too long. */
    public static String of(@Nullable String name)
    {
        String trimmed = WRITTEN_CAPITAL.matcher(StringUtils.trimToEmpty(name)).replaceAll(capital -> String.valueOf((char) Integer.parseInt(capital.group(1), HEXADECIMAL)));
        if (trimmed.isEmpty())
            return StringUtils.EMPTY;
        String kept;
        if (isUrl(trimmed))
        {
            kept = StringUtils.substringBefore(trimmed, "#").replace(",", "%2c").replace(";", "%3b");
            if (TeamFlagUrl.parse(kept) == null)
                return StringUtils.EMPTY;
        }
        else
        {
            ResourceLocation location = ResourceLocation.tryParse(trimmed.toLowerCase(Locale.ROOT));
            if (location == null || !location.getPath().startsWith(FOLDER) || !location.getPath().endsWith(FILE_TYPE))
                return StringUtils.EMPTY;
            kept = location.toString();
        }
        return write(kept).length() > MAX_LENGTH ? StringUtils.EMPTY : kept;
    }

    /** The name without capitals, which {@link #of} brings back. */
    static String write(String name)
    {
        return CAPITAL.matcher(name).replaceAll(capital -> '%' + Integer.toHexString(capital.group().charAt(0)));
    }

    public static boolean isUrl(String name)
    {
        return TeamFlagUrl.isUrl(name);
    }

    /** The site of a web address, or an empty string for a texture. */
    public static String host(String name)
    {
        URI address = TeamFlagUrl.parse(name);
        return address == null ? StringUtils.EMPTY : address.getHost().toLowerCase(Locale.ROOT);
    }

    /** Whether skins may come from the site of this name. Textures always may. */
    public static boolean isAllowed(String name, List<String> hosts)
    {
        return !isUrl(name) || isAllowedHost(host(name), hosts);
    }

    /** Whether a site or the one it belongs to is on the list, so that {@code imgur.com} stands for {@code i.imgur.com} as well. */
    private static boolean isAllowedHost(String host, List<String> hosts)
    {
        return !host.isEmpty() && hosts.stream().anyMatch(allowed -> allowed.equals(ANY_HOST) || host.equals(allowed) || host.endsWith('.' + allowed));
    }

    /** Whether the server's list can have this entry. */
    public static boolean isHostEntry(@Nullable Object entry)
    {
        return entry instanceof String text && (text.trim().equals(ANY_HOST) || HOST.matcher(text.trim().toLowerCase(Locale.ROOT)).matches());
    }
}
