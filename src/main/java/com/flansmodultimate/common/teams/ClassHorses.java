package com.flansmodultimate.common.teams;

import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.types.HorseDefinition;
import com.flansmodultimate.platform.entity.EntityPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * The horses mounted player classes ride: vanilla horses that belong to a class rather than to the world. A horse has no
 * side of its own and counts as whoever rides it. It drops nothing, keeps its equipment, and leaves with its round or
 * once it has gone without a rider for a while.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassHorses
{
    /** Ticks a horse waits for a rider before it leaves. */
    static final int RIDERLESS_TICKS = 60 * 20;

    private static final String NBT_CLASS_HORSE = "flansmodultimate_class_horse";
    private static final String NBT_OWNER = "owner";
    private static final String NBT_RIDERLESS = "riderless";

    /** Free height a horse needs for its rider's head to stay clear of the ceiling. */
    private static final double MOUNTED_HEIGHT = 2.8D;
    private static final int SEARCH_RADIUS = 3;
    /** How far around a player the horse whose inventory they opened can be. */
    private static final double INVENTORY_REACH = 16D;

    public static boolean isClassHorse(@Nullable Entity entity)
    {
        return entity instanceof Horse && entity.getPersistentData().contains(NBT_CLASS_HORSE, Tag.TAG_COMPOUND);
    }

    /** Whose side counts when the entity is hurt: the rider of a class horse, or else the entity itself. */
    public static LivingEntity judged(LivingEntity entity)
    {
        return isClassHorse(entity) && entity.getFirstPassenger() instanceof LivingEntity rider ? rider : entity;
    }

    /**
     * Puts the player on a new horse in place of the one they had. A player without room for a horse stays on foot and is
     * told so.
     */
    public static void give(ServerPlayer player, ClassHorse settings)
    {
        remove(player);
        ServerLevel level = player.serverLevel();
        Horse horse = create(level, player.getUUID(), settings, player.getRandom());
        if (horse == null)
            return;
        Vec3 place = findRoom(level, player, horse);
        if (place == null)
        {
            player.sendSystemMessage(Component.translatable("message.flansmodultimate.teams.no_room_for_horse"));
            return;
        }
        horse.moveTo(place.x, place.y, place.z, player.getYRot(), 0F);
        horse.setYHeadRot(player.getYRot());
        horse.setYBodyRot(player.getYRot());
        TeamsManager.getInstance().stampRoundDevice(horse);
        if (!level.addFreshEntity(horse))
            return;
        if (player.startRiding(horse, true))
            PlayerData.getInstance(player).setClassHorse(horse.getUUID());
        else
            horse.discard();
    }

    /** Takes away the horse the player's class gave them, unless someone else has mounted it since. */
    public static void remove(ServerPlayer player)
    {
        PlayerData data = PlayerData.getInstance(player);
        UUID id = data.getClassHorse();
        data.setClassHorse(null);
        // The player's data forgets the horse when they log out, while a ridden horse comes back with them.
        if (isOwnHorse(player.getVehicle(), player))
            player.getVehicle().discard();
        else if (id != null)
        {
            for (ServerLevel level : player.server.getAllLevels())
            {
                Entity horse = level.getEntity(id);
                if (isClassHorse(horse) && !horse.isVehicle())
                    horse.discard();
            }
        }
    }

    /** Runs at the end of every living entity's tick on the server. */
    public static void tick(LivingEntity living)
    {
        if (!isClassHorse(living) || !living.isAlive())
            return;
        Horse horse = (Horse) living;
        if (TeamsManager.getInstance().isStaleRoundDevice(horse))
        {
            horse.discard();
            return;
        }
        horse.skipDropExperience();
        if (horse.isInLove())
            horse.resetLove();
        CompoundTag tag = horse.getPersistentData().getCompound(NBT_CLASS_HORSE);
        if (horse.getFirstPassenger() instanceof LivingEntity rider)
        {
            tag.putInt(NBT_RIDERLESS, 0);
            if (rider instanceof ServerPlayer player && isOwnHorse(horse, player))
                PlayerData.getInstance(player).setClassHorse(horse.getUUID());
            return;
        }
        int riderless = tag.getInt(NBT_RIDERLESS) + 1;
        tag.putInt(NBT_RIDERLESS, riderless);
        if (riderless >= RIDERLESS_TICKS)
            horse.discard();
    }

    /** Keeps the saddle and the armour of a class horse on it when a player opens its inventory. */
    public static void lockEquipment(Player player, AbstractContainerMenu menu)
    {
        if (player.level().isClientSide || !(menu instanceof HorseInventoryMenu))
            return;
        boolean classHorse = player.level().getEntitiesOfClass(Horse.class, player.getBoundingBox().inflate(INVENTORY_REACH), ClassHorses::isClassHorse).stream()
            .anyMatch(horse -> !horse.hasInventoryChanged(menu.getSlot(0).container));
        if (!classHorse)
            return;
        for (int i = 0; i < 2; i++)
            menu.slots.set(i, new LockedSlot(menu.getSlot(i)));
    }

    private static boolean isOwnHorse(@Nullable Entity entity, Player player)
    {
        if (!isClassHorse(entity))
            return false;
        CompoundTag tag = entity.getPersistentData().getCompound(NBT_CLASS_HORSE);
        return tag.hasUUID(NBT_OWNER) && tag.getUUID(NBT_OWNER).equals(player.getUUID());
    }

    /** A tame, grown and saddled horse with the class's looks, armour and abilities, not yet in the level. */
    @Nullable
    static Horse create(ServerLevel level, UUID owner, ClassHorse settings, RandomSource random)
    {
        Horse horse = EntityType.HORSE.create(level);
        if (horse == null)
            return null;
        Variant colour = settings.colour() == null ? Util.getRandom(Variant.values(), random) : settings.colour();
        Markings markings = settings.markings() == null ? Util.getRandom(Markings.values(), random) : settings.markings();
        // The markings have no setter of their own.
        CompoundTag looks = horse.saveWithoutId(new CompoundTag());
        looks.putInt("Variant", colour.getId() & 0xFF | markings.getId() << 8 & 0xFF00);
        horse.load(looks);

        setBase(horse.getAttribute(Attributes.MAX_HEALTH), settings.health());
        setBase(horse.getAttribute(Attributes.MOVEMENT_SPEED), HorseDefinition.speedAttribute(settings.speed()));
        setBase(horse.getAttribute(Attributes.JUMP_STRENGTH), HorseDefinition.jumpAttribute(settings.jumpHeight()));
        horse.setHealth(horse.getMaxHealth());
        horse.setTamed(true);
        horse.setOwnerUUID(owner);
        horse.setPersistenceRequired();
        EntityPlatform.equipHorse(horse, settings.armour().copy());

        CompoundTag tag = new CompoundTag();
        tag.putUUID(NBT_OWNER, owner);
        horse.getPersistentData().put(NBT_CLASS_HORSE, tag);
        return horse;
    }

    private static void setBase(@Nullable AttributeInstance instance, double value)
    {
        if (instance != null)
            instance.setBaseValue(value);
    }

    /** The player's own place, or else the nearest one in sight with a floor where a horse and its rider fit. */
    @Nullable
    private static Vec3 findRoom(ServerLevel level, ServerPlayer player, Horse horse)
    {
        Vec3 here = player.position();
        if (fits(level, horse, here))
            return here;
        for (int radius = 1; radius <= SEARCH_RADIUS; radius++)
            for (int height = 0; height <= 1; height++)
                for (int direction = 0; direction < 8; direction++)
                {
                    double angle = direction * Math.PI / 4D;
                    Vec3 place = here.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
                    if (fits(level, horse, place) && hasFloor(level, horse, place) && inSight(level, player, place))
                        return place;
                }
        return null;
    }

    private static boolean fits(ServerLevel level, Horse horse, Vec3 place)
    {
        double half = horse.getBbWidth() / 2D;
        return level.noCollision(horse, new AABB(place.x - half, place.y + 0.01D, place.z - half, place.x + half, place.y + MOUNTED_HEIGHT, place.z + half));
    }

    private static boolean hasFloor(ServerLevel level, Horse horse, Vec3 place)
    {
        return !level.noCollision(horse, new AABB(place.x - 0.3D, place.y - 1.1D, place.z - 0.3D, place.x + 0.3D, place.y, place.z + 0.3D));
    }

    private static boolean inSight(ServerLevel level, ServerPlayer player, Vec3 place)
    {
        return level.clip(new ClipContext(player.getEyePosition(), place.add(0D, 1D, 0D), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    /** Shows what a slot holds without letting anything in or out. */
    private static final class LockedSlot extends Slot
    {
        private LockedSlot(Slot slot)
        {
            super(slot.container, slot.getContainerSlot(), slot.x, slot.y);
            index = slot.index;
        }

        @Override
        public boolean mayPickup(Player player)
        {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack)
        {
            return false;
        }
    }
}
