package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The parts of Tracks &amp; Rivets that rounds of both mods need, found by name because Flan's Mod is not built against
 * it. That mod offers no interface for this, so an update may rename any of them: the first failure is logged and
 * switches the whole integration off, and its tanks are then met like any other entity.
 */
final class TracksRivetsHooks
{
    static final String MOD_ID = "tracksrivets";
    private static final ResourceLocation SHELL_ID = ResourceLocation.fromNamespaceAndPath(MOD_ID, "shell");

    private static final String TANK = "tracksrivets.entity.TankEntity";
    private static final String WRECK_PIECE = "tracksrivets.entity.WreckPieceEntity";
    private static final String TANK_PART = "tracksrivets.entity.SolidPart";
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
        /** One of the boxes a tank is made of for walking on and looking at; rounds meet the tank itself. */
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

    /** A round of the other mod: metres, kilograms, metres per second and millimetres. */
    record Round(double calibre, double mass, double drag, boolean explosive, double burst)
    {}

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
                    case TANK_PART:
                        return Kind.TANK_PART;
                    case SHELL:
                        return Kind.SHELL;
                    default:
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

    private TracksRivetsHooks(ClassLoader loader) throws ReflectiveOperationException
    {
        Class<?> tank = Class.forName(TANK, false, loader);
        Class<?> piece = Class.forName(WRECK_PIECE, false, loader);
        Class<?> shell = Class.forName(SHELL, false, loader);
        Class<?> round = Class.forName(ROUND, false, loader);
        Class<?> mark = Class.forName(MARK, false, loader);
        traceTank = tank.getMethod("traceShell", Vec3.class, Vec3.class);
        hitTank = tank.getMethod("shellHit", shell, Vec3.class, Vec3.class);
        tankMarks = tank.getMethod("marks");
        standsOut = tank.getMethod("standsOut", Entity.class);
        burst = tank.getMethod("burst", ServerLevel.class, Vec3.class, Entity.class, Entity.class, boolean.class, double.class);
        tracePiece = piece.getMethod("traceShell", Vec3.class, Vec3.class);
        hitPiece = piece.getMethod("shellHit", shell, Vec3.class, Vec3.class);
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
        return kind == Kind.TANK || kind == Kind.WRECK_PIECE;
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
        return (double) call(kind(target) == Kind.TANK ? traceTank : tracePiece, target, from, to);
    }

    /** @return the velocity the round goes on with, the very object passed in when it met nothing, or null when it stopped */
    @Nullable
    Vec3 hit(Entity target, Entity shell, Vec3 at, Vec3 velocity)
    {
        return (Vec3) call(kind(target) == Kind.TANK ? hitTank : hitPiece, target, shell, at, velocity);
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
        return new Round((double) call(calibre, round), (double) call(mass, round), (double) call(drag, round), (boolean) call(explosive, round), (double) call(burstStrength, round));
    }

    /** Millimetres of plate the shell defeats at the given speed in metres per second. */
    double penetration(Entity shell, double speed)
    {
        return (double) call(penetration, null, ballistics(shell), speed);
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
    private static Object call(Method method, @Nullable Object target, Object... arguments)
    {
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
