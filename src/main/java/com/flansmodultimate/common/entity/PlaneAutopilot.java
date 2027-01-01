package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansModSounds;
import com.flansmodultimate.api.driveables.AutopilotEnd;
import com.flansmodultimate.api.driveables.AutopilotGoal;
import com.flansmodultimate.api.driveables.AutopilotGoals;
import com.flansmodultimate.api.driveables.LandingPlace;
import com.flansmodultimate.api.driveables.LandingPlaces;
import com.flansmodultimate.common.driveables.DriveableInput;
import com.flansmodultimate.common.driveables.autopilot.Autopilot;
import com.flansmodultimate.common.driveables.autopilot.Autopilot.Orders;
import com.flansmodultimate.common.driveables.autopilot.Autopilot.Search;
import com.flansmodultimate.common.driveables.autopilot.Autopilot.Step;
import com.flansmodultimate.common.driveables.autopilot.ControlTakeover;
import com.flansmodultimate.common.driveables.autopilot.FlightHull;
import com.flansmodultimate.common.driveables.autopilot.FlightHull.Leg;
import com.flansmodultimate.common.driveables.autopilot.FlightHull.Part;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Spot;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The autopilot of one aircraft while it flies: what {@link Autopilot} has to know of the world, and what it does to the aircraft. Server side. */
final class PlaneAutopilot implements Autopilot.Surroundings
{
    private static final List<AutopilotGoals> GOALS = new ArrayList<>();
    private static final TicketType<ChunkPos> TICKET = TicketType.create("flansmodultimate_autopilot", Comparator.comparingLong(ChunkPos::toLong), 60);
    private static final int TICKET_INTERVAL = 10;
    /** Keeps the chunks right around the ticket simulated. */
    private static final int TICKET_DISTANCE = 3;
    private static final double TICKET_SPACING = 32D;
    /** Of a landing place around which the ground below a large hull is kept loaded, beyond the reach of that hull. */
    private static final double PLACE_DISTANCE = 512D;
    /** How far ahead the area is loaded: a little more than the two seconds the autopilot looks ahead. */
    private static final int AHEAD_TICKS = 60;
    /** Blocks around the goal looked at first. */
    private static final int FIRST_RADIUS = 48;
    private static final long SEARCH_NANOS = 1_000_000L;
    private static final int LOADING_TICKS = 600;
    private static final int BORDER_MARGIN = 64;
    private static final int DISPLAY_INTERVAL = 10;
    private static final int GEAR_CLEARANCE = 3;
    private static final String TEXT = "message.flansmodultimate.autopilot.";
    private static final String DISPLAY = "gui.flansmodultimate.autopilot.";
    /** Controls that do something once when they are pressed. */
    private static final int SWITCHES = DriveableInput.TOGGLE_AIR_BRAKE | DriveableInput.TOGGLE_AFTERBURNER | DriveableInput.TOGGLE_GEAR | DriveableInput.TOGGLE_MODE | DriveableInput.HOVER
        | DriveableInput.TRIM;

    private final Plane plane;
    private final PlaneType type;
    @Getter
    private final AutopilotGoal goal;
    private final FlightHull hull;
    @Getter
    private final Autopilot pilot;
    private final ControlTakeover takeover;
    private int ticks;
    private int controls;

    @Nullable
    private Spot place;
    @Nullable
    private LandingSearch search;
    @Nullable
    private WorldTerrain terrain;
    private int searchRadius = FIRST_RADIUS;
    private int loadedChunks;
    private int loadingSince;

    PlaneAutopilot(Plane plane, PlaneType type, AutopilotGoal goal)
    {
        this.plane = plane;
        this.type = type;
        this.goal = goal;
        hull = FlightHull.of(type);
        pilot = new Autopilot(goal, hull);
        takeover = new ControlTakeover(plane.getInputMask(), plane.getFlightPitchControl(), plane.getFlightRollControl());
        if (goal instanceof AutopilotGoal.Land)
            LandingPlaces.get(level(), plane.getUUID()).ifPresent(reserved -> place = spotOf(reserved));
    }

    /** @return whether it is on its way out of the atmosphere */
    boolean isClimbing()
    {
        return goal instanceof AutopilotGoal.Climb;
    }

    // Goals of addons

    static void addGoals(AutopilotGoals goals)
    {
        GOALS.add(goals);
    }

