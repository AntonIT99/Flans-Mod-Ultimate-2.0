package com.flansmodultimate.common.driveables.collision;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Makes the hulls of ships solid to one driveable, and lets it stand on them.
 *
 * <p>
 * The driveable moves with its own shapes against those of the ship, in the ship's frame: what the ship moved since the last tick
 * counts as movement of the driveable the other way, so that neither passes through the other at any speed. What stands on a
 * ship is carried by it from then on, and its velocity is the one over the deck.
 * </p>
 */
public final class HullContacts
{
    /** Closing speed from which a contact is an impact, in blocks per tick. */
    public static final double MIN_IMPACT_SPEED = 0.35D;
    private static final int IMPACT_INTERVAL = 10;
    /** How fast two hulls that got into each other are parted, in blocks per tick. */
    private static final double PART_SPEED = 0.75D;
    private static final double PART_SPEED_LARGE = 0.25D;
    /** How deep, and for how long, a driveable may be inside a hull before it is let out through it. */
    private static final double TRAPPED_DEPTH = 0.5D;
    private static final int TRAPPED_TICKS = 60;
    /** How long a driveable loaded with the world waits for the ship it stood on. */
    private static final int WAIT_TICKS = 200;
    private static final double MOVING_DECK = 1.0E-3D;
    /** Height over a hull up to which an aircraft begins to hover with the ship, and up to which it goes on doing so, in blocks. */
    private static final double HOVER_HEIGHT = 16D;
    private static final double HOVER_HEIGHT_LEAVING = 24D;
    /** Speed over a hull, in blocks per tick, above which a hovering aircraft does not join the ship, as when one flies past below it. */
    private static final double HOVER_JOIN_SPEED = 1.5D;
    private static final String NBT_DECK = "hull_deck";

    /**
     * An impact on the hull of a ship.
     *
     * @param normal
     *            direction from the hull to the driveable
     * @param velocity
     *            velocity of the driveable relative to the hull, in blocks per tick
     * @param closing
     *            share of it that led into the hull
     */
    public record Impact(Driveable hull, EnumDriveablePart ownPart, EnumDriveablePart hullPart, Vec3 normal, Vec3 velocity, double closing, Vec3 place)
    {
        /** Whether the driveable came down on the hull, rather than ran into its side. */
        public boolean isLanding()
        {
            return normal.y >= DriveableHullGeometry.MIN_SUPPORT_NORMAL_Y;
        }
    }

    /** A place on a hull that a line downwards met. Its block position is that of the block the place is in, mostly air. */
    private static final class HullHit extends BlockHitResult
    {
        private HullHit(Vec3 place)
        {
            super(place, Direction.UP, BlockPos.containing(place), false);
        }
    }

    private final Driveable self;
    /** The shapes of the driveable where it is now. Its own helper poses them only at the end of a tick, and carries others by them. */
    @Nullable
    private DriveableHullGeometry probe;
    @Nullable
    private DriveableCollisionHelper probed;
    /** The hulls around, as of a tick. */
    private List<DriveableCollisionHelper> near = List.of();
    private int nearTick = Integer.MIN_VALUE;
    /** The speed up to which these are all there are. */
    private double nearSpeed;

    /** The ship it stands on */
    @Nullable
    private DriveableCollisionHelper deck;
    /** The ship whose hull its wheels found since the last movement */
    @Nullable
    private DriveableCollisionHelper underWheels;
    /** The ship its hull stood on in the last movement */
    @Nullable
    private DriveableCollisionHelper underHull;
    /** What hit the hull in the last movement. */
    @Getter
    @Nullable
    private Impact impact;
    /** Whether the last movement met a hull at all. */
    @Getter
    private boolean touching;
    /** Velocity of the deck it landed on in the last movement; zero when it landed on none. */
    @Getter
    private Vec3 landingVelocity = Vec3.ZERO;
    private Vec3 push = Vec3.ZERO;
    private int impactCooldown;
    private int trappedTicks;
    private boolean suspended;
    @Nullable
    private UUID awaited;
    private int waited;

    public HullContacts(Driveable self)
    {
        this.self = self;
    }

    // Which hulls

    /**
     * Whether the hull of one driveable is solid to another: that of a large ship to all others, and that of a smaller one to
     * aircraft. A small one is the one that gives way, so it is none to a large ship.
     */
    public static boolean isSolidTo(@NotNull Driveable hull, @NotNull Driveable mover)
    {
        if (hull == mover || DriveableCollisionBypass.isAllEntities() || !hull.hasShapedHull())
            return false;
        boolean large = hull.hasLargeHull();
        return (large || hull.isHoverShip() && mover instanceof Plane && !mover.hasLargeHull()) && !hull.isPartOfThis(mover) && !mover.isPartOfThis(hull);
    }

