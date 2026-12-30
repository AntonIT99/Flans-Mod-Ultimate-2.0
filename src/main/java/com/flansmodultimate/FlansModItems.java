package com.flansmodultimate;

import com.flansmodultimate.common.cartridge.EnumCartridge;
import com.flansmodultimate.common.item.CartridgeItem;
import com.flansmodultimate.common.item.FlagpoleItem;
import com.flansmodultimate.common.item.HandbookItem;
import com.flansmodultimate.common.item.ItemOpStick;
import com.flansmodultimate.common.item.RecruitmentItem;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FlansModItems
{
    public static final Supplier<? extends Item> gunpowderBlockItem = FlansModRegistries.itemRegistry.register("gunpowderblock",
        () -> new BlockItem(FlansModBlocks.gunpowderBlock.get(), new Item.Properties()));
    public static final Supplier<? extends Item> rainbowPaintcan = FlansModRegistries.itemRegistry.register("rainbowpaintcan", () -> new Item(new Item.Properties()));
    public static final Supplier<? extends Item> gunWorkbenchItem = FlansModRegistries.itemRegistry.register("gunworkbench",
        () -> new BlockItem(FlansModBlocks.gunWorkbench.get(), new Item.Properties()));
    public static final Supplier<? extends Item> vehicleCraftingTableItem = FlansModRegistries.itemRegistry.register("vehiclecraftingtable",
        () -> new BlockItem(FlansModBlocks.vehicleCraftingTable.get(), new Item.Properties()));
    public static final Supplier<? extends Item> paintjobTableItem = FlansModRegistries.itemRegistry.register("paintjobtable",
        () -> new BlockItem(FlansModBlocks.paintjobTable.get(), new Item.Properties()));
    public static final Supplier<? extends Item> ammoBenchItem = FlansModRegistries.itemRegistry.register("ammobench",
        () -> new BlockItem(FlansModBlocks.ammoBench.get(), new Item.Properties()));
    public static final Supplier<? extends Item> playerSpawnerItem = FlansModRegistries.itemRegistry.register("teams_player_spawner",
        () -> new BlockItem(FlansModBlocks.playerSpawner.get(), new Item.Properties()));
    public static final Supplier<? extends Item> itemSpawnerItem = FlansModRegistries.itemRegistry.register("teams_item_spawner",
        () -> new BlockItem(FlansModBlocks.itemSpawner.get(), new Item.Properties()));
    public static final Supplier<? extends Item> vehicleSpawnerItem = FlansModRegistries.itemRegistry.register("teams_vehicle_spawner",
        () -> new BlockItem(FlansModBlocks.vehicleSpawner.get(), new Item.Properties()));
    public static final Supplier<? extends Item> capturePointItem = FlansModRegistries.itemRegistry.register("teams_capture_point",
        () -> new BlockItem(FlansModBlocks.capturePoint.get(), new Item.Properties()));
    public static final Supplier<? extends Item> teamBannerItem = FlansModRegistries.itemRegistry.register("teams_banner", () -> new BlockItem(FlansModBlocks.teamBanner.get(), new Item.Properties()));
    public static final Supplier<? extends Item> opStick = FlansModRegistries.itemRegistry.register("op_stick", ItemOpStick::new);
    public static final Supplier<? extends Item> flagpoleItem = FlansModRegistries.itemRegistry.register("flagpole", FlagpoleItem::new);
    public static final Supplier<? extends Item> recruitmentOrders = FlansModRegistries.itemRegistry.register("recruitment_orders", RecruitmentItem::new);
    public static final Supplier<? extends Item> handbook = FlansModRegistries.itemRegistry.register("handbook", HandbookItem::new);
    public static final Map<EnumCartridge, Supplier<? extends Item>> cartridges = registerCartridges();

    private static Map<EnumCartridge, Supplier<? extends Item>> registerCartridges()
    {
        Map<EnumCartridge, Supplier<? extends Item>> items = new EnumMap<>(EnumCartridge.class);
        for (EnumCartridge cartridge : EnumCartridge.values())
            items.put(cartridge, FlansModRegistries.itemRegistry.register(cartridge.getItemId(), () -> new CartridgeItem(cartridge)));
        return Collections.unmodifiableMap(items);
    }

    /** Forces supplier registration without resolving any registry entries. */
    static void initialize()
    {
        // no-op
    }
}
