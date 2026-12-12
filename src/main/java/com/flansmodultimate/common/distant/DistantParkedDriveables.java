package com.flansmodultimate.common.distant;

import com.flansmodultimate.network.client.driveable.PacketDistantContacts;
import com.flansmodultimate.platform.world.FlanSavedData;
import com.flansmodultimate.platform.world.SavedDataPlatform;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * The driveables of a level whose chunks are unloaded, as they were when their chunk unloaded. Nothing moves a
 * driveable while its chunk is unloaded, so that is where it still is, and players far away are shown it there.
 * Saved with the level, so driveables left in chunks nobody has loaded since the server started are shown too.
 * Display data only. Server thread.
 */
public final class DistantParkedDriveables extends FlanSavedData
{
    public static final String ID = "flansmodultimate_distant_parked_driveables";
    private static final String NBT_DRIVEABLES = "driveables";
    /**
     * Clients are given ids for parked driveables counting down from -1, away from those of loaded entities, which
     * count up from 0. An id is only kept while the server runs, so ids are not saved.
     */
    private static final AtomicInteger NEXT_CONTACT_ID = new AtomicInteger(-1);

    /** A parked driveable: its contact, under an id of its own, and the driveable it stands for. */
    record Parked(UUID uuid, PacketDistantContacts.Contact contact)
    {}

    private final Map<UUID, Parked> parked = new LinkedHashMap<>();

    /** The parked driveables of a level, loaded from its save the first time they are asked for. */
    public static DistantParkedDriveables of(ServerLevel level)
    {
        return SavedDataPlatform.computeIfAbsent(level, ID, DistantParkedDriveables::new, DistantParkedDriveables::load);
    }

    /** Whether a driveable removed for this reason is left where it is, in a chunk that unloads. */
    static boolean parksOn(Entity.RemovalReason reason)
    {
        return reason == Entity.RemovalReason.UNLOADED_TO_CHUNK;
    }

    /** A new contact id for a parked driveable. */
    static int nextContactId()
    {
        int id = NEXT_CONTACT_ID.getAndDecrement();
        if (id < 0)
            return id;
        // Some two billion parkings later, start over from -1 rather than hand out the ids of loaded entities
        NEXT_CONTACT_ID.set(-2);
        return -1;
    }

    /** Remembers a driveable whose chunk unloads, as given by {@code contact}, whose entity id is replaced. */
    void park(UUID uuid, PacketDistantContacts.Contact contact)
    {
        parked.put(uuid, new Parked(uuid, withId(contact, nextContactId())));
        setDirty();
    }

    /** Forgets a driveable that was loaded again, destroyed or moved elsewhere. */
    void forget(UUID uuid)
    {
        if (parked.remove(uuid) != null)
            setDirty();
    }

    /**
     * Forgets the driveables that are loaded again, and those whose chunk has its entities loaded without them, as
     * when the chunk was replaced while the server was down.
     */
    void forgetLoaded(ServerLevel level)
    {
        boolean changed = parked.values().removeIf(entry ->
        {
            if (level.getEntity(entry.uuid()) != null)
                return true;
            PacketDistantContacts.Contact contact = entry.contact();
            return level.areEntitiesLoaded(ChunkPos.asLong(Mth.floor(contact.x()) >> 4, Mth.floor(contact.z()) >> 4));
        });
        if (changed)
            setDirty();
    }

    void forEach(Consumer<Parked> action)
    {
        parked.values().forEach(action);
    }

    int size()
    {
        return parked.size();
    }

    @NotNull
    @Override
    public CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registries)
    {
        ListTag list = new ListTag();
        for (Parked entry : parked.values())
            list.add(write(entry));
        tag.put(NBT_DRIVEABLES, list);
        return tag;
    }

    public static DistantParkedDriveables load(CompoundTag tag, HolderLookup.Provider registries)
    {
        DistantParkedDriveables loaded = new DistantParkedDriveables();
        ListTag list = tag.getList(NBT_DRIVEABLES, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++)
        {
            CompoundTag entry = list.getCompound(index);
            if (!entry.hasUUID("uuid") || entry.getString("shortName").isEmpty())
                continue;
            UUID uuid = entry.getUUID("uuid");
            PacketDistantContacts.Contact contact = new PacketDistantContacts.Contact(nextContactId(), entry.getString("shortName"), entry.getInt("paintjob"), entry.getDouble("x"),
                entry.getDouble("y"), entry.getDouble("z"), 0F, 0F, 0F, entry.getFloat("yaw"), entry.getFloat("pitch"), entry.getFloat("roll"), entry.getFloat("turretYaw"),
                entry.getIntArray("destroyedParts"), false, 1F, entry.getBoolean("airborne"), entry.getBoolean("wreck"));
            loaded.parked.put(uuid, new Parked(uuid, contact));
        }
        return loaded;
    }

    private static CompoundTag write(Parked entry)
    {
        PacketDistantContacts.Contact contact = entry.contact();
        CompoundTag tag = new CompoundTag();
        tag.putUUID("uuid", entry.uuid());
        tag.putString("shortName", contact.shortName());
        tag.putInt("paintjob", contact.paintjobId());
        tag.putDouble("x", contact.x());
        tag.putDouble("y", contact.y());
        tag.putDouble("z", contact.z());
        tag.putFloat("yaw", contact.yaw());
        tag.putFloat("pitch", contact.pitch());
        tag.putFloat("roll", contact.roll());
        tag.putFloat("turretYaw", contact.turretYaw());
        tag.putIntArray("destroyedParts", contact.destroyedParts());
        tag.putBoolean("airborne", contact.airborne());
        tag.putBoolean("wreck", contact.wreck());
        return tag;
    }

    /** The contact under another id, standing still: a parked driveable does not move. */
    private static PacketDistantContacts.Contact withId(PacketDistantContacts.Contact contact, int id)
    {
        return new PacketDistantContacts.Contact(id, contact.shortName(), contact.paintjobId(), contact.x(), contact.y(), contact.z(), 0F, 0F, 0F, contact.yaw(), contact.pitch(),
            contact.roll(), contact.turretYaw(), contact.destroyedParts(), contact.standIn(), contact.scale(), contact.airborne(), contact.wreck());
    }
}