    /** Whether the contact of the two is that of hulls, and no other rule may push or damage them for it. */
    public boolean isResolvedWith(@NotNull Driveable other)
    {
        return isSolidTo(other, self) || isSolidTo(self, other);
    }

    private boolean isFree()
    {
        return !(self instanceof Plane plane && plane.getCatapultTicks() > 0) && !self.noPhysics && !self.isPassenger() && !self.isCarried() && !self.isHeld() && !self.isTiedDown();
    }

    private List<DriveableCollisionHelper> near()
    {
        return near(self.getDeltaMovement().length());
    }

    private List<DriveableCollisionHelper> near(double speed)
    {
        if (nearTick == self.tickCount && speed <= nearSpeed)
            return near;
        nearTick = self.tickCount;
        // Enough for what the engine and gravity add in this tick
        nearSpeed = speed + 1D;
        near = List.of();
        DriveableCollisionWorld.LevelHulls hulls = DriveableCollisionWorld.hulls(self.level());
        if (hulls == null || !isFree())
            return near;
        double reach = self.getConfigType() == null ? 0D : self.getConfigType().getHullReach() + nearSpeed;
        AABB box = new AABB(self.position(), self.position()).inflate(reach);
        for (DriveableCollisionHelper helper : hulls.driveables())
        {
            Driveable hull = helper.owner();
            if (hull == null || hull == self || !isSolidTo(hull, self))
                continue;
            AABB swept = box.expandTowards(step(helper));
            if (!helper.geometry().mayTouch(swept.minX, swept.minY, swept.minZ, swept.maxX, swept.maxY, swept.maxZ))
                continue;
            if (near.isEmpty())
                near = new ArrayList<>(2);
            near.add(helper);
        }
        return near;
    }

    /** How far the ship moved, where the driveable is, without having carried it along. */
    private Vec3 step(DriveableCollisionHelper hull)
    {
        return hull == deck ? Vec3.ZERO : hull.geometry().hullStep(self.position());
    }

    // Movement

    /**
     * Limits the movement of a tick to what the hulls around leave. What pushes the driveable out of a hull is not part of its
     * velocity, and waits in {@link #takePush()}.
     *
     * @return the velocity it is left with
     */
    public Vec3 resolve(@Nullable DriveableCollisionHelper own, Vec3 velocity)
    {
        begin();
        if (own == null || near(velocity.length()).isEmpty())
        {
            suspended = false;
            trappedTicks = 0;
            return velocity;
        }
        DriveableHullGeometry shapes = pose(own);
        double inside = 0D;
        for (DriveableCollisionHelper hull : near())
        {
            Vec3 step = step(hull);
            double reach = velocity.length() + step.length() + push.length() + PART_SPEED + HullSweep.SKIN;
            HullSweep sweep = new HullSweep(shapes, hull.geometry(), this::meetsHulls, reach);
            if (sweep.isEmpty())
                continue;
            Vec3 offset = step.add(push);
            Vec3 out = suspended ? Vec3.ZERO : sweep.push(offset, partSpeed(hull.owner()));
            inside = Math.max(inside, sweep.deepestWayOut(offset.add(out)).length());
            if (suspended)
                continue;
            push = push.add(out);
            velocity = slide(hull, sweep, offset.add(out), velocity, step);
        }
        noteTrapped(inside);
        return velocity;
    }

    /**
     * Limits only the level part of the movement, for a wreck whose keel finds by itself what it comes down on.
     *
     * @return the velocity it is left with
     */
    public Vec3 resolveLevel(@Nullable DriveableCollisionHelper own, Vec3 velocity)
    {
        begin();
        if (own == null || near(velocity.length()).isEmpty())
            return velocity;
        DriveableHullGeometry shapes = pose(own);
        for (DriveableCollisionHelper hull : near())
        {
            Vec3 step = step(hull);
            Vec3 level = new Vec3(velocity.x - step.x, 0D, velocity.z - step.z);
            HullSweep.Slide slide = new HullSweep(shapes, hull.geometry(), this::meetsHulls, level.length() + step.length() + HullSweep.SKIN).slide(step, level);
            if (slide.contact() != null)
                velocity = new Vec3(slide.motion().x + step.x, velocity.y, slide.motion().z + step.z);
        }
        return velocity;
    }

