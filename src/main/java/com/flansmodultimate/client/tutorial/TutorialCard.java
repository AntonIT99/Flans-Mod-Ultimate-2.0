package com.flansmodultimate.client.tutorial;

import com.flansmodultimate.client.input.EnumMouseButton;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.item.AAGunItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.ItemOpStick;
import com.flansmodultimate.common.teams.centre.ArenaGuide;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.util.ModUtils;
import com.mojang.blaze3d.platform.InputConstants;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** The text of a hint. Keys are named by their binding, so the card shows whatever the player has bound. */
record TutorialCard(Component title, List<Component> lines)
{
    private static final String KEY_PREFIX = "gui.flansmodultimate.tutorial.";
    private static final String ARENA_PREFIX = "arena.";
    private static final int MAX_AMMO_NAMES = 3;

    static TutorialCard create(TutorialHint hint, TutorialSituation situation, @Nullable LocalPlayer player)
    {
        List<Component> lines = new ArrayList<>();
        switch (hint)
        {
            case VEHICLE_HELD -> addHeldVehicle(lines, situation);
            case VEHICLE_PLACED -> {
                lines.add(text("vehicle_placed.enter", useKey()));
                lines.add(text("vehicle_placed.load", inventoryKey()));
            }
            case GROUND_VEHICLE_ENTERED, SHIP_ENTERED, PLANE_ENTERED, HELICOPTER_ENTERED, MECHA_ENTERED -> addDriving(lines, hint, situation);
            case GUN_HELD -> {
                lines.add(text("gun_held.use", mouse(ModClientConfig.get().shootButton), mouse(ModClientConfig.get().aimButton), modKey("reload")));
                addAmmo(lines, situation.getHeldStack());
            }
            case DEPLOYABLE_GUN_HELD -> {
                lines.add(text("deployable_gun_held.place", useKey()));
                addAmmo(lines, situation.getHeldStack());
            }
            case DEPLOYED_GUN -> {
                lines.add(text("deployed_gun.man", useKey(), sneakKey()));
                lines.add(text("deployed_gun.load"));
            }
            case NO_AMMO -> {
                addAmmo(lines, situation.getHeldStack());
                if (player != null && player.getAbilities().instabuild && !situation.isGeneral())
                    lines.add(text("no_ammo.creative"));
                else
                    lines.add(text("no_ammo.survival", block("ammobench")));
            }
            case VEHICLE_STUCK -> addStuck(lines, situation, player);
            case VEHICLE_DAMAGED -> addRepair(lines, situation);
            case INCOMING_MISSILE -> addMissile(lines, situation);
            case LOCK_ON -> lines.add(text("lock_on.fire"));
            case ATTACHMENT_HELD -> lines.add(text("attachment_held.table", block("gunworkbench")));
            case GUN_MODIFICATION -> lines.add(text("gun_modification.slots"));
            case AMMO_BENCH -> {
                lines.add(text("ammo_bench.cartridges"));
                lines.add(text("ammo_bench.slot"));
            }
            case TEAMS_JOIN -> lines.add(text("teams_join.menu", modKey("teams_menu")));
            case CAPTURE_POINT -> lines.add(text("capture_point.stay"));
            case ROUND_RESPAWN -> {
                lines.add(text("round_respawn.map"));
                lines.add(text("round_respawn.class", modKey("teams_menu")));
            }
            case ROUND_DEATHMATCH, ROUND_TEAM_DEATHMATCH, ROUND_FLAG, ROUND_DOMINATION, ROUND_CONQUEST, ROUND_ASSAULT, ROUND_ZOMBIES -> {
                lines.add(text(hint.id() + ".goal", useKey()));
                if (!situation.isGeneral())
                    lines.add(text("round_menu", modKey("teams_menu")));
            }
        }
        addCommands(lines, hint, situation, player);
        return new TutorialCard(Component.translatable(KEY_PREFIX + hint.id() + ".title"), List.copyOf(lines));
    }

    /** What to do next to set up an arena. */
    static TutorialCard create(ArenaGuide.Guide guide, LocalPlayer player)
    {
        TutorialCard general = create(Objects.requireNonNull(guide.step()));
        List<Component> lines = new ArrayList<>(general.lines());
        ItemOpStick.Mode mode = guide.step().stickMode();
        if (guide.open() > 0)
            lines.add(text(ARENA_PREFIX + "open", guide.open()));
        if (mode != null && isInOtherMode(player, mode))
            lines.add(text(ARENA_PREFIX + "change_mode", sneakKey(), useKey(), modeName(mode)).withStyle(ChatFormatting.GRAY));
        return new TutorialCard(general.title(), List.copyOf(lines));
    }

