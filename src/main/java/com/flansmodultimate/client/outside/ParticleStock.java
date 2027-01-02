package com.flansmodultimate.client.outside;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TrackingEmitter;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;
import java.util.SortedMap;
import java.util.TreeMap;

/** The particles of one world. The particle engine only knows those of one at a time. */
public record ParticleStock(@Nullable ClientLevel level, Map<ParticleRenderType, Queue<Particle>> particles, Queue<TrackingEmitter> emitters, Queue<Particle> added)
{
    /** Internal bridge into the particle engine. Render thread. */
    public interface Holder
    {
        ParticleStock flansmodultimateStock();

        void flansmodultimateUse(ParticleStock stock);
    }

    /** An empty one, which draws in the same order. */
    ParticleStock emptyFor(ClientLevel other)
    {
        return new ParticleStock(other, particles instanceof SortedMap<ParticleRenderType, Queue<Particle>> sorted ? new TreeMap<>(sorted.comparator()) : new TreeMap<>(), new ArrayDeque<>(),
            new ArrayDeque<>());
    }
}
