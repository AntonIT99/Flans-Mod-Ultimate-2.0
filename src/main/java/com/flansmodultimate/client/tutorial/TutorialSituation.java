package com.flansmodultimate.client.tutorial;

import com.flansmodultimate.FlansModBlocks;
import com.flansmodultimate.FlansModItems;
import com.flansmodultimate.client.input.GunInputState;
import com.flansmodultimate.client.particle.LockOnMarkers;
import com.flansmodultimate.client.teams.TeamsClientState;
import com.flansmodultimate.common.driveables.DriveableInput;
import com.flansmodultimate.common.entity.AAGun;
import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.HomingMissiles;
import com.flansmodultimate.common.entity.Mecha;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.guns.reload.GunReloader;
import com.flansmodultimate.common.item.AAGunItem;
import com.flansmodultimate.common.item.AttachmentItem;
import com.flansmodultimate.common.item.DriveableItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.teams.ObjectiveSnapshot;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Watches what the local player holds, places and rides, and tells which hints that calls for. It reads only what the client knows anyway. */
@Getter
final class TutorialSituation
{
    /** Any key that should set a vehicle moving. */
    private static final int DRIVE_MASK = DriveableInput.FORWARD | DriveableInput.BACKWARD | DriveableInput.ASCEND | DriveableInput.DESCEND | DriveableInput.THROTTLE_INCREASE
        | DriveableInput.THROTTLE_DECREASE;
    private static final int STUCK_TICKS = 40;
    private static final int DRIVEN_TICKS = 60;
    private static final double DAMAGED_SHARE = 0.75D;
    private static final double REPAIRED_SHARE = 0.95D;
    /** How long after an item left the hand its entity may appear and still be the one the player placed. */
    private static final int PLACING_TICKS = 40;
    private static final double PLACED_SEARCH_RANGE = 16D;
    private static final double PLACED_FORGET_RANGE = 24D;
    private static final int SLOW_CHECK_INTERVAL = 10;
    /** A fast missile is only in the air for about ten ticks. */
    private static final int MISSILE_CHECK_INTERVAL = 2;
    /** A missile or a lock is over too soon to read about, so the card outlasts it. */
    private static final int BRIEF_TICKS = 160;
    private static final Map<String, TutorialHint> GAME_TYPES = Map.of("dm", TutorialHint.ROUND_DEATHMATCH, "tdm", TutorialHint.ROUND_TEAM_DEATHMATCH, "ctf", TutorialHint.ROUND_FLAG, "dom",
        TutorialHint.ROUND_DOMINATION, "con", TutorialHint.ROUND_CONQUEST, "aslt", TutorialHint.ROUND_ASSAULT, "zom", TutorialHint.ROUND_ZOMBIES);
    /** Stands for no situation in particular: what a card says for it holds in all of them. */
    static final TutorialSituation GENERAL = new TutorialSituation();

    @Getter(AccessLevel.NONE)
    private int ticks;
    private final Set<TutorialHint> relevant = EnumSet.noneOf(TutorialHint.class);
    private final Set<TutorialHint> done = EnumSet.noneOf(TutorialHint.class);

    /** The item in either hand that one of the hints is about. */
    private ItemStack heldStack = ItemStack.EMPTY;
    @Nullable
    private InfoType heldType;
    /** The driveable the player drives, or null for passengers. */
    @Nullable
    private Driveable driven;
    /** The driveable or gun the player has just placed. */
    @Nullable
    private Entity placed;

    @Getter(AccessLevel.NONE)
    @Nullable
    private InfoType placingType;
    @Getter(AccessLevel.NONE)
    private int placingTicks;
    @Getter(AccessLevel.NONE)
    private int stuckTicks;
    @Getter(AccessLevel.NONE)
    private int drivenTicks;
    @Getter(AccessLevel.NONE)
    private int drivenId = -1;
    @Getter(AccessLevel.NONE)
    private boolean outOfAmmo;
    @Getter(AccessLevel.NONE)
    private int missileTicks;
    @Getter(AccessLevel.NONE)
    private int lockTicks;

    void update(LocalPlayer player, Predicate<TutorialHint> unseen)
    {
        ticks++;
        relevant.clear();
        done.clear();
        updateRound(player);
        // Those who wait for their team watch the round until then and handle nothing.
        if (player.isSpectator())
            return;
        updateHeldItem(player, unseen);
        updateWorkshop(player);
        updatePlaced(player, unseen);
        updateDriven(player);
        updateMissiles(unseen);
    }

    boolean isGeneral()
    {
        return this == GENERAL;
    }

    void clear()
    {
        relevant.clear();
        done.clear();
        heldStack = ItemStack.EMPTY;
        heldType = null;
        driven = null;
        placed = null;
        placingType = null;
        placingTicks = 0;
        stuckTicks = 0;
        drivenTicks = 0;
        drivenId = -1;
        outOfAmmo = false;
        missileTicks = 0;
        lockTicks = 0;
    }

