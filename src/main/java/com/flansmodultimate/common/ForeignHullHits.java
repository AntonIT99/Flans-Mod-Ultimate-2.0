package com.flansmodultimate.common;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Constructor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Answers other mods' hit tests for driveables with the rotated part boxes Flan's own rounds meet, where those
 * mods would test the small upright box every entity has.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ForeignHullHits
{
    private static final AtomicBoolean WARNED = new AtomicBoolean();
    private static final ClassValue<Constructor<?>> TACZ_RESULTS = new ClassValue<>()
    {
        @Override
        protected Constructor<?> computeValue(Class<?> type)
        {
            try
            {
                return Class.forName("com.tacz.guns.entity.EntityKineticBullet$EntityResult", false, type.getClassLoader()).getConstructor(Entity.class, Vec3.class, boolean.class);
            }
            catch (ReflectiveOperationException | LinkageError e)
            {
                throw new IllegalStateException(e);
            }
        }
    };

    /** @return where the segment first meets a part box of the driveable, or null when it misses them all */
    @Nullable
    public static Vec3 clip(Driveable driveable, Vec3 start, Vec3 end)
    {
        return driveable.attackFromBullet(start, end.subtract(start)).stream().filter(DriveableHit.class::isInstance).map(DriveableHit.class::cast).findFirst().map(DriveableHit::getHitPosition)
            .orElse(null);
    }

    /**
     * Builds the result TACZ's own hit test would return for a hit at the given point.
     *
     * @param caller a TACZ class, whose loader finds the result class
     * @return the result, or null when it cannot be built and TACZ's own test should run
     */
    @Nullable
    public static Object taczResult(Class<?> caller, Entity entity, Vec3 hit)
    {
        try
        {
            return TACZ_RESULTS.get(caller).newInstance(entity, hit, false);
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            if (WARNED.compareAndSet(false, true))
                FlansLog.log.warn("Could not answer TACZ's hit test for driveables; its bullets meet their plain bounding boxes", e);
            return null;
        }
    }
}
