package com.flansmodultimate.network.client.abilities;

import com.flansmodultimate.client.abilities.AbilityEffects;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Something an ability does that others can see. The clients draw it by themselves, all of them alike through the seed. */
@NoArgsConstructor
public class PacketAbilityCast implements IClientPacket
{
    /** What is to be seen. */
    public enum Phase
    {
        /** An ability that acts at once goes off at a place in a direction. */
        CAST,
        /** It turned a projectile back at a place, which now flies in the direction. */
        TURNED,
        /** A target it threw met a wall at a velocity. */
        IMPACT,
        /** A leap ended in a blow at the place. */
        LANDED,
        /** Somebody learned the ability. */
        LEARNED,
        /** A storm breaks loose: the direction points up to where it spreads, and the targets are struck in their order. */
        STORM,
        /** A barrier took a hit at the place; the length of the direction is the share it has left. */
        ABSORBED,
        /** A barrier around the place broke. */
        SHATTERED,
        /** A stasis cast from the place is over, or what strengthened the caster. */
        RELEASED,
        /** A projectile stops at the place in its flight, which has the velocity of the direction. */
        STOPPED,
        /** A stopped projectile flies on from the place with the velocity of the direction, or a mob that was tricked comes to its senses. */
        FREED,
        /** The caster set a mark at the place, which stays for the ticks in the height of the direction. Repeated for those who come by. */
        MARKED,
        /** The mark is gone. */
        UNMARKED
    }

    private static final int MAX_TARGETS = 256;

    private Phase phase;
    private int entityId;
    private String ability;
    private int level;
    private int seed;
    private Vec3 origin;
    private Vec3 direction;
    private int[] targets;

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    private PacketAbilityCast(Phase phase, Entity entity, AbilityType type, int level, Vec3 origin, Vec3 direction, List<Entity> targets)
    {
        this.phase = phase;
        entityId = entity.getId();
        ability = type.getShortName();
        this.level = level;
        seed = entity.level().getRandom().nextInt();
        this.origin = origin;
        this.direction = direction;
        this.targets = targets.stream().limit(MAX_TARGETS).mapToInt(Entity::getId).toArray();
    }

    public static PacketAbilityCast cast(LivingEntity caster, AbilityType type, int level, Vec3 origin, Vec3 look, List<Entity> targets)
    {
        return new PacketAbilityCast(Phase.CAST, caster, type, level, origin, look, targets);
    }

    public static PacketAbilityCast turned(LivingEntity caster, AbilityType type, int level, Vec3 at, Vec3 direction)
    {
        return new PacketAbilityCast(Phase.TURNED, caster, type, level, at, direction, List.of());
    }

    public static PacketAbilityCast impact(Entity target, AbilityType type, int level, Vec3 velocity)
    {
        return new PacketAbilityCast(Phase.IMPACT, target, type, level, target.getBoundingBox().getCenter(), velocity, List.of());
    }

    public static PacketAbilityCast landed(LivingEntity caster, AbilityType type, int level, Vec3 at)
    {
        return new PacketAbilityCast(Phase.LANDED, caster, type, level, at, new Vec3(0D, 1D, 0D), List.of());
    }

    public static PacketAbilityCast learned(LivingEntity learner, AbilityType type)
    {
        return new PacketAbilityCast(Phase.LEARNED, learner, type, 1, learner.position(), Vec3.ZERO, List.of());
    }

    public static PacketAbilityCast storm(LivingEntity caster, AbilityType type, int level, double height, List<Entity> targets)
    {
        return new PacketAbilityCast(Phase.STORM, caster, type, level, caster.position(), new Vec3(0D, height, 0D), targets);
    }

    public static PacketAbilityCast absorbed(LivingEntity caster, AbilityType type, int level, Vec3 at, float shareLeft)
    {
        return new PacketAbilityCast(Phase.ABSORBED, caster, type, level, at, new Vec3(0D, shareLeft, 0D), List.of());
    }

