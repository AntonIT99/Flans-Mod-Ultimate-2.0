package com.flansmodultimate.common.types;

import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.guns.parts.PartShape;
import com.flansmodultimate.common.item.AttachmentItem;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ResourceUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.*;

import static com.flansmodultimate.util.TypeReaderUtils.readLines;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;
import static com.flansmodultimate.util.TypeReaderUtils.readValues;

@NoArgsConstructor
public class AttachmentType extends PaintableType implements IScope
{
    /** The type of attachment. Each gun can have one barrel, one scope, one grip, one stock and some number of generics up to a limit set by the gun */
    @Getter
    protected EnumAttachmentType enumAttachmentType = EnumAttachmentType.GENERIC;

    // Attachment Function add-ons
    /** This variable controls whether or not bullet sounds should be muffled */
    @Getter
    protected boolean silencer;
    /** If true, then this attachment will act like a flashlight */
    @Getter
    protected boolean flashlight;
    /** Flashlight range. How far away it lights things up */
    @Getter
    protected float flashlightRange = 10F;
    /** Flashlight strength between 0 and 15 */
    @Getter
    protected int flashlightStrength = 12;
    /** Colour of the flashlight, or {@code null} for that of an ordinary lamp */
    @Nullable
    @Getter
    protected LightColour lightColour;
    /** If true, the gun's toggle key switches this attachment on and off. Flashlights are toggleable by default */
    @Getter
    protected boolean toggleable;
    /** Sounds played when the gun's toggle key switches this attachment on or off */
    @Getter
    protected String toggleOnSound;
    @Getter
    protected String toggleOffSound;
    /** If true, the model parts shown while this attachment is switched on, such as a laser beam, are only visible through night vision */
    @Getter
    protected boolean infraredBeam;
    /** If true, disable the muzzle flash model */
    @Getter
    protected boolean disableMuzzleFlash;

    // Part of a weapon that is put together from parts
    /** The only slot this part fits, or null for an attachment that is no such part */
    @Getter
    @Nullable
    protected String partSlot;
    @Getter
    protected PartShape partShape = PartShape.NONE;
    /** What this part changes about the blade of its weapon */
    @Getter
    protected BladeEffects.Overlay bladeOverlay = BladeEffects.Overlay.NONE;
    /** The English name of a weapon with this part, in which %s stands for its own name. Empty when the part does not change it */
    @Getter
    protected String weaponName = StringUtils.EMPTY;

    // Gun behaviour modifiers
    /** These stack between attachments and apply themselves to the gun's default spread */
    @Getter
    protected float spreadMultiplier = 1F;
    /** Likewise these stack and affect recoil */
    @Getter
    protected float recoilMultiplier = 1F;
    /** The return to center force LOWER = BETTER */
    protected float recoilControlMultiplier = 1F;
    protected float recoilControlMultiplierSneaking = 1F;
    protected float recoilControlMultiplierSprinting = 1F;
    /** Unset (NaN) takes the sneaking one. */
    protected float recoilControlMultiplierProne = Float.NaN;
    /** Another stacking variable for damage */
    @Getter
    protected float damageMultiplier = 1F;
    /** Melee damage modifier */
    @Getter
    protected float meleeDamageMultiplier = 1F;
    /** Bullet speed modifier */
    @Getter
    protected float bulletSpeedMultiplier = 1F;
    @Getter
    protected float shootDelayMultiplier = 1F;
    /** This modifies the reload time, which is then rounded down to the nearest tick */
    @Getter
    protected float reloadTimeMultiplier = 1F;
    /** Movement speed modifier */
    @Getter
    protected float moveSpeedMultiplier = 1F;
    /** If set to anything other than null, then this attachment will override the weapon's default firing mode */
    protected EnumFireMode modeOverride = null;
    protected EnumSpreadPattern spreadPattern = null;

