package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.api.entity.HumanoidBody;
import com.flansmodultimate.api.entity.IFlanHumanoidBody;
import com.flansmodultimate.apocalyse.common.util.ApocalypseGunCombat;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.ISpeciesSource;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.teams.TeamsCombatants;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.BotType;
import com.flansmodultimate.common.types.PlayerClass;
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
 * A soldier of a content-pack bot type, as the Labjac Edition's {@code EntityFlansBot}, or of any player class: it wears the
 * armour its {@link BotProfile} gives it, carries its {@link BotWeapons weapons} with unlimited spare magazines, and fights for
 * the player who placed it, following them until told to hold its ground, or, for a hostile one, against everyone but its
 * comrades. A soldier placed by a player of a running Teams round fights for that player's team and leaves once the round ends
 * or the player changes team; one that fights for its own team joins that team if it plays. Its aim, its hesitation before the
 * first shot at a new target and how well it covers itself hand to hand follow its intelligence. Gameplay state is server side;
 * clients know its type, or its class and skin, and its owner's name.
 */
// The depth comes from the Minecraft entity hierarchy.
@SuppressWarnings("java:S110")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FlanBot extends FlanMonster implements IFlanHumanoidBody, ISpeciesSource
{
    private static final EntityDataAccessor<String> DATA_TYPE = SynchedEntityData.defineId(FlanBot.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_OWNER_NAME = SynchedEntityData.defineId(FlanBot.class, EntityDataSerializers.STRING);
    /** The class of a soldier that has no bot type, and its skin among those of the class. */
    private static final EntityDataAccessor<String> DATA_CLASS = SynchedEntityData.defineId(FlanBot.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_SKIN = SynchedEntityData.defineId(FlanBot.class, EntityDataSerializers.INT);
    /** The species drawn for a soldier of a class. */
    private static final EntityDataAccessor<String> DATA_SPECIES = SynchedEntityData.defineId(FlanBot.class, EntityDataSerializers.STRING);
    /** The Labjac Edition's own key for the placer's name. */
    private static final String NBT_OWNER_NAME = "Placer";
    private static final String NBT_OWNER = "Owner";
    private static final String NBT_FOLLOWING = "FollowingOwner";
    private static final String NBT_ROUND_TEAM = "RoundTeam";
    private static final String NBT_ARMED = "Armed";

    private static final HumanoidBody BODY = HumanoidBody.standard(HumanoidBody.PLAYER_SCALE, 0F);
    private static final float EYE_HEIGHT = 1.62F;
    private static final EquipmentSlot[] ARMOUR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** How far a soldier notices and shoots at targets, as the Labjac Edition set its follow range. */
    private static final double TARGET_RANGE = 160D;
    /** How far a soldier without a gun goes looking for a fight; it answers an attack from further away. */
    private static final double MELEE_SEEK_RANGE = 48D;
    /** What a strike with bare hands deals; the weapon in hand adds its own. */
    private static final double FIST_DAMAGE = 1D;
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

    @Getter
    private final BotWeapons weapons = new BotWeapons(this, this::aimLean);
    private final ApocalypseGunCombat gun = weapons.getGun();
    @Nullable
    private BotProfile profile;
    /** What the profile makes of the soldier, or null for a human. */
    @Nullable
    private BodyState species;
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
        setDropChance(EquipmentSlot.OFFHAND, 0.5F);
        for (EquipmentSlot slot : ARMOUR_SLOTS)
            setDropChance(slot, 0.5F);
    }

    public static AttributeSupplier.Builder createAttributes()
    {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 20D).add(Attributes.MOVEMENT_SPEED, 0.3D).add(Attributes.FOLLOW_RANGE, TARGET_RANGE)
            .add(Attributes.ATTACK_DAMAGE, FIST_DAMAGE);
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
        return place(level, new BotProfile.OfType(type), position, placer);
    }

    /**
     * Places a soldier, armed and dressed, for the player who placed it.
     *
     * @param placer
     *            the owner, or null for none; a hostile soldier never has one
     * @return the soldier, or null when it did not fit or was not added
     */
    @Nullable
    public static FlanBot place(ServerLevel level, BotProfile profile, Vec3 position, @Nullable Player placer)
    {
        FlanBot bot = new FlanBot(FlansModEntities.botEntity.get(), level);
        bot.moveTo(position.x, position.y, position.z, placer == null ? level.random.nextFloat() * 360F : placer.getYRot() + 180F, 0F);
        bot.setYHeadRot(bot.getYRot());
        bot.setYBodyRot(bot.getYRot());
        bot.setProfile(profile);
        TeamsManager manager = TeamsManager.getInstance();
        if (placer != null && !profile.isHostile())
        {
            bot.ownerId = placer.getUUID();
            bot.entityData.set(DATA_OWNER_NAME, placer.getGameProfile().getName());
            bot.joinRound(manager, TeamsCombatants.getPlayingTeam(manager, placer));
        }
        else if (profile instanceof BotProfile.OfClass soldier && soldier.team() != null)
            bot.joinRound(manager, BotRecruiter.playingTeam(manager, soldier.team()));
        bot.arm();
        bot.setHealth(bot.getMaxHealth());
        if (!level.noCollision(bot) || !level.addFreshEntity(bot))
        {
            bot.discard();
            return null;
        }
        return bot;
    }

    /** Makes the soldier fight for the team if the running round is played by it. */
    private void joinRound(TeamsManager manager, @Nullable Team team)
    {
        if (team != null && TeamsCombatants.assign(manager, this, team, 0F))
            roundTeam = team.getShortName();
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_TYPE, StringUtils.EMPTY);
        data.define(DATA_OWNER_NAME, StringUtils.EMPTY);
        data.define(DATA_CLASS, StringUtils.EMPTY);
        data.define(DATA_SKIN, BotProfile.NO_SKIN);
        data.define(DATA_SPECIES, SpeciesChoice.HUMAN.text());
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> accessor)
    {
        super.onSyncedDataUpdated(accessor);
        if (level().isClientSide && (DATA_TYPE.equals(accessor) || DATA_CLASS.equals(accessor) || DATA_SKIN.equals(accessor) || DATA_SPECIES.equals(accessor)))
            become(readAppearance());
    }

    @Nullable
    private BotProfile readAppearance()
    {
        PlayerClass playerClass = PlayerClass.getPlayerClass(entityData.get(DATA_CLASS));
        if (playerClass != null)
            return BotProfile.OfClass.appearance(playerClass, entityData.get(DATA_SKIN), SpeciesChoice.parse(entityData.get(DATA_SPECIES)));
        BotType type = BotType.getBotType(entityData.get(DATA_TYPE));
        return type == null ? null : new BotProfile.OfType(type);
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        goalSelector.addGoal(3, new BotMeleeGoal(this));
        goalSelector.addGoal(4, new GunAttackGoal());
        goalSelector.addGoal(5, new FollowOwnerGoal());
        goalSelector.addGoal(6, new StrollGoal());
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, this::seeks));
    }

    /** @return the soldier's bot type, or empty for a soldier of a player class and before it is known */
    public Optional<BotType> getBotType()
    {
        return profile instanceof BotProfile.OfType soldier ? Optional.of(soldier.type()) : Optional.empty();
    }

    /** @return what the soldier is, or empty before it is known; clients know only its appearance */
    public Optional<BotProfile> getProfile()
    {
        return Optional.ofNullable(profile);
    }

    /** Shows a soldier that is in no world, as a screen does. Client only. */
    public void setAppearance(BotProfile appearance)
    {
        become(appearance);
        for (EquipmentSlot slot : EquipmentSlot.values())
            setItemSlot(slot, ItemStack.EMPTY);
        arm();
    }

    /** How cleverly the soldier fights; 100 is average. */
    public float getIntelligence()
    {
        return profile == null ? 0F : profile.intelligence();
    }

    /** Whether the soldier was told to stay where it is. */
    public boolean isHoldingGround()
    {
        return ownerId != null && !followingOwner;
    }

    private void become(@Nullable BotProfile soldier)
    {
        profile = soldier;
        species = soldier == null ? null : soldier.species().resolve();
    }

    @Override
    public BodyState flansmodultimateOwnSpecies()
    {
        return species == null ? BodyState.HUMAN : species;
    }

    private void setProfile(BotProfile botProfile)
    {
        become(botProfile);
        if (botProfile instanceof BotProfile.OfClass soldier)
        {
            entityData.set(DATA_CLASS, soldier.playerClass().getShortName());
            entityData.set(DATA_SKIN, soldier.skinIndex());
            entityData.set(DATA_SPECIES, soldier.species().text());
        }
        else if (botProfile instanceof BotProfile.OfType soldier)
            entityData.set(DATA_TYPE, soldier.type().getShortName());
        setBase(Attributes.MAX_HEALTH, botProfile.maxHealth());
        setBase(Attributes.MOVEMENT_SPEED, botProfile.movementSpeed());
        setBase(Attributes.KNOCKBACK_RESISTANCE, botProfile.knockbackResistance());
        setBase(Attributes.ATTACK_DAMAGE, FIST_DAMAGE);
    }

    private void setBase(Holder<Attribute> attribute, double value)
    {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null)
            instance.setBaseValue(value);
    }

    /** Dresses the soldier and hands it its weapons. */
    private void arm()
    {
        if (profile == null)
            return;
        armed = true;
        for (EquipmentSlot slot : ARMOUR_SLOTS)
        {
            ItemStack armour = profile.armour(slot);
            if (!armour.isEmpty())
                setItemSlot(slot, armour);
        }
        profile.equip(weapons, random);
    }

    @Override
    public void aiStep()
    {
        super.aiStep();
        if (level().isClientSide)
            return;
        if (profile == null)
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
            hesitation = Math.max(0F, 85F - 0.25F * getIntelligence());
            gun.addDelay(Math.max(0F, 50F - 0.15F * getIntelligence()));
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
        return Math.max(0D, 3D - 0.01D * getIntelligence() + 0.1D * hesitation);
    }

    @Nullable
    public Player getOwner()
    {
        return ownerId == null ? null : level().getPlayerByUUID(ownerId);
    }

    public boolean isOwnedBy(Entity entity)
    {
        // Clients only know the owner's name; without it a click on the soldier would also use the item in hand.
        if (level().isClientSide)
            return entity instanceof Player player && player.getGameProfile().getName().equals(entityData.get(DATA_OWNER_NAME));
        return ownerId != null && ownerId.equals(entity.getUUID());
    }

    /** Whether the target goal goes looking for the entity. */
    private boolean seeks(LivingEntity candidate)
    {
        if (!mayAttack(candidate) || weapons.isMeleeOnly() && distanceToSqr(candidate) > MELEE_SEEK_RANGE * MELEE_SEEK_RANGE)
            return false;
        if (TeamsCombatants.isParticipant(TeamsManager.getInstance(), this) && TeamsCombatants.isParticipant(TeamsManager.getInstance(), candidate))
            return TeamsCombatants.areEnemies(TeamsManager.getInstance(), this, candidate);
        return candidate instanceof Player || candidate instanceof FlanBot || candidate instanceof Zombie || candidate instanceof IronGolem;
    }

    /** Whether the soldier may fight the entity at all, hunted down or in return for an attack. */
    private boolean mayAttack(LivingEntity candidate)
    {
        if (candidate == this || profile == null || !weapons.isArmed())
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

    /** Soldiers spare their comrades, and owned ones those of their owner. */
    private boolean mayAttackSoldier(FlanBot other)
    {
        if (profile == null || other.profile == null || profile.isComrade(other.profile))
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
     * Labjac Edition kept their rounds from hitting each other. So is that between soldiers of player classes of one team,
     * who fight in squads.
     */
    public static boolean sparesFriendly(LivingEntity victim, LivingEntity attacker)
    {
        if (!(victim instanceof FlanBot) && !(attacker instanceof FlanBot))
            return false;
        if (victim instanceof FlanBot struck && attacker instanceof FlanBot striker && struck.profile instanceof BotProfile.OfClass soldier && striker.profile != null
            && soldier.isComrade(striker.profile) && !areOpponents(struck, striker))
            return true;
        UUID victimSide = side(victim);
        return victimSide != null && victimSide.equals(side(attacker));
    }

    /** Whether a running round has the two on different sides, whatever they wear. */
    private static boolean areOpponents(FlanBot first, FlanBot second)
    {
        TeamsManager manager = TeamsManager.getInstance();
        return TeamsCombatants.isParticipant(manager, first) && TeamsCombatants.isParticipant(manager, second) && TeamsCombatants.areEnemies(manager, first, second);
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
        if (profile == null || profile.armorRating() <= 0F || random.nextFloat() >= profile.armorCoverage())
            return 1F;
        float armour = profile.armorRating();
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
        if (profile == null)
            return super.getTypeName();
        String owner = entityData.get(DATA_OWNER_NAME);
        return owner.isEmpty() ? profile.displayName() : Component.translatable("entity.flansmodultimate.bot.owned", owner, profile.displayName());
    }

    /** Armour that hides its wearer, such as a droid's body, does so from the first moment, not once its effect sets in. */
    @Override
    public boolean isInvisible()
    {
        return super.isInvisible() || level().isClientSide && isHiddenByArmour();
    }

    /** A soldier whose armour stands in for its body is as easy to spot as any other. */
    @Override
    public double getVisibilityPercent(@Nullable Entity looker)
    {
        return isHiddenByArmour() ? 1D : super.getVisibilityPercent(looker);
    }

    private boolean isHiddenByArmour()
    {
        for (EquipmentSlot slot : ARMOUR_SLOTS)
        {
            if (getItemBySlot(slot).getItem() instanceof CustomArmorItem armour && armour.getConfigType().isInvisible())
                return true;
        }
        return false;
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
            weapons.dropCarried();
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer)
    {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful()
    {
        return profile == null || profile.isHostile();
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
        if (profile != null)
            profile.save(tag);
        if (ownerId != null)
            tag.putUUID(NBT_OWNER, ownerId);
        String ownerName = entityData.get(DATA_OWNER_NAME);
        if (!ownerName.isEmpty())
            tag.putString(NBT_OWNER_NAME, ownerName);
        tag.putBoolean(NBT_FOLLOWING, followingOwner);
        if (roundTeam != null)
            tag.putString(NBT_ROUND_TEAM, roundTeam);
        tag.putBoolean(NBT_ARMED, armed);
        weapons.save(tag);
    }

    @Override
    public void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.readAdditionalSaveData(tag);
        BotProfile saved = BotProfile.load(tag);
        if (saved != null)
        {
            float health = getHealth();
            setProfile(saved);
            setHealth(tag.contains("Health") ? health : getMaxHealth());
        }
        ownerId = tag.hasUUID(NBT_OWNER) ? tag.getUUID(NBT_OWNER) : null;
        entityData.set(DATA_OWNER_NAME, tag.getString(NBT_OWNER_NAME));
        followingOwner = !tag.contains(NBT_FOLLOWING) || tag.getBoolean(NBT_FOLLOWING);
        roundTeam = tag.contains(NBT_ROUND_TEAM) ? tag.getString(NBT_ROUND_TEAM) : null;
        armed = tag.getBoolean(NBT_ARMED);
        weapons.load(tag);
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
            return target != null && target.isAlive() && weapons.hasFirearmInHand();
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
            return !isHoldingGround() && super.canUse();
        }
    }
}