    public static PacketAbilityCast shattered(LivingEntity caster, AbilityType type, int level, Vec3 centre)
    {
        return new PacketAbilityCast(Phase.SHATTERED, caster, type, level, centre, caster.getViewVector(1F), List.of());
    }

    public static PacketAbilityCast released(LivingEntity caster, AbilityType type, int level, Vec3 origin)
    {
        return new PacketAbilityCast(Phase.RELEASED, caster, type, level, origin, Vec3.ZERO, List.of());
    }

    public static PacketAbilityCast stopped(Entity projectile, AbilityType type, int level, Vec3 at, Vec3 velocity)
    {
        return new PacketAbilityCast(Phase.STOPPED, projectile, type, level, at, velocity, List.of());
    }

    public static PacketAbilityCast freed(Entity projectile, AbilityType type, int level, Vec3 at, Vec3 velocity)
    {
        return new PacketAbilityCast(Phase.FREED, projectile, type, level, at, velocity, List.of());
    }

    public static PacketAbilityCast marked(LivingEntity caster, AbilityType type, int level, Vec3 at, int ticks)
    {
        return new PacketAbilityCast(Phase.MARKED, caster, type, level, at, new Vec3(0D, ticks, 0D), List.of());
    }

    public static PacketAbilityCast unmarked(LivingEntity caster, AbilityType type, int level, Vec3 at)
    {
        return new PacketAbilityCast(Phase.UNMARKED, caster, type, level, at, Vec3.ZERO, List.of());
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeEnum(phase);
        data.writeVarInt(entityId);
        data.writeUtf(ability);
        data.writeByte(level);
        data.writeInt(seed);
        writeVec(data, origin);
        writeVec(data, direction);
        data.writeVarIntArray(targets);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        phase = data.readEnum(Phase.class);
        entityId = data.readVarInt();
        ability = data.readUtf();
        level = data.readByte();
        seed = data.readInt();
        origin = readVec(data);
        direction = readVec(data);
        targets = data.readVarIntArray(MAX_TARGETS);
    }

    private static void writeVec(PacketBuffer data, Vec3 vec)
    {
        data.writeDouble(vec.x);
        data.writeDouble(vec.y);
        data.writeDouble(vec.z);
    }

    private static Vec3 readVec(PacketBuffer data)
    {
        return new Vec3(data.readDouble(), data.readDouble(), data.readDouble());
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        AbilityType type = AbilityType.get(ability);
        if (type == null)
            return;
        switch (phase)
        {
            case CAST -> AbilityEffects.cast(level.getEntity(entityId), entityId, type, this.level, seed, origin, direction, targets);
            case TURNED -> AbilityEffects.turned(level.getEntity(entityId), type, this.level, seed, origin, direction);
            case LANDED -> AbilityEffects.landed(level.getEntity(entityId), type, this.level, seed, origin);
            case LEARNED -> AbilityEffects.learned(level.getEntity(entityId), type, seed);
            case STORM -> AbilityEffects.storm(level.getEntity(entityId), type, this.level, seed, origin, direction.y, targets);
            case ABSORBED -> AbilityEffects.absorbed(level.getEntity(entityId), type, seed, origin, (float) direction.y);
            case SHATTERED -> AbilityEffects.shattered(level.getEntity(entityId), type, this.level, seed, origin, direction);
            case RELEASED -> AbilityEffects.released(level.getEntity(entityId), type, this.level, seed, origin);
            case STOPPED -> AbilityEffects.stopped(level.getEntity(entityId), type, this.level, seed, origin, direction);
            case FREED -> AbilityEffects.freed(level.getEntity(entityId), type, this.level, seed, origin, direction);
            case MARKED -> AbilityEffects.marked(entityId, type, this.level, seed, origin, (int) direction.y);
            case UNMARKED -> AbilityEffects.unmarked(entityId);
            case IMPACT -> AbilityEffects.impact(level.getEntity(entityId), type, seed, origin, direction);
        }
    }
}
