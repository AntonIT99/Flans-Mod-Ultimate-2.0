package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.AbilityBookItem;
import com.flansmodultimate.common.types.AbilityBookType;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** What happens when a player uses something that teaches one of several abilities. The client shows the choice, the server grants it. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityBooks
{
    /** Whether there is an ability in it that is not learned yet. */
    public static boolean teachesSomething(AbilityBookType book, AbilityProgress progress)
    {
        return book.getOffered().stream().anyMatch(type -> !progress.knows(type));
    }

    /** Whether this ability can be chosen from it. */
    public static boolean teaches(AbilityBookType book, AbilityType type, AbilityProgress progress)
    {
        return book.getOffered().contains(type) && !progress.knows(type);
    }

    /**
     * Counts one that has nothing left to teach as points of its side.
     *
     * @return whether it did, which it does not while there is something to learn from it
     */
    public static boolean addSparePoints(AbilityBookType book, AbilityProgress progress)
    {
        if (book.getSparePoints() <= 0 || book.getOffered().isEmpty() || teachesSomething(book, progress))
            return false;
        progress.addPoints(progress.payingSide(book.getSide()), book.getSparePoints());
        return true;
    }

    /** Server side: the player used it. While it can teach them something their client asks what, else it turns into points. */
    public static void use(ServerPlayer player, AbilityBookType book, ItemStack stack)
    {
        if (AbilitySupport.isInRound(player))
        {
            player.displayClientMessage(Component.translatable("message.flansmodultimate.ability.not_in_round"), true);
            return;
        }
        AbilityProgress progress = AbilitySupport.getProgress(player);
        AbilitySide side = progress.payingSide(book.getSide());
        if (!addSparePoints(book, progress))
        {
            if (!teachesSomething(book, progress))
                player.displayClientMessage(Component.translatable("message.flansmodultimate.ability_book.nothing_new"), true);
            return;
        }
        AbilitySupport.changed(player);
        player.displayClientMessage(Component.translatable("message.flansmodultimate.ability_book.spare", book.getSparePoints(),
            Component.translatable(side.getTranslationKey()).withStyle(style -> style.withColor(side.getColour()))), true);
        useUp(player, book, book.getOffered().get(0), stack);
    }

    /** Server side: the player chose an ability from what they hold in the hand. */
    public static void choose(ServerPlayer player, InteractionHand hand, String ability)
    {
        ItemStack stack = player.getItemInHand(hand);
        AbilityType type = AbilityType.get(ability);
        if (type == null || !player.isAlive() || player.isSpectator() || !(stack.getItem() instanceof AbilityBookItem item))
            return;
        AbilityBookType book = item.getConfigType();
        if (!book.getOffered().contains(type) || EraEnforcement.refuses(player, book) || EraEnforcement.refuses(player, type) || !AbilitySupport.learn(player, type))
            return;
        useUp(player, book, type, stack);
    }

    /** The light that shows it has the colours of the ability. */
    private static void useUp(ServerPlayer player, AbilityBookType book, AbilityType shown, ItemStack stack)
    {
        if (StringUtils.isNotBlank(book.getUseSound()))
            PacketPlaySound.sendSoundPacket(player, book.getSoundRange(), book.getUseSound(), false);
        PacketHandler.sendToTracking(PacketAbilityCast.learned(player, shown), player);
        if (!player.getAbilities().instabuild)
            stack.shrink(1);
    }
}
