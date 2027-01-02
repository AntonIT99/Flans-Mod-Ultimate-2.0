package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

/**
 * The parts of Tracks &amp; Rivets that rounds of both mods need, found by name because Flan's Mod is not built against
 * it. That mod offers no interface for this, so an update may rename any of them: the first failure is logged and
 * switches the whole integration off, and its tanks are then met like any other entity. What only newer releases have is
 * looked up separately and may be absent.
 */
final class TracksRivetsHooks
{
    static final String MOD_ID = "tracksrivets";
    private static final ResourceLocation SHELL_ID = ResourceLocation.fromNamespaceAndPath(MOD_ID, "shell");

    private static final String TANK = "tracksrivets.entity.TankEntity";
    private static final String WRECK_PIECE = "tracksrivets.entity.WreckPieceEntity";
    private static final String TANK_PART = "tracksrivets.entity.SolidPart";
    private static final String PLANE_PART = "tracksrivets.entity.PlanePart";
    private static final String TRUCK_PART = "tracksrivets.entity.TruckPart";
    /** Interface of planes, lorries, towed guns, mortars and machine guns, which take shells the way tanks do. */
    private static final String BODIED = "tracksrivets.entity.Bodied";
    private static final String TRACE_SHELL = "traceShell";
    private static final String SHELL_HIT = "shellHit";
    private static final String SHELL = "tracksrivets.entity.ShellEntity";
    private static final String BALLISTICS = "tracksrivets.core.damage.Ballistics";
    private static final String ROUND = BALLISTICS + "$Round";
    private static final String MARK = "tracksrivets.core.damage.Mark";
    /** Kind of the mark a round leaves on a plate it went through. */
    private static final int HOLE = 1;

    enum Kind
    {
        OTHER,
        TANK,
        /** A gun, turret or other piece torn off a tank. */
        WRECK_PIECE,
        /** A plane, lorry, towed gun, mortar or machine gun. */
        VEHICLE,
        /** One of the boxes a tank, plane or lorry is made of for walking on and looking at; rounds meet the vehicle itself. */
        TANK_PART,
        SHELL
    }

    /** A hook that is missing or failed. */
    static final class HookException extends RuntimeException
    {
        private HookException(Throwable cause)
        {
            super(cause);
        }
    }

    /**
     * A round of the other mod: metres, kilograms, metres per second and millimetres.
     *
     * @param jet above 0 for a shaped charge: the plate its jet defeats while the round is explosive, no such figure once it is the jet
     */
    record Round(double calibre, double mass, double drag, boolean explosive, double burst, double jet)
    {
        boolean isShapedCharge()
        {
            return jet > 0D;
        }

        boolean isJet()
        {
            return jet > 0D && !explosive;
        }
    }

    /**
     * Burning fuel of a flamethrower.
     *
     * @param position where it is now, in metres
     * @param velocity in metres per second
     * @param shooter  the person who fired it
     */
    record Gulp(Vec3 position, Vec3 velocity, @Nullable Entity shooter)
    {}

    private static final ClassValue<Field[]> GULP_FIELDS = new ClassValue<>()
    {
        @Override
        protected Field[] computeValue(Class<?> type)
        {
            return Stream.of("p", "v", "who").map(name -> optional(() -> accessible(type.getDeclaredField(name)))).toArray(Field[]::new);
        }
    };
    private static final ClassValue<Kind> KINDS = new ClassValue<>()
    {
        @Override
        protected Kind computeValue(Class<?> type)
        {
            for (Class<?> parent = type; parent != null; parent = parent.getSuperclass())
            {
                switch (parent.getName())
                {
                    case TANK:
                        return Kind.TANK;
                    case WRECK_PIECE:
                        return Kind.WRECK_PIECE;
                    case TANK_PART, PLANE_PART, TRUCK_PART:
                        return Kind.TANK_PART;
                    case SHELL:
                        return Kind.SHELL;
                    default:
                        if (Arrays.stream(parent.getInterfaces()).anyMatch(face -> BODIED.equals(face.getName())))
                            return Kind.VEHICLE;
                        break;
                }
            }
            return Kind.OTHER;
        }
    };
    private static final AtomicBoolean DISABLED = new AtomicBoolean();
    private static final AtomicReference<TracksRivetsHooks> INSTANCE = new AtomicReference<>();