    static AutopilotGoals.Choice choose(Plane plane, Player player, boolean held)
    {
        for (AutopilotGoals goals : GOALS)
        {
            AutopilotGoals.Choice choice = goals.choose(plane, player, held).orElse(null);
            if (choice != null)
                return choice;
        }
        return plane.isSupportedByGround() ? AutopilotGoals.Choice.refuse(Component.translatable(TEXT + "on_ground"))
            : AutopilotGoals.Choice.of(new AutopilotGoal.LandBelow(Component.translatable(DISPLAY + "below")));
    }

    /** @return where an aircraft in another world flies to get to its owner, or null if it cannot */
    @Nullable
    static AutopilotGoal wayToOwner(ServerLevel from, Player owner)
    {
        for (AutopilotGoals goals : GOALS)
        {
            AutopilotGoal goal = goals.wayToOwner(from, owner).orElse(null);
            if (goal != null)
                return goal;
        }
        return null;
    }

    static void ended(Plane plane, AutopilotGoal goal, AutopilotEnd end)
    {
        for (AutopilotGoals goals : GOALS)
            goals.ended(plane, goal, end);
    }

    /** Tells everybody aboard, wherever they are in the aircraft. */
    static void tell(Plane plane, Component message)
    {
        for (Seat seat : plane.getSeats())
        {
            if (seat != null && seat.getRiddenByEntity() instanceof Player player)
                player.displayClientMessage(message, true);
        }
        for (AutopilotGoals goals : GOALS)
            goals.tell(plane, message);
    }

    private static boolean hasCrew(Plane plane)
    {
        if (plane.hasRider() || plane.isComingToOwner())
            return true;
        for (AutopilotGoals goals : GOALS)
        {
            if (goals.hasCrew(plane))
                return true;
        }
        return false;
    }

    // Flying

    /** @return whether these controls of the pilot take the aircraft over */
    boolean isTakenOver(int mask, float pitch, float roll, boolean mouseControl)
    {
        return takeover.takes(mask, pitch, roll, mouseControl);
    }

    /** @return the controls of a pilot who does not fly, with those of the autopilot in place of theirs */
    int merge(int mask)
    {
        return mask & ~ControlTakeover.CONTROLS | controls;
    }

    /** @return the controls of a pilot who just took over, without the switch that did it */
    static int withoutSwitches(int mask)
    {
        return mask & ~SWITCHES;
    }

    static Component unavailable()
    {
        return Component.translatable(TEXT + "unavailable");
    }

    /** @param freeFuel whether the flight takes no fuel @return why an aircraft cannot start its autopilot now, or null if it can */
    @Nullable
    static Component refusal(Plane plane, boolean freeFuel)
    {
        PlaneType type = plane.getPlaneType();
        if (type == null || !plane.hasAutopilot() || plane.isHeld())
            return unavailable();
        if (!ModCommonConfig.autopilot())
            return Component.translatable(TEXT + "disabled");
        if (!plane.isFlyable(type))
            return Component.translatable(TEXT + "cannot_fly");
        if (plane.isEngineShotOut() || plane.isEngineDisabled())
            return Component.translatable(TEXT + "start_no_engine");
        if (!plane.hasFuelForEngine(freeFuel))
            return Component.translatable(TEXT + "start_no_fuel");
        return plane.isSupportedByGround() ? roof(plane, type) : null;
    }

    /** Decides on the controls of this tick. */
    void tick()
    {
        AutopilotEnd fault = fault();
        if (fault != null)
        {
            plane.endAutopilot(fault);
            return;
        }
        if (ticks % TICKET_INTERVAL == 0)
        {
            loadWay();
            if (place != null)
                LandingPlaces.reserve(level(), plane.getUUID(), placeOf(place));
        }
        Orders orders = pilot.tick(flight(), this);
        for (Autopilot.Action action : orders.actions())
            act(action);
        controls = DriveableInput.forControls(orders.controls());
        plane.setInputMask(merge(plane.getInputMask()));
        plane.setFlightControls(0F, 0F, plane.isMouseControlEnabled());
        if (ticks++ % DISPLAY_INTERVAL == 0)
            plane.setAutopilotText(display());
        if (orders.end() != null)
            plane.endAutopilot(orders.end());
    }

    @Nullable
    private AutopilotEnd fault()
    {
        if (!hasCrew(plane))
            return AutopilotEnd.ABANDONED;
        if (!plane.isFlyable(type))
            return AutopilotEnd.CANNOT_FLY;
        if (pilot.getStep() == Step.SINKING)
            return null;
        if (plane.isEngineShotOut() || plane.isEngineDisabled())
            return AutopilotEnd.NO_ENGINE;
        return plane.hasFuelForEngine() ? null : AutopilotEnd.NO_FUEL;
    }

