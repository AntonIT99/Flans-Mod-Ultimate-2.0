package com.flansmodultimate.common.driveables;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.driveables.optics.VehicleOptics;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.content.IContentProvider;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Immutable-position, mutable-aim definition for a driver or passenger seat. */
@Getter
public final class SeatInfo
{
    private final int id;
    private final VehicleOptics optics = new VehicleOptics();
    private final Vector3f position;
    private final EnumDriveablePart part;
    private final boolean driver;
    private final String gunTypeShortName;
    private final String gunName;
    @Nullable
    private final IContentProvider contentPack;

    @Setter
    private float minYaw;
    @Setter
    private float maxYaw;
    @Setter
    private float minPitch;
    @Setter
    private float maxPitch;
    @Setter
    private int gunnerID = -1;
    @Setter
    private Vector3f rotatedOffset = new Vector3f();
    /** A point of the vertical axis this seat circles round with its own aim, in blocks, for a gunner who sits on the gun; null for a seat that stays in its place. */
    @Setter @Nullable
    private Vector3f turnAxis;
    @Setter
    private Vector3f gunOrigin;
    @Setter
    private Vector3f aimingSpeed = new Vector3f(2F, 2F, 0F);
    @Setter
    private boolean legacyAiming;
    @Setter
    private boolean invisiblePassenger;
    /** Whether the rider takes no damage while seated here; destroying the driveable still kills them. */
    @Setter
    private boolean invincible;
    /** Labjac {@code hasHUD}: an aircraft seat that shows the fighter head-up display. */
    @Setter
    private boolean hasHud;
    /** Labjac {@code hudColorR/G/B}: the head-up display's colour, green by default as in the fork. */
    @Setter
    private int hudColor = 0x00FF00;
    /** Labjac {@code AddHeliStabilizerToSeat}: an aircraft gunner seat whose sight can hold its world heading. */
    @Setter
    private boolean heliStabilizer;
    /** Labjac {@code carrier}: a deck spot where any carrier, helipad or parasite aircraft can park. */
    @Setter
    private boolean carrierSpot;
    /** Labjac {@code helipad}: a spot where only aircraft that land vertically can park. */
    @Setter
    private boolean helipad;
    /** Labjac {@code hardpoint}: a mothership's spot where only parasite fighters can hang. */
    @Setter
    private boolean hardpoint;
    /** {@code VehicleClamp}: a spot below an aircraft where a ground vehicle hangs by the top of its hull. */
    @Setter
    private boolean vehicleClamp;
    /** {@code VehicleBay}: a spot in the hold of an aircraft where a small ground vehicle stands. */
    @Setter
    private boolean vehicleBay;
    /** A seat of the troop hold: hidden, shielded, closed to players, left at the deployment point. */
    @Setter
    private boolean troopHold;
    @Setter
    private boolean yawBeforePitch;
    @Setter
    private boolean traverseSounds;
    @Setter
    private boolean latePitch = true;
    @Setter
    private String yawSound = StringUtils.EMPTY;
    @Setter
    private int yawSoundLength;
    @Setter
    private String pitchSound = StringUtils.EMPTY;
    @Setter
    private int pitchSoundLength;
    /**
     * Where each barrel of a twin or quad seat gun ends, as offsets in blocks
     * from {@link #gunOrigin}, measured off the model while the content loads.
     * Empty for a gun with one barrel.
     */
    private List<Vector3f> gunBarrels = List.of();
    @Setter
    private int authoredBarrels;
    @Setter
    private float barrelSpread = 2F;
    @Setter
    private boolean passengerHasParticles;
    /** Whether the driver fires this seat's gun too: with a gunner in the seat where they point it, otherwise where the driver looks. */
    @Setter
    private boolean sharedGun;
    /** Whether each barrel of this seat's gun turns in a mount of its own straight behind it, such as the turrets in both wings of a gunship. */
    @Setter
    private boolean separateGunMounts;
    /** Where the further guns of a battery stand, as offsets in blocks from this seat's gun. All of them turn alike and fire in turn. */
    private final List<Vector3f> batteryMounts = new ArrayList<>();

    /**
     * Where the seat gun turns round as it aims, in blocks in the same frame as {@link #gunOrigin}, measured off the model
     * while the content loads; null when it was not measured.
     */
    @Setter @Nullable
    private Vector3f gunPivot;
    /** The open mount that carries this seat's gun as the handheld weapon; null for a gun that belongs to the vehicle's model. */
    @Setter @Nullable
    private HandheldGunMount handheldGun;

    public SeatInfo(int id, Vector3f position, EnumDriveablePart part, boolean driver, float minYaw, float maxYaw, float minPitch, float maxPitch, @Nullable String gunTypeShortName,
        @Nullable String gunName)
    {
        this(id, position, part, driver, minYaw, maxYaw, minPitch, maxPitch, gunTypeShortName, gunName, null);
    }

