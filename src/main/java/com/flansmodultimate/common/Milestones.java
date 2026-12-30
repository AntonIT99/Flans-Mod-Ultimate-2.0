package com.flansmodultimate.common;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.platform.entity.AdvancementPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;

/** Awards the advancements for what a player does with the mod for the first time. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Milestones
{
    /** The only criterion of each of these advancements, which nothing but this class meets. */
    private static final String CRITERION = "done";
    private static final String ROOT = "root";
    private static final int CHECK_INTERVAL = 20;
    /** How high above the ground an aircraft counts as flying. */
    private static final int FLIGHT_HEIGHT = 10;

    public static void tick(Player player)
    {
        if (!(player instanceof ServerPlayer serverPlayer) || player.tickCount % CHECK_INTERVAL != 0 || player.isSpectator())
            return;
        if (player.isHolding(stack -> stack.getItem() instanceof GunItem))
            award(serverPlayer, "first_gun");
        if (!(player.getVehicle() instanceof Seat seat) || !seat.isDriverSeat() || seat.getDriveable() == null)
            return;
        award(serverPlayer, "first_vehicle");
        if (seat.getDriveable() instanceof Plane plane && isFlying(plane))
            award(serverPlayer, "first_flight");
    }

    private static boolean isFlying(Driveable aircraft)
    {
        return !aircraft.isWreck() && aircraft.getY() - aircraft.level().getHeight(Heightmap.Types.MOTION_BLOCKING, aircraft.getBlockX(), aircraft.getBlockZ()) >= FLIGHT_HEIGHT;
    }

    private static void award(ServerPlayer player, String name)
    {
        AdvancementPlatform.award(player, id(ROOT), CRITERION);
        AdvancementPlatform.award(player, id(name), CRITERION);
    }

    private static ResourceLocation id(String name)
    {
        return ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, name);
    }
}