    /** A step of setting up an arena, whatever has been done of it already. */
    static TutorialCard create(ArenaGuide.Step step)
    {
        ItemOpStick.Mode mode = step.stickMode();
        Component line = text(ARENA_PREFIX + step.id(), modKey("command_centre"), useKey(), mode == null ? Component.empty() : modeName(mode));
        return new TutorialCard(text(ARENA_PREFIX + "title", step.ordinal() + 1, ArenaGuide.Step.values().length), List.of(line));
    }

    private static Component modeName(ItemOpStick.Mode mode)
    {
        return mode.getDisplayName().copy().withStyle(ChatFormatting.WHITE);
    }

    /** The same card with a line on where to read it again. */
    TutorialCard withHandbook()
    {
        List<Component> extended = new ArrayList<>(lines);
        extended.add(text("handbook", modKey("handbook")).withStyle(ChatFormatting.GRAY));
        return new TutorialCard(title, List.copyOf(extended));
    }

    private static boolean isInOtherMode(LocalPlayer player, ItemOpStick.Mode mode)
    {
        ItemStack stick = player.getMainHandItem().getItem() instanceof ItemOpStick ? player.getMainHandItem() : player.getOffhandItem();
        return stick.getItem() instanceof ItemOpStick && ItemOpStick.getMode(stick) != mode;
    }

    private static void addHeldVehicle(List<Component> lines, TutorialSituation situation)
    {
        boolean land = true;
        boolean water = situation.isGeneral();
        if (situation.getHeldType() instanceof DriveableType type)
        {
            land = type.isPlaceableOnLand();
            water = type.isPlaceableOnWater();
        }
        String place = water ? "water" : "land";
        lines.add(text("vehicle_held." + (land && water ? "both" : place), useKey()));
        lines.add(text("vehicle_held.room"));
    }

    private static void addDriving(List<Component> lines, TutorialHint hint, TutorialSituation situation)
    {
        Driveable driveable = situation.getDriven();
        boolean aircraft = driveable instanceof Plane;
        switch (hint)
        {
            case SHIP_ENTERED -> {
                lines.add(aircraft
                    ? text("ship_entered.drive", modKey("plane.throttle_up"), modKey("plane.throttle_down"), modKey("plane.yaw_left"), modKey("plane.yaw_right"))
                    : vehicleText("ship_entered.drive"));
                if (situation.isGeneral() || driveable != null && driveable.getConfigType() instanceof VehicleType type && type.isCanDive())
                    lines.add(text("ship_entered.dive", modKey("vehicle.dive"), modKey("vehicle.surface")));
            }
            case PLANE_ENTERED, HELICOPTER_ENTERED -> {
                lines.add(text(hint.id() + ".throttle", modKey("plane.throttle_up"), modKey("plane.throttle_down")));
                lines.add(text("aircraft.steer", modKey("plane.pitch_down"), modKey("plane.pitch_up"), modKey("plane.roll_left"), modKey("plane.roll_right"), modKey("plane.control_mode")));
            }
            case MECHA_ENTERED -> lines.add(vehicleText("mecha_entered.walk"));
            default -> lines.add(vehicleText("ground_vehicle_entered.drive"));
        }
        if (situation.isGeneral() || driveable != null && driveable.getConfigType() != null && !(driveable.getConfigType().shootPoints(false).isEmpty() && driveable.getConfigType().shootPoints(true).isEmpty()))
            lines.add(text("driving.fire", modKey("driveable.primary"), modKey("driveable.secondary")));
        lines.add(text("driving.inventory", inventoryKey(), sneakKey()));
    }

    private static void addRepair(List<Component> lines, TutorialSituation situation)
    {
        Driveable driveable = situation.getDriven();
        if (situation.isGeneral() || (driveable instanceof Vehicle || driveable instanceof Plane) && driveable.getConfigType() != null && driveable.getConfigType().isCanRepair())
            lines.add(text("vehicle_damaged.key", modKey("driveable.repair")));
        lines.add(text("vehicle_damaged.inventory", inventoryKey()));
    }