    private void updateRound(LocalPlayer player)
    {
        if (TeamsClientState.isTeamChoicePending())
            relevant.add(TutorialHint.TEAMS_JOIN);
        if (!TeamsClientState.isLocalPlayerPlaying())
            return;
        done.add(TutorialHint.TEAMS_JOIN);
        TeamsClientState.gameTypeId().map(GAME_TYPES::get).ifPresent(relevant::add);
        if (TeamsClientState.usesDeployment())
            relevant.add(TutorialHint.ROUND_RESPAWN);
        if (TeamsClientState.objectives().stream().anyMatch(point -> isWithin(point, player)))
            relevant.add(TutorialHint.CAPTURE_POINT);
    }

    private static boolean isWithin(ObjectiveSnapshot point, LocalPlayer player)
    {
        return player.distanceToSqr(point.x(), point.y(), point.z()) <= (double) point.radius() * point.radius();
    }

    /** What the player holds or looks at that belongs to putting guns and ammunition together. */
    private void updateWorkshop(LocalPlayer player)
    {
        if (player.isHolding(stack -> stack.getItem() instanceof AttachmentItem))
            relevant.add(TutorialHint.ATTACHMENT_HELD);
        Block target = Minecraft.getInstance().hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? player.level().getBlockState(hit.getBlockPos()).getBlock() : null;
        if (target == FlansModBlocks.gunWorkbench.get() || player.isHolding(FlansModItems.gunWorkbenchItem.get()))
            relevant.add(TutorialHint.GUN_MODIFICATION);
        if (target == FlansModBlocks.ammoBench.get() || player.isHolding(FlansModItems.ammoBenchItem.get()))
            relevant.add(TutorialHint.AMMO_BENCH);
    }

    private void updateMissiles(Predicate<TutorialHint> unseen)
    {
        lockTicks = LockOnMarkers.isLocking() ? BRIEF_TICKS : Math.max(0, lockTicks - 1);
        if (lockTicks > 0)
            relevant.add(TutorialHint.LOCK_ON);

        missileTicks = Math.max(0, missileTicks - 1);
        if (driven == null)
            missileTicks = 0;
        else if (ticks % MISSILE_CHECK_INTERVAL == 0 && unseen.test(TutorialHint.INCOMING_MISSILE) && HomingMissiles.isAnyAfter(driven))
            missileTicks = BRIEF_TICKS;
        if (missileTicks <= 0)
            return;
        relevant.add(TutorialHint.INCOMING_MISSILE);
        if (driven.isVarFlare())
            done.add(TutorialHint.INCOMING_MISSILE);
    }

    private void updateHeldItem(LocalPlayer player, Predicate<TutorialHint> unseen)
    {
        heldStack = ItemStack.EMPTY;
        heldType = null;
        if (player.getVehicle() != null)
            return;
        for (InteractionHand hand : InteractionHand.values())
        {
            ItemStack stack = player.getItemInHand(hand);
            TutorialHint hint = hintFor(stack);
            if (hint == null)
                continue;
            heldStack = stack;
            relevant.add(hint);
            if (hint == TutorialHint.GUN_HELD)
                updateGun(player, stack, hand, unseen);
            else
                rememberForPlacing();
            return;
        }
    }

    @Nullable
    private TutorialHint hintFor(ItemStack stack)
    {
        if (stack.getItem() instanceof DriveableItem<?, ?> item)
        {
            heldType = item.getConfigType();
            return TutorialHint.VEHICLE_HELD;
        }
        if (stack.getItem() instanceof AAGunItem item)
        {
            heldType = item.getConfigType();
            return TutorialHint.DEPLOYABLE_GUN_HELD;
        }
        // Blades, bows and thrown weapons handle differently from what the hint says.
        if (!(stack.getItem() instanceof GunItem item) || !item.getConfigType().hasAmmoTypes() || item.getConfigType().isDrawn() || item.getConfigType().isThrowable())
            return null;
        heldType = item.getConfigType();
        return item.getConfigType().isDeployable() ? TutorialHint.DEPLOYABLE_GUN_HELD : TutorialHint.GUN_HELD;
    }

    private void updateGun(LocalPlayer player, ItemStack stack, InteractionHand hand, Predicate<TutorialHint> unseen)
    {
        if (GunInputState.getPrimaryFunctionState(hand).isPressed())
            done.add(TutorialHint.GUN_HELD);
        if (!unseen.test(TutorialHint.NO_AMMO))
            return;
        if (ticks % SLOW_CHECK_INTERVAL == 0)
            outOfAmmo = isOutOfAmmo(player, stack);
        (outOfAmmo ? relevant : done).add(TutorialHint.NO_AMMO);
    }

    private static boolean isOutOfAmmo(LocalPlayer player, ItemStack stack)
    {
        // Neither of these takes ammunition out of the inventory.
        if (ModCommonConfig.gunDevMode() || ModCommonConfig.get().enableDigitalAmmoSystem())
            return false;
        return stack.getItem() instanceof GunItem gun && !gun.hasLiveRounds(stack, player.level().registryAccess())
            && GunReloader.findBestSlotPreferredFirst(player.getInventory(), gun.getConfigType().getAmmoTypes(stack), null, null) < 0;
    }

