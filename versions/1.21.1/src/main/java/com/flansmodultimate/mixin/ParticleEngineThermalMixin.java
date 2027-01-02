package com.flansmodultimate.mixin;

import com.flansmodultimate.client.outside.ParticleStock;
import com.flansmodultimate.client.particle.LegacyParticleRenderTypes;
import com.flansmodultimate.client.render.thermal.ThermalHotParticles;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TrackingEmitter;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.particles.ParticleOptions;

import java.util.Map;
import java.util.Queue;

/** Tracks hot particles for thermal sights, draws legacy smoke depth after its blended colour and restores the depth mask after muzzle smoke. Keeps the particles outside a ship apart from those in its rooms. */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineThermalMixin implements ParticleStock.Holder
{
    @Shadow
    protected ClientLevel level;
    @Shadow @Final @Mutable
    private Map<ParticleRenderType, Queue<Particle>> particles;
    @Shadow @Final @Mutable
    private Queue<TrackingEmitter> trackingEmitters;
    @Shadow @Final @Mutable
    private Queue<Particle> particlesToAdd;

    @Unique
    private ParticleRenderType flansmodultimateBatchType;

    // ParticleRenderType has no end hook on 1.21. Capture the type at begin and wrap its mesh draw.
    @WrapOperation(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/ParticleRenderType;begin(Lcom/mojang/blaze3d/vertex/Tesselator;Lnet/minecraft/client/renderer/texture/TextureManager;)Lcom/mojang/blaze3d/vertex/BufferBuilder;"))
    private BufferBuilder flansmodultimateBeginParticleBatch(ParticleRenderType type, Tesselator tesselator, TextureManager textures, Operation<BufferBuilder> original)
    {
        flansmodultimateBatchType = type;
        return original.call(type, tesselator, textures);
    }

    @WrapOperation(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"))
    private void flansmodultimateDrawParticleBatch(MeshData mesh, Operation<Void> original)
    {
        LegacyParticleRenderTypes.drawBatch(flansmodultimateBatchType, mesh, original::call);
    }

    /** Every particle passes through here, including those the mod adds directly by class. */
    @Inject(method = "add", at = @At("HEAD"))
    private void flansmodultimateTrackHotParticleByClass(Particle particle, CallbackInfo ci)
    {
        ThermalHotParticles.trackByClass(particle);
    }

    /** Particles created from a particle type are also matched by their type id. */
    // The handler mirrors the parameters of the injected method.
    @SuppressWarnings("java:S107")
    @Inject(method = "createParticle", at = @At("RETURN"))
    private void flansmodultimateTrackHotParticleByType(ParticleOptions options, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, CallbackInfoReturnable<Particle> cir)
    {
        ThermalHotParticles.trackByType(cir.getReturnValue(), options);
    }

    // World outside a ship

    @Override
    public ParticleStock flansmodultimateStock()
    {
        return new ParticleStock(level, particles, trackingEmitters, particlesToAdd);
    }

    @Override
    public void flansmodultimateUse(ParticleStock stock)
    {
        level = stock.level();
        particles = stock.particles();
        trackingEmitters = stock.emitters();
        particlesToAdd = stock.added();
    }
}
