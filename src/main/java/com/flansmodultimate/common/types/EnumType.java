package com.flansmodultimate.common.types;

import com.flansmodultimate.common.block.ArmorBoxBlock;
import com.flansmodultimate.common.block.GunBoxBlock;
import com.flansmodultimate.common.block.IFlanBlock;
import com.flansmodultimate.common.block.ItemHolderBlock;
import com.flansmodultimate.common.block.PropBlock;
import com.flansmodultimate.common.item.AAGunItem;
import com.flansmodultimate.common.item.AbilityBookItem;
import com.flansmodultimate.common.item.AbilityItem;
import com.flansmodultimate.common.item.ArmorAttachmentItem;
import com.flansmodultimate.common.item.ArmorBoxItem;
import com.flansmodultimate.common.item.AttachmentItem;
import com.flansmodultimate.common.item.BotItem;
import com.flansmodultimate.common.item.BulletItem;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.item.GloveItem;
import com.flansmodultimate.common.item.GrenadeItem;
import com.flansmodultimate.common.item.GunBoxItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.IFlanItem;
import com.flansmodultimate.common.item.ItemHolderItem;
import com.flansmodultimate.common.item.MechaAddonItem;
import com.flansmodultimate.common.item.MechaItem;
import com.flansmodultimate.common.item.PartItem;
import com.flansmodultimate.common.item.PlaneItem;
import com.flansmodultimate.common.item.PackBlockItem;
import com.flansmodultimate.common.item.RewardBoxItem;
import com.flansmodultimate.common.item.ToolItem;
import com.flansmodultimate.common.item.VehicleAttachmentItem;
import com.flansmodultimate.common.item.VehicleItem;
import com.flansmodultimate.content.ContentPackPaths;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Getter
public enum EnumType
{
    AA_GUN("aagun", "aaguns", ContentPackPaths.FOLDER_TEXTURES_SKINS, AAGunType.class, AAGunItem.class, null, false, 7), ARMOR("armor", "armorFiles",
        ContentPackPaths.FOLDER_TEXTURES_ARMOR, ArmorType.class, CustomArmorItem.class, null, false,
        0), ARMOR_BOX("armor_box", "armorBoxes", ContentPackPaths.FOLDER_TEXTURES_SKINS, ArmorBoxType.class, ArmorBoxItem.class, ArmorBoxBlock.class, false, 10), ATTACHMENT(
            "attachment", "attachments", ContentPackPaths.FOLDER_TEXTURES_SKINS, AttachmentType.class, AttachmentItem.class, null, false,
            3), BULLET("bullet", "bullets", ContentPackPaths.FOLDER_TEXTURES_SKINS, BulletType.class, BulletItem.class, null, false, 1), GLOVE("glove", "gloves",
                ContentPackPaths.FOLDER_TEXTURES_SKINS, GloveType.class, GloveItem.class, null, false, 8), GRENADE("grenade", "grenades", ContentPackPaths.FOLDER_TEXTURES_SKINS,
                    GrenadeType.class, GrenadeItem.class, null, false, 2), GUN("gun", "guns", ContentPackPaths.FOLDER_TEXTURES_SKINS, GunType.class, GunItem.class, null, true,
                        4), GUN_BOX("gun_box", "boxes", ContentPackPaths.FOLDER_TEXTURES_SKINS, GunBoxType.class, GunBoxItem.class, GunBoxBlock.class, false, 11), ITEM_HOLDER(
                            "item_holder", "itemHolders", ContentPackPaths.FOLDER_TEXTURES_SKINS, ItemHolderType.class, ItemHolderItem.class, ItemHolderBlock.class, false,
                            9), PART("part", "parts", ContentPackPaths.FOLDER_TEXTURES_SKINS, PartType.class, PartItem.class, null, false, 5), TOOL("tool", "tools",
                                ContentPackPaths.FOLDER_TEXTURES_SKINS, ToolType.class, ToolItem.class, null, false, 6), MECHA_ITEM("mecha_item", "mechaItems",
                                    ContentPackPaths.FOLDER_TEXTURES_SKINS, MechaItemType.class, MechaAddonItem.class, null, false,
                                    7), VEHICLE("vehicle", "vehicles", ContentPackPaths.FOLDER_TEXTURES_SKINS, VehicleType.class, VehicleItem.class, null, false, 8), PLANE("plane",
                                        "planes", ContentPackPaths.FOLDER_TEXTURES_SKINS, PlaneType.class, PlaneItem.class, null, false,
                                        9), MECHA("mecha", "mechas", ContentPackPaths.FOLDER_TEXTURES_SKINS, MechaType.class, MechaItem.class, null, false, 10), PLAYER_CLASS(
                                            "player_class", "classes", ContentPackPaths.FOLDER_TEXTURES_SKINS, PlayerClass.class, null, null, false,
                                            12), TEAM("team", "teams", ContentPackPaths.FOLDER_TEXTURES_SKINS, Team.class, null, null, false, 13), REWARD_BOX("reward_box",
                                                "rewardBoxes", ContentPackPaths.FOLDER_TEXTURES_SKINS, RewardBox.class, RewardBoxItem.class, null, false,
                                                14), LOADOUT_POOL("loadout_pool", "loadouts", ContentPackPaths.FOLDER_TEXTURES_SKINS, LoadoutPool.class, null, null, false, 15),
    BOT("bot", "bots", ContentPackPaths.FOLDER_TEXTURES_SKINS, BotType.class, BotItem.class, null, false, 16),
    ABILITY("ability", "abilities", ContentPackPaths.FOLDER_TEXTURES_SKINS, AbilityType.class, AbilityItem.class, null, false, 8),
    ABILITY_BOOK("ability_book", "abilityBooks", ContentPackPaths.FOLDER_TEXTURES_SKINS, AbilityBookType.class, AbilityBookItem.class, null, false, 8),
    BLOCK("block", "blocks", ContentPackPaths.FOLDER_TEXTURES_SKINS, PackBlockType.class, PackBlockItem.class, PropBlock.class, false, 9),
    ARMOR_ATTACHMENT("armor_attachment", "armorAttachments", ContentPackPaths.FOLDER_TEXTURES_SKINS, ArmorAttachmentType.class, ArmorAttachmentItem.class, null, false, 3),
    VEHICLE_ATTACHMENT("vehicle_attachment", "vehicleAttachments", ContentPackPaths.FOLDER_TEXTURES_SKINS, VehicleAttachmentType.class, VehicleAttachmentItem.class, null, false, 7),
    SPECIES("species", "species", ContentPackPaths.FOLDER_TEXTURES_SKINS, SpeciesType.class, null, null, false, 11);