    private void begin()
    {
        impact = null;
        touching = false;
        underHull = null;
        landingVelocity = Vec3.ZERO;
        push = Vec3.ZERO;
        if (impactCooldown > 0)
            --impactCooldown;
    }

    private Vec3 slide(DriveableCollisionHelper hull, HullSweep sweep, Vec3 offset, Vec3 velocity, Vec3 step)
    {
        Vec3 relative = velocity.subtract(step);
        HullSweep.Slide slide = sweep.slide(offset, relative);
        HullSweep.Contact contact = slide.contact();
        if (contact == null)
            return velocity;
        touching = true;
        if (slide.stands())
            underHull = hull;
        if (contact.closing() >= MIN_IMPACT_SPEED && impactCooldown == 0 && (impact == null || contact.closing() > impact.closing()))
            impact = new Impact(hull.owner(), contact.moverPart(), contact.hullPart(), contact.normal(), relative, contact.closing(), contact.place());
        return slide.motion().add(step);
    }

    /** A hull that stays this deep inside another got there by other means than flying, and is let out. Two large ones only part slowly. */
    private void noteTrapped(double inside)
    {
        trappedTicks = inside > TRAPPED_DEPTH && !self.hasLargeHull() ? trappedTicks + 1 : 0;
        if (trappedTicks >= TRAPPED_TICKS)
            suspended = true;
        else if (inside <= 0D)
            suspended = false;
    }

    private double partSpeed(Driveable hull)
    {
        if (!self.hasLargeHull())
            return PART_SPEED;
        double own = self.getImpulseMassKg();
        double other = hull.getImpulseMassKg();
        return own + other > 0D ? PART_SPEED_LARGE * 2D * other / (own + other) : PART_SPEED_LARGE;
    }

    /** Wheels stand on a deck by their suspension, and a barrel would hold the whole vehicle up. */
    private boolean meetsHulls(EnumDriveablePart part)
    {
        return !EnumDriveablePart.isWheel(part) && part != EnumDriveablePart.LEFT_TRACK && part != EnumDriveablePart.RIGHT_TRACK && !DriveableCollisionProfile.isBarrelPart(part);
    }

    private DriveableHullGeometry pose(DriveableCollisionHelper own)
    {
        if (probe == null || probed != own)
        {
            probe = own.newGeometry();
            probed = own;
        }
        own.pose(probe, self, false);
        return probe;
    }

    /** @return how far the driveable has to be moved out of a hull this tick, once */
    public Vec3 takePush()
    {
        Vec3 taken = push;
        push = Vec3.ZERO;
        return taken;
    }

    /**
     * Notes what the driveable stands on after a movement.
     *
     * @param onWheels
     *            whether its wheels carry it
     * @return whether its hull rests on that of a ship
     */
    public boolean settle(boolean onWheels)
    {
        DriveableCollisionHelper wheels = onWheels ? underWheels : null;
        DriveableCollisionHelper next = underHull != null ? underHull : wheels;
        if (next == null)
            next = hoveredOver();
        underWheels = null;
        if (next != deck)
        {
            // Over the deck, the velocity counts from it.
            if (deck != null)
                self.setDeltaMovement(self.getDeltaMovement().add(deck.geometry().hullStep(self.position())));
            Vec3 velocity = next == null ? Vec3.ZERO : next.geometry().hullStep(self.position());
            self.setDeltaMovement(self.getDeltaMovement().subtract(velocity));
            landingVelocity = velocity;
            board(next);
        }
        if (impact != null)
            impactCooldown = IMPACT_INTERVAL;
        return underHull != null;
    }

    /**
     * An aircraft that hovers close over a ship stands still over its deck, not over the ground. Else the ship would fly on below
     * one that lifts off or comes down.
     *
     * @return the ship, null for none
     */
    @Nullable
    private DriveableCollisionHelper hoveredOver()
    {
        if (!(self instanceof Plane plane) || !plane.isHovering() || plane.hasLargeHull() || !isFree())
            return null;
        if (deck != null)
            return isOver(deck, HOVER_HEIGHT_LEAVING) ? deck : null;
        if (!(plane.getControllingEntity() instanceof Player) || plane.isAutopilotActive())
            return null;
        for (DriveableCollisionHelper hull : hullsBelow(HOVER_HEIGHT))
        {
            Vec3 past = self.getDeltaMovement().subtract(hull.geometry().hullStep(self.position()));
            if (past.horizontalDistance() <= HOVER_JOIN_SPEED && isOver(hull, HOVER_HEIGHT))
                return hull;
        }
        return null;
    }

