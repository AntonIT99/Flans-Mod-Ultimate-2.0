package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.util.ModUtils;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/** Why pulling the trigger did nothing, for reasons a player cannot see otherwise. */
public enum ShotRefusal
{
    BOTH_HANDS,
    NOT_FOR_PLAYERS,
    NOT_SET_UP,
    SWITCHED_OFF,
    NO_FIGHTING,
    ROUND_NOT_STARTED,
    CARRYING_FLAG,
    UNDER_WATER,
    SPRINTING,
    RELOADING,
    EMPTY,
    NO_AMMO;

    private static final int MAX_AMMO_NAMES = 3;

    public String translationKey()
    {
        return "message.flansmodultimate.shot." + name().toLowerCase(Locale.ROOT);
    }

    /** Tells the player above the hotbar; on the client that is the local player. */
    public void tell(Player player, GunType type, ItemStack gunStack)
    {
        player.displayClientMessage(switch (this)
        {
            case EMPTY -> Component.translatable(translationKey(), Component.keybind("key.flansmodultimate.reload"));
            case NO_AMMO -> Component.translatable(translationKey(), ModUtils.getDisplayNames(type.getAmmoTypes(gunStack), MAX_AMMO_NAMES));
            default -> Component.translatable(translationKey());
        }, true);
    }
}