    private void rememberForPlacing()
    {
        placingType = heldType;
        placingTicks = PLACING_TICKS;
    }

    private void updatePlaced(LocalPlayer player, Predicate<TutorialHint> unseen)
    {
        if (placed != null && (placed.isRemoved() || placed.level() != player.level() || placed.distanceToSqr(player) > PLACED_FORGET_RANGE * PLACED_FORGET_RANGE))
            placed = null;
        if (placingTicks > 0)
        {
            placingTicks--;
            findPlaced(player, unseen);
        }

        Entity mount = player.getVehicle();
        if (mount instanceof DeployedGun || mount instanceof AAGun)
        {
            relevant.add(TutorialHint.DEPLOYED_GUN);
            if (GunInputState.getPrimaryFunctionState(InteractionHand.MAIN_HAND).isPressed())
                done.add(TutorialHint.DEPLOYED_GUN);
        }
        else if (placed instanceof Driveable)
        {
            done.add(TutorialHint.VEHICLE_HELD);
            (mount instanceof Seat ? done : relevant).add(TutorialHint.VEHICLE_PLACED);
        }
        else if (placed != null)
        {
            done.add(TutorialHint.DEPLOYABLE_GUN_HELD);
            relevant.add(TutorialHint.DEPLOYED_GUN);
        }
    }

    /** The server alone places things, so the client recognizes its own by type, age and distance. */
    private void findPlaced(LocalPlayer player, Predicate<TutorialHint> unseen)
    {
        if (ticks % SLOW_CHECK_INTERVAL != 0 || !unseen.test(TutorialHint.VEHICLE_PLACED) && !unseen.test(TutorialHint.DEPLOYED_GUN))
            return;
        placed = player.level().getEntities(player, player.getBoundingBox().inflate(PLACED_SEARCH_RANGE), entity -> entity.tickCount <= PLACING_TICKS && placingType != null && typeOf(entity) == placingType)
            .stream().findFirst().orElse(placed);
    }

    @Nullable
    private static InfoType typeOf(Entity entity)
    {
        if (entity instanceof Driveable driveable)
            return driveable.getConfigType();
        if (entity instanceof DeployedGun gun)
            return gun.getConfigType();
        return entity instanceof AAGun gun ? gun.getConfigType() : null;
    }

    private void updateDriven(LocalPlayer player)
    {
        driven = player.getVehicle() instanceof Seat seat && seat.getDriveable() != null && seat.getDriveable().isMovementController(seat) ? seat.getDriveable() : null;
        int id = driven == null ? -1 : driven.getId();
        if (id != drivenId)
        {
            drivenId = id;
            stuckTicks = 0;
            drivenTicks = 0;
        }
        if (driven == null || driven.getConfigType() == null || driven.isWreck())
            return;

        DriveableType type = driven.getConfigType();
        boolean driving = DriveableInput.isDown(driven.getInputMask(), DRIVE_MASK);
        TutorialHint entered = enteredHint(driven, type);
        relevant.add(entered);
        if (driving && driven.isEngineActive() && ++drivenTicks >= DRIVEN_TICKS)
            done.add(entered);

        updateStuck(type, driving);
        double health = driven.getHealthShare().orElse(1D);
        if (health < DAMAGED_SHARE)
            relevant.add(TutorialHint.VEHICLE_DAMAGED);
        else if (health >= REPAIRED_SHARE)
            done.add(TutorialHint.VEHICLE_DAMAGED);
    }

    private void updateStuck(DriveableType type, boolean driving)
    {
        if (driven == null || driven.isEngineActive())
        {
            stuckTicks = 0;
            done.add(TutorialHint.VEHICLE_STUCK);
            return;
        }
        // An engine an enemy weapon has put out for a while needs neither fuel nor the engine key.
        // A submarine with an empty battery has to surface first, as its own display says.
        if (driving && !driven.isEngineDisabled() && !(driven instanceof Vehicle vehicle && vehicle.isOutOfBattery()))
            stuckTicks++;
        if (stuckTicks >= STUCK_TICKS + type.getEngineStartTime())
            relevant.add(TutorialHint.VEHICLE_STUCK);
    }

    private static TutorialHint enteredHint(Driveable driveable, DriveableType type)
    {
        if (driveable instanceof Mecha)
            return TutorialHint.MECHA_ENTERED;
        if (type.isShip())
            return TutorialHint.SHIP_ENTERED;
        if (driveable instanceof Plane)
            return type instanceof PlaneType plane && plane.isHelicopter() ? TutorialHint.HELICOPTER_ENTERED : TutorialHint.PLANE_ENTERED;
        return TutorialHint.GROUND_VEHICLE_ENTERED;
    }

    /** Whether an empty tank that is filled from the inventory is what keeps the driven vehicle from starting. Creative players need no fuel. */
    boolean isTankEmpty(LocalPlayer player)
    {
        return driven != null && driven.getConfigType() != null && driven.getConfigType().getFuelTankSize() > 0F && driven.getConfigType().isRefuelFromInventory() && driven.getFuel() <= 0F && !player.getAbilities().instabuild;
    }
}
