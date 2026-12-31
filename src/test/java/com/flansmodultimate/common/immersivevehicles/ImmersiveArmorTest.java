package com.flansmodultimate.common.immersivevehicles;

import org.junit.jupiter.api.Test;

import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class ImmersiveArmorTest
{
    private record Group(double armorThickness, double heatArmorThickness, int health, double damageMultiplier, double forwardsDamageMultiplier) {}
    private record Box(Group groupDef, Object definition) {}
    private record Hit(Box box) {}
    public record Damage(double amount)
    {
        public Damage(Damage original, double factor, Box box)
        {
            this(original.amount() * factor);
        }
    }

    public static final class Vehicle
    {
        private double damage;
        private double forwarded;

        public void attack(Damage hit)
        {
            forwarded += hit.amount();
        }

        public void damageCollisionBox(Box box, double amount)
        {
            damage += amount;
        }
    }

    @Test
    void stopsAtCumulativeThicknessAndDamagesPenetratedPlateOnce()
    {
        Vehicle vehicle = new Vehicle();
        Hit plate = new Hit(new Box(new Group(40, 80, 10, 2, 0), new Object()));
        TreeMap<Integer, Hit> hits = new TreeMap<>();
        hits.put(1, plate);
        hits.put(2, plate);
        ImmersiveArmor.deliver(60, false, () ->
        {
            ImmersiveArmor.penetrate(vehicle, new Damage(5), hits.values());
            return true;
        });
        assertEquals(10, vehicle.damage);
        assertEquals(2, hits.firstKey());
        ImmersiveArmor.penetrate(vehicle, new Damage(5), hits.values());
        assertEquals(1, hits.size());
        ImmersiveArmor.deliver(60, true, () ->
        {
            ImmersiveArmor.penetrate(vehicle, new Damage(5), hits.values());
            return true;
        });
        assertEquals(1, hits.size());
    }

    @Test
    void forwardingPlateStopsTheShotAndScalesDamage()
    {
        Vehicle vehicle = new Vehicle();
        TreeMap<Integer, Hit> hits = new TreeMap<>();
        hits.put(1, new Hit(new Box(new Group(40, 0, 0, 2, 0.5), new Object())));
        hits.put(2, new Hit(new Box(new Group(20, 0, 10, 1, 0), new Object())));
        ImmersiveArmor.deliver(60, false, () ->
        {
            ImmersiveArmor.penetrate(vehicle, new Damage(5), hits.values());
            return true;
        });
        assertEquals(5, vehicle.forwarded);
        assertEquals(0, vehicle.damage);
        assertTrue(hits.isEmpty());
    }

    @Test
    void onlyKineticPenetrationFallsWithSpeed()
    {
        assertEquals(50F, ImmersiveBullets.profile(100, false, 1, 2).penetrationMm());
        assertEquals(100F, ImmersiveBullets.profile(100, true, 1, 2).penetrationMm());
        assertNull(ImmersiveBullets.profile(0, false, 1, 2));
    }
}
