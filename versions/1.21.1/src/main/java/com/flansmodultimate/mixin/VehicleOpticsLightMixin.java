package com.flansmodultimate.mixin;

import com.flansmodultimate.client.render.LightmapPixels;
import com.flansmodultimate.client.render.thermal.ThermalVision;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * Hooks into the lightmap:
 * <ul>
 * <li>Optical night vision affects only this client's lightmap and never grants/removes a potion effect.</li>
 * <li>Exposes the lightmap pixels, which light distant driveable pictures drawn outside the vanilla shaders.</li>
 * <li>Lets it be worked out again within a frame, for the world outside a ship.</li>
 * </ul>
 */
@Mixin(LightTexture.class)
public abstract class VehicleOpticsLightMixin implements LightmapPixels
{
    @Shadow @Final
    private NativeImage lightPixels;
    @Shadow
    private boolean updateLightTexture;

    @WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean flansmodultimateOpticalNightVision(LocalPlayer player, Holder<MobEffect> effect, Operation<Boolean> original)
    {
        return effect == MobEffects.NIGHT_VISION && ThermalVision.opticalNightVision() || original.call(player, effect);
    }

    @WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private float flansmodultimateOpticalNightVisionStrength(LivingEntity player, float partialTick, Operation<Float> original)
    {
        return ThermalVision.opticalNightVision() ? 1F : original.call(player, partialTick);
    }

    @Override
    public NativeImage flansmodultimateLightPixels()
    {
        return lightPixels;
    }

    @Override
    public void flansmodultimateOutdate()
    {
        updateLightTexture = true;
    }
}
