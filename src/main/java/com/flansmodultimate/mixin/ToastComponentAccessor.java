package com.flansmodultimate.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.toasts.ToastComponent;

import java.util.BitSet;

/** Reads which places at the right edge pop-ups take, so that the vehicle readout makes room for them. */
@Mixin(ToastComponent.class)
public interface ToastComponentAccessor
{
    @Accessor("occupiedSlots")
    BitSet flansmodultimateOccupiedSlots();
}
