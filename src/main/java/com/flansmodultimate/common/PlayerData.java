package com.flansmodultimate.common;

import com.flansmodultimate.common.abilities.AbilityState;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.entity.JetpackState;
import com.flansmodultimate.common.medicine.BleedingState;
import com.flansmodultimate.common.guns.EnumMeleeDirection;
import com.flansmodultimate.common.guns.GunFuse;
import com.flansmodultimate.common.guns.GunSoundPermissions;
import com.flansmodultimate.common.guns.MeleeBlocking;
import com.flansmodultimate.common.guns.MeleeSwing;
import com.flansmodultimate.common.guns.MinigunSounds;
import com.flansmodultimate.common.guns.ShotCooldown;
import com.flansmodultimate.common.guns.reload.GunReloader;
import com.flansmodultimate.common.guns.reload.PendingReload;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.raytracing.PlayerSnapshot;
import com.flansmodultimate.common.raytracing.RotatedAxes;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketCancelSound;
import com.flansmodultimate.network.client.effects.PacketGunLoopSound;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.util.JomlUtils;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class PlayerData
{
    private static final Map<UUID, PlayerData> serverSideData = new HashMap<>();
    private static final Map<UUID, PlayerData> clientSideData = new HashMap<>();

    // Input related fields
    private boolean isShootKeyPressedRight;
    private boolean isPrevShootKeyPressedRight;
    private boolean isShootKeyPressedLeft;
    private boolean isPrevShootKeyPressedLeft;
    private final Set<InteractionHand> pendingShootPresses = EnumSet.noneOf(InteractionHand.class);
    private final Map<InteractionHand, ItemStack> heldGunStacks = new EnumMap<>(InteractionHand.class);
    private int selectedGunSlot = -1;
    @Getter
    private final GunSoundPermissions gunSoundPermissions = new GunSoundPermissions();
    @Getter @Setter
    private boolean isSecondaryFunctionKeyPressed;

    /**
     * Snapshots for bullet hit detection. Array size is set to number of snapshots required. When a new one is taken,
     * each snapshot is moved along one place and new one is added at the start, so that when the array fills up, the oldest one is lost
     */
    @Getter
    private PlayerSnapshot[] snapshots;

    // Gun-related fields
    /** Tickers to stop shooting too fast */
    @Getter @Setter
    private float shootTimeRight;
    @Getter @Setter
    private float shootTimeLeft;
    private int secondarySwitchRight;
    private int secondarySwitchLeft;
    /** Stops player shooting immediately after swapping weapons */
    @Getter @Setter
    private int shootClickDelay;
    /** True if this player is shooting */
    private boolean isShootingRight;
    private boolean isShootingLeft;
    /** True when the client is currently looking through a gun scope. */
    @Getter @Setter
    private boolean scoped;
    /**
     * The player's own aim pose choice: a held gun is raised only while fired or aimed, instead of always.
     * Sent by the client, and relayed by the server to everyone who sees the player. Until then it is the
     * client setting's default.
     */
    @Getter @Setter
    private boolean dynamicAimPose = true;
    /**
     * Client side: whether the server last said this player is aiming, which raises a gun in the dynamic aim
     * pose. Kept apart from {@link #scoped}, which is server state other client code must not see change.
     */
    @Getter @Setter
    private boolean shownAiming;
    /** Whether the player lies prone: decided by the server, and on clients as the server last said. */
    @Getter @Setter
    private boolean prone;
    /** Server side: the game time when the player last lay down or stood up. */
    @Getter @Setter
    private long proneChangeTime = Long.MIN_VALUE / 2;
    /** The jetpack of the player's armour: decided by the server, and on clients as the server last said. */
    @Getter
    private final JetpackState jetpack = new JetpackState();
    /** Blood and wounds: decided by the server, and on the player's own client as the server last said. */
    @Getter
    private final BleedingState bleeding = new BleedingState();
    /** The abilities of a Teams round on the server; on the client all of the player's own as the server last said. */
    @Getter
    private final AbilityState abilities = new AbilityState();
    /** The speed of the minigun the player is using */
    @Getter @Setter
    private float minigunSpeed;
    /** Reloading booleans */
    private boolean isReloadingRight;
    private boolean isReloadingLeft;
    /** When remote explosives are thrown they are added to this list. When the player uses a remote, the first one from this list detonates */
    @Getter
    private final List<Grenade> remoteExplosives = new ArrayList<>();
    private final Map<InteractionHand, UUID> idleSoundIds = new EnumMap<>(InteractionHand.class);
    private final Map<InteractionHand, Integer> idleSoundDelays = new EnumMap<>(InteractionHand.class);
    private final Map<InteractionHand, ItemStack> idleSoundStacks = new EnumMap<>(InteractionHand.class);

    /** Warm-up, spin and cool-down sounds of the guns held with the trigger down; server only */
    private final MinigunSounds minigunSounds = new MinigunSounds();
    /** Melee weapon custom hit simulation */
    @Getter @Setter
    private int meleeProgress;
    @Getter @Setter
    private int meleeLength;
    /** When the player shoots a burst fire weapon, one shot is fired immediately and this counter keeps track of how many more should be fired */
    private int burstRoundsRemainingLeft = 0;
    @Getter @Setter
    private int burstRoundsRemainingRight = 0;
    /** The burning fuses of the guns in both hands; server only */
    private final GunFuse gunFuseLeft = new GunFuse();
    private final GunFuse gunFuseRight = new GunFuse();
    private PendingReload pendingReload;
    /** In a teams round, the first reload after respawning is instant so that players are not defenceless on spawn */
    @Getter @Setter
    private boolean reloadedAfterRespawn;
    /** Ticks until the gun in the first hotbar slot is reloaded automatically after a Teams respawn; 0 when none is pending. */
    @Setter
    private int respawnReloadTicks;
    /** The horse the player's class put them on, null for none. See {@code ClassHorses}. */
    @Getter @Setter @Nullable
    private UUID classHorse;
    /** The vehicle the player's class brought along, null for none. See {@code ClassMounts}. */
    @Getter @Setter @Nullable
    private UUID classMount;
    /** Ticks a Teams respawn leaves the player unharmed for; 0 when unprotected. See {@code TeamsSpawnProtection}. */
    @Getter @Setter
    private int spawnProtectionTicks;
    /**
     * The player's own reload inventory preferences, sent by the client on login and whenever they are changed.
     * Null means the player never announced a preference (vanilla or outdated client), in which case the
     * server configuration decides on its own.
     */
    @Setter
    private Boolean combineAmmoOnReloadPreference;
    @Setter
    private Boolean ammoToUpperInventoryOnReloadPreference;
    @Setter
    private Boolean preferOffhandAmmoOnReloadPreference;
    @Getter
    private Vector3f[] lastMeleePositions;
    /** The custom melee swing in progress, if any */
    @Getter
    private MeleeSwing currentMeleeSwing;
    /** The directional swing the player's movement keys select for the next custom melee attack */
    @Getter @Setter
    private EnumMeleeDirection requestedMeleeDirection = EnumMeleeDirection.FORWARD;

    // Teams related fields
    /** Gametype variables */
    @Getter @Setter
    private int score;
    @Getter @Setter
    private int kills;
    @Getter @Setter
    private int deaths;
    /** Zombies variables */
    @Getter @Setter
    private int zombieScore;
    /** Gametype variable for Nerf */
    @Getter @Setter
    private boolean out;
    /** The player's vote for the next round from 1 ~ 5. 0 is not yet voted */
    @Getter @Setter
    private int vote;
    /** The team this player is currently on */
    @Getter @Setter
    private Team team;
    /** The team this player will switch to upon respawning */
    @Getter @Setter
    private Team newTeam;
    /** The class the player is currently using */
    @Getter
    private PlayerClass playerClass;
    /** Server-chosen skin index, stable for this life; -1 when the class has no skin. */
    @Getter
    private int playerClassSkin = -1;
    /**
     * The player's own choice to wear the skin of their class. Sent by the client, and kept when the class or
     * round changes. Until then it is the client setting's default.
     */
    @Getter @Setter
    private boolean classSkinWanted = true;
    /** The species the class made of the player for this life, or null while no class decides over it. */
    @Getter @Setter @Nullable
    private SpeciesChoice classSpecies;
    /** The class the player will switch to upon respawning */
    @Getter
    private PlayerClass newPlayerClass;
    /** The uniform variant or set the player asked for with {@link #playerClass}; blank for the one their team is issued */
    @Getter
    private String uniform = "";
    /** The uniform variant or set the player will ask for upon respawning */
    @Getter
    private String newUniform = "";
    /** Keeps the player out of having to rechose their team each round */
    @Getter @Setter
    private boolean builder;
    /** e.e */
    @Getter @Setter
    private boolean playerMovedByAutobalancer;
    /** Save the player's skin here, to replace after having done a swap for a certain class override */
    @Getter @Setter
    private ResourceLocation skin;

    private PlayerData(UUID id)
    {
        snapshots = new PlayerSnapshot[PlayerSnapshot.NUM_PLAYER_SNAPSHOTS];
    }

    public UUID getIdleSoundId(InteractionHand hand)
    {
        return idleSoundIds.computeIfAbsent(hand, key -> UUID.randomUUID());
    }

    public int getIdleSoundDelay(InteractionHand hand)
    {
        return idleSoundDelays.getOrDefault(hand, 0);
    }

    public void setIdleSoundDelay(InteractionHand hand, int delay)
    {
        idleSoundDelays.put(hand, delay);
    }

    @NotNull
    public static PlayerData getInstance(@NotNull Player player)
    {
        return getInstance(player.getUUID(), player.level().isClientSide);
    }

    /** Server-side data of the given player. */
    @NotNull
    public static PlayerData getInstance(UUID playerId)
    {
        return getInstance(playerId, false);
    }

    /** Client-side data of the given player, whether or not their entity is loaded here. */
    @NotNull
    public static PlayerData getClientInstance(UUID playerId)
    {
        return getInstance(playerId, true);
    }

    @NotNull
    private static PlayerData getInstance(UUID playerId, boolean clientSide)
    {
        if (clientSide)
            return clientSideData.computeIfAbsent(playerId, PlayerData::new);
        else
            return serverSideData.computeIfAbsent(playerId, PlayerData::new);
    }

    public boolean isShootKeyPressed(InteractionHand hand)
    {
        return hand == InteractionHand.OFF_HAND ? isShootKeyPressedLeft : isShootKeyPressedRight;
    }

    public void setShootKeyPressed(InteractionHand hand, boolean value)
    {
        if (hand == InteractionHand.OFF_HAND)
            isShootKeyPressedLeft = value;
        else if (hand == InteractionHand.MAIN_HAND)
            isShootKeyPressedRight = value;
    }

    public boolean isPrevShootKeyPressed(InteractionHand hand)
    {
        return hand == InteractionHand.OFF_HAND ? isPrevShootKeyPressedLeft : isPrevShootKeyPressedRight;
    }

    public void setPrevShootKeyPressed(InteractionHand hand, boolean value)
    {
        if (hand == InteractionHand.OFF_HAND)
            isPrevShootKeyPressedLeft = value;
        else if (hand == InteractionHand.MAIN_HAND)
            isPrevShootKeyPressedRight = value;
    }

    public float getShootTime(InteractionHand hand)
    {
        float delay = hand == InteractionHand.OFF_HAND ? shootTimeLeft : shootTimeRight;
        int switching = getSecondarySwitchRemaining(hand);
        return switching > 0 ? Math.max(delay, switching) : delay;
    }

    public int getSecondarySwitchRemaining(InteractionHand hand)
    {
        return hand == InteractionHand.OFF_HAND ? secondarySwitchLeft : secondarySwitchRight;
    }

    public boolean isSecondaryModeSwitching(InteractionHand hand)
    {
        return getSecondarySwitchRemaining(hand) > 0;
    }

    public void beginSecondaryModeSwitch(InteractionHand hand, int ticks)
    {
        int duration = Math.max(0, Math.min(1200, ticks));
        if (hand == InteractionHand.OFF_HAND)
            secondarySwitchLeft = duration;
        else
            secondarySwitchRight = duration;
        if (duration > 0)
            setShootTime(hand, Math.max(getShootTime(hand), duration));
        setBurstRoundsRemaining(hand, 0);
    }

    public void setShootTime(InteractionHand hand, float value)
    {
        if (hand == InteractionHand.OFF_HAND)
            shootTimeLeft = value;
        else if (hand == InteractionHand.MAIN_HAND)
            shootTimeRight = value;
    }

    public boolean isReloading(InteractionHand hand)
    {
        return hand == InteractionHand.OFF_HAND ? isReloadingLeft : isReloadingRight;
    }

    public void setReloading(InteractionHand hand, boolean value)
    {
        if (hand == InteractionHand.OFF_HAND)
            isReloadingLeft = value;
        else if (hand == InteractionHand.MAIN_HAND)
            isReloadingRight = value;
    }

    public boolean isShooting(InteractionHand hand)
    {
        return hand == InteractionHand.OFF_HAND ? isShootingLeft : isShootingRight;
    }

    public void setShooting(InteractionHand hand, boolean value)
    {
        if (hand == InteractionHand.OFF_HAND)
            isShootingLeft = value;
        else if (hand == InteractionHand.MAIN_HAND)
            isShootingRight = value;
    }

    public GunFuse getGunFuse(InteractionHand hand)
    {
        return hand == InteractionHand.OFF_HAND ? gunFuseLeft : gunFuseRight;
    }

    public int getBurstRoundsRemaining(InteractionHand hand)
    {
        return hand == InteractionHand.OFF_HAND ? burstRoundsRemainingLeft : burstRoundsRemainingRight;
    }

    public void setBurstRoundsRemaining(InteractionHand hand, int value)
    {
        if (hand == InteractionHand.OFF_HAND)
            burstRoundsRemainingLeft = value;
        else if (hand == InteractionHand.MAIN_HAND)
            burstRoundsRemainingRight = value;
    }

    /** Advances transient gun state once per player tick, retaining firing carry and clearing completed reloads. */
    void tickGunCooldowns()
    {
        secondarySwitchRight = Math.max(0, secondarySwitchRight - 1);
        secondarySwitchLeft = Math.max(0, secondarySwitchLeft - 1);
        shootTimeRight = ShotCooldown.tick(shootTimeRight);
        if (ShotCooldown.isReady(shootTimeRight))
            isReloadingRight = false;

        shootTimeLeft = ShotCooldown.tick(shootTimeLeft);
        if (ShotCooldown.isReady(shootTimeLeft))
            isReloadingLeft = false;

    }

    /** Records intent without allowing a packet to overwrite server input history. */
    public void receiveGunInput(InteractionHand hand, boolean pressed)
    {
        if (pressed && !isShootKeyPressed(hand))
            pendingShootPresses.add(hand);
        setShootKeyPressed(hand, pressed);
    }

    /** A brief press released before the next tick still requests one semiautomatic shot. */
    public boolean hasShootPress(InteractionHand hand)
    {
        return pendingShootPresses.contains(hand) || isShootKeyPressed(hand) && !isPrevShootKeyPressed(hand);
    }

    public void finishGunInputTick()
    {
        isPrevShootKeyPressedLeft = isShootKeyPressedLeft;
        isPrevShootKeyPressedRight = isShootKeyPressedRight;
        pendingShootPresses.clear();
    }

    /** Checks both hands before firing and on ticks without a held gun. Stack data mutations are not switches. */
    /** Advances the warm-up, spin and cool-down sounds of a gun held in this hand; server only. */
    public void updateMinigunSounds(Player player, InteractionHand hand, MinigunSounds.Sounds sounds)
    {
        minigunSounds.update(hand, sounds, isShootKeyPressed(hand), isReloading(hand), minigunSoundOutput(player));
    }

    private static MinigunSounds.Output minigunSoundOutput(Player player)
    {
        double range = ModCommonConfig.get().gunActionSoundRange();
        return new MinigunSounds.Output()
        {
            @Override
            public void playOnce(String sound)
            {
                PacketPlaySound.sendSoundPacket(player, range, sound, false);
            }

            @Override
            public void loop(InteractionHand hand, String sound)
            {
                PacketGunLoopSound.send(player, hand, sound, range);
            }

            @Override
            public void stopLoop(InteractionHand hand)
            {
                PacketGunLoopSound.send(player, hand, null, range);
            }
        };
    }

    public void updateHeldGuns(Player player)
    {
        int selected = player.getInventory().selected;
        for (InteractionHand hand : InteractionHand.values())
        {
            ItemStack current = player.getItemInHand(hand);
            ItemStack previous = heldGunStacks.put(hand, current);
            boolean switched = previous != current || hand == InteractionHand.MAIN_HAND && selected != selectedGunSlot;
            if (switched)
            {
                gunSoundPermissions.clear(hand);
                getGunFuse(hand).putOut();
            }
            if (switched && current.getItem() instanceof GunItem gun)
            {
                if (!player.level().isClientSide && StringUtils.isNotBlank(gun.getConfigType().getEquipSound()))
                    PacketPlaySound.sendSoundPacket(player, gun.getConfigType().getIdleSoundRange(), gun.getConfigType().getEquipSound(), false);
                float switchDelay = gun.getConfigType().getSwitchDelay();
                if (switchDelay > 0F)
                    setShootTime(hand, Math.max(getShootTime(hand), switchDelay));
            }
        }
        selectedGunSlot = selected;
    }

    public void tick(Player player)
    {
        if (!player.level().isClientSide)
            updateHeldGuns(player);
        tickGunCooldowns();

        if (shootClickDelay > 0)
            shootClickDelay--;

        // Slow down minigun each tick
        minigunSpeed *= 0.9F;

        finishGunInputTick();

        if (!player.level().isClientSide)
        {
            tickIdleSounds((ServerPlayer) player);
            minigunSounds.endTick(minigunSoundOutput(player));
            MeleeBlocking.tick(player);
            tickRespawnReload((ServerPlayer) player);
            if (spawnProtectionTicks > 0)
                spawnProtectionTicks--;
            GunReloader.handlePendingReload(player.level(), (ServerPlayer) player, this);
        }

        // Snapshots exist for the server's lag-compensated hit detection, so the client keeps none:
        // a bullet there is only a visual, and both it and the melee sweep fall back to the plain
        // hitbox when a snapshot is missing. This is one snapshot per player per tick not built.
        if (player.level().isClientSide)
            return;

        // Move all snapshots along one place
        System.arraycopy(snapshots, 0, snapshots, 1, snapshots.length - 2 + 1);
        // Take new snapshot
        snapshots[0] = new PlayerSnapshot(player);
    }

    /** Keeps each hand's idle playback tied to its held, powered-on gun, including ticks with no gun held. */
    private void tickIdleSounds(ServerPlayer player)
    {
        for (InteractionHand hand : InteractionHand.values())
        {
            ItemStack stack = player.getItemInHand(hand);
            GunType type = stack.getItem() instanceof GunItem gun ? gun.getConfigType() : null;
            boolean audible = player.isAlive() && type != null && StringUtils.isNotBlank(type.getIdleSound()) && !type.isPoweredOff(stack);
            ItemStack previous = idleSoundStacks.get(hand);
            if (previous != null && (previous != stack || !audible))
            {
                PacketHandler.sendToDimension(player.level().dimension(), new PacketCancelSound(getIdleSoundId(hand)));
                idleSoundStacks.remove(hand);
                setIdleSoundDelay(hand, 0);
            }
            if (!audible)
                continue;

            idleSoundStacks.put(hand, stack);
            int delay = getIdleSoundDelay(hand);
            if (delay <= 0)
            {
                UUID soundId = getIdleSoundId(hand);
                PacketHandler.sendToDimension(player.level().dimension(), new PacketCancelSound(soundId));
                PacketPlaySound.sendSoundPacket(player, type.getIdleSoundRange(), type.getIdleSound(), false, false, true, soundId);
                delay = type.getIdleSoundLength();
            }
            setIdleSoundDelay(hand, Math.max(0, delay - 1));
        }
    }

    /** Reloads the gun a player respawned holding, as 1.7.10 did five ticks after a Teams respawn. */
    private void tickRespawnReload(ServerPlayer player)
    {
        if (respawnReloadTicks <= 0 || --respawnReloadTicks > 0)
            return;
        ItemStack stack = player.getMainHandItem();
        if (stack.getItem() instanceof GunItem gunItem)
            gunItem.getGunItemHandler().doPlayerReload(player.serverLevel(), player, this, stack, InteractionHand.MAIN_HAND, false);
    }

    public Optional<PendingReload> getPendingReload()
    {
        return Optional.ofNullable(pendingReload);
    }

    public void clearPendingReload()
    {
        pendingReload = null;
    }

    public boolean queuePendingReload(PendingReload pr)
    {
        if (pendingReload != null)
            return false;

        pendingReload = pr;
        return true;
    }

    public void resetScore()
    {
        score = zombieScore = kills = deaths = 0;
        team = newTeam = null;
        playerClass = newPlayerClass = null;
        playerClassSkin = -1;
        classSpecies = null;
        uniform = newUniform = "";
    }

    public void applyPendingTeamSelection()
    {
        team = newTeam;
        setPlayerClass(newPlayerClass);
        uniform = newUniform;
    }

    /** Queues a class in the uniform its wearer's team is issued. */
    public void setNewPlayerClass(PlayerClass selectedClass)
    {
        choosePlayerClass(selectedClass, "");
    }

    /** Queues a class in a uniform variant or set of the player's choice; a blank one leaves it to the team. */
    public void choosePlayerClass(PlayerClass selectedClass, String chosenUniform)
    {
        newPlayerClass = selectedClass;
        newUniform = chosenUniform;
    }

    /** Applies a class and chooses its skin once, including when respawning as the same class. */
    public void setPlayerClass(PlayerClass selectedClass)
    {
        playerClass = selectedClass;
        classSpecies = null;
        uniform = "";
        int count = selectedClass == null ? 0 : selectedClass.getSkinOverrideVariants().size();
        playerClassSkin = count == 0 ? -1 : ThreadLocalRandom.current().nextInt(count);
    }

    /** Whether this player is shown in the skin of their class: it has one, and the player wants to wear it. */
    public boolean wearsClassSkin()
    {
        return classSkinWanted && playerClass != null && playerClassSkin >= 0;
    }

    public static void removeServerData(UUID playerId)
    {
        serverSideData.remove(playerId);
    }

    /**
     * Whether a reload by this player combines the unloaded ammo with damaged ammo in the inventory.
     * The player can opt out, but the server can also forbid it for everyone.
     */
    public boolean shouldCombineAmmoOnReload()
    {
        return ModCommonConfig.get().combineAmmoOnReload() && (combineAmmoOnReloadPreference == null || combineAmmoOnReloadPreference);
    }

    /** Whether a reload by this player puts the unloaded ammo in the upper inventory first. */
    public boolean shouldPutAmmoToUpperInventoryOnReload()
    {
        return ammoToUpperInventoryOnReloadPreference != null ? ammoToUpperInventoryOnReloadPreference : ModCommonConfig.get().ammoToUpperInventoryOnReload();
    }

    /**
     * Whether a compatible ammo stack in this player's offhand decides which ammo type their reload uses.
     * The player can opt out, but the server can also forbid it for everyone.
     */
    public boolean shouldPreferOffhandAmmoOnReload()
    {
        return ModCommonConfig.preferOffhandAmmoOnReload() && (preferOffhandAmmoOnReloadPreference == null || preferOffhandAmmoOnReloadPreference);
    }

    public void playerKilled()
    {
        isShootingRight = isShootingLeft = false;
        isShootKeyPressedRight = isShootKeyPressedLeft = false;
        finishGunInputTick();
        heldGunStacks.clear();
        for (InteractionHand hand : InteractionHand.values())
        {
            gunSoundPermissions.clear(hand);
            getGunFuse(hand).putOut();
        }
        // Clients stop the spin loop of a dead entity themselves.
        minigunSounds.reset();
        // Nobody keeps aiming through their own death: the client stops sending scope
        // state once it is out of the world, so the end of it has to be assumed here.
        scoped = false;
        shownAiming = false;
        bleeding.reset();
        snapshots = new PlayerSnapshot[PlayerSnapshot.NUM_PLAYER_SNAPSHOTS];
    }

    /**
     * @param reloadTime
     *            how long the reload itself takes, which drives the animation
     */
    public void doGunReload(InteractionHand hand, float reloadTime)
    {
        // Overlap reloading with the cooldown already left from the shot. Do not restart a full cadence.
        // Block both hands for the reload, preserving any longer cooldown each hand already has.
        shootTimeRight = Math.max(shootTimeRight, reloadTime);
        shootTimeLeft = Math.max(shootTimeLeft, reloadTime);
        setReloading(hand, true);
        setBurstRoundsRemaining(hand, 0);
    }

    public void doMelee(Player player, MeleeSwing swing)
    {
        currentMeleeSwing = swing;
        meleeProgress = 0;
        meleeLength = swing.time();
        lastMeleePositions = new Vector3f[swing.damagePoints().size()];
        if (!swing.hasPath())
            return;

        for (int k = 0; k < swing.damagePoints().size(); k++)
        {
            Vector3f meleeDamagePoint = JomlUtils.fromFlansVector(swing.damagePoints().get(k));
            // Do a raytrace from the prev pos to the current pos and attack anything in the way
            Vector3f nextPos = JomlUtils.fromFlansVector(swing.path().get(0));
            Vector3f nextAngles = JomlUtils.fromFlansVector(swing.pathAngles().get(0));
            RotatedAxes nextAxes = new RotatedAxes(-nextAngles.y, -nextAngles.z, nextAngles.x);

            Vector3f nextPosInPlayerCoords = new RotatedAxes(player.getYRot() + 90F, player.getXRot(), 0F).findLocalVectorGlobally(nextAxes.findLocalVectorGlobally(meleeDamagePoint));
            nextPosInPlayerCoords.add(nextPos);

            lastMeleePositions[k] = new Vector3f((float) (player.getX() + nextPosInPlayerCoords.x), (float) (player.getEyeY() + nextPosInPlayerCoords.y),
                (float) (player.getZ() + nextPosInPlayerCoords.z));
        }
    }

}