    private final String identifier;
    private final String configFolderName;
    private final String textureFolderName;
    private final Class<? extends InfoType> typeClass;
    private final Class<? extends IFlanItem<?>> itemClass;
    private final Class<? extends IFlanBlock<?>> blockClass;
    private final boolean hasItem;
    private final boolean hasBlock;
    private final boolean handHeldItem;
    private final int loadOrder;

    EnumType(String name, String configFolder, String textureFolder, Class<? extends InfoType> type, @Nullable Class<? extends IFlanItem<?>> item,
        @Nullable Class<? extends IFlanBlock<?>> block, boolean handHeld, int order)
    {
        identifier = name;
        configFolderName = configFolder;
        textureFolderName = textureFolder;
        typeClass = type;
        itemClass = item;
        hasItem = (itemClass != null);
        blockClass = block;
        hasBlock = (blockClass != null);
        handHeldItem = handHeld;
        loadOrder = order;
    }

    @Unmodifiable
    public static List<String> getFoldersList()
    {
        return Arrays.stream(EnumType.values()).map(EnumType::getConfigFolderName).toList();
    }

    public static Optional<EnumType> getType(String folderName)
    {
        if (StringUtils.isBlank(folderName))
            return Optional.empty();
        String requested = normalize(folderName);
        String singular = requested.endsWith("s") ? requested.substring(0, requested.length() - 1) : requested;
        return Arrays.stream(EnumType.values()).filter(type ->
        {
            String folder = normalize(type.getConfigFolderName());
            String identifier = normalize(type.getIdentifier());
            String enumName = normalize(type.name());
            return requested.equals(folder) || requested.equals(identifier) || requested.equals(enumName) || singular.equals(identifier) || singular.equals(enumName)
                || (requested.equals("armour") && type == ARMOR) || (requested.equals("armourbox") && type == ARMOR_BOX) || (singular.equals("armourattachment") && type == ARMOR_ATTACHMENT) || (requested.equals("aa") && type == AA_GUN)
                || (requested.equals("box") && type == GUN_BOX);
        }).findFirst();
    }

    private static String normalize(String value)
    {
        return value.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "").replace(" ", "");
    }

    @Override
    public String toString()
    {
        return identifier;
    }
}
