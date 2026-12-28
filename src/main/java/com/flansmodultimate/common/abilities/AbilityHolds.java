package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityHold;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The abilities that work for as long as their key is held: when they go on, what they cost, and the charge that ends in a storm.
 * Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityHolds
{
    /** Ticks a storm is charged for before it breaks loose. */
    public static final int CHARGE_TICKS = 60;
    /** Ticks after which clients are told again, so that one who came into sight later sees it too. */
    public static final int RESEND_TICKS = 10;
    private static final int CHECK_TICKS = 10;
    private static final float TICKS_PER_SECOND = 20F;

    private static final List<Hold> holds = new ArrayList<>();

    private static final class Hold
    {
        private final LivingEntity caster;
        private final Level world;
        private final AbilityType type;
        /** The level the key was pressed with, which decides over the storm and the cooldown */
        private final int level;
        /** The level whose numbers the stream has: below a storm it is that of the level before */
        private final int streamLevel;
        private final int slot;
        /** Ticks after which it ends by itself, 0 for as long as the energy lasts */
        private final int limit;
        private final boolean charging;
        private final int seed;
        private final AbilityStream stream;
        /** Those of the caster if it is a player, at the start */
        @Nullable
        private final AbilityProgress progress;
        private final AbilityEnergy energy;
        private List<AbilityLink> shownLinks = List.of();
        private int age;

        private Hold(LivingEntity caster, AbilityType type, int level, int slot, int limit, boolean charging)
        {
            this.caster = caster;
            world = caster.level();
            this.type = type;
            this.level = level;
            streamLevel = type.getStreamLevel(level);
            this.slot = slot;
            this.limit = limit;
            this.charging = charging;
            seed = caster.getRandom().nextInt();
            stream = switch (type.getBehaviour())
            {
                case HEAL -> new AbilityHeal(caster, type, streamLevel);
                case CHOKE -> new AbilityChoke(caster, type, streamLevel);
                case BARRIER -> new AbilityBarrier(caster, type, streamLevel);
                case DRAIN -> new AbilityDrain(caster, type, streamLevel);
                case QUAKE -> new AbilityQuake(caster, type, streamLevel);
                case TELEKINESIS -> new AbilityTelekinesis(caster, type, streamLevel);
                case TUTAMINIS -> new AbilityTutaminis(caster, type, streamLevel);
                case CLOAK -> new AbilityCloak(caster, type, streamLevel);
                default -> new AbilityLightning(caster, type, streamLevel);
            };
            progress = caster instanceof ServerPlayer player ? AbilitySupport.getProgress(player) : null;
            energy = progress == null ? MobAbilities.getEnergy(caster) : progress.getEnergy();
        }

        /** @return whether it has ended */
        private boolean tick()
        {
            age++;
            if (!mayGoOn())
            {
                end(true);
                return true;
            }
            stream.tick(age);
            if (stream.isInterrupted() || !pay())
            {
                end(true);
                return true;
            }
            if (charging && age >= CHARGE_TICKS)
            {
                breakLoose();
                return true;
            }
            if (age % RESEND_TICKS == 0 || !shownLinks.equals(stream.getLinks()))
                show(charging ? PacketAbilityHold.Stage.CHARGING : PacketAbilityHold.Stage.RUNNING);
            return false;
        }

        private boolean mayGoOn()
        {
            if (caster.isRemoved() || caster.level() != world || limit > 0 && age > limit || !AbilitySupport.canUse(caster) || AbilityVictims.isHeld(caster))
                return false;
            int longest = type.getHoldTicks(streamLevel);
            if (longest > 0 && age > longest)
                return false;
            if (!(caster instanceof ServerPlayer player))
                return true;
            // A round that starts or ends swaps the abilities, and the ability can be taken away meanwhile.
            if (progress != AbilitySupport.getProgress(player) || !progress.knows(type))
                return false;
            return age % CHECK_TICKS != 0 || AbilitySupport.mayUse(player, type);
        }

        /** Takes a tick's worth of energy. @return whether there is any left */
        private boolean pay()
        {
            energy.lock();
            if (caster instanceof ServerPlayer player && AbilitySupport.hasEndlessEnergy(player))
                return true;
            energy.spend(AbilityRules.cost(type, charging ? level : streamLevel, getAlignment()) / TICKS_PER_SECOND);
            if (age % RESEND_TICKS == 0 && caster instanceof ServerPlayer player)
                AbilitySupport.sendEnergy(player);
            return !energy.isExhausted();
        }

        private AbilityAlignment getAlignment()
        {
            return progress == null ? AbilityAlignment.NONE : progress.getAlignment();
        }

        private void breakLoose()
        {
            if (!(caster instanceof ServerPlayer player && AbilitySupport.hasEndlessEnergy(player)))
                energy.spend(AbilityRules.stormCost(type, getAlignment()));
            energy.startCooldown(type.getStormCooldownKey(), AbilityRules.cooldownTicks(type.getStormCooldownTicks()));
            end(false);
            AbilityStorm.cast(caster, type, level);
        }

        private void show(PacketAbilityHold.Stage stage)
        {
            shownLinks = List.copyOf(stream.getLinks());
            PacketHandler.sendToTracking(new PacketAbilityHold(caster, type, streamLevel, stage, seed, shownLinks), caster);
        }

        private void end(boolean sound)
        {
            show(PacketAbilityHold.Stage.STOPPED);
            stream.end();
            String endSound = type.getEndSound(streamLevel);
            if (sound && StringUtils.isNotBlank(endSound))
                PacketPlaySound.sendSoundPacket(caster, type.getSoundRange(), endSound, false);
            energy.startCooldown(type.getShortName(), AbilityRules.cooldownTicks(type.getCooldownTicks(level)));
            if (!(caster instanceof ServerPlayer player))
                return;
            AbilitySavedData.get(player.server).setDirty();
            AbilitySupport.sendEnergy(player);
        }
    }

    /** Whether the player's next use of the ability at this level would charge a storm rather than only run its stream. */
    public static boolean isStormReady(AbilityType type, int level, AbilityEnergy energy, float chargeCostPerSecond, float stormCost)
    {
        return AbilityRules.hasStorms() && type.hasStorm(level) && energy.cooldown(type.getStormCooldownKey()) <= 0
            && energy.getEnergy() >= chargeCostPerSecond * CHARGE_TICKS / TICKS_PER_SECOND + stormCost;
    }

    /** Starts a held ability in place of any other the caster holds. */
    static void start(LivingEntity caster, AbilityType type, int level, int slot, int limit, boolean charging)
    {
        stop(caster);
        Hold hold = new Hold(caster, type, level, slot, limit, charging);
        holds.add(hold);
        String sound = type.getUseSound(hold.streamLevel);
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(caster, type.getSoundRange(), sound, false);
        hold.show(charging ? PacketAbilityHold.Stage.CHARGING : PacketAbilityHold.Stage.RUNNING);
    }

    /** The key of a slot was let go. */
    static void release(LivingEntity caster, int slot)
    {
        stop(caster, hold -> hold.slot == slot);
    }

    /** Ends whatever the caster holds. */
    public static void stop(LivingEntity caster)
    {
        stop(caster, hold -> true);
    }

    /** Ends what the caster holds if it is an ability of the side. @return whether it was */
    static boolean stop(LivingEntity caster, AbilitySide side)
    {
        return stop(caster, hold -> hold.type.getSide() == side);
    }

    private static boolean stop(LivingEntity caster, Predicate<Hold> which)
    {
        // The end of one can act on others, so the list is left alone meanwhile.
        List<Hold> ended = holds.stream().filter(hold -> hold.caster == caster && which.test(hold)).toList();
        holds.removeAll(ended);
        ended.forEach(hold -> hold.end(true));
        return !ended.isEmpty();
    }

    public static boolean isHolding(LivingEntity caster)
    {
        for (Hold hold : holds)
            if (hold.caster == caster)
                return true;
        return false;
    }

    static void tick()
    {
        // Damage can make others start or stop while this runs.
        for (Hold hold : List.copyOf(holds))
            if (holds.contains(hold) && hold.tick())
                holds.remove(hold);
    }

    static void clear()
    {
        holds.clear();
    }
}
