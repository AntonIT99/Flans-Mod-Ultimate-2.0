package com.flansmod.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.client.model.IFlanTypeModel;
import com.flansmodultimate.client.model.ModelBase;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.common.types.GunAnimationConfig;
import com.flansmodultimate.common.types.GunType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import lombok.*;

import java.util.Optional;

@Getter
@Setter
@NoArgsConstructor
public class ModelGun extends ModelBase implements IFlanTypeModel<GunType>
{
    @Getter
    protected static final Vector3f invalid = new Vector3f(0F, Float.MAX_VALUE, 0F);

    @Getter
    protected GunType type;

    /** First-person gun position adjustments, which fade out towards the sights while aiming */
    protected float offsetX;
    protected float offsetY;
    protected float offsetZ;

    /** Static models with no animation */
    protected ModelRendererTurbo[] gunModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] backpackModel = new ModelRendererTurbo[0]; // Meant for flamethrower tanks, but never drawn, as in 1.7.10; some guns keep a muzzle flash in it
    /** Static parts only rendered while the weapon is switched on, such as a lightsaber blade or an integrated laser */
    protected ModelRendererTurbo[] toggleModel = new ModelRendererTurbo[0];
    /** The same for the second blade of a double-bladed weapon, which extends from {@link #secondBladeBase} */
    protected ModelRendererTurbo[] secondToggleModel = new ModelRendererTurbo[0];

    /** These models appear when no attachment exists */
    protected ModelRendererTurbo[] defaultBarrelModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] defaultScopeModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] defaultStockModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] defaultGripModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] defaultGadgetModel = new ModelRendererTurbo[0];

    /** Animated models */
    protected ModelRendererTurbo[] ammoModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] fullammoModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] revolverBarrelModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] revolver2BarrelModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] breakActionModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] altbreakActionModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] slideModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] altslideModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] pumpModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] chargeModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] altpumpModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] boltActionModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] minigunBarrelModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] leverActionModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] hammerModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] althammerModel = new ModelRendererTurbo[0];
    /** The legs of a bipod, modelled folded. They unfold about {@link #bipodHinge} while the holder crouches or lies prone */
    protected ModelRendererTurbo[] bipodLeftModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] bipodRightModel = new ModelRendererTurbo[0];

    /**
     * Bullet Counter Models. Can be used to display bullet count in-game interface.
     * Each part is represented by number of rounds remaining per magazine.
     * <p>
     * - Simple counter will loop through each part. Allows flexibility for bullet counter UI design.
     * <p>
     * - Adv counter used for counting mags of more than 10, to reduce texture parts. Divides count into digits.
     * Less flexibility as it requires 10 textures parts at maximum (numbers 0-9).
     */
    protected ModelRendererTurbo[] bulletCounterModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[][] advBulletCounterModel = new ModelRendererTurbo[0][0];
    /** For Adv Bullet Counter. Reads in numbers from left hand side when false */
    @Getter @Setter
    protected boolean countOnRightHandSide;
    /** Toggle the counters active. Saves render performance. */
    @Getter @Setter
    protected boolean isBulletCounterActive;
    @Getter @Setter
    protected boolean isAdvBulletCounterActive;

    /** The point about which the minigun barrel rotates. Rotation is along the line of the gun through this point */
    @Getter @Setter
    protected Vector3f minigunBarrelOrigin = new Vector3f();
    protected Vector3f minigunBarrelSpinDirection = new Vector3f(1F, 0F, 0F);
    protected float minigunBarrelSpinSpeed = 1F;

    /** These designate the locations of 3D attachment models on the gun */
    @Getter @Setter
    protected Vector3f barrelAttachPoint = new Vector3f();
    @Getter @Setter
    protected Vector3f scopeAttachPoint = new Vector3f();
    @Getter @Setter
    protected Vector3f stockAttachPoint = new Vector3f();
    @Getter @Setter
    protected Vector3f gripAttachPoint = new Vector3f();
    @Getter @Setter
    protected Vector3f gadgetAttachPoint = new Vector3f();
    @Getter @Setter
    protected Vector3f slideAttachPoint = new Vector3f();
    @Getter @Setter
    protected Vector3f pumpAttachPoint = new Vector3f();
    @Getter @Setter
    protected Vector3f accessoryAttachPoint = new Vector3f();

    /** Muzzle flash models */
    @Getter @Setter
    protected Vector3f defaultBarrelFlashPoint = null;
    @Getter @Setter
    protected Vector3f muzzleFlashPoint = null;
    /**
     * Where the blade leaves the hilt and where it ends, in model blocks as rendered, like {@link #muzzleFlashPoint}. The toggle
     * parts extend from the base, and the blade's glow and swing trail run between the two.
     */
    @Getter @Setter
    protected Vector3f bladeBase = null;
    @Getter @Setter
    protected Vector3f bladeTip = null;
    /** The ends of the second blade of a double-bladed weapon, which has a glow and a swing trail of its own. */
    @Getter @Setter
    protected Vector3f secondBladeBase = null;
    @Getter @Setter
    protected Vector3f secondBladeTip = null;
    @Getter @Setter
    protected boolean hasFlash;

    /** Arms rendering */
    @Getter @Setter
    protected boolean hasArms;
    /** Changes the rotation point to be the hand for easier animation setup */
    @Getter @Setter
    protected boolean easyArms;
    @Getter @Setter
    protected Vector3f armScale = new Vector3f(0.8F, 0.8F, 0.8F);
    @Getter @Setter
    protected Vector3f leftArmPos = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f leftArmRot = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f leftArmScale = new Vector3f(1, 1, 1);
    @Getter @Setter
    protected Vector3f rightArmPos = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f rightArmRot = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f rightArmScale = new Vector3f(1, 1, 1);
    @Getter @Setter
    protected Vector3f rightArmReloadPos = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f rightArmReloadRot = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f leftArmReloadPos = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f leftArmReloadRot = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f rightArmChargePos = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f rightArmChargeRot = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f leftArmChargePos = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f leftArmChargeRot = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f stagedrightArmReloadPos = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f stagedrightArmReloadRot = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f stagedleftArmReloadPos = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected Vector3f stagedleftArmReloadRot = new Vector3f(0, 0, 0);
    @Getter @Setter
    protected boolean rightHandAmmo;
    @Getter @Setter
    protected boolean leftHandAmmo;

    /** Casing and muzzle flash parameters */
    // Total distance to translate
    @Getter @Setter
    protected Vector3f casingAnimDistance = new Vector3f(0, 0, 16);
    // Total range in variance for random motion
    @Getter @Setter
    protected Vector3f casingAnimSpread = new Vector3f(2, 4, 4);
    // Number of ticks (I guess?) to complete movement
    @Getter @Setter
    protected int casingAnimTime = 20;
    // Rotation of the casing, 180 is the total rotation. If you do not understand rotation vectors, like me, just use the standard value here.
    @Getter @Setter
    protected Vector3f casingRotateVector = new Vector3f(0.1F, 1F, 0.1F);
    @Getter @Setter
    protected Vector3f casingAttachPoint = new Vector3f(0F, 0F, 0F);
    // Time before the casing is ejected from gun
    @Getter @Setter
    protected int casingDelay;
    // Scale the bullet casing separately from gun
    @Getter @Setter
    protected float caseScale = 1F;
    @Getter @Setter
    protected float flashScale = 1F;

    /** Recoil and slide based parameters */
    @Getter @Setter
    protected float gunSlideDistance = 0.25F;
    @Getter @Setter
    protected float altgunSlideDistance = 0.25F;
    @Getter @Setter @SuppressWarnings("java:S116")
    protected float RecoilSlideDistance = 0.125F;
    @Getter @Setter @SuppressWarnings("java:S116")
    protected float RotateSlideDistance = -3F;
    @Getter @Setter @SuppressWarnings("java:S116")
    protected float ShakeDistance;
    /** Select an amount of recoil per shot, between 0 and 1 */
    @Getter @Setter
    protected float recoilAmount = 0.33F;

    /** Charge handle distance/delay/time */
    @Getter @Setter
    protected float chargeHandleDistance;
    @Getter @Setter
    protected int chargeDelay;
    @Getter @Setter
    protected int chargeDelayAfterReload;
    @Getter @Setter
    protected int chargeTime = 1;

    @Getter
    protected EnumAnimationType animationType = EnumAnimationType.NONE;
    protected EnumMeleeAnimation meleeAnimation = EnumMeleeAnimation.DEFAULT;
    @Getter @Setter
    protected float tiltGunTime = 0.15F;
    @Getter @Setter
    protected float unloadClipTime = 0.35F;
    @Getter @Setter
    protected float loadClipTime = 0.35F;
    protected float untiltGunTime = 0.15F;
    /** If true, then the scope attachment will move with the top slide */
    @Getter @Setter
    protected boolean scopeIsOnSlide;
    /** If true, then the scope attachment will move with the break action. Can be combined with the above */
    @Getter @Setter
    protected boolean scopeIsOnBreakAction;
    /** For rifles and shotguns. Currently a generic reload animation regardless of how full the internal magazine already is */
    @Getter @Setter
    protected float numBulletsInReloadAnimation = 1F;
    /** For shotgun pump handles, rifle bolts and hammer pullbacks */
    @Getter @Setter
    protected int pumpDelay;
    @Getter @Setter
    protected int pumpDelayAfterReload;
    @Getter @Setter
    protected int pumpTime = 1;
    @Getter @Setter
    protected int hammerDelay;
    /** For shotgun pump handle */
    @Getter @Setter
    protected float pumpHandleDistance = 0.25F;
    /** For end loaded projectiles */
    @Getter @Setter
    protected float endLoadedAmmoDistance = 1F;
    /** For break action projectiles */
    @Getter @Setter
    protected float breakActionAmmoDistance = 1F;
    /** If true, then the grip attachment will move with the shotgun pump */
    @Getter @Setter
    protected boolean gripIsOnPump;
    /** If true, then the gadget attachment will move with the shotgun pump */
    @Getter @Setter
    protected boolean gadgetIsOnPump;
    /** The rotation point for the barrel break */
    @Getter @Setter
    protected Vector3f barrelBreakPoint = new Vector3f();
    @Getter @Setter
    protected Vector3f altbarrelBreakPoint = new Vector3f();
    /** The amount the revolver barrel flips out by */
    @Getter @Setter
    protected float revolverFlipAngle = 15F;
    /** The amount the revolver2 barrel flips out by */
    @Getter @Setter
    protected float revolver2FlipAngle = 15F;
    /** The rotation point for the revolver flip */
    @Getter @Setter
    protected Vector3f revolverFlipPoint = new Vector3f();
    /** The rotation point for the revolver2 flip */
    @Getter @Setter
    protected Vector3f revolver2FlipPoint = new Vector3f();
    /** The angle the gun is broken by for break actions */
    @Getter @Setter
    protected float breakAngle = 45F;
    @Getter @Setter
    protected float altbreakAngle = 45F;
    /** If true, then the gun will perform a spinning reload animation */
    @Getter @Setter
    protected boolean spinningCocking;
    /** The point, in model co-ordinates, about which the gun is spun */
    @Getter @Setter
    protected Vector3f spinPoint = new Vector3f();
    /** The point where the hammer will pivot and spin from */
    @Getter @Setter
    protected Vector3f hammerSpinPoint = new Vector3f();
    @Getter @Setter
    protected Vector3f althammerSpinPoint = new Vector3f();
    @Getter @Setter
    protected float hammerAngle = 75F;
    @Getter @Setter
    protected float althammerAngle = 75F;
    /** Where the right leg of the bipod is hinged, in model blocks; the left one mirrors it */
    protected Vector3f bipodHinge = new Vector3f();
    /** How far a leg swings down from its folded position, turns about itself so its foot points outwards, and spreads, in degrees */
    protected float bipodSwingAngle = 90F;
    protected float bipodTwistAngle;
    protected float bipodSpreadAngle = 25F;
    /** Single action cocking check */
    @Getter @Setter
    protected boolean isSingleAction;
    /** If true, lock the slide when the last bullet is fired */
    @Getter @Setter
    protected boolean slideLockOnEmpty;
    /** If true, move the hands with the pump action */
    @Getter @Setter
    protected boolean lefthandPump;
    @Getter @Setter
    protected boolean righthandPump;
    /** If true, move the hands with the charge action */
    @Getter @Setter
    protected boolean rightHandCharge;
    @Getter @Setter
    protected boolean leftHandCharge;
    /** If true, move the hands with the bolt action */
    @Getter @Setter
    protected boolean rightHandBolt;
    @Getter @Setter
    protected boolean leftHandBolt;
    /** How far to rotate the bolt */
    protected float boltRotationAngle;
    /** How far to translate the bolt */
    @Getter
    protected float boltCycleDistance = 1F;
    /** The share of the way back in which the bolt only turns before it runs back, between 0 and 1; at 0 it does both at once */
    protected float boltLiftShare;
    /** Offsets the bolt rotation point to help align it properly */
    protected Vector3f boltRotationOffset = new Vector3f(0F, 0F, 0F);
    @Getter @Setter
    protected float pumpModifier = 4F;
    /** Hand offset when gun is charging */
    @Getter @Setter
    protected Vector3f chargeModifier = new Vector3f(8F, 4F, 4F);
    /** If true, gun will translate when equipped with a sight attachment */
    @Getter @Setter
    protected float gunOffset;
    @Getter @Setter
    protected float crouchZoom;
    @Getter @Setter
    protected boolean fancyStance = true;
    /** deprecated, do not use, use sprintStanceTranslate */
    @Getter @Setter
    protected Vector3f stanceTranslate = new Vector3f();
    /** deprecated, do not use, use sprintStanceRotate */
    @Getter @Setter
    protected Vector3f stanceRotate = new Vector3f();
    protected Vector3f sprintStanceTranslate = new Vector3f();
    protected Vector3f sprintStanceRotate = new Vector3f();

    /** Custom reload Parameters. If Enum.CUSTOM is set, these parameters can build an animation within the gun model classes */
    @Getter @Setter
    protected float rotateGunVertical;
    @Getter @Setter
    protected float rotateGunHorizontal;
    @Getter @Setter
    protected float tiltGun;
    @Getter @Setter
    protected Vector3f translateGun = new Vector3f(0F, 0F, 0F);
    /** Ammo Model reload parameters */
    @Getter @Setter
    protected float rotateClipVertical;
    @Getter @Setter
    protected float stagedrotateClipVertical;
    @Getter @Setter
    protected float rotateClipHorizontal;
    @Getter @Setter
    protected float stagedrotateClipHorizontal;
    @Getter @Setter
    protected float tiltClip;
    @Getter @Setter
    protected float stagedtiltClip;
    @Getter @Setter
    protected Vector3f translateClip = new Vector3f(0F, 0F, 0F);
    @Getter @Setter
    protected Vector3f stagedtranslateClip = new Vector3f(0F, 0F, 0F);
    @Getter @Setter
    protected boolean stagedReload;

    /** Disables moving gun back when ADS. */
    @Getter @Setter
    protected boolean stillRenderGunWhenScopedOverlay;
    /** Multiplier for ADS effect (moving gun to middle, e.t.c.) */
    @Getter @Setter
    protected float adsEffectMultiplier = 1;
    /** Additional first-person translation at full aim, in translateAll model units; blended with aim progress and scaled by ModelScale. */
    @Getter @Setter
    protected Vector3f aimOffset = new Vector3f();
    /** This offsets the render position for third person */
    @Setter
    protected Vector3f thirdPersonOffset = new Vector3f();
    /** This offsets the render position for item frames */
    @Getter @Setter
    protected Vector3f itemFrameOffset = new Vector3f();
    /** For shields and standards: their front, towards positive X, looks out of an item frame, where guns are seen from the side */
    @Getter @Setter
    protected boolean facingOutOfFrame;
    /**
     * For blades, spears and other weapons held by a grip: how far the tip lies above the origin, in model units before ModelScale.
     * Such a model stands upright with the grip at the origin. It is then held like a flat handheld item, turns over while a throw
     * is charged and flies tip first. Zero for guns, which also makes a thrown weapon fly as its flat icon.
     */
    @Getter @Setter
    protected float tipHeight;
    /**
     * For bows: held out upright with the string towards the holder and drawn by them. The model lies in the plane of X, the way the
     * arrow flies, and Y, with the arrow passing through the origin. See {@link ModelBow}.
     */
    @Getter @Setter
    protected boolean bow;
    /**
     * For standards among the weapons held by a grip: how far they are raised in the hand, in model units before ModelScale. In third
     * person a standard is carried upright beside its holder.
     */
    @Getter @Setter
    protected float standardLift;
    /** Allows you to move the rotation helper to determine the required offsets for moving parts */
    protected Vector3f rotationToolOffset = new Vector3f(0F, 0F, 0F);

    /*
     * Tyrants and Plebeians (Labjac fork) model fields. Its gun models assign them in their constructors, so they
     * must exist for those classes to load at all. Keyframe (GLTF) animations move the extra ammo parts and use the
     * reload stage timings and pump handle point, and the smoke, casing, feed strip and ammo counter settings drive the
     * matching first-person effects.
     */
    /** Additional ammo variants, selected by the loaded ammunition in Tyrants and Plebeians */
    protected ModelRendererTurbo[] ammoModel2 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] ammoModel3 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] ammoModel4 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] ammoModel5 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] ammoModel6 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] ammoModel7 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] ammoModel8 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] ammoModel9 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] ammoModel10 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] fullammoModel2 = new ModelRendererTurbo[0];
    /** Ammo shown only while reloading, moved by the {@code extra_ammo} and {@code partial_ammo} animation bones */
    protected ModelRendererTurbo[] extraAmmoModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] partialAmmoModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] enBlocClipModel = new ModelRendererTurbo[0];
    protected boolean hasEnbloc;
    protected ModelRendererTurbo[] feedStripModel = new ModelRendererTurbo[0];
    protected boolean hasFeedStrip;
    protected float feedStripMovePerRound = 1F;
    protected Vector3f feedStripMoveVector = new Vector3f(0F, 0F, 0F);
    protected ModelRendererTurbo[][] ammoCounterModel = new ModelRendererTurbo[0][0];
    protected boolean rotateAmmo;
    protected float rotateAmmoRevolutions = 1F;
    /** Reload progress (0 to 1) at which the full ammo model replaces the emptied one */
    protected float ammoSwapAnimationTime = 0.5F;
    /** Arms follow their keyframe placement instead of the legacy arm rotation order */
    protected boolean enableNewArm;
    /** Shoot keyframe animation length setting, in ticks */
    protected int recoilTime = 20;
    /** Seconds of the start, per-round loop and end keyframe animations of a round-by-round reload */
    protected float startTime;
    protected float loopTime;
    protected float endTime;
    /** Rotation point of the pump handle keyframe animation */
    protected Vector3f pumpHandlePoint = new Vector3f();
    protected float slideSpeed = 0.1F;
    protected float zoomOffsetY;
    protected float zoomOffsetZ;
    protected float zoomModifier;
    protected boolean fancyCasings;
    protected float casingGravity = 0.015F;
    protected float casingDrag = 0.98F;
    protected float casingLife = 80F;
    protected boolean hasSmoke;
    protected boolean hasChamberSmoke;
    protected float muzzleSmokeScale = 0.1F;
    protected float muzzleSmokeScaleEx = 0.0008F;
    protected float muzzleSmokeVanishConst = 0.93F;
    protected boolean muzzleSmokeFreeRotate = true;
    protected Vector3f muzzleSmokeOffset = new Vector3f(-0.15F, 0F, 0F);
    protected float chamberSmokeScale = 0.1F;
    protected float chamberSmokeScaleEx = 0.0008F;
    protected float chamberSmokeVanishConst = 0.93F;
    protected boolean chamberSmokeFreeRotate = true;
    protected Vector3f chamberSmokePoint = new Vector3f(0F, 0F, 0F);
    protected Vector3f chamberSmokeVelocity = new Vector3f(0F, -0.0015F, 0F);
    protected Vector3f chamberSmokeRandomVelocity = new Vector3f(0.001F, 0.001F, 0.001F);

    protected float reloadRotate;

    /*
     * Fields and methods of other Flan's Mod forks, whose gun models use them in their constructors. A model that finds
     * one of them missing does not load at all, so they exist under their original names, but nothing reads them: the hand
     * and aiming positions, sprites and flash parts belong to the renderers of those forks. Their gun size is the product of
     * {@code modelScale} here and in the definition; bundled definitions already carry the product.
     */
    protected ModelRendererTurbo[][] flashModel = new ModelRendererTurbo[0][0];
    protected ModelRendererTurbo[] shootSprite = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] shootSprite2 = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] lHandModel = new ModelRendererTurbo[0];
    protected ModelRendererTurbo[] rHandModel = new ModelRendererTurbo[0];
    protected Vector3f firstPersonOffsetShoot = new Vector3f();
    protected Vector3f colAttachPoint = new Vector3f();
    protected float modelScale = 1F;
    protected float modelScaleFirst = 1F;
    protected float entityScale = 1F;
    protected float scaleShoot = 1F;
    protected float rotateAim;
    protected float aimPosX;
    protected float aimPosY;
    protected float aimPosZ;
    protected float scopeAimPos;
    protected float colAimPos;
    protected float shootPosInAim;
    protected float handHandleDistance;
    protected float scopeHandleDistance;
    protected float downReload;
    protected float recoilDistance;
    protected double muzzleDistance;
    protected float tiltHands;
    protected float rotateHandRVertical;
    protected float lHandPosOnReloadX;
    protected float lHandPosOnReloadZ;
    protected float rightHandX;
    protected float rightHandY;
    protected float rightHandZ;
    protected float leftHandX;
    protected float leftHandY;
    protected float leftHandZ;
    protected double scaleHands = 1D;
    protected float pistolHandX;
    protected float pistolHandY;
    protected float pistolHandZ;
    protected double scaleHandPistol = 1D;
    @SuppressWarnings("java:S116") // Pack models are compiled against this exact name
    protected boolean LeftReload;
    @SuppressWarnings("java:S116") // Pack models are compiled against this exact name
    protected SprintTypes SprintType = SprintTypes.RIFLE;

    /** Way of holding a gun while sprinting in one of those forks */
    public enum SprintTypes
    {
        RIFLE, PISTOL
    }

    @Override
    public void setType(GunType type)
    {
        this.type = type;
        writeToModel(this.type.getAnimationConfig());
    }

    /** Uses the content-pack override when present, otherwise preserves the Java model's third-person offset. */
    public Vector3f getThirdPersonOffset()
    {
        Vector3f configured = type == null ? null : type.getAnimationConfig().getThirdPersonOffset();
        return configured == null ? thirdPersonOffset : configured;
    }

    @Override
    public Class<GunType> typeClass()
    {
        return GunType.class;
    }

    /** The ammo parts of an ammo variant (Tyrants and Plebeians {@code AmmoModelType}); empty variants fall back to {@code ammoModel}. */
    public ModelRendererTurbo[] getAmmoModel(int variant)
    {
        ModelRendererTurbo[] parts = switch (variant)
        {
            case 2 -> ammoModel2;
            case 3 -> ammoModel3;
            case 4 -> ammoModel4;
            case 5 -> ammoModel5;
            case 6 -> ammoModel6;
            case 7 -> ammoModel7;
            case 8 -> ammoModel8;
            case 9 -> ammoModel9;
            case 10 -> ammoModel10;
            default -> ammoModel;
        };
        return parts.length > 0 ? parts : ammoModel;
    }

    /** The full ammo parts of an ammo variant; only variant 2 has its own. */
    public ModelRendererTurbo[] getFullammoModel(int variant)
    {
        return variant == 2 && fullammoModel2.length > 0 ? fullammoModel2 : fullammoModel;
    }

    /**
     * Flips the Generally only for backwards compatibility
     */
    public void flipAll()
    {
        flip(gunModel);
        flip(backpackModel);
        flip(toggleModel);
        flip(secondToggleModel);
        flip(defaultBarrelModel);
        flip(defaultScopeModel);
        flip(defaultStockModel);
        flip(defaultGripModel);
        flip(defaultGadgetModel);
        flip(ammoModel);
        flip(fullammoModel);
        flip(slideModel);
        flip(altslideModel);
        flip(pumpModel);
        flip(altpumpModel);
        flip(boltActionModel);
        flip(chargeModel);
        flip(minigunBarrelModel);
        flip(revolverBarrelModel);
        flip(revolver2BarrelModel);
        flip(breakActionModel);
        flip(altbreakActionModel);
        flip(leverActionModel);
        flip(hammerModel);
        flip(althammerModel);
        flip(bipodLeftModel);
        flip(bipodRightModel);
        flip(bulletCounterModel);
        flip(ammoModel2);
        flip(ammoModel3);
        flip(ammoModel4);
        flip(ammoModel5);
        flip(ammoModel6);
        flip(ammoModel7);
        flip(ammoModel8);
        flip(ammoModel9);
        flip(ammoModel10);
        flip(fullammoModel2);
        flip(extraAmmoModel);
        flip(partialAmmoModel);
        flip(enBlocClipModel);
        flip(feedStripModel);

        for (ModelRendererTurbo[] mod : advBulletCounterModel)
            flip(mod);
        for (ModelRendererTurbo[] mod : ammoCounterModel)
            flip(mod);
    }

    protected void flip(ModelRendererTurbo[] model)
    {
        for (ModelRendererTurbo part : model)
        {
            part.doMirror(false, true, true);
            part.setRotationPoint(part.rotationPointX, -part.rotationPointY, -part.rotationPointZ);
        }
    }

    /**
     * Translates the model
     */
    public void translateAll(float x, float y, float z)
    {
        translate(gunModel, x, y, z);
        translate(backpackModel, x, y, z);
        translate(toggleModel, x, y, z);
        translate(secondToggleModel, x, y, z);
        translate(defaultBarrelModel, x, y, z);
        translate(defaultScopeModel, x, y, z);
        translate(defaultStockModel, x, y, z);
        translate(defaultGripModel, x, y, z);
        translate(defaultGadgetModel, x, y, z);
        translate(ammoModel, x, y, z);
        translate(fullammoModel, x, y, z);
        translate(slideModel, x, y, z);
        translate(altslideModel, x, y, z);
        translate(pumpModel, x, y, z);
        translate(altpumpModel, x, y, z);
        translate(boltActionModel, x, y, z);
        translate(chargeModel, x, y, z);
        translate(minigunBarrelModel, x, y, z);
        translate(revolverBarrelModel, x, y, z);
        translate(revolver2BarrelModel, x, y, z);
        translate(breakActionModel, x, y, z);
        translate(altbreakActionModel, x, y, z);
        translate(leverActionModel, x, y, z);
        translate(hammerModel, x, y, z);
        translate(althammerModel, x, y, z);
        translate(bipodLeftModel, x, y, z);
        translate(bipodRightModel, x, y, z);
        translate(bulletCounterModel, x, y, z);
        translate(ammoModel2, x, y, z);
        translate(ammoModel3, x, y, z);
        translate(ammoModel4, x, y, z);
        translate(ammoModel5, x, y, z);
        translate(ammoModel6, x, y, z);
        translate(ammoModel7, x, y, z);
        translate(ammoModel8, x, y, z);
        translate(ammoModel9, x, y, z);
        translate(ammoModel10, x, y, z);
        translate(fullammoModel2, x, y, z);
        translate(extraAmmoModel, x, y, z);
        translate(partialAmmoModel, x, y, z);
        translate(enBlocClipModel, x, y, z);
        translate(feedStripModel, x, y, z);

        for (ModelRendererTurbo[] modelPart : advBulletCounterModel)
            translate(modelPart, x, y, z);
        for (ModelRendererTurbo[] modelPart : ammoCounterModel)
            translate(modelPart, x, y, z);
    }

    protected void translate(ModelRendererTurbo[] model, float x, float y, float z)
    {
        for (ModelRendererTurbo mod : model)
        {
            mod.rotationPointX += x;
            mod.rotationPointY += y;
            mod.rotationPointZ += z;
        }
    }

    protected void translateAttachment(Vector3f vector, float x, float y, float z)
    {
        vector.x -= x / 16F;
        vector.y -= y / 16F;
        vector.z -= z / 16F;
    }

    /** Called by the gun models of another fork to move the gun itself, without its muzzle sprites and hands. */
    protected void translateWeapon(float x, float y, float z)
    {
        translateAll(x, y, z);
    }

    /** Called by the gun models of another fork to place its muzzle sprites, which are not drawn here. */
    protected void translateShoot(float x, float y, float z)
    {
        // Nothing to move
    }

    /** Called by the gun models of another fork to place its hands, which are not drawn here. */
    protected void translateHands(float x, float y, float z)
    {
        // Nothing to move
    }

    public void render(ModelRendererTurbo[] models, PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha,
        float scale, EnumRenderPass renderPass)
    {
        for (ModelRendererTurbo mod : models)
        {
            mod.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass);
        }
    }

    /** @return how far the bolt is turned, from locked at 0 to fully open at 1, at this point of the way back */
    public float getBoltTurn(float cycle)
    {
        return boltLiftShare <= 0F ? cycle : Math.min(1F, cycle / boltLiftShare);
    }

    /** @return how far the bolt has run back, from 0 to 1, at this point of the way back; it stays in place until it is turned */
    public float getBoltTravel(float cycle)
    {
        return boltLiftShare <= 0F || boltLiftShare >= 1F ? cycle : Math.max(0F, (cycle - boltLiftShare) / (1F - boltLiftShare));
    }

    public boolean hasBipod()
    {
        return bipodLeftModel.length > 0 || bipodRightModel.length > 0;
    }

    /** Turns the pose to a leg of the bipod, from folded at 0 to deployed at 1, each leg on its own side so they do not cross. */
    public void applyBipodPose(PoseStack poseStack, boolean right, float deployed)
    {
        float side = right ? 1F : -1F;
        poseStack.translate(bipodHinge.x, bipodHinge.y, side * bipodHinge.z);
        // The leg swings down in a plane tilted to its side and turns around its own length meanwhile
        poseStack.mulPose(Axis.XP.rotationDegrees(-side * bipodSpreadAngle));
        poseStack.mulPose(Axis.ZP.rotationDegrees(deployed * bipodSwingAngle));
        poseStack.mulPose(Axis.XP.rotationDegrees(side * (bipodSpreadAngle - deployed * (bipodSpreadAngle + bipodTwistAngle))));
        poseStack.translate(-bipodHinge.x, -bipodHinge.y, -side * bipodHinge.z);
    }

    public void renderCustom(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale, GunAnimations anims,
        EnumRenderPass renderPass)
    {
        // This is a placeholder for custom rendering logic that can be implemented in subclasses or specific instances of ModelGun.
        // It allows for more complex rendering behavior based on the provided GunAnimations object, which can contain information about the current state of the gun's animations.
    }

    private void writeToModel(GunAnimationConfig config)
    {
        setMinigunBarrelOrigin(Optional.ofNullable(config.getMinigunBarrelOrigin()).orElse(getMinigunBarrelOrigin()));
        setBarrelAttachPoint(Optional.ofNullable(config.getBarrelAttachPoint()).orElse(getBarrelAttachPoint()));
        setScopeAttachPoint(Optional.ofNullable(config.getScopeAttachPoint()).orElse(getScopeAttachPoint()));
        setStockAttachPoint(Optional.ofNullable(config.getStockAttachPoint()).orElse(getStockAttachPoint()));
        setGripAttachPoint(Optional.ofNullable(config.getGripAttachPoint()).orElse(getGripAttachPoint()));
        setGadgetAttachPoint(Optional.ofNullable(config.getGadgetAttachPoint()).orElse(getGadgetAttachPoint()));
        setSlideAttachPoint(Optional.ofNullable(config.getSlideAttachPoint()).orElse(getSlideAttachPoint()));
        setPumpAttachPoint(Optional.ofNullable(config.getPumpAttachPoint()).orElse(getPumpAttachPoint()));
        setAccessoryAttachPoint(Optional.ofNullable(config.getAccessoryAttachPoint()).orElse(getAccessoryAttachPoint()));

        setDefaultBarrelFlashPoint(Optional.ofNullable(config.getDefaultBarrelFlashPoint()).orElse(getDefaultBarrelFlashPoint()));
        setMuzzleFlashPoint(Optional.ofNullable(config.getMuzzleFlashPoint()).orElse(getMuzzleFlashPoint()));
        setBladeBase(Optional.ofNullable(config.getBladeBase()).orElse(getBladeBase()));
        setBladeTip(Optional.ofNullable(config.getBladeTip()).orElse(getBladeTip()));
        setSecondBladeBase(Optional.ofNullable(config.getSecondBladeBase()).orElse(getSecondBladeBase()));
        setSecondBladeTip(Optional.ofNullable(config.getSecondBladeTip()).orElse(getSecondBladeTip()));

        setHasFlash(Optional.ofNullable(config.getHasFlash()).orElse(isHasFlash()));
        setHasArms(Optional.ofNullable(config.getHasArms()).orElse(isHasArms()));
        setEasyArms(Optional.ofNullable(config.getEasyArms()).orElse(isEasyArms()));
        setArmScale(Optional.ofNullable(config.getArmScale()).orElse(getArmScale()));

        setLeftArmPos(Optional.ofNullable(config.getLeftArmPos()).orElse(getLeftArmPos()));
        setLeftArmRot(Optional.ofNullable(config.getLeftArmRot()).orElse(getLeftArmRot()));
        setLeftArmScale(Optional.ofNullable(config.getLeftArmScale()).orElse(getLeftArmScale()));
        setRightArmPos(Optional.ofNullable(config.getRightArmPos()).orElse(getRightArmPos()));
        setRightArmRot(Optional.ofNullable(config.getRightArmRot()).orElse(getRightArmRot()));
        setRightArmScale(Optional.ofNullable(config.getRightArmScale()).orElse(getRightArmScale()));
        setRightArmReloadPos(Optional.ofNullable(config.getRightArmReloadPos()).orElse(getRightArmReloadPos()));
        setRightArmReloadRot(Optional.ofNullable(config.getRightArmReloadRot()).orElse(getRightArmReloadRot()));
        setLeftArmReloadPos(Optional.ofNullable(config.getLeftArmReloadPos()).orElse(getLeftArmReloadPos()));
        setLeftArmReloadRot(Optional.ofNullable(config.getLeftArmReloadRot()).orElse(getLeftArmReloadRot()));
        setRightArmChargePos(Optional.ofNullable(config.getRightArmChargePos()).orElse(getRightArmChargePos()));
        setRightArmChargeRot(Optional.ofNullable(config.getRightArmChargeRot()).orElse(getRightArmChargeRot()));
        setLeftArmChargePos(Optional.ofNullable(config.getLeftArmChargePos()).orElse(getLeftArmChargePos()));
        setLeftArmChargeRot(Optional.ofNullable(config.getLeftArmChargeRot()).orElse(getLeftArmChargeRot()));

        setStagedrightArmReloadPos(Optional.ofNullable(config.getStagedrightArmReloadPos()).orElse(getStagedrightArmReloadPos()));
        setStagedrightArmReloadRot(Optional.ofNullable(config.getStagedrightArmReloadRot()).orElse(getStagedrightArmReloadRot()));
        setStagedleftArmReloadPos(Optional.ofNullable(config.getStagedleftArmReloadPos()).orElse(getStagedleftArmReloadPos()));
        setStagedleftArmReloadRot(Optional.ofNullable(config.getStagedleftArmReloadRot()).orElse(getStagedleftArmReloadRot()));

        setRightHandAmmo(Optional.ofNullable(config.getRightHandAmmo()).orElse(isRightHandAmmo()));
        setLeftHandAmmo(Optional.ofNullable(config.getLeftHandAmmo()).orElse(isLeftHandAmmo()));

        setGunSlideDistance(Optional.ofNullable(config.getGunSlideDistance()).orElse(getGunSlideDistance()));
        setAltgunSlideDistance(Optional.ofNullable(config.getAltgunSlideDistance()).orElse(getAltgunSlideDistance()));
        setRecoilSlideDistance(Optional.ofNullable(config.getRecoilSlideDistance()).orElse(getRecoilSlideDistance()));
        setRotateSlideDistance(Optional.ofNullable(config.getRotateSlideDistance()).orElse(getRotateSlideDistance()));
        setShakeDistance(Optional.ofNullable(config.getShakeDistance()).orElse(getShakeDistance()));
        setRecoilAmount(Optional.ofNullable(config.getRecoilAmount()).orElse(getRecoilAmount()));

        setCasingAnimDistance(Optional.ofNullable(config.getCasingAnimDistance()).orElse(getCasingAnimDistance()));
        setCasingAnimSpread(Optional.ofNullable(config.getCasingAnimSpread()).orElse(getCasingAnimSpread()));
        setCasingAnimTime(Optional.ofNullable(config.getCasingAnimTime()).orElse(getCasingAnimTime()));
        setCasingRotateVector(Optional.ofNullable(config.getCasingRotateVector()).orElse(getCasingRotateVector()));
        setCasingAttachPoint(Optional.ofNullable(config.getCasingAttachPoint()).orElse(getCasingAttachPoint()));
        setCasingDelay(Optional.ofNullable(config.getCasingDelay()).orElse(getCasingDelay()));
        setCaseScale(Optional.ofNullable(config.getCaseScale()).orElse(getCaseScale()));
        setFlashScale(Optional.ofNullable(config.getFlashScale()).orElse(getFlashScale()));

        setChargeHandleDistance(Optional.ofNullable(config.getChargeHandleDistance()).orElse(getChargeHandleDistance()));
        setChargeDelay(Optional.ofNullable(config.getChargeDelay()).orElse(getChargeDelay()));
        setChargeDelayAfterReload(Optional.ofNullable(config.getChargeDelayAfterReload()).orElse(getChargeDelayAfterReload()));
        setChargeTime(Optional.ofNullable(config.getChargeTime()).orElse(getChargeTime()));
        setCountOnRightHandSide(Optional.ofNullable(config.getCountOnRightHandSide()).orElse(isCountOnRightHandSide()));
        setBulletCounterActive(Optional.ofNullable(config.getIsBulletCounterActive()).orElse(isBulletCounterActive()));
        setAdvBulletCounterActive(Optional.ofNullable(config.getIsAdvBulletCounterActive()).orElse(isAdvBulletCounterActive()));

        setTiltGunTime(Optional.ofNullable(config.getTiltGunTime()).orElse(getTiltGunTime()));
        setUnloadClipTime(Optional.ofNullable(config.getUnloadClipTime()).orElse(getUnloadClipTime()));
        setLoadClipTime(Optional.ofNullable(config.getLoadClipTime()).orElse(getLoadClipTime()));

        setScopeIsOnSlide(Optional.ofNullable(config.getScopeIsOnSlide()).orElse(isScopeIsOnSlide()));
        setScopeIsOnBreakAction(Optional.ofNullable(config.getScopeIsOnBreakAction()).orElse(isScopeIsOnBreakAction()));

        setNumBulletsInReloadAnimation(Optional.ofNullable(config.getNumBulletsInReloadAnimation()).orElse(getNumBulletsInReloadAnimation()));
        setPumpDelay(Optional.ofNullable(config.getPumpDelay()).orElse(getPumpDelay()));
        setPumpDelayAfterReload(Optional.ofNullable(config.getPumpDelayAfterReload()).orElse(getPumpDelayAfterReload()));
        setPumpTime(Optional.ofNullable(config.getPumpTime()).orElse(getPumpTime()));
        setHammerDelay(Optional.ofNullable(config.getHammerDelay()).orElse(getHammerDelay()));

        setPumpHandleDistance(Optional.ofNullable(config.getPumpHandleDistance()).orElse(getPumpHandleDistance()));
        setEndLoadedAmmoDistance(Optional.ofNullable(config.getEndLoadedAmmoDistance()).orElse(getEndLoadedAmmoDistance()));
        setBreakActionAmmoDistance(Optional.ofNullable(config.getBreakActionAmmoDistance()).orElse(getBreakActionAmmoDistance()));

        setGripIsOnPump(Optional.ofNullable(config.getGripIsOnPump()).orElse(isGripIsOnPump()));
        setGadgetIsOnPump(Optional.ofNullable(config.getGadgetIsOnPump()).orElse(isGadgetIsOnPump()));

        setBarrelBreakPoint(Optional.ofNullable(config.getBarrelBreakPoint()).orElse(getBarrelBreakPoint()));
        setAltbarrelBreakPoint(Optional.ofNullable(config.getAltbarrelBreakPoint()).orElse(getAltbarrelBreakPoint()));

        setRevolverFlipAngle(Optional.ofNullable(config.getRevolverFlipAngle()).orElse(getRevolverFlipAngle()));
        setRevolver2FlipAngle(Optional.ofNullable(config.getRevolver2FlipAngle()).orElse(getRevolver2FlipAngle()));

        setRevolverFlipPoint(Optional.ofNullable(config.getRevolverFlipPoint()).orElse(getRevolverFlipPoint()));
        setRevolver2FlipPoint(Optional.ofNullable(config.getRevolver2FlipPoint()).orElse(getRevolver2FlipPoint()));

        setBreakAngle(Optional.ofNullable(config.getBreakAngle()).orElse(getBreakAngle()));
        setAltbreakAngle(Optional.ofNullable(config.getAltbreakAngle()).orElse(getAltbreakAngle()));

        setSpinningCocking(Optional.ofNullable(config.getSpinningCocking()).orElse(isSpinningCocking()));

        setSpinPoint(Optional.ofNullable(config.getSpinPoint()).orElse(getSpinPoint()));
        setHammerSpinPoint(Optional.ofNullable(config.getHammerSpinPoint()).orElse(getHammerSpinPoint()));
        setAlthammerSpinPoint(Optional.ofNullable(config.getAlthammerSpinPoint()).orElse(getAlthammerSpinPoint()));
        setHammerAngle(Optional.ofNullable(config.getHammerAngle()).orElse(getHammerAngle()));
        setAlthammerAngle(Optional.ofNullable(config.getAlthammerAngle()).orElse(getAlthammerAngle()));

        setSingleAction(Optional.ofNullable(config.getIsSingleAction()).orElse(isSingleAction()));
        setSlideLockOnEmpty(Optional.ofNullable(config.getSlideLockOnEmpty()).orElse(isSlideLockOnEmpty()));
        setLefthandPump(Optional.ofNullable(config.getLefthandPump()).orElse(isLefthandPump()));
        setRighthandPump(Optional.ofNullable(config.getRighthandPump()).orElse(isRighthandPump()));
        setLeftHandCharge(Optional.ofNullable(config.getLeftHandCharge()).orElse(isLeftHandCharge()));
        setRightHandCharge(Optional.ofNullable(config.getRightHandCharge()).orElse(isRightHandCharge()));
        setLeftHandBolt(Optional.ofNullable(config.getLeftHandBolt()).orElse(isLeftHandBolt()));
        setRightHandBolt(Optional.ofNullable(config.getRightHandBolt()).orElse(isRightHandBolt()));

        setPumpModifier(Optional.ofNullable(config.getPumpModifier()).orElse(getPumpModifier()));
        setChargeModifier(Optional.ofNullable(config.getChargeModifier()).orElse(getChargeModifier()));
        setGunOffset(Optional.ofNullable(config.getGunOffset()).orElse(getGunOffset()));
        setCrouchZoom(Optional.ofNullable(config.getCrouchZoom()).orElse(getCrouchZoom()));
        setFancyStance(Optional.ofNullable(config.getFancyStance()).orElse(isFancyStance()));
        setStanceTranslate(Optional.ofNullable(config.getStanceTranslate()).orElse(getStanceTranslate()));
        setStanceRotate(Optional.ofNullable(config.getStanceRotate()).orElse(getStanceRotate()));

        setRotateGunVertical(Optional.ofNullable(config.getRotateGunVertical()).orElse(getRotateGunVertical()));
        setRotateGunHorizontal(Optional.ofNullable(config.getRotateGunHorizontal()).orElse(getRotateGunHorizontal()));
        setTiltGun(Optional.ofNullable(config.getTiltGun()).orElse(getTiltGun()));
        setTranslateGun(Optional.ofNullable(config.getTranslateGun()).orElse(getTranslateGun()));
        setRotateClipVertical(Optional.ofNullable(config.getRotateClipVertical()).orElse(getRotateClipVertical()));
        setStagedrotateClipVertical(Optional.ofNullable(config.getStagedrotateClipVertical()).orElse(getStagedrotateClipVertical()));
        setRotateClipVertical(Optional.ofNullable(config.getRotateClipVertical()).orElse(getRotateClipVertical()));
        setStagedrotateClipVertical(Optional.ofNullable(config.getStagedrotateClipVertical()).orElse(getStagedrotateClipVertical()));
        setTiltClip(Optional.ofNullable(config.getTiltClip()).orElse(getTiltClip()));
        setStagedtiltClip(Optional.ofNullable(config.getStagedtiltClip()).orElse(getStagedtiltClip()));
        setTranslateClip(Optional.ofNullable(config.getTranslateClip()).orElse(getTranslateClip()));
        setStagedtranslateClip(Optional.ofNullable(config.getStagedtranslateClip()).orElse(getStagedtranslateClip()));
        setStagedReload(Optional.ofNullable(config.getStagedReload()).orElse(isStagedReload()));

        setAnimationType(Optional.ofNullable(config.getAnimationType()).orElse(getAnimationType()));
        setMeleeAnimation(Optional.ofNullable(config.getMeleeAnimation()).orElse(getMeleeAnimation()));

        setAimOffset(Optional.ofNullable(config.getAimOffset()).orElse(getAimOffset()));
        setItemFrameOffset(Optional.ofNullable(config.getItemFrameOffset()).orElse(getItemFrameOffset()));
        setStillRenderGunWhenScopedOverlay(Optional.ofNullable(config.getStillRenderGunWhenScopedOverlay()).orElse(isStillRenderGunWhenScopedOverlay()));
        setAdsEffectMultiplier(Optional.ofNullable(config.getAdsEffectMultiplier()).orElse(getAdsEffectMultiplier()));
    }
}