    // Underbarrel functions
    /** This variable controls whether the underbarrel is enabled */
    @Getter
    protected boolean secondaryFire;
    /** Tyrants and Plebeians: the gun plays its secondary-mode keyframe animations with this grip, which then animates itself and its ammo */
    @Getter
    protected boolean hasSecondaryModeAnimations;
    /** Labjac {@code RefundAmmoOnSwitch}: switching the secondary mode off hands the loaded secondary rounds back */
    @Getter
    protected boolean refundAmmoOnSwitch;
    /** Labjac {@code UnSwitchAnimationOnEmpty}: whether switching off an unloaded secondary mode takes its time and plays its sound and animation */
    @Getter
    protected boolean unSwitchAnimationOnEmpty = true;
    @Getter
    protected boolean bayonet;
    @Getter
    protected int bayonetMeleeTime = 10;
    @Getter
    protected boolean renderOnlyOnMode;
    /** The list of bullet types that can be used in the secondary mode */
    @Getter
    protected List<String> secondaryAmmo = new ArrayList<>();
    /** The delay between shots in ticks (1/20ths of seconds) */
    protected float secondaryDamage = 1;
    /** The delay between shots in ticks (1/20ths of seconds) */
    @Getter
    protected float secondarySpread = 1;
    /** The speed of bullets upon leaving this gun */
    protected float secondarySpeed = 5.0F;
    /** The time (in ticks) it takes to reload this gun */
    protected int secondaryReloadTime = 1;
    /** The delay between shots in ticks (1/20ths of seconds) */
    protected int secondaryShootDelay = 1;
    /** The sound played upon shooting */
    protected String secondaryShootSound;
    /** The sound to play upon reloading */
    protected String secondaryReloadSound;
    /** The firing mode of the gun. One of semi-auto, full-auto, minigun or burst */
    protected EnumFireMode secondaryFireMode = EnumFireMode.SEMIAUTO;
    protected String secondaryFireModeString = StringUtils.EMPTY;
    /** The sound to play if toggling between primary and underbarrel */
    protected String toggleSound;
    /** The number of bullet entities created by each shot */
    protected int secondaryNumBullets = 1;
    /** The number of bullet stacks in the magazine */
    protected int numSecAmmoItems = 1;

    // Scope variables (These variables only come into play for scope attachments)
    /** The zoomLevel of this scope */
    @Getter
    protected float zoomFactor = 1F;
    /** The FOV zoom level of this scope */
    @Getter
    protected float fovFactor = 1F;
    /** If true, then this scope will active night vision potion effect */
    @Getter
    protected boolean hasNightVision;
    /** Thermal imaging while looking through this scope, from the Labjac Edition's {@code HasThermalVision} */
    protected boolean thermalVision;

