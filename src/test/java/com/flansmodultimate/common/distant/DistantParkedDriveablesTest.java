package com.flansmodultimate.common.distant;

import com.flansmodultimate.network.client.driveable.PacketDistantContacts;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DistantParkedDriveablesTest
{
    private static PacketDistantContacts.Contact contact(int id)
    {
        return new PacketDistantContacts.Contact(id, "spitfire", 3, 1200.5D, 64D, -830.25D, 0.4F, 0F, 0.2F, 90F, 5F, -2F, 30F, new int[] {1, 4}, false, 1F, false, true);
    }

    @Test
    void onlyAnUnloadingChunkParksADriveable()
    {
        assertTrue(DistantParkedDriveables.parksOn(Entity.RemovalReason.UNLOADED_TO_CHUNK));
        assertFalse(DistantParkedDriveables.parksOn(Entity.RemovalReason.KILLED));
        assertFalse(DistantParkedDriveables.parksOn(Entity.RemovalReason.DISCARDED));
        assertFalse(DistantParkedDriveables.parksOn(Entity.RemovalReason.UNLOADED_WITH_PLAYER));
        assertFalse(DistantParkedDriveables.parksOn(Entity.RemovalReason.CHANGED_DIMENSION));
    }

    @Test
    void parkedDriveablesStandStillUnderIdsNoLoadedEntityHas()
    {
        DistantParkedDriveables parked = new DistantParkedDriveables();
        UUID first = UUID.randomUUID();
        parked.park(first, contact(17));
        parked.park(UUID.randomUUID(), contact(17));

        List<PacketDistantContacts.Contact> contacts = new ArrayList<>();
        parked.forEach(entry -> contacts.add(entry.contact()));
        assertEquals(2, contacts.size());
        assertTrue(contacts.get(0).entityId() < 0);
        assertTrue(contacts.get(1).entityId() < 0);
        assertNotEquals(contacts.get(0).entityId(), contacts.get(1).entityId());
        assertEquals(0F, contacts.get(0).velocityX());
        assertEquals(0F, contacts.get(0).velocityZ());
        assertTrue(parked.isDirty());

        parked.forget(first);
        assertEquals(1, parked.size());
    }

    @Test
    void parkedDriveablesSurviveASave()
    {
        DistantParkedDriveables parked = new DistantParkedDriveables();
        UUID uuid = UUID.randomUUID();
        parked.park(uuid, contact(5));

        CompoundTag tag = parked.save(new CompoundTag(), null);
        DistantParkedDriveables loaded = DistantParkedDriveables.load(tag, null);

        List<DistantParkedDriveables.Parked> entries = new ArrayList<>();
        loaded.forEach(entries::add);
        assertEquals(1, entries.size());
        DistantParkedDriveables.Parked entry = entries.get(0);
        PacketDistantContacts.Contact contact = entry.contact();
        assertEquals(uuid, entry.uuid());
        assertTrue(contact.entityId() < 0);
        assertEquals("spitfire", contact.shortName());
        assertEquals(3, contact.paintjobId());
        assertEquals(1200.5D, contact.x());
        assertEquals(64D, contact.y());
        assertEquals(-830.25D, contact.z());
        assertEquals(90F, contact.yaw());
        assertEquals(5F, contact.pitch());
        assertEquals(-2F, contact.roll());
        assertEquals(30F, contact.turretYaw());
        assertArrayEquals(new int[] {1, 4}, contact.destroyedParts());
        assertFalse(contact.standIn());
        assertFalse(contact.airborne());
        assertTrue(contact.wreck());
    }

    @Test
    void anEntryWithoutADriveableIsDropped()
    {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        list.add(new CompoundTag());
        tag.put("driveables", list);
        assertEquals(0, DistantParkedDriveables.load(tag, null).size());
    }
}
