package com.flansmodultimate.common.types;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModItems;
import com.flansmodultimate.api.content.PaintjobVariant;
import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.paintjob.LegacyDyeMapper;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.platform.world.LootTablePlatform;
import com.flansmodultimate.util.ModUtils;
import com.flansmodultimate.util.ResourceUtils;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static com.flansmodultimate.util.TypeReaderUtils.*;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class PaintableType extends InfoType
{
    public static final String RAINBOW_DYE = "rainbow";

    // Paintjobs
    /** The list of all available paintjobs for this gun */
    @Getter
    protected final Map<Integer, Paintjob> paintjobs = new LinkedHashMap<>();
    @Getter
    protected final Map<Integer, Paintjob> nonLegendaryPaintjobs = new LinkedHashMap<>();
    /** The default paintjob for this gun. This is created automatically in the load process from existing info */
    @Getter
    protected Paintjob defaultPaintjob;
    /** Whether to add this paintjob to the paintjob table, gunmode table e.t.c. */
    @Getter
    protected boolean addAnyPaintjobToTables = true;
    /** Assigns IDs to paintjobs */
    private int nextPaintjobId = 0;

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        if (!isPaintable())
            return;
        readTexture(file);

        readValuesInLines("Paintjob", file).ifPresent(lines -> lines.forEach(split ->
        {
            if (split.length < 2)
            {
                // A paintjob needs a name and a texture; a stray line naming only one of them is no paintjob.
                logRecoverable("Paintjob '" + String.join(StringUtils.SPACE, split) + "' names no texture; ignoring the line", file);
                return;
            }
            List<Supplier<ItemStack>> dyeStacks = new ArrayList<>((split.length - 2) / 2);
            boolean isLegendary = false;
            for (int i = 0; i < (split.length - 2) / 2; i++)
            {
                String dyeName = split[i * 2 + 2];
                String dyeStackSize = split[i * 2 + 3];
                if (dyeName.equalsIgnoreCase(RAINBOW_DYE))
                    isLegendary = true;
                dyeStacks.add(dyeNameToItemStack(dyeName, dyeStackSize, "Paintjob", split, file));
            }
            nextPaintjobId++;
            Paintjob paintjob = new Paintjob(this, nextPaintjobId, StringUtils.EMPTY, ResourceUtils.sanitize(split[0]), ResourceUtils.sanitize(split[1]), dyeStacks);
            paintjobs.put(nextPaintjobId, paintjob);
            if (!isLegendary)
                nonLegendaryPaintjobs.put(nextPaintjobId, paintjob);
        }));

        readValuesInLines("AdvPaintJob", file, 3).ifPresent(lines -> lines.forEach(split ->
        {
            List<Supplier<ItemStack>> dyeStacks = new ArrayList<>((split.length - 3) / 2);
            boolean isLegendary = false;
            for (int i = 0; i < (split.length - 3) / 2; i++)
            {
                String dyeName = split[i * 2 + 3];
                String dyeStackSize = split[i * 2 + 4];
                if (dyeName.equalsIgnoreCase(RAINBOW_DYE))
                    isLegendary = true;
                dyeStacks.add(dyeNameToItemStack(dyeName, dyeStackSize, "AdvPaintJob", split, file));
            }
            nextPaintjobId++;
            Paintjob paintjob = new Paintjob(this, nextPaintjobId, split[0], ResourceUtils.sanitize(split[1]), ResourceUtils.sanitize(split[2]), dyeStacks);
            paintjobs.put(nextPaintjobId, paintjob);
            if (!isLegendary)
                nonLegendaryPaintjobs.put(nextPaintjobId, paintjob);
        }));

        readValues("AddPaintableToTables", file, 2).ifPresent(values ->
        {
            if (values.length > 1)
            {
                String paintjobName = values[0];

                for (Paintjob paintjob : paintjobs.values())
                {
                    if (paintjob.getTextureName().equals(paintjobName))
                        paintjob.setAddToTables(Boolean.parseBoolean(values[1]));
                }
            }
            else
            {
                addAnyPaintjobToTables = Boolean.parseBoolean(values[0]);
            }
        });

        defaultPaintjob = new Paintjob(this, 0, readValues("PaintjobName", StringUtils.EMPTY, file), icon, textureName, Collections.emptyList());
        paintjobs.put(0, defaultPaintjob);
        nonLegendaryPaintjobs.put(0, defaultPaintjob);

        // Add all custom paintjobs to dungeon loot. Equal chance for each.
        InfoType.setTotalDungeonChance(InfoType.getTotalDungeonChance() + dungeonChance * (nonLegendaryPaintjobs.size() - 1));
    }

    /** Whether this type takes paintjobs. One that does not has none at all, not even a default one. */
    public boolean isPaintable()
    {
        return true;
    }

    /** Whether an item notes that it wears this paintjob. An item without a note wears the default one. */
    @SuppressWarnings("java:S1172") // Overriding types tell the paintjobs apart.
    protected boolean isNotedOnItem(Paintjob paintjob)
    {
        return true;
    }

    /** Reads what the texture path of a paintjob depends on, for types with keys of their own for that. Runs before any paintjob is made. */
    @SuppressWarnings("java:S1172") // Overriding types read from the file.
    protected void readTexture(TypeFile file)
    {
        // The keys every type shares are read already.
    }

    private static Supplier<ItemStack> dyeNameToItemStack(String dyeName, String stackSize, String key, String[] values, TypeFile file)
    {
        try
        {
            if (dyeName.equalsIgnoreCase(RAINBOW_DYE))
                return () -> new ItemStack(FlansModItems.rainbowPaintcan.get(), Integer.parseInt(stackSize));
            else
                return () -> LegacyDyeMapper.toDyeStack(dyeName, Integer.parseInt(stackSize));
        }
        catch (Exception e)
        {
            logError(String.format("%s in '%s %s'", e.getMessage(), key, String.join(StringUtils.SPACE, values)), file);
        }
        return () -> ItemStack.EMPTY;
    }

    public Paintjob getPaintjob(int id)
    {
        return paintjobs.getOrDefault(id, defaultPaintjob);
    }

    /** @return the paintjob with that display name, else the one with that texture, or null */
    @Nullable
    public Paintjob findPaintjob(String name)
    {
        String wanted = ResourceUtils.sanitize(name);
        return paintjobs.values().stream().filter(paintjob -> StringUtils.isNotBlank(paintjob.getDisplayName()) && ResourceUtils.sanitize(paintjob.getDisplayName()).equals(wanted)).findFirst()
            .or(() -> paintjobs.values().stream().filter(paintjob -> ResourceUtils.sanitize(paintjob.getTextureName()).equals(wanted)).findFirst()).orElse(null);
    }

    @Override
    public List<PaintjobVariant> getPaintjobVariants()
    {
        return paintjobs.values().stream().sorted(Comparator.comparingInt(Paintjob::getId))
            .map(job -> new PaintjobVariant(job.getId(), job.getName(), job.getTexture())).toList();
    }

    public void applyPaintjobToStack(ItemStack stack, Paintjob paintjob)
    {
        ItemStackData.update(stack, tag ->
        {
            if (isNotedOnItem(paintjob))
                tag.putInt(IPaintableItem.NBT_PAINTJOB_ID, paintjob.getId());
            else
                tag.remove(IPaintableItem.NBT_PAINTJOB_ID);
        });
    }

    public int getPaintjobId(ItemStack stack)
    {
        return ItemStackData.view(stack).getInt(IPaintableItem.NBT_PAINTJOB_ID);
    }

    public Paintjob getPaintjob(ItemStack stack)
    {
        return getPaintjob(getPaintjobId(stack));
    }

    public List<Paintjob> getApplicablePaintjobs()
    {
        List<Paintjob> applicable = new ArrayList<>();
        if (addAnyPaintjobToTables)
        {
            for (Paintjob pj : paintjobs.values())
                if (pj.isAddToTables())
                    applicable.add(pj);
        }
        applicable.sort(Comparator.comparingInt(Paintjob::getId));
        return applicable;
    }

    @Override
    public void addLoot(LootTable table)
    {
        if (!isPaintable())
        {
            super.addLoot(table);
            return;
        }
        if (dungeonChance <= 0 || !type.isHasItem() || nonLegendaryPaintjobs.isEmpty())
            return;

        ModUtils.getItem(this).ifPresent(item ->
        {
            int weight = Math.max(1, (FlansMod.DUNGEON_LOOT_CHANCE * dungeonChance) / nonLegendaryPaintjobs.size());
            for (Paintjob paintjob : nonLegendaryPaintjobs.values())
                addLootEntry(table, createPaintjobLootEntry(item, weight, paintjob));
        });
    }

    private LootPoolEntryContainer createPaintjobLootEntry(Item item, int weight, Paintjob paintjob)
    {
        if (!isNotedOnItem(paintjob))
            return createDungeonLootEntry(item, weight);
        CompoundTag tag = new CompoundTag();
        tag.putInt(IPaintableItem.NBT_PAINTJOB_ID, paintjob.getId());
        return LootItem.lootTableItem(item).setWeight(weight).setQuality(1).apply(LootTablePlatform.setCustomData(tag)).build();
    }
}
