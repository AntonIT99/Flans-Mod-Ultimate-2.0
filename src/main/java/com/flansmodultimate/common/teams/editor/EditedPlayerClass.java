package com.flansmodultimate.common.teams.editor;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.api.teams.ClassAbility;
import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.api.teams.SkinOverrideVariant;
import com.flansmodultimate.common.item.IFlanItem;
import com.flansmodultimate.common.species.ClassSpecies;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmourOption;
import com.flansmodultimate.common.types.ClassAttachment;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.HorseDefinition;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PaintedType;
import com.flansmodultimate.common.types.PlayerClass;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.function.Predicate;

/** Detached effective class, leaving the content-pack original intact. */
public final class EditedPlayerClass extends PlayerClass
{
    @Nullable
    private final PlayerClass original;
    private final JsonObject patch;
    @Nullable
    private final ClassSpecies editedSpecies;

    public EditedPlayerClass(String id, @Nullable PlayerClass original, JsonObject patch)
    {
        this.original = original;
        this.patch = patch.deepCopy();
        editedSpecies = patch.has(SpeciesFields.SPECIES) ? SpeciesFields.read(patch.getAsJsonArray(SpeciesFields.SPECIES), id) : null;
        uniqueShortName = id;
        originalShortName = original == null ? id : original.getOriginalShortName();
        contentPack = original == null ? EditorCatalog.CUSTOM_PACK : original.getContentPack();
        fileName = original == null ? id : original.getFileName();
        type = EnumType.PLAYER_CLASS;
        name = original == null ? id : original.getName();
        if (patch.has("name"))
            name = patch.get("name").getAsString();
    }

    @Override
    public String getNameTranslationKey()
    {
        return original == null || !name.equals(original.getName()) ? "" : original.getNameTranslationKey();
    }

    @Override
    public int getUnlockLevel()
    {
        return number("unlockLevel", original == null ? 0 : original.getUnlockLevel()).intValue();
    }

    @Override
    public int getRequiredPrestigeLevel()
    {
        return number("requiredPrestigeLevel", original == null ? 0 : original.getRequiredPrestigeLevel()).intValue();
    }

    @Override
    public int getClassLimit()
    {
        return number("classLimit", original == null ? -1 : original.getClassLimit()).intValue();
    }

    @Override
    public float getClassLimitPercent()
    {
        return number("classLimitPercent", original == null ? -1F : original.getClassLimitPercent()).floatValue();
    }

    @Override
    public Optional<ClassHorse> getHorse()
    {
        ClassHorse base = original == null ? null : original.getHorse().orElse(null);
        if (!(patch.has(HorseFields.HORSE) ? patch.get(HorseFields.HORSE).getAsBoolean() : base != null))
            return Optional.empty();
        if (base == null)
            base = HorseDefinition.DEFAULT;
        return Optional.of(new ClassHorse(patch.has(HorseFields.COLOUR) ? HorseDefinition.colour(patch.get(HorseFields.COLOUR).getAsString()) : base.colour(),
            patch.has(HorseFields.MARKINGS) ? HorseDefinition.markings(patch.get(HorseFields.MARKINGS).getAsString()) : base.markings(),
            patch.has(HorseFields.ARMOUR) ? HorseDefinition.armour(patch.get(HorseFields.ARMOUR).getAsString(), uniqueShortName) : base.armour().copy(),
            number(HorseFields.HEALTH, base.health()).doubleValue(), number(HorseFields.SPEED, base.speed()).doubleValue(), number(HorseFields.JUMP, base.jumpHeight()).doubleValue()));
    }

    @Override
    public Optional<DriveableType> getMountType()
    {
        return original == null ? Optional.empty() : original.getMountType();
    }

    @Override
    public List<ClassAbility> getAbilities()
    {
        return original == null ? List.of() : original.getAbilities();
    }

    @Override
    public ClassSpecies getSpecies()
    {
        if (editedSpecies != null)
            return editedSpecies;
        return original == null ? ClassSpecies.NONE : original.getSpecies();
    }

    private Number number(String field, Number fallback)
    {
        return patch.has(field) ? patch.get(field).getAsNumber() : fallback;
    }

    @Override
    public boolean usesTeamArmour(EquipmentSlot slot)
    {
        return usesTeamArmour(slot, getDefaultUniform());
    }

    @Override
    public boolean usesTeamArmour(EquipmentSlot slot, String variant)
    {
        ArmourOption chosen = getChosenOption(slot, variant);
        if (chosen != null)
            return !chosen.leavesEmpty();
        JsonElement piece = EditorStacks.piece(patch, slot, ArmourVariant.nameOf(variant));
        if (piece == null)
            return original == null || original.usesTeamArmour(slot, variant);
        return piece.isJsonPrimitive() && "inherit".equals(piece.getAsString());
    }