    private final Method traceTank;
    private final Method hitTank;
    private final Method tankMarks;
    private final Method standsOut;
    private final Method burst;
    private final Method tracePiece;
    private final Method hitPiece;
    @Nullable
    private final Method traceVehicle;
    @Nullable
    private final Method hitVehicle;
    @Nullable
    private final Method firedFrom;
    private final Field markKind;
    private final Field markBorn;
    private final Method launch;
    private final Method velocity;
    private final Method owner;
    private final Method shooter;
    private final Field shellRound;
    private final Constructor<?> newRound;
    private final Method calibre;
    private final Method mass;
    private final Method drag;
    private final Method explosive;
    private final Method burstStrength;
    private final Method penetration;
    @Nullable
    private final Method jet;
    @Nullable
    private final Field jetOrigin;
    @Nullable
    private final Method thinJet;

    private TracksRivetsHooks(ClassLoader loader) throws ReflectiveOperationException
    {
        Class<?> tank = Class.forName(TANK, false, loader);
        Class<?> piece = Class.forName(WRECK_PIECE, false, loader);
        Class<?> shell = Class.forName(SHELL, false, loader);
        Class<?> round = Class.forName(ROUND, false, loader);
        Class<?> mark = Class.forName(MARK, false, loader);
        traceTank = tank.getMethod(TRACE_SHELL, Vec3.class, Vec3.class);
        hitTank = tank.getMethod(SHELL_HIT, shell, Vec3.class, Vec3.class);
        tankMarks = tank.getMethod("marks");
        standsOut = tank.getMethod("standsOut", Entity.class);
        burst = tank.getMethod("burst", ServerLevel.class, Vec3.class, Entity.class, Entity.class, boolean.class, double.class);
        tracePiece = piece.getMethod(TRACE_SHELL, Vec3.class, Vec3.class);
        hitPiece = piece.getMethod(SHELL_HIT, shell, Vec3.class, Vec3.class);
        markKind = mark.getField("kind");
        markBorn = mark.getField("born");
        launch = shell.getMethod("launch", Vec3.class, Vec3.class, round, Entity.class);
        velocity = shell.getMethod("velocity");
        owner = shell.getMethod("owner", ServerLevel.class);
        shooter = shell.getMethod("shooter", ServerLevel.class);
        shellRound = shell.getField("round");
        newRound = round.getConstructor(String.class, double.class, double.class, double.class, double.class, boolean.class, double.class, double.class, double.class, double.class);
        calibre = round.getMethod("calibre");
        mass = round.getMethod("mass");
        drag = round.getMethod("drag");
        explosive = round.getMethod("explosive");
        burstStrength = round.getMethod("burst");
        penetration = Class.forName(BALLISTICS, false, loader).getMethod("penetration", round, double.class);

        Class<?> bodied = optional(() -> Class.forName(BODIED, false, loader));
        traceVehicle = bodied == null ? null : bodied.getMethod(TRACE_SHELL, Vec3.class, Vec3.class);
        hitVehicle = bodied == null ? null : bodied.getMethod(SHELL_HIT, shell, Vec3.class, Vec3.class);
        firedFrom = bodied == null ? null : bodied.getMethod("firedFrom", Entity.class, int.class);
        jet = optional(() -> round.getMethod("jet"));
        jetOrigin = optional(() -> accessible(shell.getDeclaredField("burstAt")));
        thinJet = optional(() -> accessible(shell.getDeclaredMethod("thin", double.class)));
    }

