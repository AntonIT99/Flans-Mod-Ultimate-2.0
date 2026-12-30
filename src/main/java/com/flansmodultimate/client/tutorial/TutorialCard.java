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

    static TutorialCard create(TutorialHint hint, TutorialSituation situation, LocalPlayer player)
    {
        List<Component> lines = new ArrayList<>();
        switch (hint)
        {
            case VEHICLE_HELD -> addHeldVehicle(lines, situation);
            case VEHICLE_PLACED -> {
                lines.add(text("vehicle_placed.enter", useKey()));
                lines.add(text("vehicle_placed.load", inventoryKey()));
            }
            case GROUND_VEHICLE_ENTERED, SHIP_ENTERED, PLANE_ENTERED, HELICOPTER_ENTERED, MECHA_ENTERED -> addDriving(lines, hint, situation.getDriven());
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
                if (player.getAbilities().instabuild)
                    lines.add(text("no_ammo.creative"));
                else
                    lines.add(text("no_ammo.survival", Component.translatable("block.flansmod.ammobench").withStyle(ChatFormatting.WHITE)));
            }
            case VEHICLE_STUCK -> lines.add(situation.isTankEmpty(player) ? text("vehicle_stuck.fuel", inventoryKey()) : text("vehicle_stuck.engine", modKey("driveable.engine")));
            case VEHICLE_DAMAGED -> addRepair(lines, situation.getDriven());
        }
        addCommands(lines, hint, situation, player);
        return new TutorialCard(Component.translatable(KEY_PREFIX + hint.id() + ".title"), List.copyOf(lines));
    }

    /** What to do next to set up an arena. */
    static TutorialCard create(ArenaGuide.Guide guide, LocalPlayer player)
    {
        ArenaGuide.Step step = Objects.requireNonNull(guide.step());
        List<Component> lines = new ArrayList<>();
        ItemOpStick.Mode mode = step.stickMode();
        Component modeName = mode == null ? Component.empty() : mode.getDisplayName().copy().withStyle(ChatFormatting.WHITE);
        lines.add(text(ARENA_PREFIX + step.id(), modKey("command_centre"), useKey(), modeName));
        if (guide.open() > 0)
            lines.add(text(ARENA_PREFIX + "open", guide.open()));
        if (mode != null && isInOtherMode(player, mode))
            lines.add(text(ARENA_PREFIX + "change_mode", sneakKey(), useKey(), modeName).withStyle(ChatFormatting.GRAY));
        return new TutorialCard(text(ARENA_PREFIX + "title", step.ordinal() + 1, ArenaGuide.Step.values().length), List.copyOf(lines));
    }

    private static boolean isInOtherMode(LocalPlayer player, ItemOpStick.Mode mode)
    {
        ItemStack stick = player.getMainHandItem().getItem() instanceof ItemOpStick ? player.getMainHandItem() : player.getOffhandItem();
        return stick.getItem() instanceof ItemOpStick && ItemOpStick.getMode(stick) != mode;
    }

    private static void addHeldVehicle(List<Component> lines, TutorialSituation situation)
    {
        boolean land = true;
        boolean water = false;
        if (situation.getHeldType() instanceof DriveableType type)
        {
            land = type.isPlaceableOnLand();
            water = type.isPlaceableOnWater();
        }
        String place = water ? "water" : "land";
        lines.add(text("vehicle_held." + (land && water ? "both" : place), useKey()));
        lines.add(text("vehicle_held.room"));
    }

    private static void addDriving(List<Component> lines, TutorialHint hint, Driveable driveable)
    {
        boolean aircraft = driveable instanceof Plane;
        switch (hint)
        {
            case SHIP_ENTERED -> {
                lines.add(aircraft
                    ? text("ship_entered.drive", modKey("plane.throttle_up"), modKey("plane.throttle_down"), modKey("plane.yaw_left"), modKey("plane.yaw_right"))
                    : vehicleText("ship_entered.drive"));
                if (driveable != null && driveable.getConfigType() instanceof VehicleType type && type.isCanDive())
                    lines.add(text("ship_entered.dive", modKey("vehicle.dive"), modKey("vehicle.surface")));
            }
            case PLANE_ENTERED, HELICOPTER_ENTERED -> {
                lines.add(text(hint.id() + ".throttle", modKey("plane.throttle_up"), modKey("plane.throttle_down")));
                lines.add(text("aircraft.steer", modKey("plane.pitch_down"), modKey("plane.pitch_up"), modKey("plane.roll_left"), modKey("plane.roll_right"), modKey("plane.control_mode")));
            }
            case MECHA_ENTERED -> lines.add(vehicleText("mecha_entered.walk"));
            default -> lines.add(vehicleText("ground_vehicle_entered.drive"));
        }
        if (driveable != null && driveable.getConfigType() != null && !(driveable.getConfigType().shootPoints(false).isEmpty() && driveable.getConfigType().shootPoints(true).isEmpty()))
            lines.add(text("driving.fire", modKey("driveable.primary"), modKey("driveable.secondary")));
        lines.add(text("driving.inventory", inventoryKey(), sneakKey()));
    }

    private static void addRepair(List<Component> lines, Driveable driveable)
    {
        if ((driveable instanceof Vehicle || driveable instanceof Plane) && driveable.getConfigType() != null && driveable.getConfigType().isCanRepair())
            lines.add(text("vehicle_damaged.key", modKey("driveable.repair")));
        lines.add(text("vehicle_damaged.inventory", inventoryKey()));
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
    private static void addCommands(List<Component> lines, TutorialHint hint, TutorialSituation situation, LocalPlayer player)
    {
        List<String> commands = switch (hint)
        {
            case VEHICLE_HELD -> List.of("rearm", "craftingparts");
            case GUN_HELD, DEPLOYABLE_GUN_HELD -> List.of("defaultammo", "craftingparts");
            case NO_AMMO -> List.of("defaultammo");
            case GROUND_VEHICLE_ENTERED, SHIP_ENTERED, PLANE_ENTERED, HELICOPTER_ENTERED, MECHA_ENTERED, DEPLOYED_GUN -> List.of("rearm");
            case VEHICLE_STUCK -> situation.isTankEmpty(player) ? List.of("refuel") : List.of();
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
