package com.wolffsmod.npcs.platform;

import com.wolffsmod.npcs.NpcDistanceCommands;
import com.wolffsmod.npcs.NpcFactionCommands;
import com.wolffsmod.npcs.NpcsMod;
import com.wolffsmod.npcs.combat.NpcSkill;
import com.wolffsmod.npcs.crew.NpcCrew;
import com.wolffsmod.npcs.diag.NpcBenchmarkCommands;
import com.wolffsmod.npcs.diag.NpcBudgets;
import com.wolffsmod.npcs.diag.NpcServerSettings;
import com.wolffsmod.npcs.diag.NpcWatch;
import com.wolffsmod.npcs.diag.ServerBenchmark;
import com.wolffsmod.npcs.names.SoldierNameAssociations;
import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.network.ServerControlPacket;
import com.wolffsmod.npcs.presets.CloneEditor;
import com.wolffsmod.npcs.services.NpcServices;
import com.wolffsmod.npcs.sim.NpcActivity;
import com.wolffsmod.npcs.sim.NpcCombatants;
import com.wolffsmod.npcs.sim.NpcInactiveReturn;
import com.wolffsmod.npcs.sim.NpcPathWorkers;
import com.wolffsmod.npcs.sim.NpcServerRules;
import com.wolffsmod.npcs.sim.NpcTargetRules;
import com.wolffsmod.npcs.sim.SpawnerProtection;
import com.wolffsmod.npcs.tactics.NpcTacticCommands;
import com.wolffsmod.npcs.teams.AllyNameTags;
import com.wolffsmod.npcs.teams.BotCommands;
import com.wolffsmod.npcs.teams.FactionCommands;
import com.wolffsmod.npcs.teams.FactionMembers;
import com.wolffsmod.npcs.teams.FriendlyFireCommands;
import com.wolffsmod.npcs.teams.NpcDuties;
import com.wolffsmod.npcs.teams.NpcSuppression;
import com.wolffsmod.npcs.teams.SkirmishCommands;
import com.wolffsmod.npcs.teams.TeamsBots;
import com.wolffsmod.npcs.teams.WarCommands;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Version boundary for the module's game events: hands Forge's events to loader-neutral handlers. Forge 1.20.1 posts one
 * tick event with a phase, where NeoForge posts the start and end of a tick as separate events.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@Mod.EventBusSubscriber(modid = NpcsMod.MOD_ID)
public final class NpcsGameEvents
{
    @SubscribeEvent
    public static void spawnerDespawn(MobSpawnEvent.AllowDespawn event)
    {
        if (event.getResult() == Event.Result.DEFAULT && SpawnerProtection.active(event.getEntity()))
            event.setResult(Event.Result.DENY);
    }

    @SubscribeEvent
    @SuppressWarnings({"unused", "java:S1172"}) // Forge invokes this subscriber; startup needs no event data.
    public static void serverStarting(ServerStartingEvent event)
    {
        SoldierNameAssociations.load();
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
            NpcNetwork.startTracking(event.getTarget(), player);
    }

    /** Players draw NPC name tags at the server's range, so each one gets the server settings on joining. */
    @SubscribeEvent
    public static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            NpcNetwork.sendTo(player, ServerControlPacket.values(NpcServerSettings.get(player.server)));
            FactionMembers.warnOfWars(player);
        }
    }

    /** Fired before the player is saved, so a vehicle NPC they ride stays in the world. */
    @SubscribeEvent
    public static void playerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            CloneEditor.finish(player);
            NpcCrew.loggingOut(player);
        }
    }

    @SubscribeEvent
    public static void levelTick(TickEvent.LevelTickEvent event)
    {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level)
        {
            NpcActivity.levelTick(level);
            NpcInactiveReturn.levelTick(level);
        }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event)
    {
        if (event.phase == TickEvent.Phase.START)
        {
            ServerBenchmark.serverTickStart();
            return;
        }
        ServerBenchmark.serverTickEnd(event.getServer());
        NpcServerSettings.serverTick(event.getServer());
        NpcWatch.serverTick(event.getServer().getTickCount());
        TeamsBots.serverTick(event.getServer());
        NpcSuppression.serverTick(event.getServer());
        NpcDuties.serverTick(event.getServer());
        AllyNameTags.serverTick(event.getServer());
        CloneEditor.serverTick(event.getServer());
        NpcServices.serverTick(event.getServer());
    }

    /** Covers every way a creature gets a target, Custom NPCs' own, other mods' and scripts' included; it keeps the one it had. */
    @SubscribeEvent
    public static void changeTarget(LivingChangeTargetEvent event)
    {
        LivingEntity target = event.getNewTarget();
        if (target != null && !event.getEntity().level().isClientSide && !NpcTargetRules.mayTarget(event.getEntity(), target))
            event.setCanceled(true);
    }

    /** Runs first, so that a player Cinematic mode keeps alive counts as no death to anyone. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void cinematicDeath(LivingDeathEvent event)
    {
        if (!event.getEntity().level().isClientSide && NpcServerRules.survivesCinematic(event.getEntity(), event.getSource()))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void livingDeath(LivingDeathEvent event)
    {
        TeamsBots.entityDied(event.getEntity(), event.getSource());
        NpcServices.entityDied(event.getEntity());
    }

    /**
     * Fired after armour and absorption, just before the health is taken, so a non-lethal NPC and Cinematic mode know how much
     * the player has left.
     */
    @SubscribeEvent
    public static void livingDamage(LivingDamageEvent event)
    {
        if (event.getEntity().level().isClientSide)
            return;
        float amount = NpcSkill.damageTo(event.getEntity(), event.getSource(), event.getAmount());
        event.setAmount(NpcServerRules.cinematicDamage(event.getEntity(), event.getSource(), amount));
    }

    @SubscribeEvent
    public static void livingDrops(LivingDropsEvent event)
    {
        TeamsBots.entityDrops(event.getEntity(), event.getDrops());
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event)
    {
        ServerBenchmark.serverStopping(event.getServer());
        CloneEditor.serverStopping(event.getServer());
        TeamsBots.serverStopping(event.getServer());
        NpcServices.serverStopping();
        NpcActivity.clear();
        NpcCombatants.clear();
        NpcBudgets.clear();
        NpcPathWorkers.clear();
        NpcWatch.clear();
        NpcSkill.forget();
        AllyNameTags.serverStopping();
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event)
    {
        NpcDistanceCommands.register(event.getDispatcher());
        NpcFactionCommands.register(event.getDispatcher());
        NpcBenchmarkCommands.register(event.getDispatcher());
        BotCommands.register(event.getDispatcher());
        FactionCommands.register(event.getDispatcher());
        SkirmishCommands.register(event.getDispatcher());
        WarCommands.register(event.getDispatcher());
        FriendlyFireCommands.register(event.getDispatcher());
        NpcTacticCommands.register(event.getDispatcher());
    }
}
