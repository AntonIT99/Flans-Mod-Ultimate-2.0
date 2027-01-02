package com.wolffsmod.npcs.mixin;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.IFlanSeatOccupant;
import com.flansmodultimate.api.driveables.IFlanTiltingMount;
import com.flansmodultimate.api.entity.*;
import com.flansmodultimate.api.equipment.*;
import com.flansmodultimate.api.parts.*;
import com.flansmodultimate.api.projectiles.IProximityTarget;
import com.flansmodultimate.api.species.ISpeciesEntity;
import com.flansmodultimate.api.teams.FlansTeams;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.combat.*;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.crew.*;
import com.wolffsmod.npcs.diag.NpcProfiler;
import com.wolffsmod.npcs.diag.NpcWatch;
import com.wolffsmod.npcs.drivers.*;
import com.wolffsmod.npcs.model.*;
import com.wolffsmod.npcs.mounts.NpcMountedGoal;
import com.wolffsmod.npcs.mounts.NpcMounts;
import com.wolffsmod.npcs.names.NpcDisplayNames;
import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.presets.CloneEditor;
import com.wolffsmod.npcs.properties.*;
import com.wolffsmod.npcs.services.NpcServices;
import com.wolffsmod.npcs.sim.*;
import com.wolffsmod.npcs.soldier.NpcSpecies;
import com.wolffsmod.npcs.tactics.*;
import com.wolffsmod.npcs.teams.*;
import noppes.npcs.Resistances;
import noppes.npcs.ai.EntityAIAttackTarget;
import noppes.npcs.api.item.IItemStack;
import noppes.npcs.controllers.data.Faction;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataInventory;
import org.joml.Quaternionf;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Teams controls passive regeneration for round soldiers; medical healing and vehicle repairs stay independent.
 * Every hook into the Custom NPCs entity base class. Retained wrecks remain inert after death instead of being removed, a respawning one leaving a copy behind, and kept corpses lie in their death
 * pose for their corpse time.
 *
 * <ul>
 * <li>Equipment owns native combat; Custom NPCs' stored stats remain fallback/editor data, and stand in for each melee statistic
 * and each kind of armor protection the NPC keeps its own value for. An equipped ranged weapon is fired by a goal of its own,
 * which leaves the NPC's movement to a tactic of the mod's own, to Custom NPCs' tactical variant or else to an approach goal,
 * and it selects the ranged variant of Custom NPCs' tactic. The entity carries what its tactic remembers, and an assaulting NPC
 * walks its route between fights by a goal that comes before Custom NPCs' return home; one waiting for its start signal is
 * held where it was placed by a goal ahead of all of them. An NPC wearing an AA
 * gun, vehicle or plane model strikes nothing in melee; a mecha requires a sword addon, synchronized for its model to draw.</li>
 * <li>Recognized, enabled Flan ammunition replaces the ranged attack; every other projectile retains the original path.</li>
 * <li>Infantry hold unsuitable ranged fire against airborne targets.</li>
 * <li>Model, equipment supply and switch changes are resolved before the server runs NPC combat and movement.</li>
 * <li>Stored defaults and switches piggyback on Custom NPCs' existing server-to-client spawn/update data; old simple-render Flan models migrate to normal rendering.</li>
 * <li>Infantry roles coordinate assault, melee and skirmishing; temporary crouch/crawl postures synchronize through the native animation data with matching dimensions and speed.</li>
 * <li>Custom NPCs owns the live entity; detached model entities do not own tracking or culling. The entity box always
 * has the size Custom NPCs works out for the NPC, on both sides, which it otherwise misses on several changes.</li>
 * <li>Presentation settings control rendering, server-timed idle/movement clips and an engine pitch following the speed the server measures and synchronizes, without changing combat;
 * a playing engine sound replaces the Custom NPCs step and idle sounds.</li>
 * <li>Protection: the NPC takes Flan damage as its model would, can be invulnerable or ignore weak hits, resists Flan damage by its kind and
 * scales outside pushes by mass while it is a Flan model. Vehicle models inherit the driveable melee threshold, with per-NPC overrides;
 * melee against protected riders reaches their vehicle. Drawn as a driveable it is hit by the part: Flan rounds and blasts meet the model's part boxes,
 * the health a hit takes is handed to the part it struck, and the hit points of the parts are saved with the NPC. Drawn with the player
 * model it is hit limb by limb by Flan rounds, headshots included, as players are.</li>
 * <li>Friendly fire: hits from NPCs of the same faction and from players the faction is friendly to land where friendly fire is
 * on, and a hit from a friend never turns the NPC or its faction on that friend.</li>
 * <li>Teams bots take players as targets on Peaceful too, which Custom NPCs otherwise forbids.</li>
 * <li>Carried mines, remote charges and supply bags have deployment and use goals; machine models trigger vehicle mines.</li>
 * <li>Vanilla throwables in the projectile slot fly as the real thing; held Flan guns animate and sound when swung. Grenades and
 * other throwables the NPC carries anywhere are thrown as its main weapon or now and then beside its other attacks, as their
 * strategy says, by a goal of their own whose wind-up holds the NPC's other ranged attacks.
 * Optional melee dual wield alternates striking hands on one AI cooldown and sends item break feedback for the attacking hand.</li>
 * <li>Throw wind-ups synchronize a temporary displayed main-hand item and the player's throwing pose without moving inventory.</li>
 * <li>Presentation settings opt the NPC into server-authored ground blood splatters independently of its hurt flash and death rotation.</li>
 * <li>Armor potion effects can be disabled independently of protection. Flan armor invisibility hides the NPC's body on the client, keeping its armor drawn.</li>
 * <li>Vehicle simulation: the NPC carries the moving state of its content-pack model. A vehicle drives where its hull points and
 * slows down while the hull turns; its eyes sit at its gun, riders sit in its driver seat, and the client culls it by its whole model.
 * An aircraft below its attack altitude makes no attack, and an NPC without a hitbox is culled by the width it would have.
 * A vehicle or mecha climbs steps as high as its model does and slows on grades its engine cannot take; a ground vehicle
 * stays on its wheels rather than jumping, and a mecha jumps as high as its model. A turret carried as the head yaw turns all
 * round the hull, which the head would otherwise be held near on clients while the vehicle moves.</li>
 * <li>Repairs share driveable rates in part HP, including tools, timed sessions, carrier servicing and resource-backed nanobots.</li>
 * <li>Solid part boxes replace the NPC's rectangular entity collision and both incoming and outgoing pushing, so walking on a vehicle meets only its actual hull.</li>
 * <li>Senses and movement: line of sight reaches as far as NPCs may fight and can pass transparent blocks, a held target is kept
 * for a margin beyond aggro range, terrain profiles set land and water speeds, and sprint decisions follow navigation each tick without interrupting pursuit; the walking-speed override applies the
 * sprint boost too.
 * A falling NPC opens a parachute it carries and steers it toward its target.</li>
 * <li>Seats: the NPC sits in a driveable seat as a player does, so it can man the seat gun as a gunner; crew keep their seat's body heading through rendering.</li>
 * <li>Crew: a vehicle NPC seats its riders in its model's seats, as many as it has, crews itself when it spawns or comes back, and
 * deals with its crew when destroyed or deleted. A crew member keeps its seat in synchronized data, holds its fire as driver or
 * gunner, appears seated with empty hands while aboard, breathes aboard and may be shielded, attackers aiming at the vehicle instead. A seat gun a crew member mans fires at the
 * vehicle's target. Optional driver guns fire beside the main weapon using compatible inventory ammunition or their defaults.
 * Crew whose seats let them get out to fight do so near the vehicle's target, jumping by parachute from an aircraft above it.
 * A player on the vehicle's side who uses it without sneaking gets into the empty seat they click or another free seat when using the body, and mans the
 * gun of a gunner's seat. A vehicle NPC drawn as an evil machine joins the aggressive faction once when its model is chosen.</li>
 * <li>Soldiers deploy carried guns and man free deployable and AA emplacements, using their own ammunition policy and native mount timing.</li>
 * <li>Driving Flan's driveables: an NPC with the switch on walks to a free vehicle, mecha or aircraft nearby, before any other goal
 * moves it, gets in at the controls and drives or flies it where it would walk. It fights with the driveable's weapons, never with
 * its own.</li>
 * <li>Teams bots and duties: a bot walks to its squad's task while it has nobody to fight, and its team and name tag rule reach clients with its spawn data.
 * Any NPC with a duty carries it out once a second and walks to it the same way. An NPC holds its fire until it has reacted to a newly seen target, as its
 * human limits or a bot's difficulty say, and keeps track of whether it still sees it.</li>
 * <li>Peaceful: Teams bots attack players on Peaceful too, and any other NPC while the server's Peaceful combat setting is on.</li>
 * <li>Name tags for allies only: whether an NPC shows its name tag to allies only reaches clients with its spawn data, and clients read its faction from its
 * synchronized data.</li>
 * <li>Skins only clients know: a client puts the class skin or the model texture the server marked on its copy of the NPC whenever the server sends it.</li>
 * <li>Bound content names remain translatable components for nameplates, chat and death messages; raw display fields stay canonical.</li>
 * <li>Diagnostics: while a benchmark or the profiler measures, or an editor shows the NPC's live statistics, the whole tick of
 * the NPC is timed; the editor also counts its attacks. The movement and aim debug switches draw what the NPC is doing.</li>
 * <li>Spawner jobs temporarily protect their NPCs from distance-based despawning.</li>
 * <li>Collisions: an NPC searches for the entities it touches only while a script or an addon receives the outcome.</li>
 * <li>Pushing: what may push an NPC aside follows its collision setting; whatever may not is still pushed away by it.</li>
 * <li>Retargeting: an NPC already fighting turns on a nearer attacker as Custom NPCs does only under that retarget policy;
 * {@link NpcRetargeting} decides for the others, and keeps a vehicle on a dangerous target when something harmless hits it.</li>
 * <li>Despawning: whether an NPC far from every player is removed follows its despawn setting, and a hired follower or
 * companion never is.</li>
 * <li>Death and respawn: dead bodies push nobody, and a respawning NPC comes back on the ground of its start position.</li>
 * <li>Frozen NPCs, as Custom NPCs' freeze switch holds them, neither fly, drive nor man guns; a single NPC's own setting
 * holds it the way that switch does all of them.</li>
 * <li>Species: the playable species saved with the NPC's model decides its size, body and traits as it does for a player; its health and speed stay
 * what the editor says.</li>
 * <li>Editing aids: the moving path the NPC was given reaches clients with its spawn data, for the overlay drawn to its editors.</li>
 * <li>Clone editing: a saved clone open in the editor is not reset when it closes, as it is not in the world.</li>
 * <li>Target rules: a target the NPC may no longer have, beyond its chase limit or never targeted, is let go.</li>
 * </ul>
 *
 * <p>
 * The NeoForge 1.21.1 Custom NPCs dependency uses Mojang names and the builder-based synced-data lifecycle.
 * </p>
 */
