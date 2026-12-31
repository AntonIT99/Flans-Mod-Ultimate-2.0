package com.flansmodultimate.common.abilities;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.teams.TeamsSpawnProtection;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityEnergy;
import com.flansmodultimate.network.client.abilities.PacketAbilityState;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Learning, using and arranging abilities. The client only says which key was pressed and what the player would like changed;
 * the server decides everything and tells the client how it stands.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilitySupport
{
    /** What a player asks for in the Abilities screen or with the level key. */
    public enum Edit
    {
        /** Puts an ability into the slot given as the value. */
        ASSIGN,
        /** Empties the slot given as the value. */
        CLEAR_SLOT,
        /** Uses an ability at the level given as the value from now on. */
        CHOOSE_LEVEL,
        /** Spends points on the next level. */
        UPGRADE,
        /** Gives up one level, and the ability itself with the last one. */
        UNLEARN
    }

    /** Ticks between updates of the points while they are earned. */
    private static final int POINTS_TICKS = 20;

    /** Server side: the abilities that count for the player now, those of the round while one granted them. */
    public static AbilityProgress getProgress(ServerPlayer player)
    {
        AbilityProgress round = PlayerData.getInstance(player).getAbilities().getRound();
        return round != null ? round : AbilitySavedData.get(player.server).get(player.getUUID());
    }

    static boolean isInRound(ServerPlayer player)
    {
        return PlayerData.getInstance(player).getAbilities().getRound() != null;
    }

    /** Server side: keeps a change to the player's abilities and shows it to them. */
    public static void changed(ServerPlayer player)
    {
        AbilitySavedData.get(player.server).setDirty();
        sendState(player);
    }

    public static void sendState(ServerPlayer player)
    {
        PacketHandler.sendTo(new PacketAbilityState(getProgress(player), isInRound(player)), player);
    }

    static void sendEnergy(ServerPlayer player)
    {
        PacketHandler.sendTo(new PacketAbilityEnergy(getProgress(player).getEnergy()), player);
    }

    /**
     * Server side: teaches the player an ability at level 1 and tells them.
     *
     * @return whether they learned it, which they cannot while they know it or a round decides over their abilities
     */
    public static boolean learn(ServerPlayer player, AbilityType type)
    {
        if (isInRound(player))
        {
            player.displayClientMessage(Component.translatable("message.flansmodultimate.ability.not_in_round"), true);
            return false;
        }
        AbilityProgress progress = getProgress(player);
        if (progress.knows(type))
        {
            player.displayClientMessage(Component.translatable("message.flansmodultimate.ability.already_known", type.getNameComponent()), true);
            return false;
        }
        int slot = progress.learn(type, AbilityRules.slotCount());
        changed(player);
        player.displayClientMessage(slot >= 0 ? Component.translatable("message.flansmodultimate.ability.learned", type.getNameComponent(), Component.keybind("key." + FlansMod.MOD_ID + ".ability.slot_" + (slot + 1)))
            : Component.translatable("message.flansmodultimate.ability.learned_no_slot", type.getNameComponent()), true);
        return true;
    }

    /** Whether the entity's situation lets it use any ability. Either side. */
    public static boolean canUse(LivingEntity caster)
    {
        return caster.isAlive() && !caster.isSpectator() && !caster.isSleeping() && !(caster.getVehicle() instanceof Seat);
    }

    /** Whether the entity stands so that this ability can begin: a leap and a quake need ground below, a throw a
     * switched-on blade, and nobody does much while held in place. Either side. */
    public static boolean canStart(LivingEntity caster, AbilityType type)
    {
        // Whoever is held in place can still call on the light, which may free them.
        if (AbilityVictims.isHeld(caster) && type.getBehaviour() != AbilityBehaviour.LIGHT)
            return false;
        return switch (type.getBehaviour())
        {
            case LEAP, QUAKE -> AbilityLeap.hasFooting(caster);
            case SABER_THROW -> AbilitySaberThrow.hasBlade(caster) && !AbilitySaberThrow.isAway(caster);
            case PHASE_WALK -> !caster.isPassenger();
            default -> true;
        };
    }

    /** Whether uses cost the player no energy. Either side. */
    public static boolean hasEndlessEnergy(Player player)
    {
        return player.getAbilities().instabuild;
    }

    /** Server side: the player pressed or released the key of a slot. */
    public static void key(ServerPlayer player, int slot, boolean pressed)
    {
        if (!pressed)
        {
            AbilityHolds.release(player, slot);
            return;
        }
        AbilityProgress progress = getProgress(player);
        AbilityType type = progress.getSlot(slot, AbilityRules.slotCount());
        if (type == null || !mayUse(player, type) || !canStart(player, type))
            return;

        AbilityEnergy energy = progress.getEnergy();
        int level = progress.getChosenLevel(type);
        // A mark costs nothing and waits for nothing; only the way back to it does.
        if (type.getBehaviour() == AbilityBehaviour.PHASE_WALK && AbilityPhaseWalk.isMarking(player, type))
        {
            AbilityPhaseWalk.mark(player, type, level);
            return;
        }
        boolean held = type.getBehaviour().isHeld();
        float cost = hasEndlessEnergy(player) ? 0F : AbilityRules.cost(type, level, progress.getAlignment());
        boolean lacking = held ? cost > 0F && energy.isExhausted() : energy.getEnergy() < cost;
        if (energy.getLock() > 0 || AbilityRules.waitTicks(energy, type) > 0 || lacking)
        {
            // The client counted differently, or it would not have asked.
            sendEnergy(player);
            return;
        }
        if (held)
        {
            TeamsSpawnProtection.end(player);
            float stormCost = hasEndlessEnergy(player) ? 0F : AbilityRules.stormCost(type, progress.getAlignment());
            AbilityHolds.start(player, type, level, slot, 0, AbilityHolds.isStormReady(type, level, energy, cost, stormCost));
            return;
        }
        if (!hasGoal(player, type, level))
            return;
        cast(player, type, level);
        energy.spend(cost);
        energy.startCooldown(type.getShortName(), AbilityRules.cooldownTicks(type.getCooldownTicks(level)));
        energy.lock();
        AbilitySavedData.get(player.server).setDirty();
        sendEnergy(player);
    }

    static boolean mayUse(ServerPlayer player, AbilityType type)
    {
        return canUse(player) && !(type.getBehaviour() == AbilityBehaviour.LEAP && FlansMod.teamsManager.isFlagFlightRestricted(player)) && !isBarredByFlag(player, type)
            && !FlansMod.teamsManager.isPacifism() && !FlansMod.teamsManager.getRoundRuleRuntime().blocksCombat(player) && !EraEnforcement.refuses(player, type);
    }

    /** Whether whoever carries a flag may not use the ability, as nobody could follow them. */
    static boolean isBarredByFlag(LivingEntity caster, AbilityType type)
    {
        return (type.getBehaviour() == AbilityBehaviour.CLOAK || type.getBehaviour() == AbilityBehaviour.PHASE_WALK) && AbilityCloak.isFlagCarrier(caster);
    }

    /** Whether a use would do anything at all. A player learns why it would not, and it costs them nothing. */
    static boolean hasGoal(LivingEntity caster, AbilityType type, int level)
    {
        String refusal = switch (type.getBehaviour())
        {
            case PHASE_WALK -> AbilityPhaseWalk.refusal(caster, type, level);
            case RESCUE -> AbilityRescue.allies(caster, type, level).isEmpty() ? "nobody_to_rescue" : null;
            case SHIELD_SWITCH -> AbilityShieldSwitch.refusal(caster);
            default -> null;
        };
        if (refusal != null && caster instanceof ServerPlayer player)
            player.displayClientMessage(Component.translatable("message.flansmodultimate.ability." + refusal, type.getNameComponent()), true);
        return refusal == null;
    }

    /** Server side: makes the entity use an ability that acts at once, whatever it costs. */
    public static void cast(LivingEntity caster, AbilityType type, int level)
    {
        if (caster instanceof ServerPlayer player)
            TeamsSpawnProtection.end(player);
        // The switch sounds different when it goes on and off.
        if (type.getBehaviour() != AbilityBehaviour.SHIELD_SWITCH)
            play(caster, type, type.getUseSound(level));
        switch (type.getBehaviour())
        {
            case PUSH, PULL -> AbilityPush.cast(caster, type, level);
            case LEAP -> AbilityLeap.cast(caster, type, level);
            case LIGHT -> AbilityLight.cast(caster, type, level);
            case STASIS -> AbilityStasis.cast(caster, type, level);
            case SABER_THROW -> AbilitySaberThrow.cast(caster, type, level);
            case SCREAM -> AbilityScream.cast(caster, type, level);
            case SPEED, RAGE -> AbilitySelf.cast(caster, type, level);
            case MEDITATION -> AbilitySelf.meditate(caster, type, level);
            case MIND_TRICK -> AbilityMindTrick.cast(caster, type, level);
            case DESTRUCTION -> AbilityDestruction.cast(caster, type, level);
            case PROJECTION -> AbilityProjection.cast(caster, type, level);
            case FEAR -> AbilityFear.cast(caster, type, level);
            case PHASE_WALK -> AbilityPhaseWalk.cast(caster, type, level);
            case RESCUE -> AbilityRescue.cast(caster, type, level);
            case PLANT_SURGE -> AbilityPlantSurge.cast(caster, type, level);
            case FORCE_SENSE -> AbilitySense.cast(caster, type, level);
            case SHIELD_SWITCH -> AbilityShieldSwitch.cast(caster, type, level);
            // Held abilities have a start and an end instead of one moment.
            case LIGHTNING, HEAL, CHOKE, BARRIER, DRAIN, QUAKE, TELEKINESIS, TUTAMINIS, CLOAK -> throw new IllegalArgumentException(type.getShortName() + " is held");
        }
    }

    /** Server side: a change the player asked for in the Abilities screen or with the level key. */
    public static void edit(ServerPlayer player, Edit edit, String ability, int value)
    {
        AbilityProgress progress = getProgress(player);
        if (edit == Edit.CLEAR_SLOT)
        {
            progress.clearSlot(value);
            changed(player);
            return;
        }
        AbilityType type = AbilityType.get(ability);
        if (type == null || !progress.knows(type))
            return;
        switch (edit)
        {
            case ASSIGN -> progress.assign(type, value, AbilityRules.slotCount());
            case CHOOSE_LEVEL -> progress.setChosenLevel(type, value);
            case UPGRADE ->
            {
                if (!isInRound(player))
                    progress.upgrade(type);
            }
            case UNLEARN ->
            {
                if (!isInRound(player))
                    progress.setLevel(type, progress.getLevel(type) - 1);
            }
            default -> throw new IllegalStateException("Unhandled edit " + edit);
        }
        changed(player);
    }

    /** Each player tick on the server; the player's client counts its own copy along. */
    public static void tick(Player player)
    {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        AbilityRounds.tick(serverPlayer);
        AbilityProgress progress = getProgress(serverPlayer);
        if (!progress.isEmpty() && progress.getEnergy().tick(AbilityRules.refillScale()) && !isInRound(serverPlayer))
            AbilitySavedData.get(serverPlayer.server).setDirty();
        AbilityState state = PlayerData.getInstance(player).getAbilities();
        if (!state.isPointsChanged() || player.tickCount % POINTS_TICKS != 0)
            return;
        state.setPointsChanged(false);
        changed(serverPlayer);
    }

    /** Server side, once per tick. */
    public static void tickServer()
    {
        AbilityHolds.tick();
        AbilityStasis.tick();
        AbilityDestruction.tick();
        AbilityVictims.tick(false);
        StoppedProjectiles.tick(false);
        AbilitySaberThrow.tick();
        AbilityStorm.tick();
        AbilityPush.tick();
        AbilityLeap.tick();
        AbilityImpacts.tick();
        AbilityScream.tick();
        AbilityBoosts.tick();
        AbilityMindTrick.tick();
        AbilityFear.tick();
        AbilityPhaseWalk.tick();
        AbilityRescue.tick();
        AbilityRoots.tick(false);
        AbilityPlantSurge.tick();
        AbilitySense.tick();
    }

    /** Server side: a player died. Outside a round that costs levels where the server says so. */
    public static void died(ServerPlayer player)
    {
        if (isInRound(player) || !ModCommonConfig.abilities().loseLevelsOnDeath())
            return;
        getProgress(player).loseLevels();
        changed(player);
    }

    /** Server side: a player respawned, with full energy for a new life, or came back from the End. */
    public static void respawned(ServerPlayer player, boolean newLife)
    {
        if (newLife)
            getProgress(player).getEnergy().refill();
        changed(player);
    }

    /** Server side: drops what is under way when the server stops. */
    public static void clear()
    {
        AbilityHolds.clear();
        AbilityVictims.clear(false);
        BarrierShells.clear();
        AbilityStasis.clear();
        AbilityDestruction.clear();
        StoppedProjectiles.clear(false);
        AbilitySaberThrow.clear(false);
        AbilityStorm.clear();
        AbilityPoints.clear();
        AbilityPush.clear();
        AbilityLeap.clear();
        AbilityImpacts.clear();
        AbilityScream.clear();
        AbilityBoosts.clear();
        AbilityMindTrick.clear();
        AbilityFear.clear();
        AbilityCloak.clear();
        AbilityPhaseWalk.clear();
        AbilityRescue.clear();
        AbilityRoots.clear(false);
        AbilityPlantSurge.clear();
        AbilitySense.clear();
        MobAbilities.clear();
    }

    /** Plays a sound of an ability to everyone around, if the ability has it. */
    static void play(LivingEntity caster, AbilityType type, @Nullable String sound)
    {
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(caster, type.getSoundRange(), sound, false);
    }
}
