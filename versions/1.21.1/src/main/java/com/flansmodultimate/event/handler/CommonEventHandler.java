package com.flansmodultimate.event.handler;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.equipment.FlansMelee;
import com.flansmodultimate.api.equipment.IEquipmentPolicy;
import com.flansmodultimate.api.teams.ITeamsRespawnRule;
import com.flansmodultimate.client.render.hud.KillMessageData;
import com.flansmodultimate.common.abilities.AbilityBoosts;
import com.flansmodultimate.common.abilities.AbilityBarrier;
import com.flansmodultimate.common.abilities.AbilitySupport;
import com.flansmodultimate.common.*;
import com.flansmodultimate.common.command.*;
import com.flansmodultimate.common.digitalammo.DigitalAmmoStorageHandler;
import com.flansmodultimate.common.digitalammo.DigitalAmmoSupplyHandler;
import com.flansmodultimate.common.distant.DistantSync;
import com.flansmodultimate.common.distant.LargeHullLoader;
import com.flansmodultimate.common.driveables.collision.DriveableCollisionBypass;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.eras.EraRestrictions;
import com.flansmodultimate.common.explosions.CraterCarver;
import com.flansmodultimate.common.explosions.ExplosionKillAudit;
import com.flansmodultimate.common.factions.FactionAllegiance;
import com.flansmodultimate.common.factions.Factions;
import com.flansmodultimate.common.guns.DeflectorShields;
import com.flansmodultimate.common.guns.GunArmPoses;
import com.flansmodultimate.common.guns.HeldItemPresentation;
import com.flansmodultimate.common.guns.MeleeBlocking;
import com.flansmodultimate.common.guns.MeleeGuard;
import com.flansmodultimate.common.guns.MeleeSparks;
import com.flansmodultimate.common.item.*;
import com.flansmodultimate.common.medicine.Bleeding;
import com.flansmodultimate.common.outside.OutsideViews;
import com.flansmodultimate.common.recipe.CraftingChoices;
import com.flansmodultimate.common.species.SpeciesChanges;
import com.flansmodultimate.common.species.SpeciesChoices;
import com.flansmodultimate.common.species.SpeciesSize;
import com.flansmodultimate.common.species.SpeciesTraits;
import com.flansmodultimate.common.sync.ContentFingerprint;
import com.flansmodultimate.common.world.WorldAdditionChanges;
import com.flansmodultimate.common.teams.ClassHorses;
import com.flansmodultimate.common.teams.TeamsCombatants;
import com.flansmodultimate.common.teams.TeamsDeathDrops;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.teams.TeamsRegeneration;
import com.flansmodultimate.common.teams.TeamsSpawnProtection;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.*;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.config.PacketContentFingerprint;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.network.client.gun.PacketGunShootClient;
import com.flansmodultimate.network.client.teams.PacketKillMessage;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.damage.MutableDamageContext;
import com.flansmodultimate.platform.world.LootTablePlatform;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.eras.EraEntities;
import com.flansmodultimate.common.explosions.FlanExplosion;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;

import java.util.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
@EventBusSubscriber(modid = FlansMod.MOD_ID)
public final class CommonEventHandler
{
    /** How far away explosions of the game show from ships, in blocks. */
    private static final double BLAST_SHOWN = 160D;
    private static final Set<ResourceLocation> FLANS_LOOT_TABLES = Set.of(LootTablePlatform.id(BuiltInLootTables.ABANDONED_MINESHAFT), LootTablePlatform.id(BuiltInLootTables.VILLAGE_WEAPONSMITH),
        LootTablePlatform.id(BuiltInLootTables.END_CITY_TREASURE), LootTablePlatform.id(BuiltInLootTables.NETHER_BRIDGE), LootTablePlatform.id(BuiltInLootTables.DESERT_PYRAMID),
        ResourceLocation.fromNamespaceAndPath("lostcities", "chests/lostcitychest"), ResourceLocation.fromNamespaceAndPath("lostcities", "chests/raildungeonchest"));

    @Getter
    private static long ticker;
    @Getter
    private static final Set<UUID> nightVisionPlayers = new HashSet<>();
    private static final Map<UUID, Integer> regenTimers = new HashMap<>();
    private static boolean contentReferencesValidated;

