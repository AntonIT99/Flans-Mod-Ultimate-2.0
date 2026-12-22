package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.sim.NpcSpawnerRange;
import com.wolffsmod.npcs.sim.SpawnerDelay;
import com.wolffsmod.npcs.sim.SpawnerRanges;
import com.wolffsmod.npcs.sim.SpawnerProtection;
import noppes.npcs.controllers.data.CloneSpawnData;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.roles.JobSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.TreeMap;

/**
 * Hooks into Custom NPCs' spawner job:
 * <ul>
 * <li>Protect the job's NPCs from vanilla despawning at creation and on each subsequent range check.</li>
 * <li>Range: replaces the fixed 60 blocks a spawned creature may move from the spawner before the spawner removes it with
 * the range for its kind, the spawner's own or else the server's, so aircraft and vehicles are not removed while they
 * manoeuvre round their target. The spawner's own ranges are saved with the job, which its job page sends whole.</li>
 * <li>Spawning all: makes one creature per filled slot. Custom NPCs asks for slots 0 to 5 while its page fills 1 to 6, and
 * answers an empty slot with the next filled one, so slots repeat and the sixth never comes.</li>
 * <li>Dying after its spawns: the spawner dies as if killed and respawns by its own settings, instead of being deleted. One
 * that spawns all also dies when its last creature falls with no enemy left, but not when they despawn.</li>
 * <li>Spawn delay: the pause between two waves, which newer Custom NPCs builds have and this one lacks, under the same saved
 * name.</li>
 * </ul>
 * <p>
 * CNPCPlus-Fix changes the same job. This mixin decides for spawning all, where its version would lose track of the wave;
 * both let the spawner die the same way, and its rule for random spawners is left to it.
 */
@Mixin(value = JobSpawner.class, remap = false)
@SuppressWarnings("AddedMixinMembersNamePattern") // Shadowed members keep the target's names.
public abstract class JobSpawnerMixin implements SpawnerRanges, SpawnerDelay
{
    /** The job's spawn type that makes every slot's creature at once. */
    @Unique
    private static final int WOLFFSMODNPCS_SPAWN_ALL = 1;
    /** The slot number at which Custom NPCs takes a wave as spent; creatures of the wave carry it, so a survivor restores it. */
    @Unique
    private static final int WOLFFSMODNPCS_WAVE_SPENT = 6;

    @Shadow
    private int number;
    @Unique
    private final int[] wolffsmodnpcsRanges = new int[NpcSpawnerRange.Kind.values().length];
    /** Ticks between two waves. */
    @Unique
    private int wolffsmodnpcsSpawnDelay;
    /** Game time before which no new wave comes. */
    @Unique
    private long wolffsmodnpcsNextWave;
    /** Whether the last creature that left the job was killed rather than despawned. */
    @Unique
    private boolean wolffsmodnpcsLastKilled;

    @Shadow
    private LivingEntity spawnEntity(CompoundTag compound)
    {
        throw new AssertionError();
    }

    @Inject(method = "spawnEntity(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/entity/LivingEntity;", at = @At("RETURN"))
    private void wolffsmodnpcsProtectSpawn(CompoundTag compound, CallbackInfoReturnable<LivingEntity> callback)
    {
        SpawnerProtection.renew(callback.getReturnValue());
    }

    // Spawning all and dying after the spawns

    @WrapMethod(method = "aiUpdateTask")
    private void wolffsmodnpcsSpawnEverySlot(Operation<Void> update)
    {
        JobSpawner job = (JobSpawner) (Object) this;
        if (job.spawned.isEmpty() && job.npc.level().getGameTime() < wolffsmodnpcsNextWave)
            return;
        if (job.spawnType != WOLFFSMODNPCS_SPAWN_ALL || !job.spawned.isEmpty())
        {
            update.call();
            return;
        }
        if (number >= WOLFFSMODNPCS_WAVE_SPENT && !job.doesntDie)
        {
            wolffsmodnpcsDie(job.npc);
            return;
        }
        number = WOLFFSMODNPCS_WAVE_SPENT;
        wolffsmodnpcsLastKilled = false;
        for (CloneSpawnData slot : new TreeMap<>(job.data).values())
            spawnEntity(slot.getCompound());
    }

