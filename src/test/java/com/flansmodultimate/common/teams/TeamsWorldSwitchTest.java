package com.flansmodultimate.common.teams;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

/** A single player opens one world after another with the same manager. */
class TeamsWorldSwitchTest
{
    private Field instance;
    private Object previous;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void keepInstance() throws ReflectiveOperationException
    {
        instance = TeamsManager.class.getDeclaredField("instance");
        instance.setAccessible(true);
        previous = instance.get(null);
    }

    @AfterEach
    void restoreInstance() throws ReflectiveOperationException
    {
        instance.set(null, previous);
    }

    @Test
    void newWorldTakesNothingFromTheWorldBefore() throws ReflectiveOperationException
    {
        TeamsManager manager = new TeamsManager();
        load(manager, playedWorld());
        assertTrue(manager.isRoundRunning());
        assertTrue(manager.isPacifism());
        assertFalse(manager.isEnabled());
        assertFalse(manager.isBulletsEnabled());
        assertEquals("Hello", manager.getMotd());

        load(manager, new CompoundTag());

        TeamsManager fresh = new TeamsManager();
        assertFalse(manager.isRoundRunning());
        assertFalse(manager.isPacifism());
        assertTrue(manager.isEnabled());
        assertTrue(manager.isBulletsEnabled());
        assertEquals(fresh.getMotd(), manager.getMotd());
        assertEquals(fresh.getExperienceMultiplier(), manager.getExperienceMultiplier());
    }

    @Test
    void settingMissingFromAnOlderWorldIsNotTakenFromTheWorldBefore() throws ReflectiveOperationException
    {
        TeamsManager manager = new TeamsManager();
        load(manager, playedWorld());

        CompoundTag older = new CompoundTag();
        older.putBoolean("round_running", true);
        load(manager, older);

        assertTrue(manager.isRoundRunning());
        assertTrue(manager.isBulletsEnabled());
    }

    private static CompoundTag playedWorld()
    {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("round_running", true);
        tag.putBoolean("enabled", false);
        tag.putBoolean("pacifism", true);
        tag.putBoolean("bullets", false);
        tag.putString("motd", "Hello");
        tag.putFloat("experience_multiplier", 3F);
        return tag;
    }

    private static void load(TeamsManager manager, CompoundTag tag) throws ReflectiveOperationException
    {
        Method load = TeamsManager.class.getDeclaredMethod("loadRuntime", CompoundTag.class);
        load.setAccessible(true);
        load.invoke(manager, tag);
    }
}
