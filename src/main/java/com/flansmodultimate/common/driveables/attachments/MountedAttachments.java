package com.flansmodultimate.common.driveables.attachments;

import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.armor.ArmorPlate;
import com.flansmodultimate.common.driveables.armor.ResolvedVehicleArmor;
import com.flansmodultimate.common.driveables.armor.VehicleArmorResolver;
import com.flansmodultimate.common.driveables.armor.VehicleArmorSpec;
import com.flansmodultimate.common.driveables.collision.CollisionBox;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.VehicleAttachmentType;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The attachments one vehicle carries, with the hitboxes and armour they add to its own.
 *
 * @param types
 *            the attachments in the order they went on
 * @param boxes
 *            the boxes they add, with their own health on top of that of the vehicle. A part the vehicle has itself keeps its own box
 * @param armor
 *            the armour of the vehicle with that of its attachments, or null when they add no box
 * @param massKg
 *            what they weigh together, which the vehicle carries on top of its own mass
 * @param speedLossKmh
 *            what their drag takes from the top speed of an aircraft
 * @param fuel
 *            the fuel they hold on top of the vehicle's own tank
 */
public record MountedAttachments(List<VehicleAttachmentType> types, Map<EnumDriveablePart, CollisionBox> boxes, @Nullable ResolvedVehicleArmor armor, float massKg, float speedLossKmh, int fuel)
{
    public static final MountedAttachments NONE = new MountedAttachments(List.of(), Map.of(), null, 0F, 0F, 0);

    public static MountedAttachments of(DriveableType vehicle, List<VehicleAttachmentType> types)
    {
        if (types.isEmpty())
            return NONE;
        Map<EnumDriveablePart, CollisionBox> boxes = new EnumMap<>(EnumDriveablePart.class);
        VehicleArmorSpec own = vehicle.getArmorSpec();
        Map<EnumDriveablePart, ArmorPlate> plates = new EnumMap<>(EnumDriveablePart.class);
        plates.putAll(own.partOverrides());
        float massKg = 0F;
        float speedLossKmh = 0F;
        int fuel = 0;
        for (VehicleAttachmentType attachment : types)
        {
            if (attachment.getMassKg() != null)
                massKg += attachment.getMassKg();
            speedLossKmh += attachment.getSpeedLossKmh();
            fuel += attachment.getFuelTankSize();
            vehicle.fitAttachmentBoxes(attachment).forEach((part, box) ->
            {
                if (vehicle.getHealth().containsKey(part) || boxes.containsKey(part))
                    return;
                boxes.put(part, box);
                // Without a plate of its own a skirt must not inherit that of the hull behind it.
                plates.put(part, attachment.getPlates().getOrDefault(part, ArmorPlate.UNARMOURED));
            });
        }
        if (boxes.isEmpty())
            return new MountedAttachments(List.copyOf(types), Map.of(), null, massKg, speedLossKmh, fuel);
        Set<EnumDriveablePart> parts = EnumSet.copyOf(boxes.keySet());
        parts.addAll(vehicle.getHealth().keySet());
        ResolvedVehicleArmor armor = VehicleArmorResolver.resolve(new VehicleArmorSpec(own.hull(), own.turret(), plates), parts);
        return new MountedAttachments(List.copyOf(types), Collections.unmodifiableMap(boxes), armor, massKg, speedLossKmh, fuel);
    }

    /** @return the share of a top speed in km/h that their drag leaves, at least a half */
    public double speedShare(float topSpeedKmh)
    {
        return topSpeedKmh <= 0F ? 1D : Math.max(0.5D, 1D - speedLossKmh / topSpeedKmh);
    }

    /** @return whether a point of the vehicle is there now: its own always, that of an attachment only while it is mounted */
    public boolean brings(ShootPoint point)
    {
        return !point.needsAttachment() || types.stream().anyMatch(type -> type.getOriginalShortName().equalsIgnoreCase(point.getAttachment()));
    }

    /** @return the health of the boxes they add */
    public float totalHp()
    {
        float total = 0F;
        for (CollisionBox box : boxes.values())
            total += box.getHealth();
        return total;
    }

    /** @return the box of a part on the vehicle with its attachments, or null when neither has it */
    @Nullable
    public CollisionBox box(DriveableType vehicle, EnumDriveablePart part)
    {
        CollisionBox own = vehicle.getHealth().get(part);
        return own == null ? boxes.get(part) : own;
    }

    public ResolvedVehicleArmor armor(DriveableType vehicle)
    {
        return armor == null ? vehicle.getResolvedArmor() : armor;
    }

    /** @return whether an attachment brought the part, which makes it a screen in front of the vehicle rather than a part of it */
    public boolean isScreen(EnumDriveablePart part)
    {
        return boxes.containsKey(part);
    }

    /**
     * @param parts
     *            the parts of the vehicle
     * @param resolved
     *            the parts a round has met, those of other vehicles among them
     * @param struck
     *            the part it strikes now
     * @return what the screens it pierced before took from its penetration, in millimetres
     */
    public float pierced(Map<EnumDriveablePart, DriveablePart> parts, Set<DriveablePart> resolved, EnumDriveablePart struck, boolean shapedCharge)
    {
        if (armor == null)
            return 0F;
        float thickness = 0F;
        for (EnumDriveablePart part : boxes.keySet())
        {
            ArmorPlate plate = part != struck && resolved.contains(parts.get(part)) ? armor.source().partOverrides().get(part) : null;
            if (plate != null)
                thickness += plate.thicknessAgainst(shapedCharge);
        }
        return thickness;
    }

    /** @return whether all parts that an attachment brought are whole */
    public boolean isWhole(VehicleAttachmentType attachment, Map<EnumDriveablePart, DriveablePart> parts)
    {
        return attachment.getParts().keySet().stream().filter(this::isScreen).map(parts::get).allMatch(part -> part == null || part.getHealth() >= part.getMaxHealth());
    }
}