    public SeatInfo(int id, Vector3f position, EnumDriveablePart part, boolean driver, float minYaw, float maxYaw, float minPitch, float maxPitch, @Nullable String gunTypeShortName,
        @Nullable String gunName, @Nullable IContentProvider contentPack)
    {
        this.id = Math.max(0, id);
        this.position = new Vector3f(position.x, position.y, position.z);
        this.part = part == null ? EnumDriveablePart.CORE : part;
        this.driver = driver;
        this.minYaw = Math.min(minYaw, maxYaw);
        this.maxYaw = Math.max(minYaw, maxYaw);
        this.minPitch = Math.max(-89.9F, Math.min(minPitch, maxPitch));
        this.maxPitch = Math.min(89.9F, Math.max(minPitch, maxPitch));
        this.gunTypeShortName = StringUtils.defaultString(gunTypeShortName);
        this.gunName = StringUtils.defaultString(gunName);
        this.contentPack = contentPack;
        this.gunOrigin = new Vector3f(position.x, position.y, position.z);
    }

    /**
     * Clamps an aim yaw into this seat's traverse arc.
     *
     * <p>
     * The arc is measured from its own centre rather than being wrapped into
     * [-180, 180) first. A rear-facing arc such as {@code 135 225} straddles
     * that boundary, and wrapping first turns every yaw past 180 into a large
     * negative one, which then clamps to the opposite end of the arc and snaps
     * the gunner around. Working relative to the centre keeps the arc contiguous
     * wherever it sits, and an arc of at least a full turn stays free.
     * </p>
     */
    public float clampYaw(float yaw)
    {
        float halfSpan = (maxYaw - minYaw) * 0.5F;
        if (halfSpan >= 180F)
            return Mth.wrapDegrees(yaw);
        float centre = getYawCentre();
        return centre + Mth.clamp(Mth.wrapDegrees(yaw - centre), -halfSpan, halfSpan);
    }

    /** The authored neutral bearing at the middle of this seat's yaw traverse. */
    public float getYawCentre()
    {
        return (minYaw + maxYaw) * 0.5F;
    }

    /**
     * Clamps an aim pitch into this seat's elevation range.
     *
     * <p>
     * Type files state the pair the gunner's way round: the negative number
     * is how far the weapon depresses and the positive one how far it elevates,
     * which is why {@code -15 25} means fifteen degrees down and twenty-five up.
     * Aim pitch is carried in vanilla view space, where a positive angle points
     * down, so the authored pair maps to {@code [-maxPitch, -minPitch]}.
     * </p>
     */
    public float clampPitch(float pitch)
    {
        return Mth.clamp(pitch, -maxPitch, -minPitch);
    }

    public void setGunBarrels(List<Vector3f> offsets)
    {
        gunBarrels = ShootPoint.copyBarrels(offsets);
    }

    /** Adds another gun like this seat's own to its battery, at an offset in blocks from it. */
    public void addBatteryMount(Vector3f offset)
    {
        batteryMounts.add(offset);
    }

    /** Whether the seat fires several guns that stand apart from each other. */
    public boolean isBattery()
    {
        return !batteryMounts.isEmpty();
    }

    /** How many barrels this seat's gun fires from in turn, at least one, with those of its whole battery. */
    public int getGunBarrelCount()
    {
        return barrelsPerGun() * (1 + batteryMounts.size());
    }

    private int barrelsPerGun()
    {
        return authoredBarrels > 0 ? authoredBarrels : Math.max(1, gunBarrels.size());
    }

    /** How far, in blocks, the gun with this barrel stands from the seat's own. The guns of a battery take turns before their barrels do. */
    public Vector3f getBatteryOffset(int barrel)
    {
        int gun = Math.floorMod(barrel, 1 + batteryMounts.size());
        return gun == 0 ? new Vector3f() : batteryMounts.get(gun - 1);
    }

    /**
     * The point one barrel of this seat's gun turns round, both given sideways along X: the shared pivot, or the same point straight
     * behind the barrel for a gun whose barrels have mounts of their own.
     */
    public Vec3 mountOf(Vec3 pivot, Vec3 barrel)
    {
        return separateGunMounts ? new Vec3(barrel.x, pivot.y, pivot.z) : pivot;
    }

    /** The rest-pose muzzle, in blocks, of one barrel of this seat's gun: {@link #gunOrigin} for a single gun. */
    public Vector3f getGunOrigin(int barrel)
    {
        Vector3f offset = getBatteryOffset(barrel);
        Vector3f gun = new Vector3f(gunOrigin.x + offset.x, gunOrigin.y + offset.y, gunOrigin.z + offset.z);
        int ownBarrel = Math.floorDiv(barrel, 1 + batteryMounts.size());
        if (authoredBarrels > 0)
        {
            float side = authoredBarrels <= 1 ? 0F : (Math.floorMod(ownBarrel, authoredBarrels) - (authoredBarrels - 1F) / 2F) * barrelSpread;
            return new Vector3f(gun.x, gun.y, gun.z + side);
        }
        return ShootPoint.plusBarrel(gun, gunBarrels, ownBarrel);
    }

    public int getX()
    {
        return Math.round(position.x * 16F);
    }

    public int getY()
    {
        return Math.round(position.y * 16F);
    }

    public int getZ()
    {
        return Math.round(position.z * 16F);
    }

    @Nullable
    public GunType getGunType()
    {
        InfoType resolved = InfoType.getInfoType(gunTypeShortName, contentPack);
        return resolved instanceof GunType gunType ? gunType : null;
    }
}
