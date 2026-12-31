package com.flansmodultimate.common.factions;

import com.flansmodultimate.api.factions.FactionStanding;
import com.flansmodultimate.api.factions.IFactionsListener;
import com.flansmodultimate.api.factions.IFlansFaction;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.stream.Collectors;

/** Swearing allegiance to factions and leaving them. Server thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FactionAllegiance
{
    static final long TICKS_PER_MINUTE = 1200;
    private static final String TEXT = "commands.flansmodultimate.allegiance.";

    public static Set<ResourceLocation> of(MinecraftServer server, UUID player)
    {
        return FactionSavedData.get(server).of(player).stream().filter(Factions::isKnown).collect(Collectors.toUnmodifiableSet());
    }

    public static int count(MinecraftServer server, ResourceLocation faction)
    {
        return FactionSavedData.get(server).count(faction);
    }

    public static OptionalLong ticksSinceLeft(MinecraftServer server, UUID player, ResourceLocation faction)
    {
        return FactionSavedData.get(server).ticksSinceLeft(player, faction, now(server));
    }

    public static FactionStanding standing(MinecraftServer server, UUID player, ResourceLocation faction)
    {
        return Factions.find(faction).map(known -> FactionRules.standing(known, of(server, player))).orElse(FactionStanding.NEUTRAL);
    }

    /** @return why it cannot be done, or empty when the player belongs to the faction now */
    public static Optional<Component> join(ServerPlayer player, ResourceLocation id)
    {
        IFlansFaction faction = Factions.known(id);
        Optional<Component> refusal = refusal(player, faction);
        if (refusal.isEmpty())
            FactionSavedData.get(player.server).set(player.getUUID(), id, true);
        return refusal;
    }

    private static Optional<Component> refusal(ServerPlayer player, IFlansFaction faction)
    {
        Set<ResourceLocation> own = of(player.server, player.getUUID());
        if (own.contains(faction.getId()))
            return Optional.of(text("already", faction.getNameComponent()));
        List<ResourceLocation> enemies = FactionRules.enemiesOf(faction, own);
        if (!enemies.isEmpty())
            return Optional.of(text("refused.enemy", faction.getNameComponent(), names(enemies)));
        long minutes = FactionRules.minutesLeft(faction.getRejoinMinutes(), ticksSinceLeft(player.server, player.getUUID(), faction.getId()));
        if (minutes > 0)
            return Optional.of(text("refused.cooldown", faction.getNameComponent(), minutes));
        for (IFactionsListener listener : Factions.listeners())
        {
            Optional<Component> refusal = ask(listener, player, faction);
            if (refusal.isPresent())
                return refusal;
        }
        return Optional.empty();
    }

    private static Optional<Component> ask(IFactionsListener listener, ServerPlayer player, IFlansFaction faction)
    {
        try
        {
            return listener.refuse(player, faction);
        }
        catch (RuntimeException exception)
        {
            FlansLog.log.error("A listener for factions failed", exception);
            return Optional.empty();
        }
    }

    /** @return whether the player belonged to it */
    public static boolean leave(ServerPlayer player, ResourceLocation id)
    {
        if (!expel(player.server, player.getUUID(), id))
            return false;
        Factions.find(id).ifPresent(faction -> Factions.tell(listener -> listener.left(player, faction)));
        return true;
    }

    /** @return whether the player belonged to it */
    public static boolean expel(MinecraftServer server, UUID player, ResourceLocation id)
    {
        FactionSavedData data = FactionSavedData.get(server);
        if (!data.set(player, id, false))
            return false;
        data.markLeft(player, id, now(server));
        return true;
    }

    public static void set(MinecraftServer server, UUID player, ResourceLocation id, boolean member)
    {
        if (member)
            Factions.known(id);
        FactionSavedData.get(server).set(player, id, member);
    }

    // --- Players between two fronts ---

    /** Tells a player who arrives which of their factions are at war with each other. */
    public static void warn(ServerPlayer player)
    {
        warnOfNewWars(player, Map.of());
    }

    /** Tells the players online which of their factions have gone to war with each other since then. */
    static void warnOfNewWars(MinecraftServer server, Map<ResourceLocation, IFlansFaction> before)
    {
        server.getPlayerList().getPlayers().forEach(player -> warnOfNewWars(player, before));
    }

    private static void warnOfNewWars(ServerPlayer player, Map<ResourceLocation, IFlansFaction> before)
    {
        Set<ResourceLocation> own = of(player.server, player.getUUID());
        for (ResourceLocation id : new TreeSet<>(own))
        {
            IFlansFaction faction = Factions.known(id);
            for (ResourceLocation enemy : FactionRules.enemiesOf(faction, own))
            {
                boolean known = before.containsKey(id) && before.get(id).getEnemies().contains(enemy);
                if (id.compareTo(enemy) < 0 && !known)
                    player.sendSystemMessage(text("divided", faction.getNameComponent(), Factions.known(enemy).getNameComponent()).withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    // --- Texts ---

    /** The names of known factions, or a dash for none. */
    public static Component names(Collection<ResourceLocation> ids)
    {
        MutableComponent text = Component.empty();
        for (ResourceLocation id : new TreeSet<>(ids))
            Factions.find(id).ifPresent(faction -> text.append(text.getSiblings().isEmpty() ? "" : ", ").append(faction.getNameComponent()));
        return text.getSiblings().isEmpty() ? Component.literal("-") : text;
    }

    public static MutableComponent text(String key, Object... args)
    {
        return Component.translatable(TEXT + key, args);
    }

    private static long now(MinecraftServer server)
    {
        return server.overworld().getGameTime();
    }
}