    protected float minZoom = 1;
    protected float maxZoom = 4;
    protected float zoomAugment = 1;
    protected boolean hasVariableZoom;

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);

        enumAttachmentType = EnumAttachmentType.get(readValue("AttachmentType", StringUtils.EMPTY, file));

        silencer = readValue("Silencer", silencer, file);
        disableMuzzleFlash = readValue("DisableMuzzleFlash", disableMuzzleFlash, file);
        disableMuzzleFlash = readValue("DisableFlash", disableMuzzleFlash, file);

        // Flashlight settings
        flashlight = readValue("Flashlight", flashlight, file);
        flashlightRange = readValue("FlashlightRange", flashlightRange, file);
        flashlightStrength = readValue("FlashlightStrength", flashlightStrength, file);
        lightColour = LightColour.read(file);

        // Toggle settings
        toggleable = readValue("Toggleable", flashlight, file);
        toggleOnSound = readSound("ToggleOnSound", toggleOnSound, file);
        toggleOffSound = readSound("ToggleOffSound", toggleOffSound, file);
        infraredBeam = readValue("InfraredBeam", infraredBeam, file);

        // Mode override
        String configuredModeOverride = readValue("ModeOverride", null, file);
        modeOverride = StringUtils.isBlank(configuredModeOverride) ? null : EnumFireMode.getFireMode(configuredModeOverride);

        readPart(file);

        // Secondary Stuff
        secondaryFire = readValue("SecondaryMode", secondaryFire, file);
        renderOnlyOnMode = readValue("RenderOnlyOnMode", renderOnlyOnMode, file);
        hasSecondaryModeAnimations = readValue("HasSecondaryModeAnimations", hasSecondaryModeAnimations, file);
        refundAmmoOnSwitch = readValue("RefundAmmoOnSwitch", refundAmmoOnSwitch, file);
        unSwitchAnimationOnEmpty = readValue("UnSwitchAnimationOnEmpty", unSwitchAnimationOnEmpty, file);

        readLines("SecondaryAmmo", file).ifPresent(lines -> lines.stream().filter(StringUtils::isNotBlank).map(ResourceUtils::sanitize).forEach(secondaryAmmo::add));

        secondaryDamage = readValue("SecondaryDamage", secondaryDamage, file);
        secondarySpread = readValue("SecondarySpread", secondarySpread, file);
        secondarySpread = readValue("SecondaryAccuracy", secondarySpread, file);
        secondarySpeed = readValue("SecondaryBulletSpeed", secondarySpeed, file);
        secondaryShootDelay = readValue("SecondaryShootDelay", secondaryShootDelay, file);
        secondaryReloadTime = readValue("SecondaryReloadTime", secondaryReloadTime, file);
        secondaryShootDelay = readValue("SecondaryShootDelay", secondaryShootDelay, file);
        secondaryNumBullets = readValue("SecondaryNumBullets", secondaryNumBullets, file);
        numSecAmmoItems = readValue("LoadSecondaryIntoGun", numSecAmmoItems, file);

        secondaryFireModeString = readValue("SecondaryFireMode", secondaryFireModeString, file);

        secondaryShootSound = readSound("SecondaryShootSound", secondaryShootSound, file);
        secondaryReloadSound = readSound("SecondaryReloadSound", secondaryReloadSound, file);
        toggleSound = readSound("ModeSwitchSound", toggleSound, file);

        // Multipliers
        bayonet = readValue("Bayonet", bayonet, file);
        bayonetMeleeTime = Math.max(1, Math.min(1200, readValue("BayonetMeleeTime", bayonetMeleeTime, file)));
        meleeDamageMultiplier = readValue("MeleeDamageMultiplier", meleeDamageMultiplier, file);
        damageMultiplier = readValue("DamageMultiplier", damageMultiplier, file);
        spreadMultiplier = readValue("SpreadMultiplier", spreadMultiplier, file);
        recoilMultiplier = readValue("RecoilMultiplier", recoilMultiplier, file);
        recoilControlMultiplier = readValue("RecoilControlMultiplier", recoilControlMultiplier, file);
        recoilControlMultiplierSneaking = readValue("RecoilControlMultiplierSneaking", recoilControlMultiplierSneaking, file);
        recoilControlMultiplierProne = readValue("RecoilControlMultiplierProne", recoilControlMultiplierProne, file);
        recoilControlMultiplierSprinting = readValue("RecoilControlMultiplierSprinting", recoilControlMultiplierSprinting, file);
        bulletSpeedMultiplier = readValue("BulletSpeedMultiplier", bulletSpeedMultiplier, file);
        shootDelayMultiplier = readValue("ShootDelayMultiplier", shootDelayMultiplier, file);
        reloadTimeMultiplier = readValue("ReloadTimeMultiplier", reloadTimeMultiplier, file);
        recoilControlMultiplierSprinting = readValue("RecoilControlMultiplierSprinting", recoilControlMultiplierSprinting, file);
        moveSpeedMultiplier = readValue("MovementSpeedMultiplier", moveSpeedMultiplier, file);
        moveSpeedMultiplier = readValue("MoveSpeedModifier", moveSpeedMultiplier, file);

        // Scope Variables
        minZoom = readValue("MinZoom", minZoom, file);
        maxZoom = readValue("MaxZoom", maxZoom, file);
        zoomAugment = readValue("ZoomAugment", zoomAugment, file);
        hasVariableZoom = readValue("HasVariableZoom", hasVariableZoom, file);
        zoomFactor = readValue("ZoomLevel", zoomFactor, file);
        fovFactor = readValue("FOVZoomLevel", fovFactor, file);

        overlayName = readResource("ZoomOverlay", overlayName, file);

        hasNightVision = readValue("HasNightVision", hasNightVision, file);
        thermalVision = readValue("HasThermalVision", thermalVision, file);
        thermalVision = readValue("HasThermal", thermalVision, file);

        if (secondaryFireModeString != null)
            secondaryFireMode = EnumFireMode.getFireMode(secondaryFireModeString);

        if (overlayName.equals("none"))
            overlayName = StringUtils.EMPTY;
    }

    private void readPart(TypeFile file)
    {
        String slot = readValue("PartSlot", StringUtils.EMPTY, file);
        if (StringUtils.isBlank(slot))
            return;
        partSlot = ResourceUtils.sanitize(slot);
        partShape = PartShape.read(file);
        bladeOverlay = BladeEffects.Overlay.read(file);
        weaponName = readValues("WeaponName", weaponName, file);
    }

    /** Whether this fits nothing but the slot of a weapon that is put together from parts. */
    public boolean isPart()
    {
        return partSlot != null;
    }

    /** The return to center force multiplier while lying prone: as stated, or else the sneaking one. */
    public float getRecoilControlMultiplierProne()
    {
        return Float.isNaN(recoilControlMultiplierProne) ? recoilControlMultiplierSneaking : recoilControlMultiplierProne;
    }

    @Override
    public boolean hasZoomOverlay()
    {
        return getOverlay().isPresent();
    }

    @Override
    public boolean hasThermalVision()
    {
        return thermalVision;
    }

    @Override
    public boolean hasVariableZoom()
    {
        return hasVariableZoom;
    }

    @Override
    public float getMinZoom()
    {
        return minZoom;
    }

    @Override
    public float getMaxZoom()
    {
        return maxZoom;
    }

    @Override
    public float getZoomAugment()
    {
        return zoomAugment;
    }

    @Override
    public ResourceLocation getZoomOverlay()
    {
        return Optional.ofNullable(overlay).orElse(FlansModTextures.FALLBACK_TEXTURE);
    }

    @Nullable
    public static AttachmentType getFromNBT(CompoundTag tags)
    {
        ItemStack stack = ItemStackData.parseBuiltIn(tags);
        if (!stack.isEmpty() && stack.getItem() instanceof AttachmentItem attachment)
        {
            return attachment.getConfigType();
        }
        return null;
    }

    public static AttachmentType getAttachment(String s)
    {
        if (InfoType.getInfoType(s) instanceof AttachmentType attachmentType)
        {
            return attachmentType;
        }
        return null;
    }
}
