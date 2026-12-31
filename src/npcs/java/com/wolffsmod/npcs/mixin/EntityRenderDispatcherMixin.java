package com.wolffsmod.npcs.mixin;

import com.flansmodultimate.api.species.FlansSpecies;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.wolffsmod.npcs.crew.NpcCrew;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;

/**
 * <ul>
 * <li>Skips hidden riders of NPC vehicles completely, including their model, equipment, name tag, fire and shadow.</li>
 * <li>Draws the flames of an NPC without a hitbox at a small width.</li>
 * <li>Gives the shadow of an NPC the size of its species.</li>
 * </ul>
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin
{
    @Unique
    private static final float WOLFFSMODNPCS_MINIMUM_FLAME_WIDTH = 0.3F;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("java:S107") // The injector must match vanilla's render arguments to read the entity.
    private void wolffsmodnpcsHideSeatedCrew(Entity entity, double x, double y, double z, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo callback)
    {
        if (NpcCrew.hiddenAboard(entity))
            callback.cancel();
    }

    @ModifyArg(method = "render", index = 6,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/Entity;FFLnet/minecraft/world/level/LevelReader;F)V"))
    private float wolffsmodnpcsSpeciesShadow(PoseStack pose, MultiBufferSource buffers, Entity entity, float opacity, float partialTick, LevelReader level, float radius)
    {
        return entity instanceof EntityNPCInterface npc ? radius * FlansSpecies.getSizeFactor(npc) : radius;
    }

    /**
     * Custom NPCs gives an NPC without a hitbox, or a dead one with its body hidden, next to no width. Vanilla stacks flames by
     * the ratio of height to width, which makes hundreds of thousands of layers each frame. CNPCPlus-Fix sets the same minimum.
     */
    @WrapOperation(method = "renderFlame", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBbWidth()F"))
    private float wolffsmodnpcsFlameWidth(Entity entity, Operation<Float> width)
    {
        float actual = width.call(entity);
        return entity instanceof EntityNPCInterface ? Math.max(WOLFFSMODNPCS_MINIMUM_FLAME_WIDTH, actual) : actual;
    }
}