    @Override
    public ItemStack getArmour(EquipmentSlot slot, String variant)
    {
        ItemStack body = getSpeciesArmour(slot, variant);
        if (!body.isEmpty())
            return body;
        ArmourOption chosen = getChosenOption(slot, variant);
        if (chosen != null)
            return wearAttachments(chosen.createStack(), variant);
        // A piece of the editor wears what it was given there, until its wearer chooses something else.
        return wearChosenAttachments(EditorStacks.armour(patch, slot, ArmourVariant.nameOf(variant), () -> original == null ? ItemStack.EMPTY : original.getArmour(slot, variant)), variant);
    }

    @Override
    @Nullable
    public String getOwnPiece(EquipmentSlot slot, String uniform)
    {
        if (EditorStacks.piece(patch, slot, ArmourVariant.nameOf(uniform)) == null)
            return original == null ? null : original.getOwnPiece(slot, uniform);
        ItemStack piece = EditorStacks.armour(patch, slot, ArmourVariant.nameOf(uniform), () -> ItemStack.EMPTY);
        PaintedType painted = PaintedType.of(piece);
        return painted == null ? null : painted.reference();
    }

    /** The editor changes the pieces of a uniform, not what can be worn instead of them. */
    @Override
    public List<ArmourOption> getArmourOptions()
    {
        return original == null ? List.of() : original.getArmourOptions();
    }

    @Override
    public List<ClassAttachment> getArmourAttachments()
    {
        return original == null ? List.of() : original.getArmourAttachments();
    }

    @Override
    public boolean isAttachmentOffered(ArmorAttachmentType attachment)
    {
        return original == null ? super.isAttachmentOffered(attachment) : original.isAttachmentOffered(attachment);
    }

    @Override
    public List<ArmourVariant> getArmourVariants()
    {
        return EditorStacks.variants(patch, original == null ? List.of() : original.getArmourVariants());
    }

    @Override
    public boolean isUniformAllowed(String variant, Predicate<InfoType> allowed)
    {
        for (EquipmentSlot slot : EditorDescriptions.ARMOUR)
            if (getArmour(slot, variant).getItem() instanceof IFlanItem<?> piece && !allowed.test(piece.getConfigType()))
                return false;
        return true;
    }

    @Override
    public Map<Integer, ItemStack> createStartingInventory()
    {
        JsonObject items = patch.getAsJsonObject("items");
        if (items == null)
            return Map.of();
        Map<Integer, ItemStack> result = new TreeMap<>();
        items.entrySet().forEach(entry -> result.put(Integer.parseInt(entry.getKey()), EditorStacks.load(entry.getValue().getAsJsonObject())));
        return Collections.unmodifiableMap(result);
    }

    @Override
    public List<ItemStack> createStartingItems()
    {
        if (!patch.has("items"))
            return original == null ? List.of() : original.createStartingItems();
        return createStartingInventory().values().stream().filter(stack -> !stack.isEmpty()).toList();
    }

    @Override
    public List<PaintedType> getStartingTypes()
    {
        if (!patch.has("items"))
            return original == null ? List.of() : original.getStartingTypes();
        return createStartingItems().stream().map(PaintedType::of).filter(Objects::nonNull).toList();
    }

    @Override
    public List<ItemStack> createStartingItemPreviews()
    {
        return createStartingItems();
    }

    @Override
    public List<SkinOverrideVariant> getSkinOverrideVariants()
    {
        if (!patch.has("skins"))
            return original == null ? List.of() : original.getSkinOverrideVariants();
        List<SkinOverrideVariant> skins = new ArrayList<>();
        for (JsonElement entry : patch.getAsJsonArray("skins"))
        {
            ResourceLocation texture = ResourceLocation.tryParse(entry.getAsString());
            skins.add(new SkinOverrideVariant(entry.getAsString(), texture));
        }
        return List.copyOf(skins);
    }

    @Override
    public String getSkinOverride()
    {
        List<SkinOverrideVariant> skins = getSkinOverrideVariants();
        return skins.isEmpty() ? "" : skins.get(0).name();
    }

    @Override
    @Nullable
    public ResourceLocation getSkinOverrideTexture()
    {
        List<SkinOverrideVariant> skins = getSkinOverrideVariants();
        return skins.isEmpty() ? null : skins.get(0).texture();
    }
}
