package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.collision.CollisionBox;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import static org.junit.jupiter.api.Assertions.*;

class DriveablePartPersistenceTest
{
    private static DriveablePart part(float health)
    {
        return new DriveablePart(EnumDriveablePart.CORE, new CollisionBox(health, 0, 0, 0, 16, 16, 16));
    }

    private static DriveablePart boxless()
    {
        return new DriveablePart(EnumDriveablePart.CORE, null);
    }

    @Test
    void raisingConfiguredHealthKeepsTheDamageFractionInsteadOfTheRawHitPoints()
    {
        DriveablePart saved = part(100F);
        saved.damage(25F, false);
        CompoundTag tag = saved.save(new CompoundTag());

        DriveablePart loaded = part(400F);
        loaded.load(tag);
        assertEquals(300F, loaded.getHealth(), 0.01F);
        assertEquals(0.75F, loaded.getHealthFraction(), 0.001F);
        assertFalse(loaded.isDestroyed());

        DriveablePart weakened = part(40F);
        weakened.load(tag);
        assertEquals(30F, weakened.getHealth(), 0.01F);
    }

    @Test
    void aDestroyedPartStaysDestroyedAcrossAHealthChange()
    {
        DriveablePart saved = part(100F);
        saved.damage(100F, false);
        assertTrue(saved.isDestroyed());

        DriveablePart loaded = part(400F);
        loaded.load(saved.save(new CompoundTag()));
        assertEquals(0F, loaded.getHealth(), 0.01F);
        assertTrue(loaded.isDestroyed());
    }

    @Test
    void aPartThatGainedAHitboxStartsWholeRatherThanDestroyed()
    {
        CompoundTag tag = boxless().save(new CompoundTag());

        DriveablePart loaded = part(250F);
        loaded.load(tag);
        assertEquals(250F, loaded.getHealth(), 0.01F);
        assertFalse(loaded.isDestroyed());
    }

    @Test
    void preFractionPayloadsKeepRawHitPointsButNeverResurrectOrDestroyWrongly()
    {
        CompoundTag intactZero = new CompoundTag();
        intactZero.putFloat("health", 0F);
        intactZero.putBoolean("dead", false);
        DriveablePart gainedHitbox = part(250F);
        gainedHitbox.load(intactZero);
        assertEquals(250F, gainedHitbox.getHealth(), 0.01F);

        CompoundTag destroyed = new CompoundTag();
        destroyed.putFloat("health", 0F);
        destroyed.putBoolean("dead", true);
        DriveablePart wreck = part(250F);
        wreck.load(destroyed);
        assertTrue(wreck.isDestroyed());

        CompoundTag damaged = new CompoundTag();
        damaged.putFloat("health", 60F);
        DriveablePart survivor = part(250F);
        survivor.load(damaged);
        assertEquals(60F, survivor.getHealth(), 0.01F);
    }

    @Test
    void theLegacyMirrorIsRescaledFromItsOwnStoredMaximum()
    {
        DriveablePart saved = part(100F);
        saved.damage(50F, false);
        CompoundTag tag = new CompoundTag();
        saved.saveLegacy(tag);

        DriveablePart loaded = part(300F);
        loaded.loadLegacy(tag);
        assertEquals(150F, loaded.getHealth(), 0.01F);

        CompoundTag withoutHitbox = new CompoundTag();
        boxless().saveLegacy(withoutHitbox);
        DriveablePart gainedHitbox = part(300F);
        gainedHitbox.loadLegacy(withoutHitbox);
        assertEquals(300F, gainedHitbox.getHealth(), 0.01F);
        assertFalse(gainedHitbox.isDestroyed());
    }

    @Test
    void preTwoPointZeroPayloadsWithoutAMaximumStillReadAsRawHitPoints()
    {
        CompoundTag tag = new CompoundTag();
        tag.putFloat("core_Health", 40F);
        DriveablePart loaded = part(300F);
        loaded.loadLegacy(tag);
        assertEquals(40F, loaded.getHealth(), 0.01F);

        CompoundTag wrecked = new CompoundTag();
        wrecked.putFloat("core_Health", 0F);
        DriveablePart wreck = part(300F);
        wreck.loadLegacy(wrecked);
        assertTrue(wreck.isDestroyed());
    }
}