    private Autopilot.Flight flight()
    {
        return new Autopilot.Flight(plane.position(), plane.getDeltaMovement(), plane.flightForwardVector(), plane.flightUpVector(), plane.getThrottle(), plane.getHoverState(),
            plane.isSupportedByGround() || plane.onGround(), plane.currentTopSpeed(type), Plane.requiredTakeoffSpeed(type), plane.throttleResponse(type));
    }

    private void act(Autopilot.Action action)
    {
        switch (action)
        {
            case LIFT_OFF -> plane.beginLiftOff();
            case HOVER -> plane.beginHover();
            case FLY -> plane.beginStart(type);
            case GEAR_UP -> moveGear(false);
            case GEAR_DOWN -> moveGear(true);
            case ENGINE_OFF -> plane.stopEngine();
        }
    }

    private void moveGear(boolean down)
    {
        if (type.isHasGear() && plane.isGearDeployed() != down && !plane.isNearGround(GEAR_CLEARANCE))
            plane.setGearDeployed(down);
    }

    private ServerLevel level()
    {
        return (ServerLevel) plane.level();
    }

    /** Keeps the aircraft and the area it reaches next loaded, also when nobody sits outside to load it. */
    private void loadWay()
    {
        // A level without players stops ticking its entities after 300 ticks.
        level().resetEmptyTime();
        Vec3 velocity = plane.getDeltaMovement();
        double reach = Autopilot.stop(velocity).horizontalDistance() + velocity.horizontalDistance() * AHEAD_TICKS + TICKET_SPACING + (isWide() ? hull.halfLength() : 0D);
        Vec3 ahead = velocity.horizontalDistance() < 0.01D ? plane.flightForwardVector() : velocity;
        double length = Math.max(1.0E-4D, ahead.horizontalDistance());
        for (double distance = 0D; distance <= reach; distance += TICKET_SPACING)
        {
            ChunkPos chunk = new ChunkPos(BlockPos.containing(plane.getX() + ahead.x / length * distance, 0D, plane.getZ() + ahead.z / length * distance));
            level().getChunkSource().addRegionTicket(TICKET, chunk, TICKET_DISTANCE, chunk);
        }
        loadPlace();
    }

    /** @return whether the hull reaches beyond the chunks a ticket keeps loaded around it */
    private boolean isWide()
    {
        return hull.radius() > TICKET_DISTANCE * 16D;
    }

    /** Keeps all of the ground loaded that a hull comes down on, where it reaches beyond the area loaded anyway. Ground that is not loaded cannot be judged. */
    private void loadPlace()
    {
        if (place == null || !isWide() || goal instanceof AutopilotGoal.Descend
            || Math.hypot(plane.getX() - place.x(), plane.getZ() - place.z()) > hull.radius() + PLACE_DISTANCE)
            return;
        for (ChunkPos chunk : hull.chunksBelow(place.x(), place.z(), place.heading()))
            level().getChunkSource().addRegionTicket(TICKET, chunk, 0, chunk);
    }

    private Component display()
    {
        long remaining = Math.round(pilot.remaining());
        if (goal instanceof AutopilotGoal.Climb)
            return Component.translatable(DISPLAY + "climb", goal.name(), Math.round(plane.getY()));
        if (goal instanceof AutopilotGoal.Turn)
            return Component.translatable(DISPLAY + "turn", goal.name());
        if (pilot.getStep() == Step.SINKING)
            return Component.translatable(DISPLAY + "sinking", remaining);
        if (place == null)
            return Component.translatable(DISPLAY + "looking");
        return Component.translatable(DISPLAY + "way", goal.name(), remaining >= 100L ? remaining / 10L * 10L : remaining);
    }

    // What the autopilot knows of the world