@Mixin(value = EntityNPCInterface.class, remap = false)
// Mixin inheritance follows the target entity; Minecraft owns entity identity/equality. Once merged, self-casts and
// instanceof checks on this are valid, and the overrides keep the target signatures. The synchronized data it adds belongs
// to the target class, which IntelliJ does not see as this class.
@SuppressWarnings({"java:S110", "java:S2160", "DataFlowIssue", "NullableProblems", "ConstantValue", "AddedMixinMembersNamePattern", "UnresolvedMixinReference", "WrongEntityDataParameterClass"})
public abstract class EntityNPCInterfaceMixin extends PathfinderMob
    implements
        IEquipmentPolicy,
        IProximityTarget,
        IHeldItemPresentation,
        IFlanNpcDistance,
        IFlanSeatOccupant,
        IFlanTiltingMount,
        ILivingVisualEffects,
        IBreathingEntity,
        IEngineSoundSource,
        NpcEngineSpeed,
        IMechaEquipment,
        IFlanPartTarget,
        IFlanHumanoidBody,
        IFlanRepairTarget,
        NpcVehicleStateHolder,
        NpcThrowPresentation,
        NpcEquipmentRangedGoal.Holder,
        NpcThrowGoal.Holder,
        NpcTacticState.Holder,
        NpcCrewHolder,
        NpcMeleeState.Holder,
        NpcDriver.Holder,
        SpawnerProtection,
        NpcStartGround,
        AllyNameTags.Holder,
        ISpeciesEntity
{
    @Shadow
    private int taskCount;
    @Unique
    private long wolffsmodnpcsProtectedUntil;

    // Named by Custom NPCs.
    @SuppressWarnings("java:S116") @Shadow @Final
    private static EntityDataAccessor<Integer> FactionData;
    @Unique
    private static final String WOLFFSMODNPCS_TYPE_DEFAULTS = "WolffsModTypeDefaults";
    @Unique
    private static final String WOLFFSMODNPCS_DISTANCE_OPT_IN = "FlansDistanceOptIn";
    /** Custom NPCs moving type that keeps an NPC where it stands. */
    @Unique
    private static final int WOLFFSMODNPCS_STANDING = 0;
    @Unique
    private static final EntityDataAccessor<Boolean> WOLFFSMODNPCS_DISTANCE_DATA = SynchedEntityData.defineId(EntityNPCInterface.class, EntityDataSerializers.BOOLEAN);
    @Unique
    private static final EntityDataAccessor<ItemStack> WOLFFSMODNPCS_THROW_DISPLAY = SynchedEntityData.defineId(EntityNPCInterface.class, EntityDataSerializers.ITEM_STACK);
    @Unique
    private static final EntityDataAccessor<Float> WOLFFSMODNPCS_ENGINE_SPEED = SynchedEntityData.defineId(EntityNPCInterface.class, EntityDataSerializers.FLOAT);
    @Unique
    private static final EntityDataAccessor<ItemStack> WOLFFSMODNPCS_MECHA_TOOL = SynchedEntityData.defineId(EntityNPCInterface.class, EntityDataSerializers.ITEM_STACK);
    @Unique
    private static final EntityDataAccessor<ItemStack> WOLFFSMODNPCS_MECHA_LEFT_TOOL = SynchedEntityData.defineId(EntityNPCInterface.class, EntityDataSerializers.ITEM_STACK);
    @Unique
    private static final EntityDataAccessor<Integer> WOLFFSMODNPCS_MECHA_LIGHT = SynchedEntityData.defineId(EntityNPCInterface.class, EntityDataSerializers.INT);
    @Unique
    private final NpcMechaSystems wolffsmodnpcsMechaSystems = new NpcMechaSystems();
    @Unique
    private static final EntityDataAccessor<Integer> WOLFFSMODNPCS_CREW_SEAT = SynchedEntityData.defineId(EntityNPCInterface.class, EntityDataSerializers.INT);
    @Unique
    private static final String WOLFFSMODNPCS_CREW_SEAT_KEY = "WolffsModCrewSeat";
    /** Seats riders without a crew seat moved to, by rider id. Not saved: players get off when they log out. */
    @Unique
    private static final EntityDataAccessor<CompoundTag> WOLFFSMODNPCS_RIDER_SEATS = SynchedEntityData.defineId(EntityNPCInterface.class, EntityDataSerializers.COMPOUND_TAG);
    @Unique
    private static final String WOLFFSMODNPCS_CREWED_AS_KEY = "WolffsModCrewedAs";
    /** Ticks between checks of armor attributes while neither the armor nor the switches change. */
    @Unique
    private static final int WOLFFSMODNPCS_ARMOR_REFRESH = 20;

    @Unique
    private NpcEquipmentRangedGoal wolffsmodnpcsItemGoal;
    @Unique
    private NpcMeleeRoleGoal wolffsmodnpcsMeleeRoleGoal;
    @Unique
    private NpcMountedGoal wolffsmodnpcsMountedGoal;
    @Unique
    private final NpcExternalImpulses wolffsmodnpcsExternalImpulses = new NpcExternalImpulses();
    @Unique
    private NpcThrowGoal wolffsmodnpcsThrowGoal;
    @Unique
    private NpcGrenadeDeviceGoal wolffsmodnpcsGrenadeDeviceGoal;
    @Unique
    private NpcTacticGoal wolffsmodnpcsTacticGoal;
    @Unique
    private NpcCombatApproachGoal wolffsmodnpcsApproachGoal;
    @Unique
    private BotObjectiveGoal wolffsmodnpcsObjectiveGoal;
    @Unique
    private NpcAssaultGoal wolffsmodnpcsAssaultGoal;
    @Unique
    private NpcSignalGoal wolffsmodnpcsSignalGoal;
    @Unique @Nullable
    private NpcBuildingClearGoal wolffsmodnpcsBuildingClearGoal;
    @Unique
    private NpcBoardingGoal wolffsmodnpcsBoardingGoal;
    @Unique
    private NpcEmplacementGoal wolffsmodnpcsEmplacementGoal;
    @Unique
    private NpcSafetyGoal wolffsmodnpcsSafetyGoal;
    @Unique
    private final NpcDriver wolffsmodnpcsDriver = new NpcDriver();
    @Unique
    private final NpcTacticState wolffsmodnpcsTacticState = new NpcTacticState();
    @Unique
    private int wolffsmodnpcsShieldCooldown;
    @Unique
    private int wolffsmodnpcsRound;
    @Unique
    private boolean wolffsmodnpcsLastDistanceManaged;
    /**
     * The armor worn when its attributes were last applied, by armor slot index, null before that, and the switches they
     * were applied with. Mixin cannot merge an array initializer, hence the empty array.
     */
    @Unique
    private final ItemStack[] wolffsmodnpcsArmorSeen = new ItemStack[4];
    /**
     * The very stack objects last compared, by armor slot index, so an unchanged piece is recognized by identity and its
     * tags are never compared again. Mixin cannot merge an array initializer, hence the empty array.
     */
    @Unique
    private final ItemStack[] wolffsmodnpcsArmorWorn = new ItemStack[4];
    @Unique
    private int wolffsmodnpcsArmorRules = -1;

    @Unique
    private final NpcEngineAudio wolffsmodnpcsEngineAudio = new NpcEngineAudio();
    /** Created on first use: the entity's constructors already ask for its eye height. */
    @Unique
    private NpcVehicleState wolffsmodnpcsVehicle;
    @Unique
    private long wolffsmodnpcsTickStarted;
    /** The id the NPC had when it was last crewed as a vehicle. */
    @Unique
    private UUID wolffsmodnpcsCrewedAs;
    /** The seat guns the crew man, while the NPC is a vehicle. */
    @Unique
    private final CrewGunners wolffsmodnpcsGunners = new CrewGunners();
    @Unique
    private final NpcDriverGuns wolffsmodnpcsDriverGuns = new NpcDriverGuns();
    @Unique
    private final NpcMeleeState wolffsmodnpcsMelee = new NpcMeleeState();
    /** Ticks the body has lain since its death animation ended; not saved, so a reloaded corpse starts its time over. */
    @Unique
    private int wolffsmodnpcsCorpseTicks;

    protected EntityNPCInterfaceMixin(EntityType<? extends PathfinderMob> type, Level level)
    {
        super(type, level);
    }

    @Override
    public void wolffsmodnpcsProtectUntil(long tick)
    {
        wolffsmodnpcsProtectedUntil = tick;
    }

    @Override
    public long wolffsmodnpcsProtectedUntil()
    {
        return wolffsmodnpcsProtectedUntil;
    }

    @Inject(method = "getName", at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsContentName(CallbackInfoReturnable<Component> callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        if (npc.display != null && NpcDisplayNames.of(npc.display).getName() != null)
            callback.setReturnValue(NpcDisplayNames.name(npc.display));
    }

    /** NPCs that never respawn retain an inert wreck for its wreck lifetime instead of vanilla's removal after the death animation. */
    @Inject(method = "tickDeath", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsKeepWreck(CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        if (NpcWrecks.retainsBody(npc))
        {
            callback.cancel();
            NpcWrecks.tickRetained(npc);
        }
        else
            wolffsmodnpcsKeepCorpse(npc, callback);
    }

    /** A respawning NPC with Retain wreck leaves a copy of its dead body behind as it comes back; a revived one is no wreck. */
    @Inject(method = "reset", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsLeaveWreck(CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        // Closing the editor resets the NPC. A saved clone would run its spawner job and scripts without being in the world.
        if (CloneEditor.isClone(npc))
            callback.cancel();
        else
        {
            NpcWrecks.onReset(npc);
            NpcMounts.onReset(npc);
        }
    }

    @Shadow
    private double calculateStartYPos(BlockPos start)
    {
        throw new AssertionError();
    }

    @Override
    public double wolffsmodnpcsStartGround()
    {
        return calculateStartYPos(((EntityNPCInterface) (Object) this).ais.startPos());
    }

    /** A respawning NPC comes back standing at its start position instead of a block above it. CNPCPlus-Fix redirects the same call to the same height. */
    @WrapOperation(method = "reset", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;getStartYPos()D"))
    private double wolffsmodnpcsRespawnOnTheGround(EntityNPCInterface npc, Operation<Double> startHeight)
    {
        return wolffsmodnpcsStartGround();
    }

    /**
     * Holds a fallen body in its last death pose instead of removing it when the animation ends, until its corpse time has
     * passed. Clients never remove dying entities themselves, so only the server takes over.
     */
    @Unique
    private void wolffsmodnpcsKeepCorpse(EntityNPCInterface npc, CallbackInfo callback)
    {
        if (level().isClientSide || deathTime < FlansCorpses.DEATH_ANIMATION_TICKS - 1)
            return;
        OptionalInt seconds = NpcCorpses.lifeSeconds(npc);
        if (seconds.isEmpty())
            return;
        callback.cancel();
        deathTime = FlansCorpses.DEATH_ANIMATION_TICKS;
        if (seconds.getAsInt() > 0 && ++wolffsmodnpcsCorpseTicks >= seconds.getAsInt() * 20 && !isRemoved())
        {
            level().broadcastEntityEvent(this, EntityEvent.POOF);
            remove(RemovalReason.KILLED);
        }
    }

    // Presentation

    @Override
    public ItemStack wolffsmodnpcsThrowDisplay()
    {
        return getEntityData().get(WOLFFSMODNPCS_THROW_DISPLAY);
    }

    @Override
    public void wolffsmodnpcsThrowDisplay(ItemStack stack)
    {
        if (!level().isClientSide)
        {
            ItemStack display = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
            if (!ItemStack.matches(wolffsmodnpcsThrowDisplay(), display))
                getEntityData().set(WOLFFSMODNPCS_THROW_DISPLAY, display);
        }
    }

    @Override
    public boolean flansmodultimateChargingThrow(InteractionHand hand)
    {
        return hand == InteractionHand.MAIN_HAND && isAlive() && !((EntityNPCInterface) (Object) this).isKilled() && !wolffsmodnpcsThrowDisplay().isEmpty();
    }

    @Inject(method = "getMainHandItem", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsDisplayedThrow(CallbackInfoReturnable<ItemStack> callback)
    {
        // Only the client sees the substitute; server combat, saves and drops keep the original inventory.
        if (level().isClientSide && NpcCrew.vehicleOf(this).isPresent())
            callback.setReturnValue(ItemStack.EMPTY);
        else if (level().isClientSide && isAlive() && !((EntityNPCInterface) (Object) this).isKilled() && !wolffsmodnpcsThrowDisplay().isEmpty())
            callback.setReturnValue(wolffsmodnpcsThrowDisplay());
    }

    @Inject(method = "getOffhandItem", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsCrewEmptyOffhand(CallbackInfoReturnable<ItemStack> callback)
    {
        if (level().isClientSide && NpcCrew.vehicleOf(this).isPresent())
            callback.setReturnValue(ItemStack.EMPTY);
    }

    @Override
    public float flansmodultimateEnginePitch()
    {
        return NpcVehicleSounds.pitch((EntityNPCInterface) (Object) this);
    }

    @Override
    public float wolffsmodnpcsEngineSpeed()
    {
        return getEntityData().get(WOLFFSMODNPCS_ENGINE_SPEED);
    }

    @Override
    public void wolffsmodnpcsEngineSpeed(float share)
    {
        if (!level().isClientSide)
            getEntityData().set(WOLFFSMODNPCS_ENGINE_SPEED, share);
    }

    @Override
    public boolean flansmodultimateBloodEffects()
    {
        return NpcPresentation.of((EntityNPCInterface) (Object) this).isBloodEffects();
    }

    @Override
    public boolean flansmodultimateNeedsAir()
    {
        return NpcPresentation.needsAir((EntityNPCInterface) (Object) this);
    }

    @Override
    public boolean flansmodultimateHurtFlash()
    {
        return NpcPresentation.of((EntityNPCInterface) (Object) this).isHurtFlash();
    }

    @Override
    public boolean flansmodultimateDeathRotation()
    {
        return NpcPresentation.of((EntityNPCInterface) (Object) this).isDeathRotation();
    }

    @Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsEngineReplacesSteps(BlockPos pos, BlockState state, CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        if (NpcMechaSystems.stomp(npc) || NpcPresentation.of(npc).getVehicleSounds().resolve(npc, true).isPresent() || wolffsmodnpcsPlaysFlanSound(npc, 4))
            callback.cancel();
    }

    /** A playing engine sound is the NPC's idle sound; the Custom NPCs idle clip would play over it. Its angry sound stays. */
    @Inject(method = "playAmbientSound", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsEngineReplacesIdle(CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        if (npc.getTarget() != null)
            return;
        if (NpcPresentation.of(npc).getVehicleSounds().resolve(npc, NpcVehicleSounds.moving(npc)).isPresent() || wolffsmodnpcsPlaysFlanSound(npc, 0))
            callback.cancel();
    }

    /**
     * Plays a Flan content sound a Custom NPCs sound slot holds the way the machine it comes from sounds: as far, and as
     * loudly, as a driveable's engine, rather than at the fixed volume and radius Custom NPCs gives its own sounds. A
     * sound from anywhere else stays Custom NPCs', so its voices keep their own category and distance.
     *
     * @return whether the sound was taken over, so that Custom NPCs must not play it as well
     */
    @Unique
    private static boolean wolffsmodnpcsPlaysFlanSound(EntityNPCInterface npc, int slot)
    {
        String sound = npc.advanced.getSound(slot);
        if (!NpcSounds.isFlanSound(sound))
            return false;
        // Both sides reach this; the server's broadcast is what every listener hears, the client's local copy would double it.
        if (!npc.level().isClientSide)
            NpcSounds.play(npc, sound, NpcVehicleSounds.engineRange(npc));
        return true;
    }

    // Equipment

    @Override
    public String flansmodultimateSpecies()
    {
        return NpcSpecies.of((EntityNPCInterface) (Object) this);
    }

    @Override
    public boolean flansArmorEffects()
    {
        return NpcEquipment.enabled((EntityNPCInterface) (Object) this, Feature.ITEM_ARMOR);
    }

    @Override
    public boolean flansmodultimateArmorPotionEffects()
    {
        return flansArmorEffects() && NpcEquipment.enabled((EntityNPCInterface) (Object) this, Feature.ARMOR_POTION_EFFECTS);
    }

    @Override
    public boolean flansArmorProtects(DamageSource source)
    {
        return NpcEquipment.armorResists((EntityNPCInterface) (Object) this, NpcDamageCategory.of(source));
    }

    @Override
    public boolean flansArmorWears()
    {
        return flansArmorEffects() && NpcServerRules.armorDurability((EntityNPCInterface) (Object) this);
    }

    @Override
    public boolean flansMeleeWears()
    {
        return NpcServerRules.meleeDurability((EntityNPCInterface) (Object) this);
    }

    @Override
    public boolean flansWeaponEffects()
    {
        return NpcEquipment.enabled((EntityNPCInterface) (Object) this, Feature.ITEM_WEAPONS);
    }

    @Override
    public boolean flansArmorAnimations()
    {
        return NpcEquipment.enabled((EntityNPCInterface) (Object) this, Feature.ARMOR_ANIMATIONS);
    }

    @Override
    public boolean flansWeaponAnimations()
    {
        return NpcEquipment.enabled((EntityNPCInterface) (Object) this, Feature.WEAPON_ANIMATIONS);
    }

    @Override
    public Optional<Boolean> flansmodultimateDynamicAimPose()
    {
        return switch (NpcTuning.AimPose.values()[NpcTuning.of((EntityNPCInterface) (Object) this).get(NpcTuning.Value.AIM_POSE)])
        {
            case SERVER -> Optional.empty();
            case DYNAMIC -> Optional.of(true);
            case ENFORCED -> Optional.of(false);
        };
    }

    @Override
    public HeldItemSettings flansmodultimateHeldItemSettings(InteractionHand hand)
    {
        return NpcPresentation.of((EntityNPCInterface) (Object) this).hand(hand);
    }

    @Override
    public void flansmodultimateHeldItemSettings(InteractionHand hand, HeldItemSettings settings)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        NpcPresentation.of(npc).hand(hand, settings);
        if (!level().isClientSide)
            npc.updateClient = true;
    }

    @Override
    public boolean flansGunShotAnimations()
    {
        return NpcEquipment.enabled((EntityNPCInterface) (Object) this, Feature.GUN_SHOT_ANIMATION);
    }

    @Override
    public NpcEquipmentRangedGoal wolffsmodnpcsItemGoal()
    {
        return wolffsmodnpcsItemGoal;
    }

    /** Machine models use vehicle proximity fuses; their living entity base must not make them infantry. */
    @Override
    public boolean flansmodultimateDriveableProximityTarget()
    {
        return NpcModels.flan((EntityNPCInterface) (Object) this) != null;
    }

    @Unique
    private void wolffsmodnpcsRegisterGrenadeDevices(EntityNPCInterface npc)
    {
        if (wolffsmodnpcsGrenadeDeviceGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsGrenadeDeviceGoal);
        else
            wolffsmodnpcsGrenadeDeviceGoal = new NpcGrenadeDeviceGoal(npc);
        goalSelector.addGoal(0, wolffsmodnpcsGrenadeDeviceGoal);
    }

    @Override
    public NpcThrowGoal wolffsmodnpcsThrowGoal()
    {
        return wolffsmodnpcsThrowGoal;
    }

    @Override
    public NpcTacticState wolffsmodnpcsTacticState()
    {
        return wolffsmodnpcsTacticState;
    }

    /**
     * The firing goal and the goal that throws now and then beside it claim no flag, so their priority does not matter. A tactic of the mod's own comes first, before the
     * tactical movement Custom NPCs registered. The approach goal takes the priority of Custom NPCs' attack goal: that
     * tactical movement then wins the NPC's movement, and melee, which only starts within melee range where the approach
     * ends, takes over from it there. Safety movement interrupts combat and boarding, while retaining the firing target.
     */
    @Inject(method = "updateTasks", at = @At("TAIL"))
    private void wolffsmodnpcsItemAI(CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        NpcSprinting.removeLegacyGoal(goalSelector);
        // An NPC held to what Custom NPCs alone does is given none of the mod's goals, and loses those it has; each is kept
        // so that turning the mod's features back on, which builds its tasks again, returns it with its memory intact.
        if (!NpcEquipment.modFeatures(npc))
        {
            wolffsmodnpcsRemoveOwnGoals();
            return;
        }
        // Every goal of the mod's own outlives a rebuild of Custom NPCs' tasks: each is re-registered, never replaced, so
        // that a rebuild in the middle of a battle discards neither an ongoing reload, a throwable's cooldown nor a
        // tactic's memory, and costs no garbage. Only the approach goal depends on what the rebuild found.
        if (wolffsmodnpcsBoardingGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsBoardingGoal);
        else
            wolffsmodnpcsBoardingGoal = new NpcBoardingGoal(npc);
        goalSelector.addGoal(1, wolffsmodnpcsBoardingGoal);
        if (wolffsmodnpcsEmplacementGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsEmplacementGoal);
        else
            wolffsmodnpcsEmplacementGoal = new NpcEmplacementGoal(npc);
        goalSelector.addGoal(1, wolffsmodnpcsEmplacementGoal);
        wolffsmodnpcsRegisterGrenadeDevices(npc);
        if (wolffsmodnpcsSafetyGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsSafetyGoal);
        else
            wolffsmodnpcsSafetyGoal = new NpcSafetyGoal(npc);
        goalSelector.addGoal(0, wolffsmodnpcsSafetyGoal);
        wolffsmodnpcsRegisterInfantryAttacks(npc);
        if (wolffsmodnpcsThrowGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsThrowGoal);
        else
            wolffsmodnpcsThrowGoal = new NpcThrowGoal(npc);
        goalSelector.addGoal(1, wolffsmodnpcsThrowGoal);
        if (wolffsmodnpcsTacticGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsTacticGoal);
        else
            wolffsmodnpcsTacticGoal = new NpcTacticGoal(npc);
        goalSelector.addGoal(1, wolffsmodnpcsTacticGoal);
        // It walks an assaulting NPC on along its route between fights, ahead of Custom NPCs' return home, which would take it back.
        if (wolffsmodnpcsAssaultGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsAssaultGoal);
        else
            wolffsmodnpcsAssaultGoal = new NpcAssaultGoal(npc);
        goalSelector.addGoal(1, wolffsmodnpcsAssaultGoal);
        // It keeps an NPC waiting for its start signal where it was placed, ahead of everything else that would move it.
        if (wolffsmodnpcsSignalGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsSignalGoal);
        else
            wolffsmodnpcsSignalGoal = new NpcSignalGoal(npc);
        goalSelector.addGoal(0, wolffsmodnpcsSignalGoal);
        // It carries a Teams bot to its squad's task, and any NPC to its duty, while it has nobody to fight.
        if (wolffsmodnpcsObjectiveGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsObjectiveGoal);
        else
            wolffsmodnpcsObjectiveGoal = new BotObjectiveGoal(npc);
        goalSelector.addGoal(3, wolffsmodnpcsObjectiveGoal);
        // It follows an enemy that slipped into a building, ahead of the objective it would otherwise return to.
        if (wolffsmodnpcsBuildingClearGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsBuildingClearGoal);
        else
            wolffsmodnpcsBuildingClearGoal = new NpcBuildingClearGoal(npc);
        goalSelector.addGoal(2, wolffsmodnpcsBuildingClearGoal);
        if (wolffsmodnpcsApproachGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsApproachGoal);
        wolffsmodnpcsApproachGoal = null;
        goalSelector.getAvailableGoals().stream().filter(goal -> goal.getGoal() instanceof EntityAIAttackTarget).mapToInt(WrappedGoal::getPriority).findFirst().ifPresent(priority ->
        {
            wolffsmodnpcsApproachGoal = new NpcCombatApproachGoal(npc);
            goalSelector.addGoal(priority, wolffsmodnpcsApproachGoal);
        });
    }

    /** Register the restored manoeuvre before normal attacks, retaining sprint/leap priority. */
    @Inject(method = "setResponse", at = @At(value = "FIELD", target = "Lnoppes/npcs/entity/EntityNPCInterface;inventory:Lnoppes/npcs/entity/data/DataInventory;", ordinal = 0))
    private void wolffsmodnpcsRestoreTactics(CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        // This build registers melee immediately before checking its projectile slot. Move it down one priority so
        // the restored manoeuvre wins movement; subsequent ranged/wander registrations use the incremented count.
        goalSelector.getAvailableGoals().stream().filter(goal -> goal.getGoal() instanceof EntityAIAttackTarget).findFirst().ifPresent(attack ->
        {
            goalSelector.removeGoal(attack.getGoal());
            goalSelector.addGoal(taskCount + 1, attack.getGoal());
        });
        goalSelector.addGoal(taskCount++, new CustomNpcTacticGoal(npc));
    }

    /**
     * Takes every goal of the mod's own off the NPC, keeping the goals themselves for the moment its features return. Listed
     * one by one rather than as an array, which a mixin cannot merge.
     */
    @Unique
    private void wolffsmodnpcsRemoveOwnGoals()
    {
        List<Goal> own = new ArrayList<>();
        own.add(wolffsmodnpcsBoardingGoal);
        own.add(wolffsmodnpcsEmplacementGoal);
        own.add(wolffsmodnpcsGrenadeDeviceGoal);
        own.add(wolffsmodnpcsSafetyGoal);
        own.add(wolffsmodnpcsItemGoal);
        own.add(wolffsmodnpcsMeleeRoleGoal);
        own.add(wolffsmodnpcsMountedGoal);
        own.add(wolffsmodnpcsThrowGoal);
        own.add(wolffsmodnpcsTacticGoal);
        own.add(wolffsmodnpcsAssaultGoal);
        own.add(wolffsmodnpcsSignalGoal);
        own.add(wolffsmodnpcsObjectiveGoal);
        own.add(wolffsmodnpcsBuildingClearGoal);
        own.add(wolffsmodnpcsApproachGoal);
        for (Goal goal : own)
        {
            if (goal != null)
                goalSelector.removeGoal(goal);
        }
        wolffsmodnpcsApproachGoal = null;
    }

    @Unique
    private void wolffsmodnpcsRegisterInfantryAttacks(EntityNPCInterface npc)
    {
        if (wolffsmodnpcsItemGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsItemGoal);
        else
            wolffsmodnpcsItemGoal = new NpcEquipmentRangedGoal(npc);
        goalSelector.addGoal(1, wolffsmodnpcsItemGoal);
        if (wolffsmodnpcsMeleeRoleGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsMeleeRoleGoal);
        else
            wolffsmodnpcsMeleeRoleGoal = new NpcMeleeRoleGoal(npc);
        goalSelector.addGoal(1, wolffsmodnpcsMeleeRoleGoal);
        if (wolffsmodnpcsMountedGoal != null)
            goalSelector.removeGoal(wolffsmodnpcsMountedGoal);
        else
            wolffsmodnpcsMountedGoal = new NpcMountedGoal(npc);
        goalSelector.addGoal(1, wolffsmodnpcsMountedGoal);
    }

    // Teams owns passive healing during a round; explicit healing and vehicle repairs remain independent.
    @Redirect(method = "aiStep", at = @At(value = "FIELD", target = "Lnoppes/npcs/entity/data/DataStats;healthRegen:I", opcode = Opcodes.GETFIELD))
    private int wolffsmodnpcsRoundHealthRegen(noppes.npcs.entity.data.DataStats stats)
    {
        return FlansTeams.usesRoundRegeneration((EntityNPCInterface) (Object) this) ? 0 : stats.healthRegen;
    }

    @Redirect(method = "aiStep", at = @At(value = "FIELD", target = "Lnoppes/npcs/entity/data/DataStats;combatRegen:I", opcode = Opcodes.GETFIELD))
    private int wolffsmodnpcsRoundCombatRegen(noppes.npcs.entity.data.DataStats stats)
    {
        return FlansTeams.usesRoundRegeneration((EntityNPCInterface) (Object) this) ? 0 : stats.combatRegen;
    }

    /** An equipped ranged weapon gets the ranged attack and the ranged variant of the NPC's tactic. */
    @Redirect(method = "setResponse", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/data/DataInventory;getProjectile()Lnoppes/npcs/api/item/IItemStack;"))
    private IItemStack wolffsmodnpcsWeaponChoosesResponse(DataInventory inventory)
    {
        return NpcEquipment.combatProjectile((EntityNPCInterface) (Object) this);
    }

    /**
     * Keeps the entity box at the size Custom NPCs works out for the NPC. It registers its NPCs at 1 x 1 block and resizes the
     * box on only some of the changes that size depends on: a client reading the spawn data, an animation change, mounting.
     * An NPC created on the server kept a block-high box there, and one that got off a vehicle kept the 77% box of a rider,
     * so rounds, arrows and melee aimed at its chest or head passed over it.
     */
    @Unique
    private void wolffsmodnpcsKeepBoxSized()
    {
        EntityDimensions size = getDimensions(getPose());
        if (Float.compare(NpcPlatform.width(size), getBbWidth()) != 0 || Float.compare(NpcPlatform.height(size), getBbHeight()) != 0)
            refreshDimensions();
    }

    /**
     * The dependency's walking-speed getter bypasses the vanilla sprint attribute boost. The whole method is wrapped because
     * CNPCPlus-Fix answers it early with its decimal speed, which an injection at the end would never see.
     */
    @WrapMethod(method = "getSpeed")
    private float wolffsmodnpcsSprintSpeed(Operation<Float> walkingSpeed)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        return NpcTacticalPosture.speed(npc, NpcSprinting.movementSpeed(npc, walkingSpeed.call()));
    }

    @ModifyVariable(method = "setCurrentAnimation", at = @At("HEAD"), argsOnly = true)
    private int wolffsmodnpcsTacticalAnimation(int requested)
    {
        return level().isClientSide ? requested : wolffsmodnpcsTacticState().getPosture().animation(requested);
    }

    /**
     * Custom NPCs builds the NPC's box in getDimensions. Its crouch animation otherwise retains a standing box (crawl already has
     * native dimensions), and Minecraft 1.21 takes the eye height from the final dimensions, so the driveable eye height
     * applies after the posture scaling and the size of a species.
     */
    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        EntityDimensions dimensions = callback.getReturnValue();
        if (!npc.isPassenger() && npc.currentAnimation == noppes.npcs.api.constants.AnimationType.CROUCH)
            dimensions = dimensions.scale(1F, 0.8F);
        // Custom NPCs gives every rider a seated 77% box; an operator standing at a deployed gun keeps its full height like a player.
        else if (npc.deathTime <= 0 && npc.currentAnimation != noppes.npcs.api.constants.AnimationType.SLEEP && npc.currentAnimation != noppes.npcs.api.constants.AnimationType.CRAWL
            && NpcDrivers.standsWhileRiding(npc))
            dimensions = dimensions.scale(1F, 1F / 0.77F);
        EntityDimensions sized = FlansEquipment.speciesDimensions(npc, dimensions);
        callback.setReturnValue(wolffsmodnpcsVehicleState().eyeHeight(npc, sized.height()).map(sized::withEyeHeight).orElse(sized));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void wolffsmodnpcsEquipmentTick(CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        wolffsmodnpcsKeepBoxSized();
        if (level().isClientSide)
            return;
        // Both put back what the mod lent the NPC, so they run before its master switch is read: turning it off takes the
        // armor attributes and the knockback resistance away again.
        wolffsmodnpcsUpdateArmorAttributes();
        NpcProtection.updateKnockback(npc);
        NpcServices.tick(npc);
        if (!NpcEquipment.modFeatures(npc))
        {
            NpcThrowPresentation.clear(npc);
            return;
        }
        NpcSkill.watch(npc);
        if (!NpcFreeze.frozen(npc))
            NpcDuties.tick(npc);
        NpcTacticalPosture.update(npc);
        NpcSprinting.tick(npc, goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.isRunning() && goal.getGoal() == wolffsmodnpcsObjectiveGoal));
        NpcAbilities.tick(npc);
        NpcJetpacks.tick(npc);
        NpcParachutes.tick(npc);
        NpcMounts.tick(npc);
        if (npc.isKilled() || !npc.isAlive() || !NpcEquipment.enabled(npc, Feature.WEAPON_ANIMATIONS))
            NpcThrowPresentation.clear(npc);
        wolffsmodnpcsEngineAudio.tick(npc);
        if (wolffsmodnpcsShieldCooldown > 0)
            wolffsmodnpcsShieldCooldown--;
        if (!flansWeaponEffects() || npc.getTarget() == null || !npc.getTarget().isAlive() || wolffsmodnpcsShieldCooldown > 0)
        {
            if (isUsingItem() && NpcEquipment.shield(getUseItem()))
                stopUsingItem();
        }
        else if (!isUsingItem())
        {
            if (NpcEquipment.shield(getOffhandItem()))
                startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
            else if (NpcEquipment.shield(getMainHandItem()))
                startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

    /**
     * Brings the attributes worn armor lends the NPC in line with its switches. Reading a piece's attributes posts an event
     * each time, so this runs when the armor or the switches change, as vanilla applies armor attributes, and once a second
     * in case something else reset them.
     */
    @Unique
    private void wolffsmodnpcsUpdateArmorAttributes()
    {
        int rules = (flansArmorEffects() ? 1 : 0) | (NpcEquipment.inherits((EntityNPCInterface) (Object) this, EquipmentProperty.ARMOR_KNOCKBACK) ? 2 : 0);
        // Always compared, so that the pieces worn now are remembered.
        boolean armorChanged = wolffsmodnpcsArmorChanged();
        if (!armorChanged && rules == wolffsmodnpcsArmorRules && (tickCount + getId()) % WOLFFSMODNPCS_ARMOR_REFRESH != 0)
            return;
        wolffsmodnpcsArmorRules = rules;
        wolffsmodnpcsApplyArmorAttributes();
    }

    /**
     * @return whether any armor piece differs from when its attributes were last applied, remembering the pieces worn now.
     *         The stack the NPC hands back is compared by identity first: it is the same object from tick to tick unless
     *         something swapped the piece, so a battle of hundreds of soldiers pays for no deep comparison of their armor
     *         tags every tick. An edit of a worn stack in place is not seen that way, and is picked up by the refresh that
     *         applies the attributes once a second regardless.
     */
    @Unique
    private boolean wolffsmodnpcsArmorChanged()
    {
        boolean changed = false;
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (!NpcPlatform.isHumanoidArmor(slot))
                continue;
            ItemStack armor = getItemBySlot(slot);
            if (wolffsmodnpcsArmorWorn[slot.getIndex()] == armor)
                continue;
            ItemStack seen = wolffsmodnpcsArmorSeen[slot.getIndex()];
            wolffsmodnpcsArmorWorn[slot.getIndex()] = armor;
            if (seen == null || !ItemStack.matches(seen, armor))
            {
                wolffsmodnpcsArmorSeen[slot.getIndex()] = armor.copy();
                changed = true;
            }
        }
        return changed;
    }

    @Unique
    private void wolffsmodnpcsApplyArmorAttributes()
    {
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (!NpcPlatform.isHumanoidArmor(slot))
                continue;
            ItemStack armor = getItemBySlot(slot);
            armor.forEachModifier(slot, (attribute, modifier) ->
            {
                var instance = getAttribute(attribute);
                if (instance == null)
                    return;
                if (!wolffsmodnpcsArmorAttribute(attribute))
                    instance.removeModifier(modifier.id());
                else if (!instance.hasModifier(modifier.id()))
                    instance.addTransientModifier(modifier);
            });
        }
    }

    /** Worn armor lends the NPC its attributes, except a knockback resistance the NPC keeps its own value for. */
    @Unique
    private boolean wolffsmodnpcsArmorAttribute(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        if (attribute.equals(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE))
            return NpcEquipment.inherits(npc, EquipmentProperty.ARMOR_KNOCKBACK);
        return flansArmorEffects();
    }

    @Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsItemMelee(Entity target, CallbackInfoReturnable<Boolean> callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        // An aircraft below its attack altitude attacks with nothing, whatever asks it to, nor does an NPC at the wheel, nor a
        // machine with nothing to strike with.
        if (NpcRepairs.active(npc) || wolffsmodnpcsVehicleState().getFlight().holdsFire() || NpcDrivers.holdsFire(npc) || NpcModels.meleeless(npc))
        {
            callback.setReturnValue(false);
            return;
        }
        // A held Flan gun is swung whether the item or the editor decides the damage.
        NpcItemAttacks.meleeFeedback(npc);
        if (NpcEquipment.itemMelee(npc))
            callback.setReturnValue(NpcItemAttacks.melee(npc, target));
    }

    @Override
    public NpcMeleeState wolffsmodnpcsMeleeState()
    {
        return wolffsmodnpcsMelee;
    }

    /** Both arms synchronize independently of the humanoid held-item slots. */
    @Override
    public ItemStack flansmodultimateMechaTool(boolean left)
    {
        return getEntityData().get(left ? WOLFFSMODNPCS_MECHA_LEFT_TOOL : WOLFFSMODNPCS_MECHA_TOOL);
    }

    @Override
    public int flansmodultimateMechaLightLevel()
    {
        return getEntityData().get(WOLFFSMODNPCS_MECHA_LIGHT) & 15;
    }

    @Override
    public boolean flansmodultimateMechaForceDark()
    {
        return (getEntityData().get(WOLFFSMODNPCS_MECHA_LIGHT) & 16) != 0;
    }

    @Override
    public NpcDriver wolffsmodnpcsDriver()
    {
        return wolffsmodnpcsDriver;
    }

    /**
     * Vanilla's body rotation control holds a moving mob's head within this many degrees of its body, on every client as
     * well as the server. A turret whose traverse travels as the head yaw would be pulled back toward the hull on clients
     * while the vehicle moves, and left there until the server's head yaw next changed, so it is free to turn all round.
     */
    @Override
    public int getMaxHeadYRot()
    {
        return wolffsmodnpcsVehicleState().isTurretInHead() ? 180 : super.getMaxHeadYRot();
    }

    @Override
    public void onEquippedItemBroken(net.minecraft.world.item.Item item, EquipmentSlot slot)
    {
        super.onEquippedItemBroken(item, wolffsmodnpcsMelee.breakSlot(slot));
    }

    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsNativeArmor(DamageSource source, float amount, CallbackInfoReturnable<Float> callback)
    {
        if (NpcEquipment.armorResists((EntityNPCInterface) (Object) this, NpcDamageCategory.of(source)))
            callback.setReturnValue(super.getDamageAfterArmorAbsorb(source, amount));
    }

    @Inject(method = "fireImmune", at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsArmorFireProtection(CallbackInfoReturnable<Boolean> callback)
    {
        if (NpcEquipment.armorProtects((EntityNPCInterface) (Object) this, EquipmentProperty.ARMOR_FIRE, EquippedArmorProperties::fireResistance))
            callback.setReturnValue(true);
    }

    @Inject(method = "decreaseAirSupply", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsArmorAir(int air, CallbackInfoReturnable<Integer> callback)
    {
        // Crew breathe inside their vehicle, a diving submarine included.
        if (NpcEquipment.armorProtects((EntityNPCInterface) (Object) this, EquipmentProperty.ARMOR_BREATHING, EquippedArmorProperties::waterBreathing) || NpcCrew.vehicleOf(this).isPresent())
            callback.setReturnValue(air);
    }

    /**
     * Flan armor that makes its wearer invisible, or is itself the body of a species, hides the NPC's body and leaves the
     * armor drawn, as it does for a player. Custom NPCs ignores that effect, so the armor is read directly; only on the client, which leaves what the
     * server makes of the NPC unchanged.
     */
    @Inject(method = "isInvisible", at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsArmorHidesBody(CallbackInfoReturnable<Boolean> callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        if (level().isClientSide && !callback.getReturnValueZ() && (FlansEquipment.hidesBody(npc) || NpcEquipment.armorProtects(npc, EquippedArmorProperties::invisibility)))
            callback.setReturnValue(true);
    }

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsArmorFall(float distance, float multiplier, DamageSource source, CallbackInfoReturnable<Boolean> callback)
    {
        if (wolffsmodnpcsMechaSystems.getUpgrades().stopFallDamage()
            || NpcEquipment.armorProtects((EntityNPCInterface) (Object) this, EquipmentProperty.ARMOR_FALL, EquippedArmorProperties::negatesFallDamage))
            callback.setReturnValue(false);
    }

    @Redirect(method = "hurt", at = @At(value = "INVOKE", target = "Lnoppes/npcs/Resistances;applyResistance(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float wolffsmodnpcsArmorNotEditor(Resistances resistances, DamageSource source, float amount)
    {
        return NpcEquipment.armorResists((EntityNPCInterface) (Object) this, NpcDamageCategory.of(source))
            ? amount
            : NpcProtection.resist((EntityNPCInterface) (Object) this, resistances, source, amount);
    }

    @Redirect(method = "knockback", at = @At(value = "FIELD", target = "Lnoppes/npcs/Resistances;knockback:F", opcode = Opcodes.GETFIELD))
    private float wolffsmodnpcsNativeKnockback(Resistances resistances)
    {
        return NpcEquipment.inherits((EntityNPCInterface) (Object) this, EquipmentProperty.ARMOR_KNOCKBACK) ? 1F : resistances.knockback;
    }

    // LivingEntity's default equipment wear hooks are empty for ordinary mobs.
    @Override
    protected void hurtArmor(DamageSource source, float amount)
    {
        if (!flansArmorWears() || amount <= 0F)
            return;
        int wear = Math.max(1, (int) (amount / 4F));
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (NpcPlatform.isHumanoidArmor(slot))
            {
                ItemStack stack = getItemBySlot(slot);
                if (stack.getItem() instanceof net.minecraft.world.item.ArmorItem && stack.canBeHurtBy(source))
                    stack.hurtAndBreak(wear, this, slot);
            }
        }
    }

    @Override
    protected void hurtCurrentlyUsedShield(float amount)
    {
        if (amount >= 3F && flansWeaponEffects() && NpcEquipment.shield(getUseItem()))
        {
            getUseItem().hurtAndBreak(1 + (int) amount, this, getSlotForHand(getUsedItemHand()));
            if (getUseItem().isEmpty())
                stopUsingItem();
        }
    }

    @Override
    protected void blockUsingShield(LivingEntity attacker)
    {
        super.blockUsingShield(attacker);
        if (attacker.getMainHandItem().canDisableShield(getUseItem(), this, attacker))
        {
            wolffsmodnpcsShieldCooldown = 100;
            stopUsingItem();
            level().broadcastEntityEvent(this, (byte) 30);
        }
    }

    // Ranged attack

    @Inject(method = "performRangedAttack", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsFireFlanRound(LivingEntity target, float distanceFactor, CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        // The fallback ranged AI waits by itself; this stops scripts and anything else that pulls the trigger.
        // A gun whose turret has been shot off stays silent, and an NPC at the wheel fights with the driveable's weapons.
        // A throw being wound up beside the NPC's other attacks holds them meanwhile.
        // Guns wait for a bot to react, while bombs must take their brief release window.
        if (NpcRepairs.active(npc) || wolffsmodnpcsVehicleState().getFlight().holdsFire() || wolffsmodnpcsVehicleState().getParts().effects().gunDisabled() || NpcDrivers.holdsFire(npc)
            || NpcCrew.holdsFire(npc) || NpcThrowGoal.throwing(npc) || NpcSkill.holdsFire(npc, target, wolffsmodnpcsVehicleState().isBombing()) || NpcInfantryAirDefense.holdsFire(npc, target))
        {
            callback.cancel();
            return;
        }
        NpcWatch.attack(npc);
        if (NpcEquipment.weaponAuthority(npc))
        {
            // Scripted ranged triggers use the same item action, never the editor projectile template.
            if (NpcEquipment.ranged(npc) && NpcItemAttacks.ranged(npc, target))
                NpcItemAttacks.launched(npc, target, NpcEquipment.offHandPrimary(npc) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            callback.cancel();
            return;
        }
        if (NpcRangedAttack.fire(npc, target, distanceFactor == 1F, wolffsmodnpcsRound))
        {
            wolffsmodnpcsRound = wolffsmodnpcsRound >= Integer.MAX_VALUE / 10 - 1 ? 0 : wolffsmodnpcsRound + 1;
            callback.cancel();
            return;
        }
        // A projectile slot that only holds a throwable thrown now and then launches nothing of Custom NPCs' own either.
        if (NpcThrowables.fire(npc, target, distanceFactor == 1F) || NpcAmmunition.modelTemplate(npc).isEmpty() && npc.inventory.getProjectile() != null)
            callback.cancel();
    }

    // Protection

    @Override
    public Optional<IContentType> flansmodultimateDamageModel()
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        if (!NpcEquipment.enabled(npc, Feature.VEHICLE_DAMAGE) || !(npc instanceof EntityCustomNpc custom) || !(custom.modelData.getEntity(npc) instanceof FlanModelEntity model))
            return Optional.empty();
        return Optional.ofNullable(model.getInfoType());
    }

    @Override
    public boolean flansmodultimateModelArmour()
    {
        return NpcEquipment.enabled((EntityNPCInterface) (Object) this, Feature.MODEL_ARMOUR);
    }

    @Override
    public Optional<HumanoidBody> flansmodultimateHumanoidBody()
    {
        return NpcHumanoidBody.of((EntityNPCInterface) (Object) this);
    }

    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true)
    private float wolffsmodnpcsVehicleMeleeDamage(float amount, DamageSource source, float originalAmount)
    {
        return NpcProtection.meleeDamage((EntityNPCInterface) (Object) this, source, amount);
    }

    // After the HEAD damage normalization, before resistance, damage scripts or hit side effects.
    @Inject(method = "hurt", at = @At(value = "INVOKE", target = "Lnoppes/npcs/Resistances;applyResistance(Lnet/minecraft/world/damagesource/DamageSource;F)F"), cancellable = true)
    private void wolffsmodnpcsIgnoreHit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback)
    {
        if (!level().isClientSide && (FlansMelee.protectRider((EntityNPCInterface) (Object) this, source, amount) || NpcCrew.shielded(this, source, amount)
            || NpcProtection.ignores((EntityNPCInterface) (Object) this, source, amount)))
            callback.setReturnValue(false);
    }

    // Peaceful

    /**
     * Vanilla never lets a mob attack a player on Peaceful; Teams bots fight players on every difficulty, and other NPCs too
     * while the server's Peaceful combat setting is on. The installed NeoForge build inherits vanilla's {@code canAttack}
     * rather than overriding it as the Forge build does, so the rule is added as an override instead of an injection.
     */
    @Override
    public boolean canAttack(LivingEntity target)
    {
        if (target instanceof Player && level().getDifficulty() == Difficulty.PEACEFUL && (BotTag.isBot(this) || NpcServerRules.peacefulCombat((EntityNPCInterface) (Object) this)))
            return target.canBeSeenAsEnemy();
        return super.canAttack(target);
    }

    // Friendly fire

    /** Custom NPCs spares every hit from an NPC of the same faction; friendly fire lets it land where it is on. */
    @Redirect(method = "hurt", at = @At(value = "FIELD", target = "Lnoppes/npcs/controllers/data/Faction;id:I", opcode = Opcodes.GETFIELD, ordinal = 0))
    private int wolffsmodnpcsFriendlyFireFaction(Faction attackerFaction, DamageSource source, float amount)
    {
        // The attacker's faction id is compared with this NPC's: a different value lets the hit through.
        LivingEntity attacker = FriendlyFire.attacker(source);
        return attacker instanceof EntityNPCInterface && FriendlyFire.lands((EntityNPCInterface) (Object) this, attacker) ? ~attackerFaction.id : attackerFaction.id;
    }

    /** Custom NPCs spares every hit from a player the faction is friendly to; friendly fire lets it land where it is on. */
    @Redirect(method = "hurt", at = @At(value = "INVOKE", target = "Lnoppes/npcs/controllers/data/Faction;isFriendlyToPlayer(Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean wolffsmodnpcsFriendlyFirePlayer(Faction faction, Player player)
    {
        return faction.isFriendlyToPlayer(player) && !FriendlyFire.lands((EntityNPCInterface) (Object) this, player);
    }

    /**
     * A hit from a friend, landed or not, does not turn the NPC on that friend. Nor does Custom NPCs turn an NPC already fighting
     * on an attacker nearer than its target unless its retarget policy is that rule: {@link NpcRetargeting} decides for the
     * others once the combat handler has counted the hit. Only that turn finds the NPC fighting and with a target here. A vehicle
     * holds a dangerous target against a harmless attacker under every policy.
     */
    @Redirect(method = "hurt", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;setTarget(Lnet/minecraft/world/entity/LivingEntity;)V", remap = true))
    private void wolffsmodnpcsFriendlyFireTarget(EntityNPCInterface npc, LivingEntity target)
    {
        if (target != null && (FriendlyFire.areFriends(npc, target) || NpcRetargeting.holds(npc, target) || npc.isAttacking() && npc.getTarget() != null && !NpcRetargeting.customNpcsDecides(npc)))
            return;
        npc.setTarget(target);
    }

    /** Nor does it call the NPC's faction to defend it against that friend. */
    @Redirect(method = "hurt", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;onAttack(Lnet/minecraft/world/entity/LivingEntity;)V"))
    private void wolffsmodnpcsFriendlyFireDefence(EntityNPCInterface defender, LivingEntity attacker)
    {
        if (!FriendlyFire.areFriends(defender, attacker))
            defender.onAttack(attacker);
    }

    @Override
    public Optional<IPartBody> flansmodultimatePartBody()
    {
        return wolffsmodnpcsVehicleState().getParts().body();
    }

    @Override
    public boolean flansmodultimateRepair(Vec3 origin, int amount)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        NpcParts parts = wolffsmodnpcsVehicleState().getParts();
        return parts.body().map(body -> parts.repairs().tool(npc, body, origin, amount)).orElse(false);
    }

    @Override
    public boolean flansmodultimateRestore()
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        NpcParts parts = wolffsmodnpcsVehicleState().getParts();
        return parts.body().map(body -> parts.repairs().restore(npc, body)).orElse(false);
    }

    @Override
    public boolean flansmodultimateStartRepair()
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        NpcParts parts = wolffsmodnpcsVehicleState().getParts();
        return parts.body().map(body -> parts.repairs().start(npc, body)).orElse(false);
    }

    @Override
    public boolean flansmodultimateRebuild(net.minecraft.world.entity.player.Player player, String part)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        NpcParts parts = wolffsmodnpcsVehicleState().getParts();
        return parts.body().map(body -> parts.repairs().rebuild(npc, body, player, part)).orElse(false);
    }

    @Override
    public boolean flansmodultimateHurtPart(String part, DamageSource source, float amount)
    {
        return wolffsmodnpcsVehicleState().getParts().hurtPart((EntityNPCInterface) (Object) this, part, source, amount);
    }

    @Inject(method = "actuallyHurt", at = @At("HEAD"))
    private void wolffsmodnpcsBeforePartDamage(DamageSource source, float amount, CallbackInfo callback)
    {
        wolffsmodnpcsVehicleState().getParts().beforeDamage((EntityNPCInterface) (Object) this);
    }

    // The health lost is handed to the part that was struck before the NPC is checked for death.
    @Inject(method = "actuallyHurt", at = @At("RETURN"))
    private void wolffsmodnpcsAfterPartDamage(DamageSource source, float amount, CallbackInfo callback)
    {
        wolffsmodnpcsVehicleState().getParts().afterDamage((EntityNPCInterface) (Object) this, source);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void wolffsmodnpcsSaveParts(CompoundTag tag, CallbackInfo callback)
    {
        CompoundTag parts = wolffsmodnpcsVehicleState().getParts().save();
        if (parts != null)
            tag.put(NpcParts.NBT_KEY, parts);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void wolffsmodnpcsReadParts(CompoundTag tag, CallbackInfo callback)
    {
        if (tag.contains(NpcParts.NBT_KEY, net.minecraft.nbt.Tag.TAG_COMPOUND))
            wolffsmodnpcsVehicleState().getParts().load(tag.getCompound(NpcParts.NBT_KEY));
    }

    // Type properties

    @Inject(method = "tick", at = @At("HEAD"))
    private void wolffsmodnpcsInheritType(CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        // Zero doubles as "not measuring": the clock never reads it in practice.
        wolffsmodnpcsTickStarted = !npc.level().isClientSide && (NpcProfiler.server() || NpcWatch.watched(npc)) ? System.nanoTime() : 0L;
        if (!npc.level().isClientSide)
        {
            wolffsmodnpcsExternalImpulses.absorb(npc);
            NpcProtection.updateKnockback(npc);
            NpcAmmunition.refillEmptySlots(npc);
            wolffsmodnpcsMechaSystems.refresh(npc);
            MechaUpgrades upgrades = wolffsmodnpcsMechaSystems.getUpgrades();
            getEntityData().set(WOLFFSMODNPCS_MECHA_LIGHT, upgrades.lightLevel() | (upgrades.forceDark() ? 16 : 0));
            ItemStack left = NpcMechaTools.hand(npc, true);
            if (!ItemStack.matches(left, getEntityData().get(WOLFFSMODNPCS_MECHA_LEFT_TOOL)))
                getEntityData().set(WOLFFSMODNPCS_MECHA_LEFT_TOOL, left.copy());
            ItemStack sword = NpcMechaTools.hand(npc, false);
            if (!ItemStack.matches(sword, getEntityData().get(WOLFFSMODNPCS_MECHA_TOOL)))
                getEntityData().set(WOLFFSMODNPCS_MECHA_TOOL, sword.copy());
            NpcTypeProperties.of(npc).refresh(npc);
            // Vanilla's flying navigator does not run the base navigator's tick, so the NPC takes up its path searches itself.
            if (npc.getNavigation() instanceof NpcPathWorkers.Navigator navigator)
                navigator.wolffsmodnpcsTakeUpPathSearch();
        }
    }

    @Inject(method = "writeSpawnData()Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"))
    private void wolffsmodnpcsSyncTypeDefaults(CallbackInfoReturnable<CompoundTag> callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        callback.getReturnValue().put(WOLFFSMODNPCS_TYPE_DEFAULTS, NpcTypeProperties.of(npc).syncDefaults(npc));
        BotTag.writeClient(npc, callback.getReturnValue());
        AllyNameTags.writeClient(npc, callback.getReturnValue());
        NpcRoute.writeClient(npc, callback.getReturnValue());
    }

    @ModifyVariable(method = "readSpawnData(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("HEAD"), argsOnly = true)
    private CompoundTag wolffsmodnpcsMigrateSpawnRenderer(CompoundTag tag)
    {
        return NpcSkins.keepEditedLooks((EntityNPCInterface) (Object) this, FlanModelRendering.migrateNpc(tag, "ModelData"));
    }

    @Inject(method = "readSpawnData(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("TAIL"))
    private void wolffsmodnpcsReadTypeDefaults(CompoundTag tag, CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        if (!npc.level().isClientSide)
            return;
        if (tag.contains(WOLFFSMODNPCS_TYPE_DEFAULTS))
            NpcTypeProperties.of(npc).readSyncedDefaults(npc, tag.getCompound(WOLFFSMODNPCS_TYPE_DEFAULTS));
        BotTag.readClient(npc, tag);
        AllyNameTags.readClient(npc, tag);
        NpcRoute.readClient(npc, tag);
        NpcSkins.resolveOnClient(npc);
    }

    /** Clients cannot rely on {@code getFaction()}, which looks the faction up among those they may not know. */
    @Override
    public int wolffsmodnpcsFactionId()
    {
        return getEntityData().get(FactionData);
    }

    // Vehicle simulation

    @Inject(method = "canBeCollidedWith", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsUseHullCollision(CallbackInfoReturnable<Boolean> callback)
    {
        if (wolffsmodnpcsHasSolidHull())
            callback.setReturnValue(false);
    }

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsNoHullPushing(CallbackInfoReturnable<Boolean> callback)
    {
        if (wolffsmodnpcsHasSolidHull())
            callback.setReturnValue(false);
    }

    /** Skips the search for neighbours whose only outcome is an event nobody receives. CNPCPlus-Fix does the same, so either may answer. */
    @Inject(method = "onCollide", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsSkipUnusedCollisions(CallbackInfo callback)
    {
        if (!level().isClientSide && !NpcCollisions.observed((EntityNPCInterface) (Object) this))
            callback.cancel();
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsNoHullPushOthers(CallbackInfo callback)
    {
        // isPushable only protects this NPC; its own pushEntities still calls player.push(this). A dead body pushes nobody either.
        if (wolffsmodnpcsHasSolidHull() || ((EntityNPCInterface) (Object) this).isKilled())
            callback.cancel();
    }

    @Unique
    private boolean wolffsmodnpcsHasSolidHull()
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        return NpcEquipment.enabled(npc, Feature.PART_HITBOXES) && NpcEquipment.enabled(npc, Feature.SOLID_HITBOXES) && flansmodultimatePartBody().isPresent();
    }

    // Collision setting

    /** Nothing moves the NPC, so its own search for entities to push would only push them away, which theirs does too. */
    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsPushedByNothing(CallbackInfo callback)
    {
        if (NpcPushing.movedByNothing((EntityNPCInterface) (Object) this))
            callback.cancel();
    }

    /** The entity touching the NPC pushes it, as it pushes the entity back, only where its collision setting allows. */
    @Override
    public void push(Entity entity)
    {
        if (NpcPushing.movedBy((EntityNPCInterface) (Object) this, entity))
        {
            super.push(entity);
            return;
        }
        Vec3 motion = getDeltaMovement();
        boolean impulse = hasImpulse;
        super.push(entity);
        setDeltaMovement(motion);
        hasImpulse = impulse;
    }

    /** The NPC pushing an entity it touches is pushed back by it only where its collision setting allows. */
    @Override
    protected void doPush(Entity entity)
    {
        if (NpcPushing.movedBy((EntityNPCInterface) (Object) this, entity))
        {
            super.doPush(entity);
            return;
        }
        Vec3 motion = getDeltaMovement();
        boolean impulse = hasImpulse;
        super.doPush(entity);
        setDeltaMovement(motion);
        hasImpulse = impulse;
    }

    /** Only the server holds a single NPC still, so that clients go on placing it where the server says it is. */
    @WrapOperation(method = {"aiStep", "hurt"}, at = @At(value = "FIELD", target = "Lnoppes/npcs/CustomNpcs;FreezeNPCs:Z", opcode = Opcodes.GETSTATIC))
    private boolean wolffsmodnpcsFreezeOne(Operation<Boolean> original)
    {
        return original.call() || !level().isClientSide && NpcFreeze.own((EntityNPCInterface) (Object) this);
    }

    // Despawning

    /** Custom NPCs removes only NPCs whose respawn setting is Naturally; the despawn setting and the hire rule decide instead. */
    @Inject(method = "removeWhenFarAway", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsDespawnSetting(double distanceToPlayer, CallbackInfoReturnable<Boolean> callback)
    {
        // Asked for while the entity is still being constructed, before it has settings to look at.
        if (((EntityNPCInterface) (Object) this).stats != null)
            callback.setReturnValue(NpcDespawning.despawns((EntityNPCInterface) (Object) this));
    }

    @Override
    public NpcVehicleState wolffsmodnpcsVehicleState()
    {
        if (wolffsmodnpcsVehicle == null)
            wolffsmodnpcsVehicle = new NpcVehicleState();
        return wolffsmodnpcsVehicle;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void wolffsmodnpcsVehicleTick(CallbackInfo callback)
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        NpcVehicleState state = wolffsmodnpcsVehicleState();
        boolean server = !level().isClientSide;
        // Frozen NPCs neither fly, drive nor man guns, as Custom NPCs holds their own AI still.
        boolean acting = server && !NpcFreeze.frozen(npc);
        if (acting)
        {
            NpcTargetRules.release(npc);
            // Before the model state, which reads the heading these leave the NPC with.
            if (!NpcRepairs.active(npc))
                state.getFlight().tick(npc);
            state.getSubmarine().tick(npc);
        }
        state.tick(npc);
        if (server)
        {
            NpcMobility.tick(npc);
            if (acting)
                wolffsmodnpcsMechaSystems.tick(npc);
            state.getParts().body().ifPresent(body -> state.getParts().repairs().shipMotion(npc, body));
            NpcPathDebug.tick(npc, state);
            NpcAimDebug.tick(npc, state);
            EvilMachines.tick(npc);
        }
        if (acting)
        {
            NpcCrew.tick(npc);
            CrewDisembark.tick(npc);
            wolffsmodnpcsGunners.tick(npc);
            wolffsmodnpcsDriverGuns.tick(npc);
            NpcDrivers.tick(npc);
        }
        else if (server)
            NpcFreeze.tick(npc);
        if (server)
            wolffsmodnpcsExternalImpulses.settle(npc.getDeltaMovement());
        if (wolffsmodnpcsTickStarted != 0L)
        {
            long nanos = System.nanoTime() - wolffsmodnpcsTickStarted;
            if (NpcProfiler.server())
                NpcProfiler.npcTick(nanos);
            NpcWatch.tick(npc, nanos);
        }
    }

    // Apply to the final input: Custom NPCs replaces the argument with rider controls when mounted.
    @ModifyArg(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/PathfinderMob;travel(Lnet/minecraft/world/phys/Vec3;)V", remap = true), index = 0)
    private Vec3 wolffsmodnpcsDrive(Vec3 travel)
    {
        if (level().isClientSide)
            return travel;
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        if (NpcRepairs.active(npc))
        {
            NpcRepairs.hold(npc);
            return Vec3.ZERO;
        }
        Vec3 driven = wolffsmodnpcsVehicleState().getParts().effects().movementInput(wolffsmodnpcsVehicleState().beforeTravel(npc, travel));
        // A vehicle set to stand turns on the spot but goes nowhere, however its driving or flight would move it.
        if (wolffsmodnpcsVehicleState().isActive() && npc.ais.getMovingType() == WOLFFSMODNPCS_STANDING && !(npc.isVehicle() && npc.ais.mountControl))
        {
            Vec3 motion = getDeltaMovement();
            setDeltaMovement(0D, motion.y, 0D);
            return new Vec3(0D, driven.y, 0D);
        }
        // Broken tracks, wheels and engines slow the NPC down or stop it, and so do a grade too steep for its engine
        // and soft ground under its wheels.
        float factor = NpcMobility.landFactor(npc) * wolffsmodnpcsVehicleState().climbFactor(npc) * wolffsmodnpcsVehicleState().surfaceFactor(npc);
        return factor == 1F ? driven : new Vec3(driven.x * factor, driven.y, driven.z * factor);
    }

    @Inject(method = "getWaterSlowDown", at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsWaterSpeed(CallbackInfoReturnable<Float> callback)
    {
        callback.setReturnValue(NpcMobility.waterSlowDown((EntityNPCInterface) (Object) this, callback.getReturnValueF()));
    }

    // Custom NPCs sets the step height attribute on every move; the path search reads this.
    @Override
    public float maxUpStep()
    {
        // Asked for while the entity is still being constructed, before it has settings to look at.
        if (((EntityNPCInterface) (Object) this).stats == null)
            return super.maxUpStep();
        OptionalDouble step = NpcMobility.stepHeight((EntityNPCInterface) (Object) this);
        return step.isPresent() ? (float) step.getAsDouble() : super.maxUpStep();
    }

    @Override
    protected float getJumpPower()
    {
        return NpcMobility.jumpPower((EntityNPCInterface) (Object) this, super.getJumpPower());
    }

    @Override
    public void jumpFromGround()
    {
        if (!NpcMobility.keepsWheelsDown((EntityNPCInterface) (Object) this))
            super.jumpFromGround();
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move)
    {
        if (!hasPassenger(passenger) || !NpcCrew.positionRider((EntityNPCInterface) (Object) this, passenger, move))
            super.positionRider(passenger, move);
    }

    @Override
    public AABB getBoundingBoxForCulling()
    {
        EntityNPCInterface npc = (EntityNPCInterface) (Object) this;
        return wolffsmodnpcsVehicleState().cullingBox(npc).or(() -> NpcModels.unhitCullingBox(npc)).orElseGet(super::getBoundingBoxForCulling);
    }

    // Crew

    @Override
    public boolean flansmodultimateHasSeatBodyRotation()
    {
        return NpcCrew.vehicleOf(this).isPresent();
    }

    @Override
    public Quaternionf flansmodultimateRiderTilt(float partialTick)
    {
        // Riders of an NPC drawn as a Flan vehicle lean with its hull as it is drawn.
        NpcVehicleState state = NpcVehicleState.of((EntityNPCInterface) (Object) this);
        return NpcRiderTilt.of(state.attitudePitch(partialTick), state.attitudeBank(partialTick));
    }

    @Override
    public boolean flansmodultimateMayYieldSeat(Player player, boolean deployment)
    {
        return NpcSeatPriority.mayYield((EntityNPCInterface) (Object) this, player, deployment);
    }

    @Override
    public boolean flansmodultimateYieldSeat(Player player, boolean deployment)
    {
        return NpcSeatPriority.giveWay((EntityNPCInterface) (Object) this, player, deployment);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger)
    {
        return NpcCrew.canCarry((EntityNPCInterface) (Object) this, passenger).orElseGet(() -> super.canAddPassenger(passenger));
    }

    /**
     * A player on the vehicle's side who uses it gets into a seat instead of talking to it. Placed after Custom NPCs'
     * own tools and interact event, so the wand still edits the vehicle and scripts can still cancel; sneaking talks as before.
     * A hired soldier takes the orders of the player who hired it instead.
     */
    @Inject(method = "mobInteract", at = @At(value = "INVOKE", target = "Lnoppes/npcs/controllers/data/Faction;isAggressiveToPlayer(Lnet/minecraft/world/entity/player/Player;)Z"), cancellable = true)
    private void wolffsmodnpcsCarryPlayer(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback)
    {
        if (NpcCrew.carry((EntityNPCInterface) (Object) this, player) || NpcServices.openOrders((EntityNPCInterface) (Object) this, player))
            callback.setReturnValue(InteractionResult.CONSUME);
    }

    /** Crew holding their fire take no target, and attackers aiming at shielded crew aim at their vehicle. */
    @ModifyVariable(method = "setTarget", at = @At("HEAD"), argsOnly = true)
    private LivingEntity wolffsmodnpcsCrewTarget(LivingEntity target)
    {
        return NpcCrew.target((EntityNPCInterface) (Object) this, target);
    }

    @Inject(method = "die", at = @At("HEAD"))
    private void wolffsmodnpcsCrewOnDeath(DamageSource source, CallbackInfo callback)
    {
        if (!level().isClientSide)
        {
            NpcCrew.destroyed((EntityNPCInterface) (Object) this);
            NpcMounts.onDeath((EntityNPCInterface) (Object) this);
        }
    }

    /** Custom NPCs can enter its killed state directly, ejecting passengers before deleting its body. */
    @Inject(method = "remove", at = @At("HEAD"))
    private void wolffsmodnpcsCrewOnKilledRemoval(Entity.RemovalReason reason, CallbackInfo callback)
    {
        if (!level().isClientSide && reason == Entity.RemovalReason.KILLED)
            NpcCrew.destroyed((EntityNPCInterface) (Object) this);
    }

    @Inject(method = "delete", at = @At("HEAD"))
    private void wolffsmodnpcsCrewOnDelete(CallbackInfo callback)
    {
        NpcCrew.deleted((EntityNPCInterface) (Object) this);
        NpcMounts.onDelete((EntityNPCInterface) (Object) this);
    }

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void wolffsmodnpcsDefineCrewSeat(SynchedEntityData.Builder builder, CallbackInfo callback)
    {
        builder.define(WOLFFSMODNPCS_CREW_SEAT, NpcCrew.NO_SEAT);
        builder.define(WOLFFSMODNPCS_RIDER_SEATS, new CompoundTag());
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void wolffsmodnpcsReadCrew(CompoundTag tag, CallbackInfo callback)
    {
        getEntityData().set(WOLFFSMODNPCS_CREW_SEAT, tag.contains(WOLFFSMODNPCS_CREW_SEAT_KEY) ? tag.getInt(WOLFFSMODNPCS_CREW_SEAT_KEY) : NpcCrew.NO_SEAT);
        wolffsmodnpcsCrewedAs = tag.hasUUID(WOLFFSMODNPCS_CREWED_AS_KEY) ? tag.getUUID(WOLFFSMODNPCS_CREWED_AS_KEY) : null;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void wolffsmodnpcsSaveCrew(CompoundTag tag, CallbackInfo callback)
    {
        if (wolffsmodnpcsCrewSeat() >= 0)
            tag.putInt(WOLFFSMODNPCS_CREW_SEAT_KEY, wolffsmodnpcsCrewSeat());
        if (wolffsmodnpcsCrewedAs != null)
            tag.putUUID(WOLFFSMODNPCS_CREWED_AS_KEY, wolffsmodnpcsCrewedAs);
    }

    @Override
    public int wolffsmodnpcsCrewSeat()
    {
        return getEntityData().get(WOLFFSMODNPCS_CREW_SEAT);
    }

    @Override
    public void wolffsmodnpcsCrewSeat(int seat)
    {
        getEntityData().set(WOLFFSMODNPCS_CREW_SEAT, Math.max(NpcCrew.NO_SEAT, seat));
    }

    @Override
    public CompoundTag wolffsmodnpcsRiderSeats()
    {
        return getEntityData().get(WOLFFSMODNPCS_RIDER_SEATS);
    }

    @Override
    public void wolffsmodnpcsRiderSeats(CompoundTag seats)
    {
        getEntityData().set(WOLFFSMODNPCS_RIDER_SEATS, seats);
    }

    @Override
    public UUID wolffsmodnpcsCrewedAs()
    {
        return wolffsmodnpcsCrewedAs;
    }

    @Override
    public void wolffsmodnpcsCrewedAs(UUID id)
    {
        wolffsmodnpcsCrewedAs = id;
    }

    @Override
    public CrewGunners wolffsmodnpcsGunners()
    {
        return wolffsmodnpcsGunners;
    }

    // Senses

    @Override
    public boolean hasLineOfSight(Entity entity)
    {
        return NpcSight.sees((EntityNPCInterface) (Object) this, entity);
    }

    @ModifyVariable(method = "isInRange(Lnet/minecraft/world/entity/Entity;D)Z", at = @At("HEAD"), argsOnly = true)
    private double wolffsmodnpcsKeepTarget(double range, Entity entity)
    {
        return entity != null && entity == getTarget() ? range + NpcTargetSearch.margin(this) : range;
    }

    // Tracking and render distance

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void wolffsmodnpcsDefineDistance(SynchedEntityData.Builder builder, CallbackInfo callback)
    {
        builder.define(WOLFFSMODNPCS_DISTANCE_DATA, false);
        builder.define(WOLFFSMODNPCS_THROW_DISPLAY, ItemStack.EMPTY);
        builder.define(WOLFFSMODNPCS_ENGINE_SPEED, 0F);
        builder.define(WOLFFSMODNPCS_MECHA_TOOL, ItemStack.EMPTY);
        builder.define(WOLFFSMODNPCS_MECHA_LEFT_TOOL, ItemStack.EMPTY);
        builder.define(WOLFFSMODNPCS_MECHA_LIGHT, 0);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void wolffsmodnpcsReadDistance(CompoundTag tag, CallbackInfo callback)
    {
        getEntityData().set(WOLFFSMODNPCS_DISTANCE_DATA, tag.getBoolean(WOLFFSMODNPCS_DISTANCE_OPT_IN));
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void wolffsmodnpcsSaveDistance(CompoundTag tag, CallbackInfo callback)
    {
        tag.putBoolean(WOLFFSMODNPCS_DISTANCE_OPT_IN, isFlanNpcDistanceOptIn());
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void wolffsmodnpcsChangedModel(CallbackInfo callback)
    {
        Entity npc = this;
        if (npc.level() instanceof ServerLevel level)
        {
            boolean managed = usesFlanNpcDistanceSettings();
            if (managed != wolffsmodnpcsLastDistanceManaged)
            {
                wolffsmodnpcsLastDistanceManaged = managed;
                FlansModApi.refreshEntityTracking(level);
            }
        }
    }

    // The (Object) cast is required: the mixin class itself is unrelated to EntityCustomNpc until merged.
    @SuppressWarnings("java:S1905")
    @Override
    public boolean usesFlanNpcDistanceSettings()
    {
        return isFlanNpcDistanceOptIn() || (Object) this instanceof EntityCustomNpc npc && npc.modelData.getEntity(npc) instanceof FlanModelEntity;
    }

    @Override
    public boolean isFlanNpcDistanceOptIn()
    {
        return getEntityData().get(WOLFFSMODNPCS_DISTANCE_DATA);
    }

    @Override
    public void setFlanNpcDistanceOptIn(boolean enabled)
    {
        Entity npc = this;
        if (!(npc.level() instanceof ServerLevel level) || !level.getServer().isSameThread())
            return;
        npc.getEntityData().set(WOLFFSMODNPCS_DISTANCE_DATA, enabled);
        FlansModApi.refreshEntityTracking(level);
    }
}
