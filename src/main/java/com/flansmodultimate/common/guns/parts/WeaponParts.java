package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.item.ReplacedGunItem;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.common.types.BladeEffects;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PaintedType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ResourceUtils;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static com.flansmodultimate.util.TypeReaderUtils.readFloatValues;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * The parts a weapon is put together from, and those a stack of it has. Unlike other attachments they belong to a slot that only takes parts made for it.
 * A stack without data of its own has the parts of the first preset; a stack with data has exactly what the data tells.
 */
public final class WeaponParts
{
    /** Holds each part as a whole item under the name of its slot. */
    public static final String NBT_PARTS = "parts";
    /** Tells an item model which preset to show, by its number in the definition */
    public static final ResourceLocation PRESET_PROPERTY = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "preset");

    /** Combinations kept per weapon. They are cheap to work out again, so a full cache is simply emptied. */
    private static final int MAX_CACHED = 256;

    private final GunType weapon;
    @Getter
    private final List<PartSlot> slots;
    @Getter
    private final List<WeaponPreset> presets;
    /** Whether the parts at the upper end are there a second time, upside down at the lower end */
    @Getter
    private final boolean doubleBladed;
    @Getter
    private final float bladeLengthFactor;
    /** Where the axis of the parts stands in the model of the weapon, in model units */
    @Getter
    private final float axisX;
    @Getter
    private final float axisZ;
    /** Gives the ends of the middle part as long as there is none */
    @Getter
    private final PartShape ownShape;
    /** Ends the names of the images an icon with freely chosen parts is made of, see {@link IconLayer}. Empty for a weapon that only has ready-made icons. */
    @Getter
    private final String iconLayers;
    private final BladeEffects weaponEffects;
    private final WeaponAssembly plain;
    private final Map<CompoundTag, WeaponAssembly> assemblies = new ConcurrentHashMap<>();
    private final Map<WeaponPreset, List<FittedPart>> presetParts = new ConcurrentHashMap<>();
    private final Map<WeaponPreset, WeaponAssembly> presetAssemblies = new ConcurrentHashMap<>();

    /** Parts of a weapon whose definition is not read yet. */
    public WeaponParts(GunType weapon)
    {
        this(weapon, new TypeFile("", null, null, List.of()), BladeEffects.NONE);
    }

    public WeaponParts(GunType weapon, TypeFile file, BladeEffects weaponEffects)
    {
        this.weapon = weapon;
        this.weaponEffects = weaponEffects;
        slots = PartSlot.readAll(file);
        presets = slots.isEmpty() ? List.of() : WeaponPreset.readAll(file);
        doubleBladed = readValue("DoubleBladed", false, file);
        float factor = readValue("BladeLengthFactor", 1F, file);
        bladeLengthFactor = Float.isFinite(factor) && factor >= 0F ? factor : 1F;
        float[] axis = readFloatValues("PartAxis", file, 1).orElse(new float[0]);
        axisX = axis.length > 0 ? axis[0] : 0F;
        axisZ = axis.length > 1 ? axis[1] : 0F;
        ownShape = PartShape.read(file);
        iconLayers = ResourceUtils.sanitize(readValue("IconLayers", "", file));
        plain = WeaponAssembly.plain(weaponEffects);
    }

    /** Whether the weapon is put together from parts at all. */
    public boolean isModular()
    {
        return !slots.isEmpty();
    }

    /** @return the slot the part goes to, or null for a part that does not fit this weapon and for any other attachment */
    @Nullable
    public PartSlot findSlot(AttachmentType part)
    {
        return part.isPart() ? slots.stream().filter(slot -> slot.name().equals(part.getPartSlot())).findFirst().orElse(null) : null;
    }

    @Nullable
    public WeaponPreset findPreset(@Nullable String name)
    {
        if (name == null || presets.isEmpty())
            return null;
        String wanted = ResourceUtils.sanitize(name);
        return presets.stream().filter(preset -> preset.name().equals(wanted)).findFirst().orElse(null);
    }

    /** Whether the preset is the one a stack without data has. */
    public boolean isDefault(WeaponPreset preset)
    {
        return !presets.isEmpty() && presets.get(0).equals(preset);
    }

    /** Whether the stack tells its parts itself instead of having the default ones. */
    public static boolean hasOwn(ItemStack stack)
    {
        return ItemStackData.view(stack).contains(NBT_PARTS, Tag.TAG_COMPOUND);
    }

    /** What the stack is put together from. Cheap enough to be asked several times a tick. */
    public WeaponAssembly of(ItemStack stack)
    {
        if (!isModular())
            return plain;
        CompoundTag data = ItemStackData.view(stack);
        if (!data.contains(NBT_PARTS, Tag.TAG_COMPOUND))
        {
            WeaponPreset preset = stack.getItem() instanceof ReplacedGunItem replaced ? findPreset(replaced.getPresetName()) : null;
            if (preset == null && !presets.isEmpty())
                preset = presets.get(0);
            return preset == null ? assemble(List.of()) : presetAssemblies.computeIfAbsent(preset, key -> assemble(getParts(key)));
        }
        CompoundTag saved = data.getCompound(NBT_PARTS);
        WeaponAssembly known = assemblies.get(saved);
        if (known != null)
            return known;
        if (assemblies.size() >= MAX_CACHED)
            assemblies.clear();
        // The data of a stack may change, so the key is a copy.
        CompoundTag key = saved.copy();
        WeaponAssembly assembly = assemble(read(key));
        assemblies.put(key, assembly);
        return assembly;
    }

    /** The name of the icon for a stack without any part. */
    public String getCoreIcon()
    {
        return ResourceUtils.sanitize(weapon.getOriginalShortName()) + "core";
    }

    /**
     * The number of the preset whose icon shows the stack best: the one it has, else the first with the same needed parts such as the crystal, else the
     * default. A stack without any part has the number after the last preset.
     */
    public int getIconPreset(ItemStack stack)
    {
        WeaponAssembly assembly = of(stack);
        if (assembly.parts().isEmpty())
            return presets.size();
        if (assembly.preset() != null)
            return presets.indexOf(assembly.preset());
        List<PartSlot> needed = slots.stream().filter(PartSlot::required).toList();
        for (int i = 0; i < presets.size(); i++)
        {
            WeaponAssembly preset = presetAssemblies.computeIfAbsent(presets.get(i), key -> assemble(getParts(key)));
            if (needed.stream().allMatch(slot -> getType(assembly, slot) == getType(preset, slot)))
                return i;
        }
        return 0;
    }

    @Nullable
    private static AttachmentType getType(WeaponAssembly assembly, PartSlot slot)
    {
        FittedPart part = assembly.getPart(slot);
        return part == null ? null : part.type();
    }

    /** @return the parts of the weapon in the stack, or null for anything that is not put together from parts */
    @Nullable
    public static WeaponParts ofWeapon(ItemStack stack)
    {
        // Old items turn into the weapon that took their place as soon as a player carries them.
        return stack.getItem() instanceof GunItem gun && !(gun instanceof ReplacedGunItem) && gun.getConfigType().getWeaponParts().isModular() ? gun.getConfigType().getWeaponParts() : null;
    }

    /** @return the kind of part the stack is, or null for anything that is no part of a weapon */
    @Nullable
    public static AttachmentType getPartType(ItemStack stack)
    {
        return stack.getItem() instanceof IPaintableItem<?> item && item.getPaintableType() instanceof AttachmentType type && type.isPart() ? type : null;
    }

    private WeaponAssembly assemble(List<FittedPart> parts)
    {
        WeaponPreset same = presets.stream().filter(preset -> WeaponAssembly.looksLike(getParts(preset), parts)).findFirst().orElse(null);
        return WeaponAssembly.of(this, parts, weaponEffects, same);
    }

    private List<FittedPart> read(CompoundTag saved)
    {
        List<FittedPart> parts = new ArrayList<>();
        for (PartSlot slot : slots)
        {
            CompoundTag savedPart = saved.getCompound(slot.name());
            ResourceLocation id = ResourceLocation.tryParse(savedPart.getString("id"));
            if (id == null || !(InfoType.getInfoType(id.getPath()) instanceof AttachmentType type) || !slot.equals(findSlot(type)))
                continue;
            Paintjob paintjob = type.getPaintjob(ItemStackData.viewSaved(savedPart).getInt(IPaintableItem.NBT_PAINTJOB_ID));
            parts.add(new FittedPart(slot, type, paintjob, ItemStackData.parseBuiltIn(savedPart)));
        }
        return parts;
    }

    /** The parts of a preset, in the order of the slots. Only to be asked once every definition is loaded. */
    public List<FittedPart> getParts(WeaponPreset preset)
    {
        return presetParts.computeIfAbsent(preset, this::resolve);
    }

    private List<FittedPart> resolve(WeaponPreset preset)
    {
        List<FittedPart> parts = new ArrayList<>();
        for (String reference : preset.partReferences())
        {
            PaintedType painted = PaintedType.resolve(reference, weapon.getContentPack());
            PartSlot slot = painted != null && painted.type() instanceof AttachmentType type ? findSlot(type) : null;
            ItemStack stack = slot == null ? ItemStack.EMPTY : painted.createStack();
            if (stack.isEmpty() || parts.stream().anyMatch(part -> part.slot().equals(slot)))
                FlansLog.log.warn("Part '{}' of the preset '{}' of {} does not exist, does not fit or has no free slot", reference, preset.name(), weapon);
            else
                parts.add(new FittedPart(slot, (AttachmentType) painted.type(), painted.paintjob(), stack));
        }
        parts.sort(Comparator.comparingInt(part -> slots.indexOf(part.slot())));
        return List.copyOf(parts);
    }

    /** Gives the stack the parts of a preset. */
    public void applyPreset(ItemStack stack, WeaponPreset preset)
    {
        if (isDefault(preset) && !(stack.getItem() instanceof ReplacedGunItem))
            ItemStackData.update(stack, tag -> tag.remove(NBT_PARTS));
        else
            write(stack, getParts(preset));
    }

    /**
     * Puts a copy of the part into its slot, in place of what is there.
     *
     * @return whether the part fits this weapon
     */
    public boolean fit(ItemStack stack, ItemStack part)
    {
        AttachmentType type = getPartType(part);
        return type != null && fit(stack, type, part);
    }

    boolean fit(ItemStack stack, AttachmentType type, ItemStack part)
    {
        PartSlot slot = findSlot(type);
        if (slot == null)
            return false;
        List<FittedPart> parts = new ArrayList<>(of(stack).parts());
        parts.removeIf(other -> other.slot().equals(slot));
        parts.add(new FittedPart(slot, type, type.getPaintjob(part), part.copyWithCount(1)));
        write(stack, parts);
        return true;
    }

    /** Takes the part out of the slot, which stays empty. */
    public ItemStack remove(ItemStack stack, PartSlot slot)
    {
        FittedPart removed = of(stack).getPart(slot);
        if (removed == null)
            return ItemStack.EMPTY;
        write(stack, of(stack).parts().stream().filter(part -> part != removed).toList());
        return removed.stack().copy();
    }

    static void write(ItemStack stack, List<FittedPart> parts)
    {
        CompoundTag saved = new CompoundTag();
        for (FittedPart part : parts)
            saved.put(part.slot().name(), ItemStackData.saveBuiltIn(part.stack()));
        ItemStackData.update(stack, tag -> tag.put(NBT_PARTS, saved));
    }

    /** The name of the stack: that of the preset it matches, else the one a part such as its crystal gives, else that of the weapon. */
    public Component getName(ItemStack stack, Component weaponName)
    {
        if (!isModular())
            return weaponName;
        WeaponAssembly assembly = of(stack);
        if (assembly.preset() != null)
            return assembly.preset().getDisplayName(weaponName);
        for (FittedPart part : assembly.parts())
        {
            AttachmentType type = part.type();
            if (!type.getWeaponName().isEmpty())
                return Component.translatableWithFallback("item.flansmod." + type.getShortName() + ".weapon", type.getWeaponName(), weaponName);
        }
        return assembly.parts().isEmpty() ? Component.translatable("item.flansmodultimate.weapon_core", weaponName) : weaponName;
    }
}
