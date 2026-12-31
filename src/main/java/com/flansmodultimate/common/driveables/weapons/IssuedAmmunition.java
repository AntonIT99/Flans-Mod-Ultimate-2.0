package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.GunType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * The default rounds an empty weapon of one driveable fires for whoever {@link SparedAmmunition#issues} them. They exist
 * for the shot alone and never enter an inventory, so nobody can take them out. Server thread.
 */
public final class IssuedAmmunition
{
    private record Weapon(DriveableType type, @Nullable GunType gun, boolean secondary)
    {}

    private final Map<Weapon, ItemStack> rounds = new HashMap<>();

    /** @return a full item of a mounted or hand-held gun's default round, never to be changed; empty for a gun without one */
    public ItemStack forGun(DriveableType type, GunType gun)
    {
        return rounds.computeIfAbsent(new Weapon(type, gun, false), weapon -> DriveableAmmoLoader.defaultGunStack(type, gun));
    }

    /** @return a full item of the default round of a bank firing the driveable's own ordnance, never to be changed; empty for a bank without one */
    public ItemStack forBank(DriveableType type, boolean secondary)
    {
        return rounds.computeIfAbsent(new Weapon(type, null, secondary), weapon -> DriveableAmmoLoader.defaultBankStack(type, secondary));
    }

    /** @return whether this very stack is one of the issued rounds, which must not be used up or put into a slot */
    public boolean contains(ItemStack stack)
    {
        for (ItemStack round : rounds.values())
        {
            if (round == stack && !stack.isEmpty())
                return true;
        }
        return false;
    }
}
