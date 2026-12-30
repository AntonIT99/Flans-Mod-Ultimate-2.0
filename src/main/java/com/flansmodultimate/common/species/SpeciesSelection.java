package com.flansmodultimate.common.species;

import com.flansmodultimate.common.block.PropBlock;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.PacketSpeciesSelection;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** The server's part of the selection screen: opens it, tells what the player may pick and carries out what they picked. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesSelection
{
    private static final double REACH = 8D;

    /**
     * Shows the screen to the player, or tells them that they are in a round, where nothing on it could be picked.
     *
     * @param block
     *            the block they used, or null when they opened it from the menu or with the key
     */
    public static void open(ServerPlayer player, @Nullable BlockPos block)
    {
        if (!player.isAlive())
            return;
        BlockPos used = isAtBlock(player, block) ? block : null;
        EnumChangeVerdict verdict = SpeciesChanges.verdict(player, used != null);
        if (verdict == EnumChangeVerdict.IN_ROUND)
            player.displayClientMessage(verdict.text(), true);
        else
            PacketHandler.sendTo(new PacketSpeciesSelection(true, used, verdict, offers(player), null), player);
    }

    /**
     * Carries out what the player picked, after checking all of it again, and tells their screen what came of it.
     *
     * @param species
     *            short name of the species
     * @param detail
     *            the skin, or the armor for a species that is a worn armor
     */
    public static void choose(ServerPlayer player, String species, String detail, @Nullable BlockPos block)
    {
        if (!player.isAlive())
            return;
        BlockPos used = isAtBlock(player, block) ? block : null;
        Optional<Component> refusal = change(player, species, detail, used != null);
        PacketHandler.sendTo(new PacketSpeciesSelection(false, used, SpeciesChanges.verdict(player, used != null), offers(player), refusal.orElse(null)), player);
    }

    private static Optional<Component> change(ServerPlayer player, String name, String detail, boolean atBlock)
    {
        if (SpeciesType.HUMAN.equalsIgnoreCase(name))
            return SpeciesChanges.choose(player, null, detail, atBlock);
        SpeciesType species = SpeciesType.find(name);
        if (species == null)
            return Optional.of(SpeciesArmors.UNKNOWN);
        if (!species.isArmorBody())
            return SpeciesChanges.choose(player, species, species.getSkinNames().contains(detail) ? detail : "", atBlock);
        for (ArmorType armor : SpeciesArmors.of(species))
        {
            if (armor.getShortName().equals(detail))
                return SpeciesChanges.wear(player, armor, ArmorAccess.of(player, false), atBlock);
        }
        return Optional.of(SpeciesArmors.UNKNOWN);
    }

    /** What stands between the player and each armor that is the body of a species. Only the server knows the allowed eras. */
    private static Map<String, EnumArmorOffer> offers(ServerPlayer player)
    {
        ArmorAccess access = ArmorAccess.of(player, false);
        Map<String, EnumArmorOffer> offers = new LinkedHashMap<>();
        for (ArmorType armor : SpeciesArmors.all())
            offers.put(armor.getShortName(), SpeciesArmors.offer(player, armor, access));
        return offers;
    }

    /** Whether the player stands at a block that opens the screen, which is what lets them change where the server allows no other way. */
    private static boolean isAtBlock(ServerPlayer player, @Nullable BlockPos block)
    {
        return block != null && player.level().isLoaded(block) && player.distanceToSqr(Vec3.atCenterOf(block)) <= REACH * REACH
            && player.level().getBlockState(block).getBlock() instanceof PropBlock prop && prop.getConfigType().getOpens() == PackBlockType.Screen.SPECIES_SELECTION;
    }
}