    @Override
    public double surface(double x, double z)
    {
        LevelChunk chunk = level().getChunkSource().getChunkNow(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
        if (chunk == null)
            return Double.NaN;
        int highest = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x) & 15, Mth.floor(z) & 15);
        // The bottom of an empty orbit is nothing to fly into.
        return highest < level().getMinBuildHeight() ? Double.NEGATIVE_INFINITY : highest + 1D;
    }

    @Override
    public boolean isInsideBorder(double x, double z)
    {
        return level().getWorldBorder().getDistanceToBorder(x, z) >= BORDER_MARGIN;
    }

    @Override
    public Search search(double x, double z)
    {
        ServerLevel ground = goalLevel();
        if (ground == null)
            return Search.NOTHING;
        if (search == null)
        {
            LandingPlace known = LandingPlaces.find(ground, plane, new Vec3(x, 0D, z), ModCommonConfig.autopilotSearchRadius()).orElse(null);
            if (known != null)
                return take(spotOf(known));
            if (!isLoaded(ground, x, z))
                return ticks - loadingSince > LOADING_TICKS ? Search.NOT_LOADED : Search.LOOKING;
            terrain = new WorldTerrain(ground);
            search = new LandingSearch(hull, x, z, searchRadius(), Mth.wrapDegrees(plane.getEntityFacingYaw()), spot -> isUntaken(ground, spot));
        }
        if (ticks % TICKET_INTERVAL == 0)
            load(ground, x, z);
        if (!search.run(terrain, SEARCH_NANOS))
            return Search.LOOKING;
        Spot found = search.getFound();
        search = null;
        if (found != null)
            return take(found);
        if (searchRadius() >= ModCommonConfig.autopilotSearchRadius())
            return Search.NOTHING;
        searchRadius = ModCommonConfig.autopilotSearchRadius();
        loadingSince = ticks;
        return Search.LOOKING;
    }

    private int searchRadius()
    {
        return Math.min(searchRadius, ModCommonConfig.autopilotSearchRadius());
    }

    private Search take(Spot spot)
    {
        place = spot;
        LandingPlaces.reserve(level(), plane.getUUID(), placeOf(spot));
        return Search.FOUND;
    }

    @Nullable
    private ServerLevel goalLevel()
    {
        return goal instanceof AutopilotGoal.Descend descend ? level().getServer().getLevel(descend.ground()) : level();
    }

    private int chunksAround()
    {
        return Mth.ceil((searchRadius() + hull.radius()) / 16D) + 1;
    }

    private void load(ServerLevel ground, double x, double z)
    {
        ChunkPos centre = new ChunkPos(BlockPos.containing(x, 0D, z));
        int around = chunksAround();
        if (!isWide())
        {
            ground.getChunkSource().addRegionTicket(TICKET, centre, around, centre);
            return;
        }
        // One ticket reaches 33 chunks at most, which a warship needs more than, and would let all of them tick.
        ChunkPos.rangeClosed(centre, around).forEach(chunk -> ground.getChunkSource().addRegionTicket(TICKET, chunk, 0, chunk));
    }

    /** @return whether all of the area to look at is loaded, after asking for it */
    private boolean isLoaded(ServerLevel ground, double x, double z)
    {
        if (ticks % TICKET_INTERVAL != 0)
            return false;
        load(ground, x, z);
        ChunkPos centre = new ChunkPos(BlockPos.containing(x, 0D, z));
        int around = chunksAround();
        int loaded = 0;
        for (int i = -around; i <= around; i++)
        {
            for (int j = -around; j <= around; j++)
            {
                if (ground.getChunkSource().getChunkNow(centre.x + i, centre.z + j) != null)
                    loaded++;
            }
        }
        if (loaded != loadedChunks)
            loadingSince = ticks;
        loadedChunks = loaded;
        return loaded == (2 * around + 1) * (2 * around + 1);
    }

    @Override
    @Nullable
    public Spot place()
    {
        return place;
    }

    @Override
    public boolean isPlaceFree()
    {
        return place != null && LandingSearch.fits(hull, new WorldTerrain(level()), place) && isUntaken(level(), place);
    }

    @Override
    public void forgetPlace()
    {
        place = null;
        LandingPlaces.release(plane.getUUID());
    }

    private Spot spotOf(LandingPlace landing)
    {
        return new Spot(landing.position().x, landing.position().y - hull.legBottom(), landing.position().z, landing.heading());
    }

    private LandingPlace placeOf(Spot spot)
    {
        ServerLevel ground = goalLevel();
        return new LandingPlace(ground == null ? level().dimension() : ground.dimension(), new Vec3(spot.x(), spot.y() + hull.legBottom(), spot.z()), spot.heading(), hull.radius() * 2D);
    }

    /** @return whether a place is inside the border, reserved for nobody else and nobody is where the aircraft comes down */
    private boolean isUntaken(ServerLevel ground, Spot spot)
    {
        if (ground.getWorldBorder().getDistanceToBorder(spot.x(), spot.z()) < BORDER_MARGIN + hull.radius() || !LandingPlaces.isFree(ground, placeOf(spot), plane.getUUID()))
            return false;
        double reach = hull.radius();
        AABB room = new AABB(spot.x() - reach, spot.y() + hull.legBottom(), spot.z() - reach, spot.x() + reach, spot.y() + Autopilot.OPEN_SKY / 16D, spot.z() + reach);
        for (Entity entity : ground.getEntities(plane, room, entity -> entity instanceof Driveable || entity instanceof LivingEntity))
        {
            if (entity.getRootVehicle() != plane && !(entity.getRootVehicle() instanceof Seat seat && seat.getDriveable() == plane) && isUnderHull(spot, entity))
                return false;
        }
        return true;
    }

    private boolean isUnderHull(Spot spot, Entity entity)
    {
        double aheadX = -Math.sin(spot.heading() * Mth.DEG_TO_RAD);
        double aheadZ = Math.cos(spot.heading() * Mth.DEG_TO_RAD);
        double x = entity.getX() - spot.x();
        double z = entity.getZ() - spot.z();
        double ahead = x * aheadX + z * aheadZ;
        double side = z * aheadX - x * aheadZ;
        boolean vehicle = entity instanceof Driveable driveable && driveable.getConfigType() != null;
        double wide = vehicle ? FlightHull.of(((Driveable) entity).getConfigType()).radius() : entity.getBbWidth() / 2D;
        double bottom = entity.getY() - spot.y();
        double top = bottom + entity.getBbHeight();
        for (Part part : hull.parts())
        {
            boolean below = ahead > part.minAhead() - wide && ahead < part.maxAhead() + wide && side > part.minSide() - wide && side < part.maxSide() + wide;
            if (below && (vehicle || top > part.bottom() - 0.5D && bottom < part.top()))
                return true;
        }
        for (Leg leg : hull.legs())
        {
            if (Math.hypot(ahead - leg.ahead(), side - leg.side()) < wide + 1D)
                return true;
        }
        return false;
    }

    // Starting and ending

    /** @return why the aircraft cannot start from the ground here, or null */
    @Nullable
    static Component roof(Plane plane, PlaneType type)
    {
        if (!(plane.level() instanceof ServerLevel level))
            return null;
        FlightHull hull = FlightHull.of(type);
        Vec3 nose = plane.flightForwardVector();
        double length = Math.max(1.0E-4D, nose.horizontalDistance());
        double aheadX = nose.x / length;
        double aheadZ = nose.z / length;
        for (Part part : hull.parts())
        {
            for (double ahead = part.minAhead(); ahead <= part.maxAhead(); ahead += 1D)
            {
                for (double side = part.minSide(); side <= part.maxSide(); side += 1D)
                {
                    int x = Mth.floor(plane.getX() + ahead * aheadX - side * aheadZ);
                    int z = Mth.floor(plane.getZ() + ahead * aheadZ + side * aheadX);
                    if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > plane.getY() + part.top())
                        return Component.translatable(TEXT + "roof");
                }
            }
        }
        return null;
    }

    Component startMessage()
    {
        if (goal instanceof AutopilotGoal.Climb)
            return Component.translatable(TEXT + "climbing", goal.name());
        return Component.translatable(TEXT + (goal instanceof AutopilotGoal.Turn ? "turning" : "landing"), goal.name());
    }

    /** @return the message for those aboard, or null if there is nothing to say */
    @Nullable
    Component endMessage(AutopilotEnd end)
    {
        return switch (end)
        {
            case ARRIVED -> Component.translatable(TEXT + "landed");
            case TAKEN_OVER, STOPPED -> Component.translatable(TEXT + (goal instanceof AutopilotGoal.Turn ? "off_flying" : "off"));
            case ABANDONED -> null;
            case NO_FUEL -> Component.translatable(TEXT + "no_fuel");
            case NO_ENGINE -> Component.translatable(TEXT + "no_engine");
            case CANNOT_FLY -> Component.translatable(TEXT + "cannot_fly");
            case BLOCKED -> Component.translatable(TEXT + "blocked");
            case NOT_LOADED -> Component.translatable(TEXT + "not_loaded");
            case NO_PLACE -> Component.translatable(TEXT + "no_place", ModCommonConfig.autopilotSearchRadius(), goal.name());
        };
    }

    /** A short tone for whoever is aboard, so that a pilot hears when the aircraft lets go of its controls. */
    static void playTone(Plane plane, boolean start)
    {
        plane.playSoundAboard(start ? FlansModSounds.SOUND_AUTOPILOT_ON : FlansModSounds.SOUND_AUTOPILOT_OFF);
    }
}
