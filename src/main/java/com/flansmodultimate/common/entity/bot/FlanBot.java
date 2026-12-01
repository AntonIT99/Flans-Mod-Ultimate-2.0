package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.api.entity.HumanoidBody;
import com.flansmodultimate.api.entity.IFlanHumanoidBody;
import com.flansmodultimate.apocalyse.common.util.ApocalypseGunCombat;
import com.flansmodultimate.apocalyse.common.util.ApocalypseGunHelper;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.teams.TeamsCombatants;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.BotType;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.platform.entity.FlanMonster;
import com.flansmodultimate.platform.entity.SynchedDataDefinition;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

/**
 * A soldier of a content-pack bot type, as the Labjac Edition's {@code EntityFlansBot}: it wears the type's armour, carries
 * one of its guns with unlimited spare magazines, and fights for the player who placed it, following them until told to hold
 * its ground, or, for a hostile type, against everyone. A soldier placed by a player of a running Teams round fights for
 * that player's team and leaves once the round ends or the player changes team. Its aim and its hesitation before the first
 * shot at a new target follow the type's intelligence. Gameplay state is server side; clients know its type and owner name.
 */
// The depth comes from the Minecraft entity hierarchy.
@SuppressWarnings("java:S110")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FlanBot extends FlanMonster implements IFlanHumanoidBody
{
    private static final EntityDataAccessor<String> DATA_TYPE = SynchedEntityData.defineId(FlanBot.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_OWNER_NAME = SynchedEntityData.defineId(FlanBot.class, EntityDataSerializers.STRING);
    /** The Labjac Edition's own keys for the type and the placer's name. */
    private static final String NBT_TYPE = "Type";
    private static final String NBT_OWNER_NAME = "Placer";
    private static final String NBT_OWNER = "Owner";
    private static final String NBT_FOLLOWING = "FollowingOwner";
    private static final String NBT_ROUND_TEAM = "RoundTeam";
    private static final String NBT_ARMED = "Armed";

    private static final HumanoidBody BODY = HumanoidBody.standard(HumanoidBody.PLAYER_SCALE, 0F);
    private static final float EYE_HEIGHT = 1.62F;
    private static final int RESERVE_SLOTS = 5;
    /** How far a soldier notices and shoots at targets, as the Labjac Edition set its follow range. */
    private static final double TARGET_RANGE = 160D;
    /** Seconds' worth of ticks between checks that a Teams soldier's round and owner's team still hold. */
    private static final int TEAM_CHECK_INTERVAL = 20;
    /** Beyond this many blocks from its owner a following soldier walks back; it stops within the second distance. */
    private static final float FOLLOW_START_DISTANCE = 15F;
    private static final float FOLLOW_STOP_DISTANCE = 10F;
    /**
     * Rounds below this penetration still count as this much against a soldier's armour, as in the Labjac Edition, where it
     * was the default armour penetration and the floor a round's penetration decayed to.
     */
    private static final float MIN_PENETRATION = 2F;
    private static final float BLOCKING_SHARE = 0.7F;
    private static final float BARELY_PENETRATED_DAMAGE = 0.5F;
    private static final float PENETRATED_DAMAGE = 0.95F;

    private final ApocalypseGunCombat gun = new ApocalypseGunCombat(this, ApocalypseGunCombat.Profile.BOT, RESERVE_SLOTS, this::aimLean);
    @Nullable
    private BotType type;
    @Nullable
    @Getter
    private UUID ownerId;
    private boolean followingOwner = true;
    /** The team the soldier was placed for in a Teams round, or null outside one. */
    @Nullable
    private String roundTeam;
    private boolean armed;
    /** Ticks left during which the soldier is still settling its aim on a new target. */
    private float hesitation;
    @Nullable
    private LivingEntity lastTarget;

    public FlanBot(EntityType<? extends FlanBot> entityType, Level level)
    {
        super(entityType, level);
        xpReward = 20;
        if (getNavigation() instanceof GroundPathNavigation navigation)
            navigation.setCanOpenDoors(true);
        setDropChance(EquipmentSlot.MAINHAND, 1F);
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            setDropChance(slot, 0.5F);
    }

    public static AttributeSupplier.Builder createAttributes()
    {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 20D).add(Attributes.MOVEMENT_SPEED, 0.3D).add(Attributes.FOLLOW_RANGE, TARGET_RANGE)
            .add(Attributes.ATTACK_DAMAGE, 2D);
    }

    /**
     * Places a soldier of the type, armed and dressed, for the player who placed it.
     *
     * @param placer
     *            the owner, or null for none; a hostile type never has one
     * @return the soldier, or null when it did not fit or was not added
     */
    @Nullable
    public static FlanBot place(ServerLevel level, BotType type, Vec3 position, @Nullable Player placer)
    {
        FlanBot bot = new FlanBot(FlansModEntities.botEntity.get(), level);
        bot.moveTo(position.x, position.y, position.z, placer == null ? level.random.nextFloat() * 360F : placer.getYRot() + 180F, 0F);
        bot.setYHeadRot(bot.getYRot());
        bot.setYBodyRot(bot.getYRot());
        bot.setBotType(type);
        if (placer != null && !type.isHostile())
        {
            bot.ownerId = placer.getUUID();
            bot.entityData.set(DATA_OWNER_NAME, placer.getGameProfile().getName());
            TeamsManager manager = TeamsManager.getInstance();
            Team team = TeamsCombatants.getPlayingTeam(manager, placer);
            if (team != null && TeamsCombatants.assign(manager, bot, team, 0F))
                bot.roundTeam = team.getShortName();
        }
        bot.arm();
        bot.setHealth(bot.getMaxHealth());
        if (!level.noCollision(bot) || !level.addFreshEntity(bot))
        {
            bot.discard();
            return null;
        }
        return bot;
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_TYPE, StringUtils.EMPTY);
        data.define(DATA_OWNER_NAME, StringUtils.EMPTY);
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> accessor)
    {
        super.onSyncedDataUpdated(accessor);
        if (DATA_TYPE.equals(accessor) && level().isClientSide)
            type = BotType.getBotType(entityData.get(DATA_TYPE));
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        goalSelector.addGoal(3, new GunAttackGoal());
        goalSelector.addGoal(4, new FollowOwnerGoal());
        goalSelector.addGoal(5, new StrollGoal());
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, this::seeks));
    }

    /** @return the soldier's type, or empty before it is known */
    public Optional<BotType> getBotType()
    {
        return Optional.ofNullable(type);
    }

    private void setBotType(BotType botType)
    {
        type = botType;
        entityData.set(DATA_TYPE, botType.getShortName());
        setBase(Attributes.MAX_HEALTH, botType.getMaxHealth());
        setBase(Attributes.MOVEMENT_SPEED, botType.getMovementSpeed());
        setBase(Attributes.KNOCKBACK_RESISTANCE, botType.getKnockbackResistance());
    }

    private void setBase(Holder<Attribute> attribute, double value)
    {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null)
            instance.setBaseValue(value);
    }

    /** Dresses the soldier in the type's armour and hands it one of the type's guns with spare magazines. */
    private void arm()
    {
        if (type == null)
            return;
        armed = true;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
        {
            ItemStack armour = type.getArmour(slot);
            if (!armour.isEmpty())
                setItemSlot(slot, armour);
        }
        type.rollWeapon(random).flatMap(weapon -> ApocalypseGunHelper.loadGun(weapon, random, true)).ifPresent(stack ->
        {
            setItemSlot(EquipmentSlot.MAINHAND, stack);
            gun.stockReserve(random, random.nextInt(4) + 2);
        });
    }

    @Override
    public void aiStep()
    {
        super.aiStep();
        if (level().isClientSide)
            return;
        if (type == null)
        {
            discard();
            return;
        }
        if (!armed)
            arm();
        gun.tick();
        // Carried in a troop hold, a soldier sits still and fights nobody until it gets out.
        if (isInTroopHold())
        {
            setTarget(null);
            return;
        }
        if (hesitation > 0F)
            hesitation -= 1F;
        LivingEntity target = getTarget();
        if (target != lastTarget && target != null)
        {
            // Taking aim at a new target takes a moment, and a moment more to steady.
            hesitation = Math.max(0F, 85F - 0.25F * type.getIntelligence());
            gun.addDelay(Math.max(0F, 50F - 0.15F * type.getIntelligence()));
        }
        lastTarget = target;
        if (roundTeam != null && tickCount % TEAM_CHECK_INTERVAL == 0 && !stillFightsForTeam())
            discard();
    }

    /** A soldier of a Teams round only fights for as long as that round runs and its owner stays on its team. */
    private boolean stillFightsForTeam()
    {
        TeamsManager manager = TeamsManager.getInstance();
        Team current = TeamsCombatants.getPlayingTeam(manager, this);
        if (current == null || !current.getShortName().equals(roundTeam))
            return false;
        Player owner = getOwner();
        return owner == null || TeamsCombatants.getPlayingTeam(manager, owner) == current;
    }

    /** As in the Labjac Edition: up to three, less one percent per IQ point, plus a tenth of the remaining hesitation. */
    private double aimLean()
    {
        return type == null ? 0D : Math.max(0D, 3D - 0.01D * type.getIntelligence() + 0.1D * hesitation);
    }

    @Nullable
    public Player getOwner()
    {
        return ownerId == null ? null : level().getPlayerByUUID(ownerId);
    }

    public boolean isOwnedBy(Entity entity)
    {
        return ownerId != null && ownerId.equals(entity.getUUID());
    }

    /** Whether the target goal goes looking for the entity. */
    private boolean seeks(LivingEntity candidate)
    {
        if (!mayAttack(candidate))
            return false;
        if (TeamsCombatants.isParticipant(TeamsManager.getInstance(), this) && TeamsCombatants.isParticipant(TeamsManager.getInstance(), candidate))
            return TeamsCombatants.areEnemies(TeamsManager.getInstance(), this, candidate);
        return candidate instanceof Player || candidate instanceof FlanBot || candidate instanceof Zombie || candidate instanceof IronGolem;
    }

    /** Whether the soldier may fight the entity at all, hunted down or in return for an attack. */
    private boolean mayAttack(LivingEntity candidate)
    {
        if (candidate == this || type == null)
            return false;
        TeamsManager manager = TeamsManager.getInstance();
        if (TeamsCombatants.isParticipant(manager, this) && TeamsCombatants.isParticipant(manager, candidate))
            return TeamsCombatants.mayHarm(manager, candidate, this).orElse(true) && TeamsCombatants.areEnemies(manager, this, candidate);
        if (roundTeam != null && candidate instanceof Player && TeamsCombatants.getPlayingTeam(manager, candidate) == null)
            return false;
        if (isOwnedBy(candidate))
            return false;
        return !(candidate instanceof FlanBot other) || mayAttackSoldier(other);
    }

    /** Soldiers spare those of their own type, hostile ones each other, and owned ones those of their owner. */
    private boolean mayAttackSoldier(FlanBot other)
    {
        if (type == null || other.type == null || other.type.getShortName().equals(type.getShortName()))
            return false;
        if (type.isHostile() && other.type.isHostile())
            return false;
        return ownerId == null || !ownerId.equals(other.ownerId);
    }

    @Override
    public boolean canAttack(@NotNull LivingEntity target)
    {
        return super.canAttack(target) && !isInTroopHold() && (level().isClientSide || mayAttack(target));
    }

    /** @return whether the soldier rides in a driveable's troop hold */
    public boolean isInTroopHold()
    {
        return getVehicle() instanceof Seat seat && seat.isTroopHold();
    }

    /**
     * Friendly fire between a player and their own soldiers, and between soldiers of one owner, is held back, as the
     * Labjac Edition kept their rounds from hitting each other.
     */
    public static boolean sparesFriendly(LivingEntity victim, LivingEntity attacker)
    {
        if (!(victim instanceof FlanBot) && !(attacker instanceof FlanBot))
            return false;
        UUID victimSide = side(victim);
        return victimSide != null && victimSide.equals(side(attacker));
    }

    @Nullable
    private static UUID side(LivingEntity entity)
    {
        if (entity instanceof FlanBot bot)
            return bot.ownerId;
        return entity instanceof Player player ? player.getUUID() : null;
    }

    /**
     * The share of a round's damage the soldier's own protection lets through, as the Labjac Edition: a round that meets
     * it, with the type's coverage as the chance, deals nothing below 70% of the armour rating, half below the rating and
     * 95% otherwise. Server side.
     *
     * @param penetration
     *            the round's penetration where it struck, in millimetres
     * @param wound
     *            where it struck, for the effect of a stopped round
     */
    public float armourDamageFactor(float penetration, Vec3 wound)
    {
        if (type == null || type.getArmorRating() <= 0F || random.nextFloat() >= type.getArmorCoverage())
            return 1F;
        float armour = type.getArmorRating();
        float effective = Float.isFinite(penetration) ? Math.max(MIN_PENETRATION, penetration) : MIN_PENETRATION;
        if (effective < BLOCKING_SHARE * armour)
        {
            if (level() instanceof ServerLevel server)
                server.sendParticles(ParticleTypes.CRIT, wound.x, wound.y, wound.z, 8, 0.1D, 0.1D, 0.1D, 0.2D);
            return 0F;
        }
        return effective < armour ? BARELY_PENETRATED_DAMAGE : PENETRATED_DAMAGE;
    }

    @Override
    @NotNull
    protected InteractionResult mobInteract(@NotNull Player player, @NotNull InteractionHand hand)
    {
        if (hand != InteractionHand.MAIN_HAND || !isOwnedBy(player))
            return super.mobInteract(player, hand);
        if (!level().isClientSide)
        {
            followingOwner = !followingOwner;
            if (!followingOwner)
                getNavigation().stop();
            player.displayClientMessage(Component.translatable(followingOwner ? "entity.flansmodultimate.bot.following" : "entity.flansmodultimate.bot.holding", getTypeName()), true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    @NotNull
    protected Component getTypeName()
    {
        if (type == null)
            return super.getTypeName();
        String owner = entityData.get(DATA_OWNER_NAME);
        return owner.isEmpty() ? type.getNameComponent() : Component.translatable("entity.flansmodultimate.bot.owned", owner, type.getNameComponent());
    }

    @Override
    public Optional<HumanoidBody> flansmodultimateHumanoidBody()
    {
        return Optional.of(BODY);
    }

    /** 1.21 carries the eye height in the dimensions rather than asking for it separately. */
    @Override
    @NotNull
    protected EntityDimensions getDefaultDimensions(@NotNull Pose pose)
    {
        EntityDimensions dimensions = super.getDefaultDimensions(pose);
        return pose == Pose.STANDING ? dimensions.withEyeHeight(EYE_HEIGHT) : dimensions;
    }

    @Override
    protected void dropEntityDeathLoot(@NotNull DamageSource source, boolean recentlyHit)
    {
        // Ammunition piling up on a Teams map would only feed the players, so soldiers drop none during a round.
        if (TeamsManager.getInstance().getCurrentRound().isEmpty())
            gun.dropReserve();
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer)
    {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful()
    {
        return type == null || type.isHostile();
    }

    @Override
    public boolean isPreventingPlayerRest(@NotNull Player player)
    {
        return !isOwnedBy(player) && super.isPreventingPlayerRest(player);
    }

    @Override
    public void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.addAdditionalSaveData(tag);
        if (type != null)
            tag.putString(NBT_TYPE, type.getShortName());
        if (ownerId != null)
            tag.putUUID(NBT_OWNER, ownerId);
        String ownerName = entityData.get(DATA_OWNER_NAME);
        if (!ownerName.isEmpty())
            tag.putString(NBT_OWNER_NAME, ownerName);
        tag.putBoolean(NBT_FOLLOWING, followingOwner);
        if (roundTeam != null)
            tag.putString(NBT_ROUND_TEAM, roundTeam);
        tag.putBoolean(NBT_ARMED, armed);
        gun.save(tag);
    }

    @Override
    public void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.readAdditionalSaveData(tag);
        BotType saved = BotType.getBotType(tag.getString(NBT_TYPE));
        if (saved != null)
        {
            float health = getHealth();
            setBotType(saved);
            setHealth(tag.contains("Health") ? health : getMaxHealth());
        }
        ownerId = tag.hasUUID(NBT_OWNER) ? tag.getUUID(NBT_OWNER) : null;
        entityData.set(DATA_OWNER_NAME, tag.getString(NBT_OWNER_NAME));
        followingOwner = !tag.contains(NBT_FOLLOWING) || tag.getBoolean(NBT_FOLLOWING);
        roundTeam = tag.contains(NBT_ROUND_TEAM) ? tag.getString(NBT_ROUND_TEAM) : null;
        armed = tag.getBoolean(NBT_ARMED);
        gun.load(tag);
    }

    /**
     * The Labjac Edition's ranged attack: walk towards the target until it has been in sight for a second within range,
     * then stand and shoot whenever it is visible, the gun's cadence and reloads permitting.
     */
    private final class GunAttackGoal extends Goal
    {
        private static final int SIGHTED_TICKS = 20;

        private int seeTime;

        private GunAttackGoal()
        {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse()
        {
            LivingEntity target = getTarget();
            return target != null && target.isAlive() && gun.hasGun();
        }

        @Override
        public void start()
        {
            setAggressive(true);
        }

        @Override
        public void stop()
        {
            setAggressive(false);
            seeTime = 0;
            getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick()
        {
            return true;
        }

        @Override
        public void tick()
        {
            LivingEntity target = getTarget();
            if (target == null)
                return;
            double range = getAttributeValue(Attributes.FOLLOW_RANGE);
            boolean inRange = distanceToSqr(target) <= range * range;
            boolean canSee = getSensing().hasLineOfSight(target);
            seeTime = canSee ? seeTime + 1 : 0;
            if (inRange && seeTime >= SIGHTED_TICKS)
                getNavigation().stop();
            else
                getNavigation().moveTo(target, 1D);
            getLookControl().setLookAt(target, 30F, 30F);
            if (inRange && canSee)
                gun.tryFire(target);
        }
    }

    /** Walks back to the owner, unless told to hold its ground. */
    private final class FollowOwnerGoal extends Goal
    {
        private static final int PATH_INTERVAL = 10;

        @Nullable
        private Player owner;
        private int pathTimer;

        private FollowOwnerGoal()
        {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse()
        {
            if (!followingOwner || getTarget() != null)
                return false;
            owner = getOwner();
            return owner != null && !owner.isSpectator() && distanceToSqr(owner) > FOLLOW_START_DISTANCE * FOLLOW_START_DISTANCE;
        }

        @Override
        public boolean canContinueToUse()
        {
            return owner != null && owner.isAlive() && followingOwner && getTarget() == null && !getNavigation().isDone()
                && distanceToSqr(owner) > FOLLOW_STOP_DISTANCE * FOLLOW_STOP_DISTANCE;
        }

        @Override
        public void start()
        {
            pathTimer = adjustedTickDelay(PATH_INTERVAL);
            if (owner != null)
                getNavigation().moveTo(owner, 1D);
        }

        @Override
        public void stop()
        {
            owner = null;
            getNavigation().stop();
        }

        @Override
        public void tick()
        {
            if (owner == null)
                return;
            getLookControl().setLookAt(owner, 10F, getMaxHeadXRot());
            if (--pathTimer <= 0)
            {
                pathTimer = adjustedTickDelay(PATH_INTERVAL);
                getNavigation().moveTo(owner, 1D);
            }
        }
    }

    /** Wanders about, except for a soldier told to hold its ground. */
    private final class StrollGoal extends WaterAvoidingRandomStrollGoal
    {
        private StrollGoal()
        {
            super(FlanBot.this, 1D);
        }

        @Override
        public boolean canUse()
        {
            return (ownerId == null || followingOwner) && super.canUse();
        }
    }
}
