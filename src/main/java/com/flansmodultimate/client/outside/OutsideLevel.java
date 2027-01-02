package com.flansmodultimate.client.outside;

import org.jetbrains.annotations.NotNull;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.dimension.DimensionType;

/** The world around a ship on the client of somebody in its rooms. It only holds entities: there are no blocks, and everything is under the open sky. */
public final class OutsideLevel extends ClientLevel
{
    private static final int FULL_LIGHT = 15;
    /** Far more than in the world around a player, since there is no less to see from a ship. */
    private static final double PARTICLE_RANGE = 128D;
    /** Sounds from further away than this can come later, by this many blocks per tick. */
    private static final double NEAR_SOUND = 10D;
    private static final double SOUND_SPEED = 2D;

    OutsideLevel(Minecraft minecraft, ClientPacketListener connection, ResourceKey<Level> dimension, Holder<DimensionType> type)
    {
        super(connection, new ClientLevelData(Difficulty.NORMAL, false, false), dimension, type, 2, 2, minecraft::getProfiler, minecraft.levelRenderer, false, 0L);
    }

    @Override
    public int getBrightness(@NotNull LightLayer layer, @NotNull BlockPos pos)
    {
        return layer == LightLayer.SKY ? FULL_LIGHT : 0;
    }

    @Override
    public int getRawBrightness(@NotNull BlockPos pos, int darkening)
    {
        return Math.max(0, FULL_LIGHT - darkening);
    }

    // Mirrors the method of the game.
    @SuppressWarnings("java:S107")
    @Override
    public void playLocalSound(double x, double y, double z, @NotNull SoundEvent sound, @NotNull SoundSource category, float volume, float pitch, boolean distanceDelay)
    {
        Minecraft minecraft = Minecraft.getInstance();
        double distance = Math.sqrt(minecraft.gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z));
        if (!distanceDelay || distance <= NEAR_SOUND || !OutsideScene.isActive())
            super.playLocalSound(x, y, z, sound, category, volume, pitch, distanceDelay);
        else
            // By the time it starts, nobody would know that it is from here.
            minecraft.getSoundManager().playDelayed(OutsideSound.heardInside(new SimpleSoundInstance(sound, category, volume, pitch, RandomSource.create(random.nextLong()), x, y, z)),
                (int) (distance / SOUND_SPEED));
    }

    // The renderer would count from the camera in the rooms and stop at 32 blocks.

    @Override
    public void addParticle(ParticleOptions particle, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed)
    {
        add(particle, particle.getType().getOverrideLimiter(), x, y, z, xSpeed, ySpeed, zSpeed);
    }

    @Override
    public void addParticle(ParticleOptions particle, boolean force, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed)
    {
        add(particle, force || particle.getType().getOverrideLimiter(), x, y, z, xSpeed, ySpeed, zSpeed);
    }

    @Override
    public void addAlwaysVisibleParticle(@NotNull ParticleOptions particle, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed)
    {
        add(particle, false, x, y, z, xSpeed, ySpeed, zSpeed);
    }

    @Override
    public void addAlwaysVisibleParticle(@NotNull ParticleOptions particle, boolean force, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed)
    {
        add(particle, force || particle.getType().getOverrideLimiter(), x, y, z, xSpeed, ySpeed, zSpeed);
    }

    // Mirrors the methods of the game.
    @SuppressWarnings("java:S107")
    private void add(ParticleOptions particle, boolean force, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (!force && (minecraft.options.particles().get() == ParticleStatus.MINIMAL || minecraft.gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z) > PARTICLE_RANGE * PARTICLE_RANGE))
            return;
        // What the level itself throws off while the rooms are in charge would land there.
        OutsideScene.run(() -> minecraft.particleEngine.createParticle(particle, x, y, z, xSpeed, ySpeed, zSpeed));
    }
}