    private void board(@Nullable DriveableCollisionHelper next)
    {
        if (deck != null)
            deck.riders().remove(this);
        deck = next;
        if (deck != null)
            deck.riders().add(this);
    }

    /** Lets go of the ship, for a driveable that leaves the level or is moved by something else. */
    public void leave()
    {
        board(null);
    }

    /** Takes the driveable along with the ship it stands on, which has just moved. */
    void carry(DriveableCollisionHelper ship)
    {
        if (self.isRemoved() || !isFree() || !self.movesHere())
        {
            leave();
            return;
        }
        Vec3 step = ship.geometry().hullStep(self.position());
        float turn = ship.geometry().hullTurn();
        if (step.lengthSqr() > 1.0E-12D || Math.abs(turn) > 1.0E-3F)
            self.rideHull(step, turn);
    }

    Driveable driveable()
    {
        return self;
    }

    /** Whether it stands on a ship that moves, where only the server can tell its place on the deck. */
    public boolean isOnMovingDeck()
    {
        return deck != null && deck.geometry().hullStep(self.position()).lengthSqr() > MOVING_DECK * MOVING_DECK;
    }

    // Looking for a deck

    /**
     * @param ground
     *            what the line met of the terrain, null for nothing
     * @return that, or the hull of a ship where the line meets one before
     */
    @Nullable
    public BlockHitResult clip(Vec3 from, Vec3 to, @Nullable BlockHitResult ground)
    {
        BlockHitResult nearest = ground;
        double distance = ground == null ? Double.POSITIVE_INFINITY : from.distanceToSqr(ground.getLocation());
        for (DriveableCollisionHelper hull : near())
        {
            Vec3 step = step(hull);
            // Where the hull will be once it has taken the driveable along
            Vec3 place = suspended ? null : hull.geometry().clipSegment(from.add(step), to.add(step), 0D);
            if (place == null)
                continue;
            place = place.subtract(step);
            if (from.distanceToSqr(place) >= distance)
                continue;
            distance = from.distanceToSqr(place);
            nearest = new HullHit(place);
            underWheels = hull;
        }
        return nearest;
    }

    /** Whether there is a hull within this distance below the driveable. */
    public boolean isAbove(double distance)
    {
        for (DriveableCollisionHelper hull : hullsBelow(distance))
        {
            if (isOver(hull, distance))
                return true;
        }
        return false;
    }

    private boolean isOver(DriveableCollisionHelper hull, double distance)
    {
        Vec3 from = new Vec3(self.getX(), self.getBoundingBox().maxY, self.getZ());
        Vec3 to = new Vec3(self.getX(), self.getBoundingBox().minY - distance, self.getZ());
        return hull.geometry().clipSegment(from, to, 0D) != null;
    }

    private List<DriveableCollisionHelper> hullsBelow(double distance)
    {
        DriveableCollisionWorld.LevelHulls hulls = DriveableCollisionWorld.hulls(self.level());
        if (hulls == null)
            return List.of();
        AABB box = self.getBoundingBox().expandTowards(0D, -distance, 0D);
        return hulls.driveables().stream().filter(helper -> helper.geometry().mayTouch(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ) && helper.owner() != null && isSolidTo(helper.owner(), self)).toList();
    }

    // A ship that is not there yet

    public void save(CompoundTag tag)
    {
        UUID ship = deck != null && deck.owner() != null ? deck.owner().getUUID() : awaited;
        if (ship != null)
            tag.putUUID(NBT_DECK, ship);
    }

    public void load(CompoundTag tag)
    {
        awaited = tag.hasUUID(NBT_DECK) ? tag.getUUID(NBT_DECK) : null;
        waited = 0;
    }

    /** Whether the ship it stood on is not loaded, so that it has to stay where it is instead of falling. Server side. */
    public boolean isWaitingForDeck()
    {
        if (deck != null && deck.owner() != null && deck.owner().isRemoved())
        {
            if (deck.owner().getRemovalReason() != null && deck.owner().getRemovalReason().shouldSave())
            {
                awaited = deck.owner().getUUID();
                waited = 0;
            }
            leave();
        }
        if (awaited == null)
            return false;
        if (self.level() instanceof ServerLevel level && level.getEntity(awaited) instanceof Driveable ship && ship.getCollisionHelper() != null
            && ship.getCollisionHelper().geometry().hasActiveShapes())
        {
            board(ship.getCollisionHelper());
            awaited = null;
            return false;
        }
        if (++waited < WAIT_TICKS)
            return true;
        awaited = null;
        return false;
    }
}