    @WrapOperation(method = "aiUpdateTask", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;discard()V", remap = true))
    @SuppressWarnings({"unused", "java:S1172"}) // The handler receives the deletion it replaces.
    private void wolffsmodnpcsDieInsteadOfVanishing(EntityNPCInterface npc, Operation<Void> discard)
    {
        wolffsmodnpcsDie(npc);
    }

    @WrapOperation(method = "checkSpawns", at = @At(value = "INVOKE", target = "Lnoppes/npcs/roles/JobSpawner;shouldDelete(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean wolffsmodnpcsNoteDeath(JobSpawner job, LivingEntity spawned, Operation<Boolean> gone)
    {
        boolean leaves = gone.call(job, spawned);
        if (leaves)
            wolffsmodnpcsLastKilled = spawned.getHealth() <= 0F;
        return leaves;
    }

    /** The job stops without an enemy and forgets its wave, so a spawner whose enemy fell with its last creature would never die. */
    @Inject(method = "aiShouldExecute", at = @At("RETURN"))
    private void wolffsmodnpcsDieWithoutEnemy(CallbackInfoReturnable<Boolean> callback)
    {
        JobSpawner job = (JobSpawner) (Object) this;
        if (!callback.getReturnValueZ() && wolffsmodnpcsLastKilled && job.spawnType == WOLFFSMODNPCS_SPAWN_ALL && !job.doesntDie && job.spawned.isEmpty() && !job.npc.isKilled())
            wolffsmodnpcsDie(job.npc);
    }

    @Inject(method = "killed", at = @At("TAIL"))
    private void wolffsmodnpcsForgetWave(CallbackInfo callback)
    {
        wolffsmodnpcsLastKilled = false;
    }

    @Unique
    private void wolffsmodnpcsDie(EntityNPCInterface npc)
    {
        wolffsmodnpcsLastKilled = false;
        npc.remove(Entity.RemovalReason.KILLED);
    }

    // Spawn delay

    @Override
    public int wolffsmodnpcsSpawnDelay()
    {
        return wolffsmodnpcsSpawnDelay;
    }

    @Override
    public void wolffsmodnpcsSetSpawnDelay(int ticks)
    {
        wolffsmodnpcsSpawnDelay = Math.max(0, ticks);
    }

    @Inject(method = "checkSpawns", at = @At("TAIL"))
    private void wolffsmodnpcsDelayNextWave(CallbackInfo callback)
    {
        JobSpawner job = (JobSpawner) (Object) this;
        if (job.spawned.isEmpty())
            wolffsmodnpcsNextWave = job.npc.level().getGameTime() + wolffsmodnpcsSpawnDelay;
    }

    // Range

    @Override
    public int wolffsmodnpcsSpawnerRange(NpcSpawnerRange.Kind kind)
    {
        return wolffsmodnpcsRanges[kind.ordinal()];
    }

    @Override
    public void wolffsmodnpcsSetSpawnerRange(NpcSpawnerRange.Kind kind, int blocks)
    {
        wolffsmodnpcsRanges[kind.ordinal()] = NpcSpawnerRange.clamp(blocks);
    }

    @ModifyArg(method = "shouldDelete", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;isInRange(Lnet/minecraft/world/entity/Entity;D)Z"), index = 1)
    @SuppressWarnings({"unused", "java:S1172"}) // The handler receives the replaced stock range along with the spawned creature.
    private double wolffsmodnpcsSpawnedRange(Entity spawned, double range)
    {
        SpawnerProtection.renew(spawned);
        return NpcSpawnerRange.of(this, spawned);
    }

    @Inject(method = "save", at = @At("TAIL"))
    private void wolffsmodnpcsSaveSettings(CompoundTag compound, CallbackInfoReturnable<CompoundTag> callback)
    {
        NpcSpawnerRange.save(this, compound);
        compound.putInt("SpawnDelay", wolffsmodnpcsSpawnDelay);
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void wolffsmodnpcsLoadSettings(CompoundTag compound, CallbackInfo callback)
    {
        NpcSpawnerRange.load(this, compound);
        wolffsmodnpcsSetSpawnDelay(compound.getInt("SpawnDelay"));
    }
}
