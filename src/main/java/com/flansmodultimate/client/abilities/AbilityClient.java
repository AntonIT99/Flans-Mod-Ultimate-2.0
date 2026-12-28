package com.flansmodultimate.client.abilities;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.abilities.AbilityEnergy;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.common.abilities.AbilityRoots;
import com.flansmodultimate.common.abilities.AbilityRules;
import com.flansmodultimate.common.abilities.AbilityState;
import com.flansmodultimate.common.abilities.AbilitySupport;
import com.flansmodultimate.common.abilities.AbilityVictims;
import com.flansmodultimate.common.abilities.StoppedProjectiles;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.abilities.PacketAbilityEdit;
import com.flansmodultimate.network.server.abilities.PacketAbilityUse;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.Arrays;

/** The local player's own abilities: what the server told about them, the energy counted along, and what the keys ask for. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityClient
{
    /** Ticks a slot blinks after it could not be used. */
    public static final int REFUSED_TICKS = 10;

    /** Ticks left for each slot that was refused. */
    private static final int[] refused = new int[AbilityProgress.MAX_SLOTS];
    /** The ability used or changed last, whose level the mouse wheel changes; null before the first one. */
    @Nullable
    private static String lastTouched;
    /** Whether the level key is down, so that the costs are shown. */
    @Getter
    private static boolean choosingLevel;

    @Nullable
    private static AbilityState state()
    {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : PlayerData.getInstance(player).getAbilities();
    }

    /** The local player's abilities, without any while there is no player. */
    public static AbilityProgress progress()
    {
        AbilityState state = state();
        return state == null ? new AbilityProgress() : state.getShown();
    }

    /** Whether the abilities shown were granted for a round, so that they cannot be upgraded or given up. */
    public static boolean isRound()
    {
        AbilityState state = state();
        return state != null && state.isShownRound();
    }

    public static void receive(Player player, AbilityProgress progress, boolean inRound)
    {
        PlayerData.getInstance(player).getAbilities().show(progress, inRound);
    }

    public static void receive(Player player, AbilityEnergy energy)
    {
        PlayerData.getInstance(player).getAbilities().getShown().getEnergy().copyFrom(energy);
    }

    /** Once per client tick. */
    public static void tick()
    {
        if (Minecraft.getInstance().isPaused())
            return;
        for (int i = 0; i < refused.length; i++)
            refused[i] = Math.max(0, refused[i] - 1);
        AbilityVictims.tick(true);
        AbilityRoots.tick(true);
        StoppedProjectiles.tick(true);
        AbilityState state = state();
        if (state == null)
            return;
        AbilityEnergy energy = state.getShown().getEnergy();
        HeldEffect held = AbilityEffects.heldBy(Minecraft.getInstance().player);
        if (held != null)
        {
            energy.lock();
            energy.spend(cost(held.getType(), held.isCharging() ? state.getShown().getChosenLevel(held.getType()) : held.getLevel()) / 20F);
        }
        energy.tick(AbilityRules.refillScale());
    }

    /** Energy one use of the ability costs the local player at its chosen level, or at the level given. */
    public static float cost(AbilityType type, int level)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && AbilitySupport.hasEndlessEnergy(player))
            return 0F;
        return AbilityRules.cost(type, level, progress().getAlignment());
    }

    /** Whether the ability in the slot has too little energy for its chosen level. */
    public static boolean lacksEnergy(AbilityType type)
    {
        AbilityProgress progress = progress();
        if (type.getBehaviour().isHeld())
            return progress.getEnergy().isExhausted() && cost(type, progress.getChosenLevel(type)) > 0F;
        return progress.getEnergy().getEnergy() < cost(type, progress.getChosenLevel(type));
    }

    /** @return how many ticks the slot still blinks for a refused use */
    public static int refusedTicks(int slot)
    {
        return refused[slot];
    }

    public static void setChoosingLevel(boolean choosing)
    {
        choosingLevel = choosing;
    }

    /** The key of a slot went down or up. The server decides; the slot only blinks when the answer is clear already. */
    public static void use(int slot, boolean pressed)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        AbilityType type = progress().getSlot(slot, AbilityRules.slotCount());
        if (player == null || type == null)
            return;
        if (pressed)
        {
            lastTouched = type.getShortName();
            // A mark is set for free at any time.
            boolean marking = type.getBehaviour() == AbilityBehaviour.PHASE_WALK && (AbilityEffects.markOf(player, type) < 0 || player.isShiftKeyDown());
            if (!marking && (lacksEnergy(type) || AbilityRules.waitTicks(progress().getEnergy(), type) > 0) || !AbilitySupport.canUse(player) || !AbilitySupport.canStart(player, type))
                refused[slot] = REFUSED_TICKS;
        }
        PacketHandler.sendToServer(new PacketAbilityUse(slot, pressed));
    }

    /** The level key together with the key of a slot: one level down, and from the first back to the highest. */
    public static void cycleLevel(int slot)
    {
        AbilityType type = progress().getSlot(slot, AbilityRules.slotCount());
        if (type == null)
            return;
        int level = progress().getChosenLevel(type) - 1;
        chooseLevel(type, level < 1 ? progress().getLevel(type) : level);
    }

    /**
     * The mouse wheel while the level key is down: changes the level of the ability used last.
     *
     * @return whether the wheel was taken
     */
    public static boolean scroll(double delta)
    {
        if (!choosingLevel || delta == 0D || Minecraft.getInstance().screen != null)
            return false;
        AbilityType type = scrolled();
        if (type == null)
            return false;
        chooseLevel(type, Mth.clamp(progress().getChosenLevel(type) + (delta > 0D ? 1 : -1), 1, progress().getLevel(type)));
        return true;
    }

    /** The ability whose level the mouse wheel changes: the one touched last, or the first in the slots. */
    @Nullable
    public static AbilityType scrolled()
    {
        AbilityProgress progress = progress();
        AbilityType first = null;
        for (int slot = 0; slot < AbilityRules.slotCount(); slot++)
        {
            AbilityType type = progress.getSlot(slot, AbilityRules.slotCount());
            if (type == null)
                continue;
            if (type.getShortName().equals(lastTouched))
                return type;
            if (first == null)
                first = type;
        }
        return first;
    }

    public static void chooseLevel(AbilityType type, int level)
    {
        lastTouched = type.getShortName();
        if (progress().getChosenLevel(type) == level)
            return;
        // Shown at once; the server answers with the same.
        progress().setChosenLevel(type, level);
        edit(AbilitySupport.Edit.CHOOSE_LEVEL, type, level);
    }

    public static void edit(AbilitySupport.Edit edit, @Nullable AbilityType type, int value)
    {
        PacketHandler.sendToServer(new PacketAbilityEdit(edit, type == null ? "" : type.getShortName(), value));
    }

    public static void reset()
    {
        lastTouched = null;
        choosingLevel = false;
        Arrays.fill(refused, 0);
    }
}
