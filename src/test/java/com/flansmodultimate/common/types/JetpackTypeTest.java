package com.flansmodultimate.common.types;

import com.flansmodultimate.FlansModSounds;
import com.flansmodultimate.common.entity.JetpackState;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The jetpack keys of armour, and how thrust, fuel and falls work out from them. */
class JetpackTypeTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "jetpack"));

    @Test
    void onlyArmourThatAsksForAJetpackHasOne()
    {
        assertNull(armor("JetpackFuel 5").getJetpack());
        JetpackType jetpack = armor("Jetpack True").getJetpack();
        assertNotNull(jetpack);
        assertEquals(FlansModSounds.SOUND_JETPACK, jetpack.getSound());
        assertEquals(1, jetpack.getNozzles().size());
    }

    @Test
    void everyKeyIsRead()
    {
        JetpackType jetpack = armor("Jetpack True", "JetpackClimbSpeed 5", "JetpackSpeed 12", "JetpackThrust 3", "JetpackFuel 4", "JetpackRechargeTime 10", "JetpackParticle smoke", "JetpackNozzle 2 -4 4",
            "JetpackNozzle -3 -4 4").getJetpack();
        assertEquals(5F, jetpack.getClimbSpeed());
        assertEquals(12F, jetpack.getFlightSpeed());
        assertEquals(3F, jetpack.getThrust());
        assertEquals(4F, jetpack.getFuelSeconds());
        assertEquals(10F, jetpack.getRechargeSeconds());
        assertEquals("smoke", jetpack.getParticle());
        assertEquals(List.of(new Vector3f(2F, -4F, 4F), new Vector3f(-3F, -4F, 4F)), jetpack.getNozzles());
    }

    @Test
    void uselessValuesFallBackToTheDefaults()
    {
        JetpackType jetpack = armor("Jetpack True", "JetpackFuel 0", "JetpackThrust -1", "JetpackNozzle a b c").getJetpack();
        assertEquals(6F, jetpack.getFuelSeconds());
        assertEquals(2F, jetpack.getThrust());
        assertEquals(1, jetpack.getNozzles().size());
    }

    @Test
    void thrustClimbsUpToItsSpeedAndNeverSlowsAFasterRise()
    {
        JetpackType jetpack = armor("Jetpack True").getJetpack();
        double speed = -0.5D;
        for (int i = 0; i < 40; i++)
            speed = jetpack.liftedSpeed(speed);
        assertEquals(8D / 20D, speed, 1e-6);
        assertEquals(1D, jetpack.liftedSpeed(1D));
    }

    @Test
    void theTankLastsAsLongAsStated()
    {
        JetpackType jetpack = armor("Jetpack True", "JetpackFuel 5", "JetpackRechargeTime 2").getJetpack();
        JetpackState state = new JetpackState();
        state.setThrusting(true);
        assertEquals(100, ticksUntil(state, jetpack, 0F), 1);
        state.setThrusting(false);
        state.tickFuel(jetpack, false, false);
        assertEquals(0F, state.getFuel(), 1e-4F);
        assertEquals(40, ticksUntil(state, jetpack, 1F), 1);
    }

    @Test
    void creativeWearersNeverRunDry()
    {
        JetpackState state = new JetpackState();
        state.setThrusting(true);
        state.tickFuel(armor("Jetpack True").getJetpack(), false, true);
        assertEquals(1F, state.getFuel());
    }

    @Test
    void thrustTakesTheDangerOutOfAFallOnceItIsSlowed()
    {
        JetpackState state = new JetpackState();
        state.setThrusting(true);
        assertEquals(20F, state.brakedFall(20F, 100D));
        assertTrue(state.brakedFall(20F, 98.5D) > 10F);
        assertTrue(state.brakedFall(20F, 98.4D) < 1F);
        assertEquals(0F, state.brakedFall(20F, 98.6D));
        state.setThrusting(false);
        assertEquals(20F, state.brakedFall(20F, 97D));
    }

    private static int ticksUntil(JetpackState state, JetpackType jetpack, float fuel)
    {
        int ticks = 0;
        while (state.getFuel() != fuel && ticks < 1000)
        {
            state.tickFuel(jetpack, true, false);
            ticks++;
        }
        return ticks;
    }

    private static ArmorType armor(String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName jetpackTest", "Name Jetpack Test", "Type Body"));
        all.addAll(List.of(lines));
        ArmorType type = new ArmorType();
        type.load(new TypeFile("jetpackTest.txt", EnumType.ARMOR, PACK, all));
        return type;
    }
}