    /** Rolls content-pack equipment for eligible mob spawns. */
    public static void onMobFinalizeSpawn(Mob mob, MobSpawnType spawnType)
    {
        if (mob instanceof Pillager pillager)
            PillagerGuns.onSpawn(pillager, spawnType, ModCommonConfig.pillagerGunSpawnRate());
        if (!(mob instanceof Zombie) && !(mob instanceof AbstractSkeleton) || spawnType != MobSpawnType.NATURAL && spawnType != MobSpawnType.CHUNK_GENERATION)
            return;

        int spawnRate = ModCommonConfig.get().ambientMobArmorSpawnRate();
        if (spawnRate > 0 && mob.getRandom().nextInt(100) < spawnRate)
            AmbientMobArmor.markPending(mob);
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event)
    {
        if (event.getLevel().isClientSide)
            return;
        if (event.getEntity() instanceof Mob mob)
            AmbientMobArmor.equipIfPending(mob);
        if (event.getEntity() instanceof Pillager pillager)
            PillagerGuns.equipIfPending(pillager);
        EraEntities.checkJoined(event.getEntity());
    }

    /** A rider put on a driveable's hull, as a mob-mounting tool or the ride command does, is seated in it instead. */
    @SubscribeEvent
    public static void onEntityMount(EntityMountEvent event)
    {
        if (event.isDismounting() && !event.getLevel().isClientSide && event.getEntityBeingMounted() instanceof Seat seat && seat.keepsIn(event.getEntityMounting()))
        {
            event.setCanceled(true);
            return;
        }
        if (!event.isMounting() || event.getLevel().isClientSide || !(event.getEntityBeingMounted() instanceof Driveable driveable))
            return;
        event.setCanceled(true);
        if (event.getEntityMounting() instanceof LivingEntity rider)
            driveable.seatHullRider(rider);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event)
    {
        DigitalAmmoCommand.register(event.getDispatcher());
        DefaultAmmoCommand.register(event.getDispatcher());
        CraftingPartsCommand.register(event.getDispatcher());
        FMParticleCommand.register(event.getDispatcher());
        FlanEntityCommand.register(event.getDispatcher());
        GunAttachmentsCommand.register(event.getDispatcher());
        FlansModHelpCommand.register(event.getDispatcher());
        RearmCommand.register(event.getDispatcher());
        RefuelDriveableCommand.register(event.getDispatcher());
        RepairDriveableCommand.register(event.getDispatcher());
        ShootPointDebugCommand.register(event.getDispatcher());
        HitboxDebugCommand.register(event.getDispatcher());
        TargetPlaneCommand.register(event.getDispatcher());
        TeamsCommand.register(event.getDispatcher());
        EraCommand.register(event.getDispatcher());
        AbilityCommand.register(event.getDispatcher());
        SpeciesCommand.register(event.getDispatcher());
        AllegianceCommand.register(event.getDispatcher());
        ThrownGunDespawnCommand.register(event.getDispatcher());
        ArmorBreakingCommand.register(event.getDispatcher());
        TryClassCommand.register(event.getDispatcher());
        TryTeamCommand.register(event.getDispatcher());
        VehicleCollisionDebugCommand.register(event.getDispatcher());
        VehiclePhysicsCommand.register(event.getDispatcher());
        WorldDimensionsCommand.register(event.getDispatcher());
        WorldPhysicsCommand.register(event.getDispatcher());
        FlansModCommandAliases.register(event.getDispatcher());
        DigitalAmmoSupplyHandler.reloadSupplyBlocks();
    }

    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event)
    {
        ItemStack left = event.getLeft();
        if (left.getItem() instanceof CustomArmorItem armor && armor.refusesAnvilInput(left, event.getRight()))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void registerLoot(LootTableLoadEvent event)
    {
        if (!ModCommonConfig.get().addChestLoot() || !FLANS_LOOT_TABLES.contains(event.getName()))
            return;

        LootTable table = event.getTable();
        InfoType.beginLootTableLoad(table);
        try
        {
            for (InfoType type : InfoType.getInfoTypes().values())
                type.addLoot(table);
        }
        finally
        {
            InfoType.finishLootTableLoad(table);
        }
    }

    @SubscribeEvent
    public static void onWorldLoad(LevelEvent.Load event)
    {
        if (event.getLevel().isClientSide())
            return;

        FlansMod.teamsManager.setExplosionsBreakBlocks(ModCommonConfig.get().explosionsBreakBlocks());
        FlansMod.teamsManager.setCanBreakGlass(ModCommonConfig.get().shootablesCanBreakGlass());
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event)
    {
        com.flansmodultimate.common.teams.editor.TeamEditorService.get().start(event.getServer());
        FlansMod.teamsManager.attachServer(event.getServer());
        Factions.update(event.getServer());
        if (contentReferencesValidated || !ModCommonConfig.get().validateContentReferencesOnWorldLoad())
            return;

        ContentManager.validateContentReferences();
        contentReferencesValidated = true;
    }

    /** The world is saved, closed and unlocked by now. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event)
    {
        WorldAdditionChanges.apply(event.getServer());
        OutsideViews.clear();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event)
    {
        FlansMod.teamsManager.detachServer();
        com.flansmodultimate.common.teams.editor.TeamEditorService.get().stop();
        HitboxDebugCommand.clearSession();
        CraterCarver.clear();
        AbilitySupport.clear();
        SpeciesChoices.clearServer();
        Factions.clear();
        DriveableCollisionBypass.reset();
        DistantSync.clear();
        EntityTrackingPins.clear();
        Companions.clear();
        contentReferencesValidated = false;
    }

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event)
    {
        event.addListener(new Factions.Loader());
    }

    /** Runs at the end of every server tick. */
    public static void onServerTick(@Nullable MinecraftServer server)
    {
        if (ticker == Long.MAX_VALUE)
            ticker = 0;
        else
            ticker++;

        if (server == null)
            return;

        Factions.update(server);
        FlansMod.teamsManager.tick();
        MeleeBlocking.tickNonPlayers();
        AbilitySupport.tickServer();
        CraterCarver.tick();
        DistantSync.tick(server, ticker);
        LargeHullLoader.tick(server, ticker);
        Companions.tick(server);
        OutsideViews.tick();

        Iterator<UUID> it = nightVisionPlayers.iterator();
        while (it.hasNext())
        {
            UUID uuid = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);

            if (player == null || !shouldKeepNightVision(player))
            {
                if (player != null)
                    player.removeEffect(MobEffects.NIGHT_VISION);
                it.remove();
            }
        }
    }

    private static boolean shouldKeepNightVision(ServerPlayer player)
    {
        ItemStack currentItem = player.getMainHandItem();
        if (currentItem.isEmpty() || !(currentItem.getItem() instanceof GunItem itemGun))
            return false;

        AttachmentType scope = itemGun.getConfigType().getScope(currentItem);
        return itemGun.getConfigType().isAllowNightVision() || (scope != null && scope.isHasNightVision());
    }

    /** Runs at the end of every player tick, on both sides. */
    public static void onPlayerTick(Player player)
    {
        PlayerData.getInstance(player).tick(player);
        ProneSupport.tick(player);
        JetpackSupport.tick(player);
        Bleeding.tick(player);
        AbilitySupport.tick(player);
        Milestones.tick(player);

        if (!player.level().isClientSide)
        {
            int regenTimer = regenTimers.merge(player.getUUID(), 1, Integer::sum);
            if (regenTimer >= ModCommonConfig.get().bonusRegenTickDelay())
            {
                if (!TeamsRegeneration.applies(player) && player.getFoodData().getFoodLevel() >= ModCommonConfig.get().bonusRegenFoodLimit())
                    player.heal(ModCommonConfig.get().bonusRegenAmount());
                regenTimers.put(player.getUUID(), 0);
            }

            if (FlansMod.teamsManager.isRoundRunning() && FlansMod.teamsManager.isOverrideHunger())
            {
                player.getFoodData().setFoodLevel(20);
                player.getFoodData().setSaturation(20F);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent e)
    {
        DigitalAmmoStorageHandler.onPlayerJoin(e.getEntity());
        if (e.getEntity() instanceof ServerPlayer sp)
        {
            // Player data outlives the connection, so a player who disconnected while
            // aiming would come back still aiming until they next raised the sights.
            PlayerData.getInstance(sp).setScoped(false);
            // The client remembers players across connections; a player always arrives standing.
            ProneSupport.sendState(sp, sp);
            JetpackSupport.sendState(sp, sp);
            Bleeding.sendState(sp);
            AbilitySupport.sendState(sp);
            SpeciesChoices.sendTo(sp);
            GunArmPoses.syncPlayer(sp);
            HeldItemPresentation.sendTo(sp, sp);
            PacketHandler.sendTo(new PacketContentFingerprint(ContentFingerprint.get()), sp);
            ModCommonConfigSync.syncClientIfServer(sp);
            VehicleCollisionDebugCommand.syncOnLogin(sp);
            HitboxDebugCommand.syncOnLogin(sp);
            com.flansmodultimate.common.teams.editor.TeamEditorService.get().sync(sp, "", "", "");
            FlansMod.teamsManager.playerLoggedIn(sp);
            EraRestrictions.sync(sp);
            applyMaxHealth(sp);
            StarterKit.giveIfNew(sp);
            FactionAllegiance.warn(sp);
        }
    }

    /** Sets the player's base maximum health from the config, as 1.7.10 did on login and respawn. */
    public static void applyMaxHealth(ServerPlayer player)
    {
        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        double configured = ModCommonConfig.maxPlayerHealth();
        if (maxHealth != null && maxHealth.getBaseValue() != configured)
        {
            maxHealth.setBaseValue(configured);
            if (player.getHealth() > player.getMaxHealth())
                player.setHealth(player.getMaxHealth());
        }
        com.flansmodultimate.common.teams.TeamsHealth.apply(player, FlansMod.teamsManager.getPlayerHealth());
    }

    /** The client builds a new player entity in the new dimension, which stands up. */
    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            ProneSupport.reset(player);
            JetpackSupport.reset(player, false);
            Bleeding.sendState(player);
            AbilitySupport.sendState(player);
            // A dimension can carry its own era restriction.
            EraRestrictions.sync(player);
        }
    }

    /** A player coming into view brings how they hold their guns and whether they lie prone, which only change when they change them. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event)
    {
        if (!(event.getEntity() instanceof ServerPlayer tracker))
            return;
        if (event.getTarget() instanceof LivingEntity holder)
        {
            HeldItemPresentation.sendTo(holder, tracker);
            MobJetpacks.sendTo(holder, tracker);
        }
        if (event.getTarget() instanceof ServerPlayer target)
        {
            GunArmPoses.sendPlayerState(target, tracker);
            ProneSupport.sendState(target, tracker);
            JetpackSupport.sendState(target, tracker);
        }
        else if (event.getTarget() instanceof Driveable driveable)
            driveable.sendPartStateTo(tracker);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event)
    {
        // Before the config overrides are cleared, while the digital ammo setting still applies
        DigitalAmmoStorageHandler.onPlayerLeave(event.getEntity());
        DigitalAmmoSupplyHandler.clearPlayerCooldown(event.getEntity().getUUID());
        ModCommonConfig.clearServerOverride();
        ModApocalypseConfig.clearServerOverride();
        DriveableCollisionBypass.clear(event.getEntity());
        DistantSync.unsubscribe(event.getEntity().getUUID());
        EntityTrackingPins.unpin(event.getEntity().getUUID());
        regenTimers.remove(event.getEntity().getUUID());
        ProneSupport.forget(event.getEntity());
        JetpackSupport.forget(event.getEntity());
        EraRestrictions.loggedOut(event.getEntity());
        CraftingChoices.forget(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player)
            FlansMod.teamsManager.playerLoggedOut(player);
    }

    @SubscribeEvent
    public static void onPlayerSaveToFile(PlayerEvent.SaveToFile event)
    {
        DigitalAmmoStorageHandler.onPlayerSave(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerLoadFromFile(PlayerEvent.LoadFromFile event)
    {
        DigitalAmmoStorageHandler.onPlayerLoad(event.getEntity());
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event)
    {
        if (event.getEntity() instanceof ServerPlayer player && !PlatformEvents.isBlockUseDenied(event))
            DigitalAmmoSupplyHandler.useSupplyBlock(player, event.getLevel(), event.getPos());
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            ProneSupport.reset(player);
            JetpackSupport.reset(player, !event.isEndConquered());
            Bleeding.sendState(player);
            AbilitySupport.respawned(player, !event.isEndConquered());
            applyMaxHealth(player);
            // A player respawning after death starts at full health, including any health the setting added
            if (!event.isEndConquered())
                player.setHealth(player.getMaxHealth());
            // Leaving the End is no death, so respawn rules have nothing to decide then.
            FlansMod.teamsManager.respawnPlayer(player, false, event.isEndConquered() ? null : ITeamsRespawnRule.Reason.DIED);
        }
    }

    /**
     * Whether a Teams round lets the player pick up the item: spectators loot nothing, and the game type
     * may forbid more (zombies cannot pick anything up).
     */
    public static boolean canPickUp(ServerPlayer player, ItemEntity item)
    {
        InfoType pickedType = EraEnforcement.typeOf(item.getItem());
        if (pickedType != null && EraEnforcement.refuses(player, pickedType))
            return false;
        TeamsManager manager = FlansMod.teamsManager;
        if (!manager.isEnabled() || manager.getCurrentRound().isEmpty())
            return true;
        if (manager.getPlayerTeam(player) == Team.SPECTATORS)
            return false;
        return manager.getCurrentGameType().map(type -> type.canPlayerPickup(manager, player, item.getItem())).orElse(true);
    }

    @SubscribeEvent
    public static void onContainerOpened(PlayerContainerEvent.Open event)
    {
        ClassHorses.lockEquipment(event.getEntity(), event.getContainer());
    }

    /** Items whose type declares {@code CanDrop False} cannot be tossed out of the inventory. */
    @SubscribeEvent
    public static void onItemToss(ItemTossEvent event)
    {
        if (!canDrop(event.getEntity().getItem()))
            event.setCanceled(true);
    }

    /** Adds ambient mob armor drops; items whose type declares {@code CanDrop False} are removed from the player's death drops. */
    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event)
    {
        if (ClassHorses.isClassHorse(event.getEntity()))
        {
            event.setCanceled(true);
            return;
        }
        if (event.getEntity() instanceof Mob mob)
            AmbientMobArmor.dropArmor(mob, event.getDrops());
        if (event.getEntity() instanceof Player)
        {
            event.getDrops().removeIf(item -> !canDrop(item.getItem()));
            TeamsDeathDrops.apply(FlansMod.teamsManager, event.getDrops());
        }
    }

    private static boolean canDrop(ItemStack stack)
    {
        return !(stack.getItem() instanceof IFlanItem<?> flanItem) || flanItem.getConfigType().isCanDrop();
    }

    /** Runs at the end of every living entity tick. */
    public static void onLivingTick(LivingEntity living)
    {
        if (living instanceof ServerPlayer player)
        {
            SpeciesChoices.tick(player);
            SpeciesChanges.tick(player);
        }
        if (living instanceof Player || living instanceof Mob)
            SpeciesSize.tick(living);
        if (living.level().isClientSide)
            return;

        HeldItemPresentation.tick(living);
        TeamsRegeneration.tick(living);
        ClassHorses.tick(living);

        if (living instanceof Player || living instanceof Mob)
        {
            SpeciesTraits.tick(living);
            CustomArmorItem.removeEraBlockedArmor(living);
            EraEntities.dismountBlocked(living);
            DeflectorShields.tick(living);
            CustomArmorItem.handleSwitchedOffArmor(living);
            CustomArmorItem.handleSpecialEffects(living);
            MobJetpacks.tick(living);
            CustomArmorItem.handleMobEffects(living);
        }
    }

    @SubscribeEvent
    public static void onLivingJump(LivingEvent.LivingJumpEvent event)
    {
        if (event.getEntity().level().isClientSide)
            return;

        if (event.getEntity() instanceof Player || event.getEntity() instanceof Mob)
            CustomArmorItem.handleJumpModifier(event.getEntity());
    }

    /**
     * Whether incoming damage is cancelled before any processing: another mod's gun fired from a seat that hides
     * its occupant does no harm, entities riding Flan vehicles are immune,
     * the Teams game type or an addon's friendly fire rule may reject the attack, Teams spawn protection may spare a player
     * who just took the field, all three judging the horse of a player class by its rider, and a shield may block a melee hit or a thrown projectile.
     */
    public static boolean shouldCancelIncomingDamage(LivingEntity entity, DamageSource source, float amount)
    {
        if (!entity.level().isClientSide && isDamageRefused(entity, source, amount))
            return true;

        boolean cancel = FlansMelee.protectRider(entity, source, amount);

        if (!cancel && !entity.level().isClientSide && takesFlansWeaponEffects(entity)
            && (tryParry(entity, source, amount) || tryShieldBlock(entity, source, amount)))
            cancel = true;
        return cancel;
    }

    /** The reasons to cancel damage that only the server can tell. */
    private static boolean isDamageRefused(LivingEntity entity, DamageSource source, float amount)
    {
        LivingEntity judged = ClassHorses.judged(entity);
        if (isRejectedByTeams(judged, source) || FriendlyFireRules.sparesDamage(judged, source))
            return true;
        if (ForeignWeapons.isFiredFromHiddenSeat(source))
            return true;
        if (ridesInvincibleSeat(entity) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            return true;
        if (isAttackerUnableToStrike(source))
            return true;
        // Hitting an enemy ends the attacker's own spawn protection, whether or not the victim is protected.
        TeamsSpawnProtection.attacked(judged, source);
        if (TeamsSpawnProtection.spares(judged, source))
            return true;

        return AbilityBarrier.stopsBlast(entity, source, amount);
    }

    /** Whether the entity sits in a seat its driveable's definition makes invincible, such as a carrier's crew stations. */
    private static boolean ridesInvincibleSeat(LivingEntity entity)
    {
        return entity.getVehicle() instanceof Seat seat && seat.getSeatInfo() != null && seat.getSeatInfo().isInvincible();
    }

    /** Whether the running Teams game type spares a player or a combatant this damage, as it spares allies. Server side. */
    private static boolean isRejectedByTeams(LivingEntity entity, DamageSource source)
    {
        return FlansMod.teamsManager.getCurrentGameType().map(type ->
        {
            if (entity instanceof ServerPlayer player)
                return !type.playerAttacked(player, source);
            return TeamsCombatants.getCombatantTeam(FlansMod.teamsManager, entity) != null && !type.combatantAttacked(entity, source);
        }).orElse(false);
    }

    private static boolean takesFlansWeaponEffects(LivingEntity entity)
    {
        return !(entity instanceof IEquipmentPolicy policy) || policy.flansWeaponEffects();
    }

    /** A raised melee block keeps its holder from striking at all, vanilla swings included, and so does having been parried. */
    private static boolean isAttackerUnableToStrike(DamageSource source)
    {
        if (!(source.getEntity() instanceof LivingEntity attacker))
            return false;
        if (isMeleeDamage(source) && source.getDirectEntity() == attacker)
            return MeleeBlocking.isBlocking(attacker) || MeleeGuard.isStaggered(attacker);
        return MeleeGuard.isGunSwordStrike(source) && MeleeGuard.isStaggered(attacker);
    }

    /** Whether the entity's raised melee block can hold this strike from the front. */
    private static boolean meetsGuard(LivingEntity entity, DamageSource source, float amount)
    {
        return takesFlansWeaponEffects(entity) && MeleeGuard.holds(entity, source, isMeleeDamage(source), getShieldBlockHitStrength(source, amount))
            && isAttackFromFront(entity, source);
    }

    /** Stops a strike that meets a melee block raised just before it, and staggers the attacker. */
    private static boolean tryParry(LivingEntity entity, DamageSource source, float amount)
    {
        if (!MeleeGuard.isParrying(entity) || !meetsGuard(entity, source, amount))
            return false;

        playShieldBlockSound(entity, 1.2F);
        onMeleeImpact(entity, source, true);
        if (source.getEntity() instanceof LivingEntity attacker)
            MeleeGuard.stagger(entity, attacker);
        return true;
    }

    private static void playShieldBlockSound(LivingEntity entity, float pitch)
    {
        entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1F, pitch + entity.getRandom().nextFloat() * 0.4F);
    }

    /**
     * Rolls the {@code ShieldBlockChance} of the best shield held against a hit from the front: a melee hit,
     * vanilla or custom melee alike, or a blockable projectile such as an arrow or a thrown gun. A blocked hit
     * deals no damage at all, but one stronger than the shield's {@code ShieldMaxBlockableMeleeDamage} cannot
     * be blocked.
     */
    private static boolean tryShieldBlock(LivingEntity player, DamageSource source, float amount)
    {
        if (!isShieldBlockable(source) || !isAttackFromFront(player, source))
            return false;

        float hitStrength = getShieldBlockHitStrength(source, amount);

        float blockChance = 0F;
        for (InteractionHand hand : InteractionHand.values())
        {
            if (!(player.getItemInHand(hand).getItem() instanceof GunItem gunItem) || hitStrength > gunItem.getConfigType().getShieldMaxBlockableMeleeDamage())
                continue;
            // A raised full CanBlock melee block always stops what it can hold, as in the Labjac Edition
            if (MeleeBlocking.isBlocking(player, hand) && gunItem.getConfigType().isStoppedByBlock(isMeleeDamage(source)))
                blockChance = 1F;
            else if (MeleeBlocking.isShieldUp(player, hand))
                blockChance = Math.max(blockChance, gunItem.getConfigType().getShieldBlockChance());
        }

        if (blockChance <= 0F || player.getRandom().nextFloat() >= blockChance)
            return false;

        playShieldBlockSound(player, 0.8F);
        onMeleeImpact(player, source, true);
        return true;
    }

    /**
     * Plays the attacking weapon's {@code MeleeHitSound} when its melee swing lands, or its {@code ShieldHitSound}
     * when a shield stops it, and throws off its {@code MeleeSparks}. Covers vanilla swings and custom melee paths alike.
     */
    public static void onMeleeImpact(LivingEntity target, DamageSource source, boolean blocked)
    {
        if (!isMeleeDamage(source) || !(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker)
            return;

        MeleeSparks.onHit(attacker, target, blocked);

        ItemStack stack = attacker.getMainHandItem();
        if (!(stack.getItem() instanceof GunItem gunItem) || gunItem.getConfigType().isPoweredOff(stack))
            return;

        GunType type = gunItem.getConfigType();
        String sound = blocked ? type.getShieldHitSound() : type.getMeleeHitSound();
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(attacker, type.getMeleeSoundRange(), sound, true);
    }

    /**
     * How strong a hit is against {@code ShieldMaxBlockableMeleeDamage}: a Flan's weapon counts with its
     * {@code MeleeDamage}, thrown or swung, other melee with the attacker's attack damage and other
     * projectiles with the damage they deal.
     */
    private static float getShieldBlockHitStrength(DamageSource source, float amount)
    {
        if (source.getDirectEntity() instanceof ThrownGun thrownGun)
            return thrownGun.getGunType() != null ? thrownGun.getGunType().getMeleeDamage(thrownGun.getWeapon(), false) : amount;
        if (!isMeleeDamage(source))
            return amount;

        Entity attacker = source.getEntity();
        if (attacker instanceof LivingEntity living && living.getMainHandItem().getItem() instanceof GunItem gunItem)
            return gunItem.getConfigType().getMeleeDamage(living.getMainHandItem(), false);
        if (attacker instanceof IEquipmentPolicy policy && policy.flansWeaponEffects())
            return amount;
        return attacker instanceof LivingEntity living ? (float) living.getAttributeValue(Attributes.ATTACK_DAMAGE) : amount;
    }

    /** Melee, thrown guns and vanilla projectiles; Flan's bullets and grenades meet the shield hitbox instead */
    private static boolean isShieldBlockable(DamageSource source)
    {
        return isMeleeDamage(source) || source.getDirectEntity() instanceof ThrownGun || source.is(DamageTypeTags.IS_PROJECTILE) && !FlanDamageSources.isShootableDamage(source);
    }

    /** A direct hit by a player or mob, or a Flan's custom melee swing */
    private static boolean isMeleeDamage(DamageSource source)
    {
        return source.is(FlanDamageSources.MELEE) || source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO);
    }

    /** A strike held by a guard pushes its holder as little as it hurts. */
    @SubscribeEvent
    public static void onLivingKnockBack(LivingKnockBackEvent event)
    {
        event.setStrength(event.getStrength() * MeleeGuard.knockbackFactor(event.getEntity()));
    }

    /** Applies Flan damage modifiers once shields and attack cooldown have been handled. */
    public static void applyLivingHurt(MutableDamageContext damage)
    {
        LivingEntity entity = damage.entity();
        DamageSource source = damage.source();

        if (entity.level().isClientSide)
            return;

        boolean guarded = meetsGuard(entity, source, damage.amount());
        float guardShare = MeleeGuard.takeStrike(entity, guarded);
        onMeleeImpact(entity, source, guarded);
        damage.setAmount(AbilityBoosts.scale(entity, source, damage.amount()));
        EnchantmentModule.applyOffHandWeaponDamage(damage);
        EnchantmentModule.applyJuggernaut(damage);

        if (guarded)
        {
            damage.setAmount(damage.amount() * guardShare);
            playShieldBlockSound(entity, 0.6F);
        }

        if (takesFlansWeaponEffects(entity))
        {
            float absorption = getShieldAbsorption(entity);
            // Melee and thrown projectiles are instead blocked outright, or not at all, by ShieldBlockChance
            // Players' Flan rounds already meet snapshot shield hitboxes. Other living entities use held-shield absorption here.
            boolean shieldHitboxResolved = entity instanceof Player && FlanDamageSources.isShootableDamage(source);
            if (absorption > 0F && !shieldHitboxResolved && !isShieldBlockable(source) && isAttackFromFront(entity, source))
            {
                damage.setAmount(damage.amount() * (1F - absorption));
            }
        }

        if (FlanDamageSources.isShootableDamage(source))
            damage.setAmount(ForeignTargets.resistBullet(entity, damage.amount()));

        if (entity instanceof Player || entity instanceof Mob)
        {
            if (FlanDamageSources.isShootableDamage(source) && CustomArmorItem.tryApplyIgnoreArmorShot(damage, entity, source))
                return;

            float beforeArmor = damage.amount();
            CustomArmorItem.applyOldArmorRatioSystem(damage, entity);

            if (ForeignWeapons.isBulletOfAnyMod(source))
                CustomArmorItem.applyArmorBulletDefense(damage, entity);

            CustomArmorItem.wearArmor(entity, source, beforeArmor, damage.amount() <= 0F);
        }
    }

    private static float getShieldAbsorption(LivingEntity player)
    {
        float absorption = 0F;
        for (InteractionHand hand : InteractionHand.values())
        {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof GunItem gunItem && MeleeBlocking.isShieldUp(player, hand))
            {
                absorption = Math.max(absorption, gunItem.getConfigType().getShieldDamageAbsorption());
            }
        }
        return absorption;
    }

    private static boolean isAttackFromFront(LivingEntity player, DamageSource source)
    {
        Entity attacker = source.getDirectEntity();
        if (attacker == null)
            attacker = source.getEntity();
        Vec3 origin = attacker == null ? source.getSourcePosition() : attacker.position();
        // Falling, burning, drowning and the like come from no side a shield could be held against
        if (origin == null)
            return false;

        Vec3 playerLook = player.getLookAngle();
        // A projectile has already reached the player, so the side it came from is where it flies from
        Vec3 toAttacker = attacker instanceof Projectile projectile && projectile.getDeltaMovement().lengthSqr() > 1.0E-6
            ? projectile.getDeltaMovement().reverse().normalize()
            : player.position().vectorTo(origin).normalize();
        if (toAttacker.lengthSqr() < 0.001)
            return true;

        double dot = playerLook.dot(toAttacker);
        return dot > 0.0;
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event)
    {
        LivingEntity entity = event.getEntity();
        if (entity instanceof ServerPlayer player)
        {
            FlansMod.teamsManager.playerDied(player, event.getSource());
            sendKillMessage(player, event.getSource());
            ExplosionKillAudit.logIfApplicable(player, event.getSource());
            AbilitySupport.died(player);
            SpeciesChanges.died(player);
        }
        else if (!entity.level().isClientSide)
        {
            // Read before the death is scored, while the combatant's team still answers for it.
            boolean combatant = TeamsCombatants.getCombatantTeam(FlansMod.teamsManager, entity) != null;
            FlansMod.teamsManager.entityDied(entity, event.getSource());
            if (combatant)
                sendKillMessage(entity, event.getSource());
        }
        if (entity instanceof Player player)
            PlayerData.getInstance(player).playerKilled();
        // The respawned player is not aiming, which is not otherwise sent unless they aim again
        if (entity instanceof ServerPlayer player)
        {
            // Death bypasses the gun tick that normally tells clients to stop firing.
            for (InteractionHand hand : InteractionHand.values())
                PacketHandler.sendToTracking(new PacketGunShootClient(player.getUUID(), hand, false), player);
            GunArmPoses.syncPlayer(player);
        }
    }

    /**
     * Announces to the kill feed a player or Teams combatant killed by another one's Flan's weapon. Combatants are
     * named as they are displayed, players by their profile name.
     */
    private static void sendKillMessage(LivingEntity victim, DamageSource source)
    {
        if (TeamsCombatants.getPlayingTeam(FlansMod.teamsManager, victim) != null
            && FlansMod.teamsManager.getRoundRuleRuntime().rules().enabled(com.flansmodultimate.common.teams.RoundRule.HIDE_KILL_MESSAGES))
            return;
        if (!ModCommonConfig.enableKillMessages() || !(source.getEntity() instanceof LivingEntity killer) || killer == victim || !isKillFeedFighter(killer))
            return;
        if (!ModCommonConfig.showBotKillsInKillFeed() && !(killer instanceof ServerPlayer) && !(victim instanceof ServerPlayer))
            return;
        InfoType weapon = FlanDamageSources.getWeaponType(source).orElse(null);
        if (weapon == null)
            return;

        PacketHandler.sendToDimension(victim.level().dimension(), new PacketKillMessage(
            new KillMessageData(source.is(FlanDamageSources.HEADSHOT), weapon.getOriginalShortName(), killFeedName(killer), teamColour(killer), killFeedName(victim), teamColour(victim))));
    }

    private static boolean isKillFeedFighter(LivingEntity entity)
    {
        return entity instanceof ServerPlayer || TeamsCombatants.getCombatantTeam(FlansMod.teamsManager, entity) != null;
    }

    private static String killFeedName(LivingEntity entity)
    {
        return entity instanceof ServerPlayer player ? player.getGameProfile().getName() : entity.getName().getString();
    }

    private static ChatFormatting teamColour(LivingEntity entity)
    {
        Team team = TeamsCombatants.getTeam(entity);
        return team == null ? ChatFormatting.WHITE : team.getTextColour();
    }

    /** Explosions of the game also show from the rooms of ships. Those of the mod tell about themselves. */
    @SubscribeEvent
    public static void onExplosionSeenFromShips(ExplosionEvent.Detonate event)
    {
        Explosion explosion = event.getExplosion();
        if (event.getLevel().isClientSide || explosion instanceof FlanExplosion)
            return;
        Vec3 place = explosion.center();
        OutsideViews.send(event.getLevel().dimension(), place, 0D, BLAST_SHOWN, new ClientboundExplodePacket(place.x, place.y, place.z, explosion.radius(), List.of(), null, explosion.getBlockInteraction(), explosion.getSmallExplosionParticles(),
            explosion.getLargeExplosionParticles(), explosion.getExplosionSound()));
    }
}
