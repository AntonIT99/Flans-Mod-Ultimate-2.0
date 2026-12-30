package com.flansmodultimate.common.teams.editor;

import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.common.types.*;
import com.google.gson.*;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Shared GUI/command descriptions, using complete effective values for previews and duplication. */
public final class EditorDescriptions
{
    public static final List<EquipmentSlot> ARMOUR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private static final String FIELD_ARMOUR = "armour";

    private EditorDescriptions()
    {}

    public static JsonObject team(Team team)
    {
        JsonObject json = new JsonObject();
        json.addProperty("name", team.getName());
        json.addProperty("colour", String.format("#%06X", team.getTeamColour() & 0xFFFFFF));
        json.addProperty("textColour", team.getTextColour().getName());
        json.addProperty("roundsGenerator", team.isAllowedForRoundsGenerator());
        json.addProperty("victorySoundEnabled", team.isVictorySoundEnabled());
        json.addProperty("victorySound", team.getVictorySound());
        json.addProperty("defeatSound", team.getDefeatSound());
        json.addProperty("victoryFlag", Objects.requireNonNullElseGet(team.getVictoryFlagUrl(), () -> Objects.toString(team.getVictoryFlagTextureLocation(), "")));
        JsonArray classes = new JsonArray();
        team.getClasses().forEach(type -> classes.add(EditorCatalog.key(type)));
        json.add("classes", classes);
        JsonObject armour = new JsonObject();
        ARMOUR.forEach(slot -> armour.add(slot.getName(), piece(team.getArmour(slot), "empty")));
        json.add(FIELD_ARMOUR, armour);
        JsonObject uniforms = new JsonObject();
        team.getUniforms().forEach(set ->
        {
            JsonObject uniform = new JsonObject();
            ARMOUR.forEach(slot -> uniform.add(slot.getName(), piece(team.getArmour(slot, set), "empty")));
            uniforms.add(set, uniform);
        });
        json.add(EditorStacks.UNIFORMS, uniforms);
        return json;
    }

    public static JsonObject playerClass(PlayerClass type)
    {
        JsonObject json = new JsonObject();
        json.addProperty("name", type.getName());
        json.addProperty("unlockLevel", type.getUnlockLevel());
        json.addProperty("requiredPrestigeLevel", type.getRequiredPrestigeLevel());
        json.addProperty("classLimit", type.getClassLimit());
        json.addProperty("classLimitPercent", type.getClassLimitPercent());
        json.addProperty(HorseFields.HORSE, type.getHorse().isPresent());
        ClassHorse horse = type.getHorse().orElse(HorseDefinition.DEFAULT);
        json.addProperty(HorseFields.COLOUR, HorseDefinition.name(horse.colour()));
        json.addProperty(HorseFields.MARKINGS, HorseDefinition.name(horse.markings()));
        json.addProperty(HorseFields.ARMOUR, horse.armour().isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(horse.armour().getItem()).toString());
        json.addProperty(HorseFields.HEALTH, horse.health());
        json.addProperty(HorseFields.SPEED, horse.speed());
        json.addProperty(HorseFields.JUMP, horse.jumpHeight());
        JsonArray skins = new JsonArray();
        type.getSkinOverrideVariants().forEach(skin ->
        {
            if (skin.texture() != null)
                skins.add(skin.texture().toString());
            else if (type.getContentPack() != EditorCatalog.CUSTOM_PACK)
                skins.add(InfoType.loadSkinTexture(skin.name(), type).toString());
        });
        json.add("skins", skins);
        json.add(SpeciesFields.SPECIES, SpeciesFields.write(type.getSpecies()));
        JsonObject armour = new JsonObject();
        ARMOUR.forEach(slot -> armour.add(slot.getName(), piece(type.getArmour(slot), type.usesTeamArmour(slot) ? "inherit" : "empty")));
        json.add(FIELD_ARMOUR, armour);
        JsonObject uniforms = new JsonObject();
        type.getArmourVariants().forEach(variant ->
        {
            JsonObject uniform = new JsonObject();
            uniform.addProperty(EditorStacks.SET, variant.set());
            ARMOUR.forEach(slot -> uniform.add(slot.getName(), piece(type.getArmour(slot, variant.name()), type.usesTeamArmour(slot, variant.name()) ? "inherit" : "empty")));
            uniforms.add(variant.name(), uniform);
        });
        json.add(EditorStacks.UNIFORMS, uniforms);
        JsonObject items = new JsonObject();
        Map<Integer, ItemStack> layout = type.createStartingInventory();
        if (!layout.isEmpty())
            layout.forEach((slot, stack) -> items.add(Integer.toString(slot), EditorStacks.save(stack)));
        else
        {
            int slot = 0;
            for (ItemStack stack : type.createStartingItems())
            {
                if (slot >= 36)
                    break;
                items.add(Integer.toString(slot++), EditorStacks.save(stack));
            }
        }
        json.add("items", items);
        return json;
    }

    private static JsonElement piece(ItemStack stack, String empty)
    {
        return stack.isEmpty() ? new JsonPrimitive(empty) : EditorStacks.save(stack);
    }

    /** Only changed fields become overrides; untouched pack fields keep following the pack. */
    public static JsonObject changes(JsonObject before, JsonObject after)
    {
        JsonObject changes = new JsonObject();
        after.entrySet().forEach(entry ->
        {
            if (entry.getValue().equals(before.get(entry.getKey())))
                return;
            if (FIELD_ARMOUR.equals(entry.getKey()))
            {
                JsonObject previous = before.has(FIELD_ARMOUR) ? before.getAsJsonObject(FIELD_ARMOUR) : new JsonObject();
                changes.add(FIELD_ARMOUR, changes(previous, entry.getValue().getAsJsonObject()));
            }
            else if (EditorStacks.UNIFORMS.equals(entry.getKey()))
            {
                JsonObject previous = before.has(EditorStacks.UNIFORMS) ? before.getAsJsonObject(EditorStacks.UNIFORMS) : new JsonObject();
                JsonObject changed = new JsonObject();
                entry.getValue().getAsJsonObject().entrySet().stream().filter(uniform -> !uniform.getValue().equals(previous.get(uniform.getKey())))
                    .forEach(uniform -> changed.add(uniform.getKey(),
                        changes(previous.has(uniform.getKey()) ? previous.getAsJsonObject(uniform.getKey()) : new JsonObject(), uniform.getValue().getAsJsonObject())));
                changes.add(EditorStacks.UNIFORMS, changed);
            }
            else
                changes.add(entry.getKey(), entry.getValue().deepCopy());
        });
        return changes;
    }

    public static void merge(JsonObject target, JsonObject changes)
    {
        changes.entrySet().forEach(entry ->
        {
            if (FIELD_ARMOUR.equals(entry.getKey()) && target.has(FIELD_ARMOUR))
                merge(target.getAsJsonObject(FIELD_ARMOUR), entry.getValue().getAsJsonObject());
            else if (EditorStacks.UNIFORMS.equals(entry.getKey()) && target.has(EditorStacks.UNIFORMS))
            {
                JsonObject uniforms = target.getAsJsonObject(EditorStacks.UNIFORMS);
                entry.getValue().getAsJsonObject().entrySet().forEach(uniform ->
                {
                    if (uniforms.has(uniform.getKey()))
                        merge(uniforms.getAsJsonObject(uniform.getKey()), uniform.getValue().getAsJsonObject());
                    else
                        uniforms.add(uniform.getKey(), uniform.getValue().deepCopy());
                });
            }
            else
                target.add(entry.getKey(), entry.getValue().deepCopy());
        });
    }
}