    /** @return what the lookup finds, or null when the installed release does not have it */
    @Nullable
    private static <T> T optional(Callable<T> lookup)
    {
        try
        {
            return lookup.call();
        }
        // Reflection reports a missing member in several ways, and none of them matters here.
        catch (Exception e)
        {
            return null;
        }
    }

    // The other mod keeps these members to its own package and offers nothing in their place.
    @SuppressWarnings("java:S3011")
    private static <T extends AccessibleObject> T accessible(T member)
    {
        member.setAccessible(true);
        return member;
    }

    static boolean isInstalled()
    {
        return !DISABLED.get() && BuiltInRegistries.ENTITY_TYPE.containsKey(SHELL_ID);
    }

    /** @return what the entity is to the other mod, {@link Kind#OTHER} once the integration is switched off */
    static Kind kind(@Nullable Entity entity)
    {
        return entity == null || DISABLED.get() ? Kind.OTHER : KINDS.get(entity.getClass());
    }

    static boolean isTarget(@Nullable Entity entity)
    {
        Kind kind = kind(entity);
        return kind == Kind.TANK || kind == Kind.WRECK_PIECE || kind == Kind.VEHICLE;
    }

    /** The hooks, looked up through the loader of one of the other mod's own entities. */
    static TracksRivetsHooks of(Entity entity)
    {
        TracksRivetsHooks known = INSTANCE.get();
        if (known != null)
            return known;
        try
        {
            TracksRivetsHooks found = new TracksRivetsHooks(entity.getClass().getClassLoader());
            INSTANCE.set(found);
            return found;
        }
        catch (ReflectiveOperationException | LinkageError e)
        {
            throw new HookException(e);
        }
    }

    static void disable(HookException failure)
    {
        if (DISABLED.compareAndSet(false, true))
            FlansLog.log.warn("Could not use the armour and ballistics of Tracks & Rivets; its tanks and shells are treated like those of any other mod", failure.getCause());
    }

    /** @return the share of the segment at which it meets the armour or a track, or a negative number when it misses */
    double trace(Entity target, Vec3 from, Vec3 to)
    {
        return (double) call(choose(target, traceTank, tracePiece, traceVehicle), target, from, to);
    }

    /** @return the velocity the round goes on with, the very object passed in when it met nothing, or null when it stopped */
    @Nullable
    Vec3 hit(Entity target, Entity shell, Vec3 at, Vec3 velocity)
    {
        return (Vec3) call(choose(target, hitTank, hitPiece, hitVehicle), target, shell, at, velocity);
    }

    @Nullable
    private static Method choose(Entity target, Method tank, Method piece, @Nullable Method vehicle)
    {
        return switch (kind(target))
        {
            case TANK -> tank;
            case VEHICLE -> vehicle;
            default -> piece;
        };
    }

    /** @return whether a shell of this owner, in flight for the given ticks, passes the vehicle because it was fired from it */
    boolean isFiredFrom(Entity vehicle, @Nullable Entity owner, int ticks)
    {
        return firedFrom != null && kind(vehicle) == Kind.VEHICLE && (boolean) call(firedFrom, vehicle, owner, ticks);
    }

    /** @return whether a round went through one of the tank's plates in the given tick */
    boolean isHoled(Entity target, long gameTime)
    {
        if (kind(target) != Kind.TANK)
            return false;
        try
        {
            for (Object mark : (List<?>) call(tankMarks, target))
            {
                if (markKind.getInt(mark) == HOLE && markBorn.getLong(mark) == gameTime)
                    return true;
            }
            return false;
        }
        catch (IllegalAccessException e)
        {
            throw new HookException(e);
        }
    }

    boolean standsOut(Entity tank, Entity rider)
    {
        return (boolean) call(standsOut, tank, rider);
    }