    private static void addStuck(List<Component> lines, TutorialSituation situation, @Nullable LocalPlayer player)
    {
        boolean empty = player != null && situation.isTankEmpty(player);
        if (!empty)
            lines.add(text("vehicle_stuck.engine", modKey("driveable.engine")));
        if (empty || situation.isGeneral())
            lines.add(text("vehicle_stuck.fuel", inventoryKey()));
    }

    private static void addMissile(List<Component> lines, TutorialSituation situation)
    {
        Driveable driveable = situation.getDriven();
        if (situation.isGeneral() || driveable != null && driveable.getConfigType() != null && driveable.getConfigType().isHasFlare())
            lines.add(text("incoming_missile.flares", modKey("driveable.flare")));
        lines.add(text("incoming_missile.evade"));
    }

    private static void addAmmo(List<Component> lines, ItemStack stack)
    {
        List<ShootableType> ammo = List.of();
        if (stack.getItem() instanceof GunItem item)
            ammo = item.getConfigType().getAmmoTypes(stack);
        else if (stack.getItem() instanceof AAGunItem item)
            ammo = item.getConfigType().getAmmoTypes();
        if (ammo.isEmpty())
            return;

        MutableComponent names = Component.empty().withStyle(ChatFormatting.WHITE);
        for (int i = 0; i < Math.min(ammo.size(), MAX_AMMO_NAMES); i++)
        {
            if (i > 0)
                names.append(", ");
            names.append(ModUtils.getDisplayName(ammo.get(i)));
        }
        if (ammo.size() > MAX_AMMO_NAMES)
            names.append(", …");
        lines.add(text("ammo", names));
    }

    /** Names the commands that help here, if the player may use them. */
    private static void addCommands(List<Component> lines, TutorialHint hint, TutorialSituation situation, @Nullable LocalPlayer player)
    {
        if (player == null)
            return;
        List<String> commands = switch (hint)
        {
            case VEHICLE_HELD -> List.of("rearm", "craftingparts");
            case GUN_HELD, DEPLOYABLE_GUN_HELD -> List.of("defaultammo", "craftingparts");
            case NO_AMMO -> List.of("defaultammo");
            case GROUND_VEHICLE_ENTERED, SHIP_ENTERED, PLANE_ENTERED, HELICOPTER_ENTERED, MECHA_ENTERED, DEPLOYED_GUN -> List.of("rearm");
            case VEHICLE_STUCK -> situation.isGeneral() || situation.isTankEmpty(player) ? List.of("refuel") : List.of();
            case VEHICLE_DAMAGED -> List.of("repair");
            default -> List.of();
        };
        // A server tells each player only the commands they may use, whatever decides on their permissions.
        commands.stream().filter(command -> player.connection.getCommands().getRoot().getChild(command) != null)
            .forEach(command -> lines.add(text("command." + command, Component.literal("/" + command).withStyle(ChatFormatting.GREEN)).withStyle(ChatFormatting.GRAY)));
    }

    private static MutableComponent text(String key, Object... values)
    {
        return Component.translatable(KEY_PREFIX + key, values);
    }

    /** A text about the keys that move a vehicle. The last one, the brake, is not mentioned in all of them. */
    private static MutableComponent vehicleText(String key)
    {
        return text(key, modKey("vehicle.forward"), modKey("vehicle.backward"), modKey("vehicle.left"), modKey("vehicle.right"), modKey("vehicle.brake"));
    }

    private static Component block(String name)
    {
        return Component.translatable("block.flansmod." + name).withStyle(ChatFormatting.WHITE);
    }

    private static Component useKey()
    {
        return key("key.use");
    }

    private static Component sneakKey()
    {
        return key("key.sneak");
    }

    private static Component inventoryKey()
    {
        return modKey("driveable.inventory");
    }

    private static Component modKey(String name)
    {
        return key("key.flansmodultimate." + name);
    }

    private static Component key(String name)
    {
        return Component.keybind(name).withStyle(ChatFormatting.YELLOW);
    }

    private static Component mouse(EnumMouseButton button)
    {
        return InputConstants.Type.MOUSE.getOrCreate(button.toGlfw()).getDisplayName().copy().withStyle(ChatFormatting.YELLOW);
    }
}
