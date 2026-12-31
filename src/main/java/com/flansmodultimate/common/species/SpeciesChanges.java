package com.flansmodultimate.common.species;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.abilities.AbilityRounds;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.config.EnumSpeciesChanges;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/**
 * Changes the species of players outside rounds, whichever way they ask for it: by command, on the selection screen or at a
 * block. Counts what the server's rule allows them. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesChanges
{
    /** How long after joining the screen opens by itself, so that the world is there to be seen behind it. */
    private static final int ASK_AFTER_TICKS = 40;

    /**
     * @param unlimited
     *            whether the change is made by an operator or at a block, which the server's rule does not limit
     */
    public static EnumChangeVerdict verdict(ServerPlayer player, boolean unlimited)
    {
        if (AbilityRounds.isPlaying(player))
            return EnumChangeVerdict.IN_ROUND;
        if (isUnlimited(player, unlimited))
            return EnumChangeVerdict.ALLOWED;
        return EnumChangeVerdict.of(ModCommonConfig.speciesChanges(), SpeciesSavedData.get(player.server).uses(player.getUUID()));
    }

    /**
     * Makes a species the player's own, which counts whenever no worn armor brings another one.
     *
     * @param wish
     *            the species with its skin and look; what the species does not have of them is left out
     * @return why it cannot be done, or empty when it is what the player has chosen now
     */
    public static Optional<Component> choose(ServerPlayer player, SpeciesChoice wish, boolean unlimited)
    {
        String texture = wish.look().texture();
        if (!SkinTexture.isAllowed(texture, ModCommonConfig.skinHosts()))
            return Optional.of(blockedSite(texture));
        SpeciesSavedData data = SpeciesSavedData.get(player.server);
        BodyState state = wish.resolve();
        SpeciesType species = state.species();
        SpeciesChoice choice = species == null ? SpeciesChoice.HUMAN : new SpeciesChoice(species.getShortName(), state.skin(), state.look());
        Optional<Component> refusal = refusal(player, unlimited);
        PlayerData playerData = PlayerData.getInstance(player.getUUID());
        if (refusal.isPresent() || playerData.getClassSpecies() == null && choice.equals(data.get(player.getUUID())))
            return refusal;
        if (Species.ofArmor(player) == null && !SpeciesSize.fits(player, state.body()))
            return Optional.of(SpeciesArmors.NO_ROOM);
        data.set(player.getUUID(), choice);
        // Whoever tries out a class outside a round is what they pick from now on.
        playerData.setClassSpecies(null);
        SpeciesChoices.tick(player);
        count(player, unlimited);
        return Optional.empty();
    }

    /** Tells that the server does not allow skins from the site of a web address. */
    public static Component blockedSite(String texture)
    {
        return Component.translatable("gui.flansmodultimate.species.skin_site_blocked", SkinTexture.host(texture));
    }

    /**
     * Makes the player a species that is a worn armor.
     *
     * @return why it cannot be done, or empty when the player wears it
     */
    public static Optional<Component> wear(ServerPlayer player, ArmorType armor, ArmorAccess access, boolean unlimited)
    {
        Optional<Component> refusal = refusal(player, unlimited);
        if (refusal.isPresent() || SpeciesArmors.worn(player) == armor)
            return refusal;
        refusal = SpeciesArmors.wear(player, armor, access);
        if (refusal.isEmpty())
            count(player, unlimited);
        return refusal;
    }

    /** A death outside a round brings the next change where the server allows one after each. */
    public static void died(ServerPlayer player)
    {
        if (!AbilityRounds.isPlaying(player))
            SpeciesSavedData.get(player.server).addDeath(player.getUUID());
    }

    /** Asks a player who joins for the first time what they want to be, where that is the one change they have. */
    public static void tick(ServerPlayer player)
    {
        if (player.tickCount != ASK_AFTER_TICKS || ModCommonConfig.speciesChanges() != EnumSpeciesChanges.FIRST_JOIN || !SpeciesType.hasChoice()
            || TeamsManager.getInstance().isRoundRunning())
            return;
        SpeciesSavedData data = SpeciesSavedData.get(player.server);
        SpeciesSavedData.Uses uses = data.uses(player.getUUID());
        if (uses.used() || uses.asked())
            return;
        data.addAsked(player.getUUID());
        SpeciesSelection.open(player, null);
    }

    private static Optional<Component> refusal(ServerPlayer player, boolean unlimited)
    {
        EnumChangeVerdict verdict = verdict(player, unlimited);
        return verdict == EnumChangeVerdict.ALLOWED ? Optional.empty() : Optional.of(verdict.text());
    }

    private static boolean isUnlimited(ServerPlayer player, boolean unlimited)
    {
        return unlimited || player.hasPermissions(2);
    }

    /** Counted under every rule, so that a rule the server sets later applies to what players did before. */
    private static void count(ServerPlayer player, boolean unlimited)
    {
        if (!isUnlimited(player, unlimited))
            SpeciesSavedData.get(player.server).addChange(player.getUUID());
    }
}