    /** A round that is never added to the world: it only tells the target what struck it. */
    Entity createShell(ServerLevel level, TankRound round, Vec3 at, Vec3 velocity, @Nullable Entity owner)
    {
        Entity shell = BuiltInRegistries.ENTITY_TYPE.getOptional(SHELL_ID).map(type -> type.create(level)).orElse(null);
        if (kind(shell) != Kind.SHELL)
            throw new HookException(new IllegalStateException("The shell entity is missing"));
        try
        {
            Object ballistics = newRound.newInstance("flansmodultimate", round.calibre(), velocity.length(), round.massKg(), round.penetrationMm(), false, 0D, 0D, round.burstingCharge(), 0D);
            call(launch, shell, at, velocity, ballistics, owner);
            return shell;
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            throw e instanceof HookException failure ? failure : new HookException(e);
        }
    }

    Vec3 velocity(Entity shell)
    {
        return (Vec3) call(velocity, shell);
    }

    /** The tank or person that fired the shell. */
    @Nullable
    Entity owner(Entity shell, ServerLevel level)
    {
        return (Entity) call(owner, shell, level);
    }

    /** The person who fired the shell, or the tank when it has no crew. */
    @Nullable
    Entity shooter(Entity shell, ServerLevel level)
    {
        return (Entity) call(shooter, shell, level);
    }

    Round round(Entity shell)
    {
        Object round = ballistics(shell);
        return new Round((double) call(calibre, round), (double) call(mass, round), (double) call(drag, round), (boolean) call(explosive, round), (double) call(burstStrength, round),
            jet == null ? 0D : (double) call(jet, round));
    }

    /** Millimetres of plate the shell defeats at the given speed in metres per second. */
    double penetration(Entity shell, double speed)
    {
        return (double) call(penetration, null, ballistics(shell), speed);
    }

    /** @return where the shaped charge went off whose jet the shell now is, or null for any other shell */
    @Nullable
    Vec3 jetOrigin(Entity shell)
    {
        try
        {
            return jetOrigin == null ? null : (Vec3) jetOrigin.get(shell);
        }
        catch (IllegalAccessException e)
        {
            throw new HookException(e);
        }
    }

    /** Slows the jet by what it has lost at this distance from where it formed. */
    void thinJet(Entity shell, double distance)
    {
        if (thinJet != null)
            call(thinJet, shell, distance);
    }

    /** @return the explosive of a mine or grenade in kg TNT, or 0 when it is not known */
    static double tnt(Object charge)
    {
        Double tnt = optional(() -> (Double) charge.getClass().getMethod("tnt").invoke(charge));
        return tnt == null ? 0D : tnt;
    }

    /** @return the burning fuel a flamethrower has in the air, or null when it cannot be read */
    @Nullable
    static Gulp gulp(Object gulp)
    {
        return optional(() ->
        {
            Field[] fields = GULP_FIELDS.get(gulp.getClass());
            return new Gulp(vector(fields[0].get(gulp)), vector(fields[1].get(gulp)), (Entity) fields[2].get(gulp));
        });
    }

    private static Vec3 vector(Object coordinates)
    {
        double[] values = (double[]) coordinates;
        return new Vec3(values[0], values[1], values[2]);
    }

    /** Detonates a high-explosive charge with the other mod's own effects, splinters and sound. */
    void burst(ServerLevel level, Vec3 at, Entity shell, @Nullable Entity shooter, double strength)
    {
        call(burst, null, level, at, shell, shooter, false, strength);
    }

    private Object ballistics(Entity shell)
    {
        try
        {
            return shellRound.get(shell);
        }
        catch (IllegalAccessException e)
        {
            throw new HookException(e);
        }
    }

    /** Calls a hook; one without a result returns null. */
    private static Object call(@Nullable Method method, @Nullable Object target, Object... arguments)
    {
        if (method == null)
            throw new HookException(new NoSuchMethodException("The installed release lacks a hook"));
        try
        {
            return method.invoke(target, arguments);
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            throw new HookException(e);
        }
    }
}
