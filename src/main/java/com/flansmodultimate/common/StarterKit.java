package com.flansmodultimate.common;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.platform.registry.RegistryEntry;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What a server may hand to players who join its world for the first time. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StarterKit
{
    /** Stands for a random one-handed gun of the loaded content packs. */
    public static final String RANDOM_GUN = "gun";
    public static final List<String> DEFAULT_ITEMS = List.of(RANDOM_GUN, "flansmod:handbook");

    private static final int SPARE_MAGAZINES = 3;
    private static final Pattern ENTRY = Pattern.compile("(" + RANDOM_GUN + "|[a-z0-9_.-]+:[a-z0-9_./-]+)(?: ([1-9]\\d?))?");

    record Entry(String item, int count)
    {}

    /** Whether the config accepts a line of the kit: an item ID or {@value #RANDOM_GUN}, and optionally how many. */
    public static boolean isValidEntry(Object line)
    {
        return line instanceof String text && parse(text).isPresent();
    }

    static Optional<Entry> parse(String line)
    {
        Matcher matcher = ENTRY.matcher(line.trim());
        if (!matcher.matches())
            return Optional.empty();
        return Optional.of(new Entry(matcher.group(1), matcher.group(2) == null ? 1 : Integer.parseInt(matcher.group(2))));
    }

    /** Gives the kit to a player who has never played in this world. A round being played equips its players itself. */
    public static void giveIfNew(ServerPlayer player)
    {
        if (!ModCommonConfig.isStarterKitEnabled() || player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) > 0 || FlansMod.teamsManager.isRoundRunning())
            return;
        for (String line : ModCommonConfig.getStarterKitItems())
            parse(line).ifPresent(entry -> give(player, entry));
    }

    private static void give(ServerPlayer player, Entry entry)
    {
        Item item = RANDOM_GUN.equals(entry.item()) ? randomGun(player) : find(entry.item());
        if (item == null)
        {
            FlansLog.log.warn("The starter kit has nothing to give for '{}'", entry.item());
            return;
        }
        if (item instanceof GunItem)
        {
            for (int i = 0; i < entry.count(); i++)
                giveGun(player, new ItemStack(item));
            return;
        }
        // An item that does not stack is given one by one.
        int left = entry.count();
        while (left > 0)
        {
            ItemStack stack = new ItemStack(item);
            stack.setCount(Math.min(left, stack.getMaxStackSize()));
            left -= stack.getCount();
            player.getInventory().placeItemBackInInventory(stack);
        }
    }

    /** A gun comes loaded and with spare magazines. */
    private static void giveGun(ServerPlayer player, ItemStack gun)
    {
        ItemStack magazine = magazineFor(player, gun);
        if (!magazine.isEmpty())
            FlansEquipment.loadMagazine(player, gun, magazine.copy());
        player.getInventory().placeItemBackInInventory(gun);
        for (int i = 0; i < SPARE_MAGAZINES && !magazine.isEmpty(); i++)
            player.getInventory().placeItemBackInInventory(magazine.copyWithCount(1));
    }

    private static ItemStack magazineFor(ServerPlayer player, ItemStack gun)
    {
        return FlansEquipment.createDefaultAmmunitionChoices(gun).stream().filter(stack -> FlansEquipment.acceptsAmmunition(gun, stack) && EraEnforcement.permits(player, stack)).findFirst()
            .orElse(ItemStack.EMPTY);
    }

    private static Item randomGun(ServerPlayer player)
    {
        List<GunItem> guns = FlansMod.getItems(EnumType.GUN).stream().map(RegistryEntry::get).filter(GunItem.class::isInstance).map(GunItem.class::cast)
            .filter(gun -> isStarterGun(gun.getConfigType()) && EraEnforcement.permits(player, gun.getConfigType()) && !magazineFor(player, new ItemStack(gun)).isEmpty()).toList();
        return Util.getRandomSafe(guns, player.getRandom()).orElse(null);
    }

    private static boolean isStarterGun(GunType type)
    {
        return type.isOneHanded() && type.isUsableByPlayers() && type.hasAmmoTypes() && !type.isDeployable() && !type.isShield() && !type.isThrowable() && !type.isDrawn();
    }

    @SuppressWarnings("deprecation") // Forge 1.20.1 retains the vanilla built-in item registry for item-id lookup.
    private static Item find(String id)
    {
        ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? null : BuiltInRegistries.ITEM.getOptional(location).orElse(null);
    }
}
