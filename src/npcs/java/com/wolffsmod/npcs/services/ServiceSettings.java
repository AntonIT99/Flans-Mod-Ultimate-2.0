package com.wolffsmod.npcs.services;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.DriveableKind;
import com.flansmodultimate.api.driveables.IDriveableType;
import lombok.Getter;
import lombok.Setter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.*;

/** What a builder sets on a service NPC. Saved with the NPC, and with its clones, under one key of its own. */
public final class ServiceSettings
{
    /** Custom NPCs saves roles and jobs flat into the NPC's own tag, so everything sits below one key per slot. */
    private static final String ROLE_KEY = "WolffsmodnpcsRole";
    private static final String JOB_KEY = "WolffsmodnpcsJob";
    private static final String KIND_KEY = "Kind";
    public static final int MAX_OFFERS = 32;
    public static final int MAX_SPOTS = 16;

    @Getter
    private final ServiceKind kind;
    @Getter
    private final List<ServiceOffer> offers = new ArrayList<>();
    @Getter
    private final List<ServiceSpot> spots = new ArrayList<>();
    /** The chauffeur's vehicle. */
    @Getter
    @Setter
    private String vehicle = "";
    private final Map<ServiceValue, Integer> values = new EnumMap<>(ServiceValue.class);

    public ServiceSettings(ServiceKind kind)
    {
        this.kind = kind;
        reset();
    }

    private void reset()
    {
        offers.clear();
        spots.clear();
        vehicle = "";
        values.clear();
        values.putAll(kind.getDefaults());
        fillFixedOffers();
    }

    private void fillFixedOffers()
    {
        if (!kind.fixedOffers())
            return;
        while (offers.size() > WorkshopTask.values().length)
            offers.remove(offers.size() - 1);
        while (offers.size() < WorkshopTask.values().length)
            offers.add(ServiceOffer.empty());
    }

    /** @return settings of their own that say the same */
    public ServiceSettings copy()
    {
        ServiceSettings copy = new ServiceSettings(kind);
        copy.load(save(new CompoundTag()));
        return copy;
    }

    /** Whether an NPC of this kind can put the vehicle out. A chauffeur drives ground vehicles only: NPCs land aircraft and berth ships where they find room, not on a marked spot. */
    public static boolean offersVehicle(ServiceKind kind, IContentType type)
    {
        return type instanceof IDriveableType driveable && (kind != ServiceKind.CHAUFFEUR || driveable.getDriveableKind() == DriveableKind.VEHICLE && !driveable.isShip());
    }

    public int get(ServiceValue value)
    {
        return values.getOrDefault(value, value.getMin());
    }

    /** Sets a number the kind uses, within its limits; others are ignored. */
    public void set(ServiceValue value, int number)
    {
        if (kind.getDefaults().containsKey(value))
            values.put(value, value.clamp(number));
    }

    public CompoundTag save(CompoundTag compound)
    {
        CompoundTag tag = new CompoundTag();
        tag.putString(KIND_KEY, kind.name());
        ListTag offerList = new ListTag();
        offers.stream().limit(MAX_OFFERS).forEach(offer -> offerList.add(offer.save()));
        tag.put("Offers", offerList);
        ListTag spotList = new ListTag();
        spots.stream().limit(MAX_SPOTS).forEach(spot -> spotList.add(spot.save()));
        tag.put("Spots", spotList);
        tag.putString("Vehicle", vehicle);
        CompoundTag numbers = new CompoundTag();
        values.forEach((value, number) -> numbers.putInt(value.name(), number));
        tag.put("Values", numbers);
        compound.put(kind.isJob() ? JOB_KEY : ROLE_KEY, tag);
        return compound;
    }

    /** Reads the settings back; a tag without settings of this kind leaves the defaults. */
    public void load(CompoundTag compound)
    {
        reset();
        CompoundTag tag = compound.getCompound(kind.isJob() ? JOB_KEY : ROLE_KEY);
        if (!kind.name().equals(tag.getString(KIND_KEY)))
            return;
        offers.clear();
        for (Tag offer : tag.getList("Offers", Tag.TAG_COMPOUND))
        {
            if (offers.size() < MAX_OFFERS)
                offers.add(ServiceOffer.load((CompoundTag) offer));
        }
        fillFixedOffers();
        for (Tag spot : tag.getList("Spots", Tag.TAG_COMPOUND))
        {
            if (spots.size() < MAX_SPOTS)
                spots.add(ServiceSpot.load((CompoundTag) spot));
        }
        vehicle = tag.getString("Vehicle");
        CompoundTag numbers = tag.getCompound("Values");
        for (ServiceValue value : kind.getDefaults().keySet())
        {
            if (numbers.contains(value.name()))
                set(value, numbers.getInt(value.name()));
        }
    }
}
