package com.flansmodultimate.util;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.ForeignVehicles;
import com.flansmodultimate.common.ForeignWeapons;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.EnumMovement;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.world.ProtectedBlocks;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.PlatformTags;
import com.flansmodultimate.platform.entity.EntityPlatform;
import com.mojang.authlib.GameProfile;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Predicate;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ModUtils
{
    private static final GameProfile BLOCK_BREAK_FAKE_PLAYER = new GameProfile(UUID.fromString("8b90a6f3-93ce-4a42-bd86-88ec5eb17b5d"), "[FlansMod]");
    /** The value the defaulted item registry hands back for any id it does not know. */
    private static final ResourceLocation AIR_ID = ResourceLocation.fromNamespaceAndPath("minecraft", "air");

    /** Whether lock-on weapons treat another mod's entity as a ground vehicle: by entity tag, else by the type it reports, else by its name. */
    public static boolean isVehicleLike(Entity entity)
    {
        return ForeignWeapons.isLockOnVehicle(entity.getType(), isKind(entity, ForeignVehicles.Kind.GROUND, "vehicle"));
    }

    /** Whether lock-on weapons treat another mod's entity as an aircraft: by entity tag, else by the type it reports, else by its name. */
    public static boolean isPlaneLike(Entity entity)
    {
        return ForeignWeapons.isLockOnPlane(entity.getType(), isKind(entity, ForeignVehicles.Kind.AIRCRAFT, "plane"));
    }

    private static boolean isKind(Entity entity, ForeignVehicles.Kind kind, String word)
    {
        ForeignVehicles.Kind reported = ForeignVehicles.kind(entity);
        return reported == ForeignVehicles.Kind.UNKNOWN ? isNamed(entity, word) : reported == kind;
    }

    private static boolean isNamed(Entity entity, String word)
    {
        if (entity.getClass().getName().toLowerCase(Locale.ROOT).contains(word))
            return true;
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().toLowerCase(Locale.ROOT).contains(word);
    }

    public static boolean hasGunItemInHands(LivingEntity living)
    {
        return living.getMainHandItem().getItem() instanceof GunItem || living.getOffhandItem().getItem() instanceof GunItem;
    }

    public static List<GunItem> getGunItemsInHands(LivingEntity living)
    {
        List<GunItem> list = new ArrayList<>();
        if (living.getMainHandItem().getItem() instanceof GunItem gunItem)
            list.add(gunItem);
        if (living.getOffhandItem().getItem() instanceof GunItem gunItem)
            list.add(gunItem);
        return list;
    }

    public static boolean canEntityBeHitByBullets(Entity entity)
    {
        return (!(entity instanceof Parachute) || ModCommonConfig.parachutesCanBeHit()) && !(entity instanceof Bullet) && !(entity instanceof Seat) && !(entity instanceof Wheel)
            && !(entity instanceof ItemEntity) && !(entity instanceof PlacedFlag) && !(entity instanceof Projectile)
            && !(entity instanceof ExperienceOrb) && !(entity instanceof Display) && !(entity instanceof Interaction)
            && !(entity instanceof Grenade grenade && grenade.getConfigType() != null && grenade.getConfigType().isBulletProof());
    }

    public static List<Entity> queryEntities(Level level, @Nullable Entity except, AABB box, @Nullable Predicate<? super Entity> filter)
    {
        return level.getEntities(except, box, e -> e != null && e.isAlive() && (except == null || e != except) && (filter == null || filter.test(e)));
    }

    public static List<Entity> queryEntities(Level level, @Nullable Entity except, AABB box)
    {
        return queryEntities(level, except, box, null);
    }

    public static <T extends Entity> List<T> queryEntities(Level level, @Nullable Entity except, AABB box, Class<T> type, @Nullable Predicate<? super T> filter)
    {
        return level.getEntitiesOfClass(type, box, e -> e != null && e.isAlive() && (except == null || e != except) && (filter == null || filter.test(e)));
    }

    public static List<Entity> queryEntitiesInRange(Level level, Entity source, double radius, @Nullable Predicate<? super Entity> filter)
    {
        AABB box = source.getBoundingBox().inflate(radius);
        return queryEntities(level, source, box, filter);
    }

    public static <T extends Entity> List<T> queryEntitiesInRange(Level level, Entity source, double radius, Class<T> type, @Nullable Predicate<? super T> filter)
    {
        AABB box = source.getBoundingBox().inflate(radius);
        return queryEntities(level, source, box, type, filter);
    }

    public static List<LivingEntity> queryLivingEntities(Level level, @Nullable Entity except, AABB box, @Nullable Predicate<? super LivingEntity> filter)
    {
        return queryEntities(level, except, box, LivingEntity.class, filter);
    }

    public static List<LivingEntity> queryLivingEntities(Level level, AABB box, @Nullable Predicate<? super LivingEntity> filter)
    {
        return queryEntities(level, null, box, LivingEntity.class, filter);
    }

    public static List<LivingEntity> queryLivingEntities(Level level, @Nullable Entity except, AABB box)
    {
        return queryEntities(level, except, box, LivingEntity.class, null);
    }

    public static List<LivingEntity> queryLivingEntities(Level level, AABB box)
    {
        return queryEntities(level, null, box, LivingEntity.class, null);
    }

    public static Optional<ItemStack> getItemStack(@Nullable InfoType infoType)
    {
        return getItemStack(infoType, 1);
    }

    public static Optional<ItemStack> getItemStack(@Nullable InfoType infoType, int amount)
    {
        return getItemStack(infoType, amount, 0);
    }

    public static Optional<ItemStack> getItemStack(@Nullable InfoType infoType, int amount, int damage)
    {
        Optional<Item> item = getItem(infoType);
        if (item.isPresent())
        {
            ItemStack stack = new ItemStack(item.get(), amount);
            if (damage > 0)
                stack.setDamageValue(damage);
            return Optional.of(stack);
        }
        return Optional.empty();
    }

    /**
     * Display name of a content pack type, exactly as the player reads it in their own inventory.
     * Authored and generated translations retain their existing keys. The definition's {@code Name} is the
     * runtime fallback when that key has no translation, including when no item has been registered.
     *
     * @see com.flansmodultimate.content.ContentManager
     */
    public static Component getDisplayName(@Nullable InfoType infoType)
    {
        return getItemStack(infoType).map(ItemStack::getHoverName).orElseGet(() -> infoType == null ? Component.empty() : infoType.getNameComponent());
    }

    /** The names of the first few types as a list, with an ellipsis for those left out. */
    public static MutableComponent getDisplayNames(List<? extends InfoType> types, int max)
    {
        MutableComponent names = Component.empty();
        for (int i = 0; i < Math.min(types.size(), max); i++)
            names.append(i > 0 ? ", " : "").append(getDisplayName(types.get(i)));
        return types.size() > max ? names.append(", …") : names;
    }

    /** {@link #getDisplayName(InfoType)} as plain text, for the string-based font and layout helpers. */
    public static String getDisplayNameString(@Nullable InfoType infoType)
    {
        return getDisplayName(infoType).getString();
    }

    public static Optional<Item> getItem(@Nullable InfoType infoType)
    {
        if (infoType != null && infoType.getType().isHasItem())
        {
            return resolveItem(ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, infoType.getShortName()));
        }
        return Optional.empty();
    }

    /**
     * The item registry is defaulted, so an unknown id resolves to {@code minecraft:air}
     * instead of null. Passing that on would hand callers a present-but-empty stack and hide the failure,
     * so an air result is only accepted when air is what was actually asked for.
     */
    private static Optional<Item> resolveItem(@Nullable ResourceLocation id)
    {
        if (id == null)
            return Optional.empty();

        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == Items.AIR && !AIR_ID.equals(id))
            return Optional.empty();
        return Optional.of(item);
    }

    /**
     * get an ItemStack from id "modid:name"
     */
    public static Optional<ItemStack> getItemStack(@Nullable String id, int amount, int damage)
    {
        Optional<Item> item = getItemById(id);
        if (item.isPresent())
        {
            ItemStack stack = new ItemStack(item.get(), amount);
            if (damage > 0)
                stack.setDamageValue(damage);
            return Optional.of(stack);
        }
        return Optional.empty();
    }

    /**
     * get an Item from id "modid:name"
     */
    public static Optional<Item> getItemById(@Nullable String id)
    {
        if (StringUtils.isBlank(id))
            return Optional.empty();

        id = id.trim();

        if (id.contains(":"))
        {
            String[] split = id.split(":", 2);
            id = ResourceUtils.sanitize(split[0]) + ":" + ResourceUtils.sanitize(split[1]);
        }
        else
        {
            // If no namespace, assume minecraft
            id = "minecraft:" + ResourceUtils.sanitize(id);
        }

        return resolveItem(ResourceLocation.tryParse(id));
    }

    private static boolean isInteger(String s)
    {
        if (s == null)
            return false;
        try
        {
            Integer.parseInt(s);
            return true;
        }
        catch (NumberFormatException e)
        {
            return false;
        }
    }

    /**
     * Resolves a block from a registry name. Numeric ids are a 1.7.10 / 1.12 legacy syntax: since 1.13 numeric ids are
     * a dynamic runtime palette, so resolving them would yield an arbitrary block. Such ids are therefore rejected.
     */
    public static Optional<BlockState> getBlockState(String id)
    {
        if (isInteger(id))
        {
            FlansLog.log.warn("Numeric block id '{}' is not supported since Minecraft 1.13, use a registry name such as 'minecraft:stone' instead", id);
            return Optional.empty();
        }

        return Optional.ofNullable(ResourceLocation.tryParse(id)).filter(BuiltInRegistries.BLOCK::containsKey).map(BuiltInRegistries.BLOCK::get).map(Block::defaultBlockState);
    }

    /**
     * Resolves an item from a registry name. Numeric ids are rejected, see {@link #getBlockState(String)}.
     */
    public static Optional<ItemStack> getItemStack(String id)
    {
        if (isInteger(id))
        {
            FlansLog.log.warn("Numeric item id '{}' is not supported since Minecraft 1.13, use a registry name such as 'minecraft:stone' instead", id);
            return Optional.empty();
        }

        return resolveItem(ResourceLocation.tryParse(id)).map(ItemStack::new);
    }

    public static boolean isGlass(BlockState state)
    {
        return state.is(PlatformTags.GLASS_BLOCKS) || state.is(PlatformTags.GLASS_PANES) || state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE);
    }

    /**
     * Destroys a block through Forge's cancellable break-event path, unless it is one of the {@link ProtectedBlocks}.
     *
     * @return {@code true} only when the event was accepted and the block was removed
     */
    public static boolean destroyBlock(ServerLevel level, BlockPos pos, @Nullable Entity cause, boolean dropBlock)
    {
        Player player;

        if (cause instanceof Player p)
        {
            // real player
            player = p;
        }
        else
        {
            // Reuse one stable identity so protection mods can configure this
            // actor and the loader does not allocate a fake player per broken block.
            player = EntityPlatform.fakePlayer(level, BLOCK_BREAK_FAKE_PLAYER);
        }

        BlockState state = level.getBlockState(pos);
        if (state.isAir() || ProtectedBlocks.contains(level, pos))
            return false;

        if (PlatformEvents.isBlockBreakCancelled(level, pos, state, player))
            return false;

        return level.destroyBlock(pos, dropBlock, cause == null ? player : cause);
    }

    /**
     * Method for dropping Flan's Mod items at the entity's location
     */
    public static void dropItem(Level level, Entity entity, @Nullable String itemName, IContentProvider contentPack)
    {
        if (!level.isClientSide && StringUtils.isNotBlank(itemName))
        {
            ItemStack dropStack = InfoType.getRecipeElement(itemName, contentPack);
            entity.spawnAtLocation(dropStack, 0.5F);
        }
    }

    public static String getItemLocalizedName(String itemId)
    {
        return resolveItem(ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, itemId)).map(item -> item.getDescription().getString()).orElse(itemId);
    }

    public static float getYawFromDirection(Vec3 dir)
    {
        if (dir.lengthSqr() < 1e-12)
            return 0.0F;

        return Mth.wrapDegrees((float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG));
    }

    public static float getPitchFromDirection(Vec3 dir)
    {
        if (dir.lengthSqr() < 1e-12)
            return 0.0F;

        return (float) (Mth.atan2(-dir.y, Math.sqrt(dir.x * dir.x + dir.z * dir.z)) * Mth.RAD_TO_DEG);
    }

    public static Vec3 getDirectionFromPitchAndYaw(float pitchDeg, float yawDeg)
    {
        float yawRad = yawDeg * Mth.DEG_TO_RAD;
        float pitchRad = pitchDeg * Mth.DEG_TO_RAD;

        double x = -Mth.sin(yawRad) * Mth.cos(pitchRad);
        double y = -Mth.sin(pitchRad);
        double z = Mth.cos(yawRad) * Mth.cos(pitchRad);

        return new Vec3(x, y, z);
    }

    public static EnumMovement getEnumMovement(LivingEntity entity)
    {
        if (entity != null)
        {
            if (entity.isSprinting())
            {
                return EnumMovement.SPRINTING;
            }

            Vec3 delta = entity.getDeltaMovement();
            boolean isMoving = Math.abs(delta.x) > 0.005 || Math.abs(delta.z) > 0.005;
            if (isMoving)
            {
                return EnumMovement.WALKING;
            }

            if (ProneSupport.isProne(entity))
            {
                return EnumMovement.PRONE;
            }

            if (entity.isCrouching())
            {
                return EnumMovement.SNEAKING;
            }
        }

        return EnumMovement.NONE;
    }
}
