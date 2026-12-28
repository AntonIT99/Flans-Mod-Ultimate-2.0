package com.flansmodultimate.common.integration;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.DriveableKind;
import com.flansmodultimate.api.driveables.FlansDriveables;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.common.types.DriveableType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import dev.testbridge.api.BridgeTool;
import dev.testbridge.api.StateBuilder;
import dev.testbridge.api.TestBridge;
import dev.testbridge.api.ToolRequest;

/**
 * Offers this mod's content to an agent that plays through the Test Bridge or PromptBridge, on a client and on a
 * dedicated server: a tool that finds content, and the driveables for its squads and scenes.
 *
 * <p>
 * With {@link AgentVehicles} and {@link com.flansmodultimate.client.integration.TestBridgeHooks} one of the only classes
 * that mention {@code dev.testbridge}, so it is entered behind a mod list check only; see {@code docs/test-bridge.md}.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AgentHooks
{
    private static final String OTHER = "other";
    private static final int DEFAULT_LIMIT = 40;
    private static final int MAX_LIMIT = 200;

    public static void register()
    {
        AgentVehicles vehicles = new AgentVehicles();
        TestBridge.registerVehicles(FlansMod.MOD_ID, vehicles);
        // Nobody brings them more, and what a tank spawns with is gone in a minute, long before a battle is decided.
        FlansDriveables.addSparedAmmunitionRule(vehicles::commands);
        TestBridge.registerTool(BridgeTool.onServer(FlansMod.MOD_ID + "_find_content", """
            Finds what the installed Flan's Mod content packs bring, by name and kind. A vehicle or mecha found here goes into \
            squad members as their "vehicle", with "crew" for its guns, and any driveable into a scene as an actor's "entity". \
            Planes and helicopters fly only in scenes: a squad's crew does not take off with one. Everything else is an item.""")
            .readOnly()
            .choice("kind", "Default: all.", "vehicle", "plane", "mecha", OTHER)
            .text("text", "Part of the id, the name or the content pack, such as \"tiger\".")
            .integer("limit", "Default: " + DEFAULT_LIMIT + ".", 1, MAX_LIMIT)
            .run(AgentHooks::findContent));
    }

    private static void findContent(ToolRequest request, StateBuilder result)
    {
        String kind = request.string("kind", "");
        String text = request.string("text", "").strip();
        List<IContentType> found = FlansModApi.getTypes().stream().filter(type -> kind.isEmpty() || kind.equals(kind(type))).filter(type -> matches(type, text))
            .sorted(Comparator.comparing(IContentType::getShortName)).toList();
        result.put("found", found.size());
        result.array("content", list -> found.stream().limit(request.integer("limit", DEFAULT_LIMIT)).forEach(type -> list.object(entry -> describe(type, entry))));
    }

    private static boolean matches(IContentType type, String text)
    {
        return StringUtils.containsIgnoreCase(type.getShortName(), text) || StringUtils.containsIgnoreCase(type.getName(), text)
            || StringUtils.containsIgnoreCase(type.getContentPack().getName(), text);
    }

    private static void describe(IContentType type, StateBuilder entry)
    {
        entry.put("id", AgentVehicles.PREFIX + type.getShortName()).put("name", type.getName()).put("pack", type.getContentPack().getName()).put("kind", kind(type));
        if (!(type instanceof DriveableType driveable))
        {
            entry.put("item", type.getItem() != null);
            return;
        }
        entry.put("seats", AgentVehicles.authoredSeats(driveable)).put("size", Math.round(AgentVehicles.size(driveable) * 10D) / 10D);
        if (driveable.isShip())
            entry.put("ship", true);
        if (driveable.isHelicopter())
            entry.put("helicopter", true);
        if (driveable.getDriveableKind() == DriveableKind.PLANE)
            entry.put("fliesOnlyInScenes", true);
    }

    private static String kind(IContentType type)
    {
        return type instanceof IDriveableType driveable ? driveable.getDriveableKind().name().toLowerCase(Locale.ROOT) : OTHER;
    }
}
