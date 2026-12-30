package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.species.SpeciesChoices;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.util.ModUtils;
import com.mojang.authlib.GameProfile;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** The player as another species, shown on the selection screen only. Has the player's skin and armor, but an id of its own. */
@SuppressWarnings({"java:S110", "java:S2160"}) // The depth comes from Minecraft's players, and entities are equal by their id.
final class SpeciesFigure extends RemotePlayer
{
    /** Far enough from every camera that no name is drawn over it. */
    private static final double OUT_OF_SIGHT = 1000D;

    private final LocalPlayer original;

    SpeciesFigure(ClientLevel level, LocalPlayer original)
    {
        super(level, new GameProfile(UUID.randomUUID(), "Species"));
        this.original = original;
        getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, original.getEntityData().get(DATA_PLAYER_MODE_CUSTOMISATION));
        setMainArm(original.getMainArm());
        setPos(original.getX(), original.getY() + OUT_OF_SIGHT, original.getZ());
    }

    /** Where the game looks up the skin. */
    @Override
    @Nullable
    protected PlayerInfo getPlayerInfo()
    {
        var connection = Minecraft.getInstance().getConnection();
        // Asked for while the figure is still being constructed, too
        return connection == null || original == null ? null : connection.getPlayerInfo(original.getUUID());
    }

    /** Always the whole body, of which a spectator would show no more than the head. */
    @Override
    public boolean isSpectator()
    {
        return false;
    }

    /**
     * Shows the figure as a species.
     *
     * @param armor
     *            the armor that is its body, or null for a species with one of its own
     */
    void dress(SpeciesChoice choice, @Nullable ArmorType armor)
    {
        SpeciesChoices.show(getUUID(), choice);
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            ItemStack worn = original.getItemBySlot(slot);
            setItemSlot(slot, slot.isArmor() && isBody(worn) ? ItemStack.EMPTY : worn.copy());
        }
        if (armor != null)
            ModUtils.getItemStack(armor).ifPresent(piece ->
            {
                if (piece.getItem() instanceof CustomArmorItem item)
                    setItemSlot(item.getEquipmentSlot(), piece);
            });
    }

    /** Shows the figure as a species without armor or anything in its hands, which would cover the clothes chosen for it. */
    void show(SpeciesChoice choice)
    {
        SpeciesChoices.show(getUUID(), choice);
        for (EquipmentSlot slot : EquipmentSlot.values())
            setItemSlot(slot, ItemStack.EMPTY);
    }

    /** Turns the whole figure to the given side, in degrees. */
    void turnTo(float angle)
    {
        setYRot(angle);
        yRotO = angle;
        yBodyRot = angle;
        yBodyRotO = angle;
        yHeadRot = angle;
        yHeadRotO = angle;
    }

    /** Forgets what the figure was. */
    void leave()
    {
        SpeciesChoices.show(getUUID(), SpeciesChoice.HUMAN);
    }

    private static boolean isBody(ItemStack stack)
    {
        return stack.getItem() instanceof CustomArmorItem item && item.getConfigType().getBodyState() != null;
    }
}
