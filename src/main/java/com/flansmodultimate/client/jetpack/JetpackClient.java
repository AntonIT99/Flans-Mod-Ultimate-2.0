package com.flansmodultimate.client.jetpack;

import com.flansmodultimate.client.particle.ParticleHelper;
import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.JetpackState;
import com.flansmodultimate.common.entity.JetpackSupport;
import com.flansmodultimate.common.types.JetpackType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.PacketJetpackRequest;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** The wearer's side of a jetpack, flown with the jump key, and the exhaust and sound of every jetpack in sight. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JetpackClient
{
    private static final String SOUND_CHANNEL = "jetpack";
    private static final float SOUND_RANGE = 48F;
    /** Blocks per pixel of a player's model, which is drawn slightly smaller than its size. */
    private static final double MODEL_PIXEL = 0.9375D / 16D;
    /** Height of a player's model from its feet to its neck in pixels. */
    private static final double MODEL_NECK = 24D;
    private static final int FLAMES_PER_NOZZLE = 2;
    private static final double EXHAUST_SPEED = 0.3D;
    private static final double EXHAUST_SPREAD = 0.03D;
    private static final int SMOKE_INTERVAL = 3;

    /** Height of the standing box a player's model is drawn for. */
    private static final float PLAYER_HEIGHT = 1.8F;

    private static final JetpackTrigger TRIGGER = new JetpackTrigger();
    /** Entities other than players whose jetpacks thrust, as the server says. */
    private static final Set<LivingEntity> THRUSTING_MOBS = new HashSet<>();

    /** Each tick, once the movement keys are read and before the player moves. */
    public static void tickMovement(Player player, Input input)
    {
        if (!(player instanceof LocalPlayer))
            return;
        JetpackState state = PlayerData.getInstance(player).getJetpack();
        JetpackType jetpack = JetpackSupport.getWorn(player);
        boolean endless = JetpackSupport.hasEndlessFuel(player);
        boolean wanted = TRIGGER.update(input.jumping, player.onGround());
        if (wanted && jetpack != null && state.getFuel() <= 0F && !endless)
        {
            TRIGGER.shutOff();
            wanted = false;
        }
        boolean thrust = wanted && jetpack != null && JetpackSupport.canThrust(player);
        if (thrust != state.isThrusting())
        {
            state.setThrusting(thrust);
            PacketHandler.sendToServer(new PacketJetpackRequest(thrust));
        }
        if (jetpack == null)
            return;
        state.tickFuel(jetpack, JetpackSupport.isResting(player), endless);
        if (!thrust)
            return;
        player.moveRelative((float) jetpack.horizontalAcceleration(), new Vec3(input.leftImpulse, 0D, input.forwardImpulse));
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, jetpack.liftedSpeed(motion.y), motion.z);
    }

    /** The server's word on a player's jetpack. The wearer's own client flies ahead of it, and only takes over the fuel and a shut-off. */
    public static void receive(Player self, UUID playerId, boolean thrusting, boolean shutOff, float fuel)
    {
        JetpackState state = PlayerData.getClientInstance(playerId).getJetpack();
        state.setFuel(fuel);
        if (!self.getUUID().equals(playerId))
            state.setThrusting(thrusting);
        else if (shutOff)
        {
            state.setThrusting(false);
            TRIGGER.shutOff();
        }
    }

    /** The server's word on the jetpack of an entity that is no player. */
    public static void receive(@Nullable Entity entity, boolean thrusting)
    {
        if (!(entity instanceof LivingEntity wearer))
            return;
        // Entities are equal by their number, which one of an earlier level may have had.
        THRUSTING_MOBS.remove(wearer);
        if (thrusting)
            THRUSTING_MOBS.add(wearer);
        else
            SoundHelper.setLoopingEntitySound(wearer, SOUND_CHANNEL, null, SOUND_RANGE, false);
    }

    /** Each client tick: the exhaust and the sound of everyone in sight who thrusts. */
    public static void tickEffects(ClientLevel level)
    {
        THRUSTING_MOBS.removeIf(mob -> mob.isRemoved() || mob.level() != level);
        for (LivingEntity mob : THRUSTING_MOBS)
            tickEffects(mob, true, mob.getBbHeight() / PLAYER_HEIGHT);
        for (Player player : level.players())
            tickEffects(player, PlayerData.getInstance(player).getJetpack().isThrusting(), 1F);
    }

    private static void tickEffects(LivingEntity wearer, boolean thrusting, float scale)
    {
        JetpackType jetpack = thrusting && wearer.isAlive() ? JetpackSupport.getWorn(wearer) : null;
        SoundHelper.setLoopingEntitySound(wearer, SOUND_CHANNEL, jetpack == null ? null : jetpack.getSound(), SOUND_RANGE, false);
        if (jetpack != null)
            spawnExhaust(wearer, jetpack, scale);
    }

    private static void spawnExhaust(LivingEntity wearer, JetpackType jetpack, float scale)
    {
        RandomSource random = wearer.getRandom();
        Vec3 motion = new Vec3(wearer.getX() - wearer.xo, wearer.getY() - wearer.yo, wearer.getZ() - wearer.zo);
        for (Vector3f nozzle : jetpack.getNozzles())
        {
            Vec3 at = wearer.position().add(nozzleOffset(nozzle, wearer.yBodyRot).scale(scale));
            for (int i = 0; i < FLAMES_PER_NOZZLE; i++)
            {
                // Spread along the way flown this tick, so that a fast climb leaves no gaps
                Vec3 from = at.subtract(motion.scale((double) i / FLAMES_PER_NOZZLE));
                ParticleHelper.spawnFromString(jetpack.getParticle(), from.x, from.y, from.z, spread(random), -EXHAUST_SPEED, spread(random), 1F);
            }
            if (wearer.tickCount % SMOKE_INTERVAL == 0)
                ParticleHelper.spawnFromString("smoke", at.x, at.y, at.z, spread(random), -EXHAUST_SPEED, spread(random), 1F);
        }
    }

    private static double spread(RandomSource random)
    {
        return (random.nextDouble() - 0.5D) * 2D * EXHAUST_SPREAD;
    }

    /** @return where a point of the body model is, from the player's feet, with the body turned to the given yaw */
    static Vec3 nozzleOffset(Vector3f nozzle, float bodyYaw)
    {
        double left = nozzle.x() * MODEL_PIXEL;
        double back = nozzle.z() * MODEL_PIXEL;
        float yaw = bodyYaw * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yaw);
        double cos = Mth.cos(yaw);
        return new Vec3(left * cos + back * sin, (MODEL_NECK - nozzle.y()) * MODEL_PIXEL, left * sin - back * cos);
    }

    /** @return how full the local player's tank is while there is something to show, or a negative value */
    static float shownFuel(@Nullable LocalPlayer player)
    {
        if (player == null || JetpackSupport.hasEndlessFuel(player) || JetpackSupport.getWorn(player) == null)
            return -1F;
        JetpackState state = PlayerData.getInstance(player).getJetpack();
        return state.isThrusting() || state.getFuel() < 1F ? state.getFuel() : -1F;
    }
}
