package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.armor.*;
import com.flansmodultimate.common.guns.ShootingHelper.HitData;
import com.flansmodultimate.common.raytracing.hits.VehiclePartHit;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.DamageStats;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** Rounds that meet a skirt of 10 mm in front of a side of 30 mm. */
class ArmourScreenTest
{
    private static final float SKIRT_MM = 10F;
    private final Entity entity = mock(Entity.class);
    private final DriveableType type = mock(DriveableType.class);
    private final BulletType bullet = mock(BulletType.class);
    private final Map<EnumDriveablePart, DriveablePart> parts = new EnumMap<>(EnumDriveablePart.class);
    private final Map<EnumDriveablePart, Float> applied = new EnumMap<>(EnumDriveablePart.class);
    private final Target target = new Target();

    private record Hit(Entity getEntity, EnumDriveablePart getPart) implements VehiclePartHit
    {
        @Override
        public Vec3 getHitPosition()
        {
            return Vec3.ZERO;
        }

        @Override
        public Vec3 getLocalProjectileDirection()
        {
            return new Vec3(1D, 0D, 0D);
        }

        @Override
        public EnumArmorFacing getFacing()
        {
            return EnumArmorFacing.LEFT;
        }
    }

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        Level level = mock(Level.class);
        when(entity.level()).thenReturn(level);
        when(type.getResolvedHealth()).thenReturn(VehicleHealthScaler.resolve(false, null, Map.of(), 1F));
        DamageStats damage = new DamageStats();
        damage.setDamageVsVehicles(100F);
        damage.setDamage(100F);
        when(bullet.getDamage()).thenReturn(damage);
        when(bullet.getExplosiveMass()).thenReturn(1F);
        for (EnumDriveablePart part : List.of(EnumDriveablePart.LEFT_SKIRT, EnumDriveablePart.CORE))
            parts.put(part, mock(DriveablePart.class));
    }

    private HitData fire(EnumDriveablePart part, float penetration, HitData data)
    {
        when(bullet.getPenetrationAt100m(anyInt())).thenReturn(penetration);
        return VehicleProjectileImpact.hit(target, null, bullet, new Hit(entity, part), data);
    }

    private boolean struckHard(EnumDriveablePart part)
    {
        return applied.getOrDefault(part, 0F) > 0F;
    }

    @Test
    void aRoundThatPiercesTheSkirtLacksThePenetrationForTheSide()
    {
        HitData after = fire(EnumDriveablePart.LEFT_SKIRT, 35F, new HitData(1F, 0F, false));
        assertTrue(struckHard(EnumDriveablePart.LEFT_SKIRT));
        assertEquals(1F, after.penetratingPower(), "the skirt does not swallow the round");
        fire(EnumDriveablePart.CORE, 35F, after);
        assertFalse(struckHard(EnumDriveablePart.CORE));
    }

    @Test
    void theSameRoundPiercesTheSideWithoutASkirtAndAStrongerOneThroughIt()
    {
        fire(EnumDriveablePart.CORE, 35F, new HitData(1F, 0F, false));
        assertTrue(struckHard(EnumDriveablePart.CORE));

        applied.clear();
        fire(EnumDriveablePart.CORE, 90F, fire(EnumDriveablePart.LEFT_SKIRT, 90F, new HitData(1F, 0F, false)));
        assertTrue(struckHard(EnumDriveablePart.CORE));
    }

    @Test
    void aRoundTooWeakForTheSkirtEndsThere()
    {
        assertEquals(0F, fire(EnumDriveablePart.LEFT_SKIRT, 5F, new HitData(1F, 0F, false)).penetratingPower());
        assertFalse(struckHard(EnumDriveablePart.LEFT_SKIRT));
    }

    @Test
    void aJetReachesTheHullThroughTheSkirtAtOnce()
    {
        when(bullet.isHeat()).thenReturn(true);
        assertEquals(0F, fire(EnumDriveablePart.LEFT_SKIRT, 100F, new HitData(1F, 0F, false)).penetratingPower());
        assertTrue(struckHard(EnumDriveablePart.CORE));

        applied.clear();
        fire(EnumDriveablePart.LEFT_SKIRT, 38F, new HitData(1F, 0F, false));
        assertTrue(struckHard(EnumDriveablePart.LEFT_SKIRT));
        assertFalse(struckHard(EnumDriveablePart.CORE), "what is left of the jet does not pierce the side");
    }

    @Test
    void aShellThatBurstsOnImpactStillReachesTheHull()
    {
        when(bullet.isExplodeOnImpact()).thenReturn(true);
        assertEquals(0F, fire(EnumDriveablePart.LEFT_SKIRT, 90F, new HitData(1F, 0F, false)).penetratingPower());
        assertTrue(struckHard(EnumDriveablePart.CORE));

        applied.clear();
        fire(EnumDriveablePart.LEFT_SKIRT, 35F, new HitData(1F, 0F, false));
        assertFalse(struckHard(EnumDriveablePart.CORE));
    }

    @Test
    void aSquashHeadIsSpentOnTheSkirt()
    {
        when(bullet.isHesh()).thenReturn(true);
        assertEquals(0F, fire(EnumDriveablePart.LEFT_SKIRT, 100F, new HitData(1F, 0F, false)).penetratingPower());
        assertFalse(applied.containsKey(EnumDriveablePart.CORE));
    }

    private final class Target implements VehicleProjectileImpact.Target<Hit>
    {
        private final ResolvedVehicleArmor armor = VehicleArmorResolver.resolve(
            new VehicleArmorSpec(Map.of(EnumArmorFacing.LEFT, new ArmorPlate(30F, 0F)), Map.of(), Map.of(EnumDriveablePart.LEFT_SKIRT, new ArmorPlate(SKIRT_MM, 0F))),
            List.of(EnumDriveablePart.CORE, EnumDriveablePart.LEFT_SKIRT));

        @Override
        public DriveableType type()
        {
            return type;
        }

        @Override
        public ResolvedVehicleArmor armor()
        {
            return armor;
        }

        @Override
        public DriveablePart part(EnumDriveablePart part)
        {
            return parts.get(part);
        }

        @Override
        public boolean active(EnumDriveablePart part)
        {
            return true;
        }

        @Override
        public boolean finished()
        {
            return false;
        }

        @Override
        public boolean isScreen(EnumDriveablePart part)
        {
            return part == EnumDriveablePart.LEFT_SKIRT;
        }

        @Override
        public float piercedScreens(Set<DriveablePart> resolved, EnumDriveablePart struck, boolean shapedCharge)
        {
            return struck != EnumDriveablePart.LEFT_SKIRT && resolved.contains(parts.get(EnumDriveablePart.LEFT_SKIRT)) ? SKIRT_MM : 0F;
        }

        @Override
        public List<Hit> traceBehind(Hit hit)
        {
            return hit.getPart() == EnumDriveablePart.LEFT_SKIRT ? List.of(new Hit(entity, EnumDriveablePart.CORE)) : List.of();
        }

        @Override
        public float apply(Hit hit, VehicleProjectileImpact.Impact impact, float damage, Vec3 detonation, HitData data)
        {
            applied.merge(hit.getPart(), damage, Float::sum);
            return 0F;
        }
    }
}
