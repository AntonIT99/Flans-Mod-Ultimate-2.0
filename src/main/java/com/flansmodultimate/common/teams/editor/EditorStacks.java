package com.flansmodultimate.common.teams.editor;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.platform.item.ItemStackData;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Human-readable item IDs/counts with lossless SNBT for custom item data. */
@SuppressWarnings("deprecation") // Use the same static registry IDs as the version-specific ItemStackData serialization boundary.
public final class EditorStacks
{
    static final String UNIFORMS = "uniforms";
    static final String SET = "set";

    private EditorStacks()
    {}

    public static ItemStack armour(JsonObject patch, EquipmentSlot slot, Supplier<ItemStack> fallback)
    {
        return armour(patch, slot, "", fallback);
    }

    /** The piece a patch sets for a slot in one uniform, else the one it sets for every uniform, else the fallback. */
    public static ItemStack armour(JsonObject patch, EquipmentSlot slot, String uniform, Supplier<ItemStack> fallback)
    {
        JsonElement piece = piece(patch, slot, uniform);
        if (piece == null)
            return fallback.get();
        return piece.isJsonObject() ? load(piece.getAsJsonObject()) : ItemStack.EMPTY;
    }

    @Nullable
    static JsonElement piece(JsonObject patch, EquipmentSlot slot, String uniform)
    {
        JsonObject dressed = uniform.isBlank() ? null : uniform(patch, uniform);
        if (dressed != null && dressed.has(slot.getName()))
            return dressed.get(slot.getName());
        JsonObject armour = patch.getAsJsonObject("armour");
        return armour == null ? null : armour.get(slot.getName());
    }

    /** What a patch says about one uniform, or null when it leaves it alone. */
    @Nullable
    private static JsonObject uniform(JsonObject patch, String uniform)
    {
        if (!patch.has(UNIFORMS))
            return null;
        return patch.getAsJsonObject(UNIFORMS).entrySet().stream().filter(entry -> entry.getKey().equalsIgnoreCase(uniform)).findFirst().map(entry -> entry.getValue().getAsJsonObject())
            .orElse(null);
    }

    /** The variants of a definition, followed by those only its patch names. */
    static List<ArmourVariant> variants(JsonObject patch, List<ArmourVariant> original)
    {
        if (!patch.has(UNIFORMS))
            return original;
        List<ArmourVariant> variants = new ArrayList<>(original);
        patch.getAsJsonObject(UNIFORMS).entrySet().stream().filter(entry -> original.stream().noneMatch(variant -> variant.name().equalsIgnoreCase(entry.getKey()))).forEach(entry ->
        {
            JsonObject uniform = entry.getValue().getAsJsonObject();
            variants.add(new ArmourVariant(entry.getKey(), uniform.has(SET) ? uniform.get(SET).getAsString() : entry.getKey()));
        });
        return List.copyOf(variants);
    }

    public static JsonObject save(ItemStack stack)
    {
        JsonObject json = new JsonObject();
        json.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        json.addProperty("count", stack.getCount());
        if (ItemStackData.has(stack))
            json.addProperty("nbt", ItemStackData.copy(stack).toString());
        var extra = ItemStackData.saveBuiltIn(stack);
        extra.remove("id");
        extra.remove("Count");
        extra.remove("tag");
        if (!extra.isEmpty())
            json.addProperty("extra", extra.toString());
        return json;
    }

    public static ItemStack load(JsonObject json)
    {
        ResourceLocation id = ResourceLocation.tryParse(json.get("item").getAsString());
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id) || BuiltInRegistries.ITEM.get(id) == Items.AIR)
            return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id), json.has("count") ? json.get("count").getAsInt() : 1);
        if (json.has("nbt"))
        {
            try
            {
                ItemStackData.set(stack, TagParser.parseTag(json.get("nbt").getAsString()));
            }
            catch (CommandSyntaxException exception)
            {
                throw new IllegalArgumentException("Invalid item nbt: " + exception.getMessage(), exception);
            }
        }
        if (json.has("extra"))
        {
            try
            {
                var encoded = TagParser.parseTag(json.get("extra").getAsString());
                encoded.merge(ItemStackData.saveBuiltIn(stack));
                return ItemStackData.parseBuiltIn(encoded);
            }
            catch (CommandSyntaxException exception)
            {
                throw new IllegalArgumentException("Invalid extra item data: " + exception.getMessage(), exception);
            }
        }
        return stack;
    }
}
