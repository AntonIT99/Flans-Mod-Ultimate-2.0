package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.item.JetpackAttachment;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.JetpackType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.PacketJetpackState;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Flying with an armour piece that carries a jetpack. The wearer's client moves them, as it does for walking and jumping, and
 * asks the server to thrust; the server decides, burns the fuel and tells everyone who sees them.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JetpackSupport
{
    /** Ticks between updates of the fuel to the wearer, whose client counts along in between. */
    private static final int FUEL_SYNC_INTERVAL = 20;

    /** @return the jetpack the entity wears in any armour slot, or null; a worn-out piece does not fly */
    @Nullable
    public static JetpackType getWorn(LivingEntity entity)
    {
        for (ItemStack armor : entity.getArmorSlots())
        {
            JetpackType jetpack = armor.getItem() instanceof CustomArmorItem armorItem && !armorItem.isDepleted(armor) ? JetpackAttachment.getJetpack(armor) : null;
            if (jetpack != null)
                return jetpack;
        }
        return null;
    }

    /** Whether the player's situation lets a jetpack lift them, whatever is in its tank. Either side. */
    public static boolean canThrust(Player player)
    {
        return !ProneSupport.isKeptUp(player) && !player.onClimbable() && !PlayerData.getInstance(player).isProne();
    }

    public static boolean hasEndlessFuel(Player player)
    {
        return player.getAbilities().instabuild;
    }

    /** Whether the tank fills: at rest on the ground, or carried by a vehicle or mount. */
    public static boolean isResting(Player player)
    {
        return player.onGround() || player.isPassenger();
    }

    /** Server side: whether the player is held up by their jetpack, so they are not floating by cheating. */
    public static boolean isThrusting(ServerPlayer player)
    {
        return PlayerData.getInstance(player).getJetpack().isThrusting();
    }

    /** Server side: the wearer's client starts or stops thrusting. */
    public static void request(ServerPlayer player, boolean thrust)
    {
        boolean granted = thrust && mayThrust(player, getWorn(player));
        setThrusting(player, granted, thrust && !granted);
    }

    private static boolean mayThrust(ServerPlayer player, @Nullable JetpackType jetpack)
    {
        return jetpack != null && canThrust(player) && (hasEndlessFuel(player) || PlayerData.getInstance(player).getJetpack().getFuel() > 0F) && !TeamsManager.getInstance().isFlagFlightRestricted(player);
    }

    private static void setThrusting(ServerPlayer player, boolean thrusting, boolean shutOff)
    {
        JetpackState state = PlayerData.getInstance(player).getJetpack();
        boolean changed = state.isThrusting() != thrusting;
        state.setThrusting(thrusting);
        PacketJetpackState packet = new PacketJetpackState(player.getUUID(), thrusting, shutOff, state.getFuel());
        // A refused request changes nothing for the others, but the wearer's client has to hear of it.
        if (changed)
            PacketHandler.sendToTracking(packet, player);
        else
            PacketHandler.sendTo(packet, player);
    }

    /** Each player tick on the server; the wearer's client ticks its own copy with their movement. */
    public static void tick(Player player)
    {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        JetpackState state = PlayerData.getInstance(player).getJetpack();
        JetpackType jetpack = getWorn(player);
        if (state.isThrusting() && !mayThrust(serverPlayer, jetpack))
            setThrusting(serverPlayer, false, true);
        player.fallDistance = state.brakedFall(player.fallDistance, player.getY());
        if (jetpack == null)
            return;
        float before = state.getFuel();
        state.tickFuel(jetpack, isResting(player), hasEndlessFuel(player));
        if (state.getFuel() != before && (player.tickCount % FUEL_SYNC_INTERVAL == 0 || state.getFuel() >= 1F))
            sendState(serverPlayer, serverPlayer);
    }

    /** Server side: tells a player who just started seeing another one, or the wearer, how the jetpack stands. */
    public static void sendState(ServerPlayer player, ServerPlayer receiver)
    {
        JetpackState state = PlayerData.getInstance(player).getJetpack();
        PacketHandler.sendTo(new PacketJetpackState(player.getUUID(), state.isThrusting(), false, state.getFuel()), receiver);
    }

    /** Server side: shuts the jetpack off for a player who respawned or changed dimension, with a full tank for a new life. */
    public static void reset(ServerPlayer player, boolean refill)
    {
        forget(player);
        if (refill)
            PlayerData.getInstance(player).getJetpack().setFuel(1F);
        PacketHandler.sendTo(new PacketJetpackState(player.getUUID(), false, true, PlayerData.getInstance(player).getJetpack().getFuel()), player);
    }

    /** Server side: shuts the jetpack off for a player who left. */
    public static void forget(Player player)
    {
        JetpackState state = PlayerData.getInstance(player).getJetpack();
        state.setThrusting(false);
        state.forgetHeight();
    }
}
