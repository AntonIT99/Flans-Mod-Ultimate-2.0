package com.flansmodultimate.common.types;

import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.common.recipe.RecipeIngredient;
import com.flansmodultimate.common.recipe.RecipeParser;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.ModUtils;
import com.flansmodultimate.util.ResourceUtils;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.*;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.logRecoverable;

public class ArmorBoxType extends BlockType
{
    @Getter
    protected List<ArmourBoxEntry> pages = new ArrayList<>();
    protected String guiTexturePath;
    /** The first line no page has claimed yet, so that armour pieces are not read as pages of their own. */
    private int nextPageLineIndex;

    @Override
    protected void read(TypeFile file)
    {
        nextPageLineIndex = 0;
        super.read(file);
        guiTexturePath = readFileNameResource("GuiTexture", guiTexturePath, file);
    }

    @Override
    protected boolean readsLinesInOrder()
    {
        return true;
    }

    @Override
    protected void readLine(String[] split, int lineIndex, TypeFile file)
    {
        super.readLine(split, lineIndex, file);

        if (!isAddArmourKey(split) || lineIndex < nextPageLineIndex)
            return;

        try
        {
            if (split.length < 2 || split[1].isBlank())
            {
                // Toolbox-generated boxes end their list with a bare AddArmour line, which names no piece at all.
                logRecoverable("AddArmour names no armour item; ignoring the line", file);
                nextPageLineIndex = lineIndex + 1;
                return;
            }

            if (split.length == 2)
            {
                nextPageLineIndex = readFlatArmourPage(file, lineIndex, contentPack);
                return;
            }

            ArmourBoxEntry entry = createArmourBoxEntry(split, contentPack);
            nextPageLineIndex = readArmourPieces(entry, file, lineIndex, contentPack);
            pages.add(entry);
        }
        catch (Exception ex)
        {
            logError("Adding armor to box failed", file, ex);
            nextPageLineIndex = lineIndex + 1;
        }
    }

    private static boolean isAddArmourKey(String[] split)
    {
        return split.length > 0 && (split[0].equalsIgnoreCase("AddArmour") || split[0].equalsIgnoreCase("AddArmor"));
    }

    /**
     * Reads a page written in the dialect of the Minecraft-SMP Toolbox, where every line repeats the
     * {@code AddArmour} keyword and names one armour piece instead of a page followed by its four pieces.
     * Four consecutive piece lines make up one page, which the first piece names.
     *
     * @return the index of the first line this page did not consume
     */
    protected int readFlatArmourPage(TypeFile file, int lineIndex, @Nullable IContentProvider contentPack)
    {
        List<String> lines = file.getLines();
        ArmourBoxEntry entry = null;
        int armorSlot = 0;
        int index = lineIndex;

        while (armorSlot < 4 && index < lines.size())
        {
            String line = lines.get(index);
            if (line == null || line.isBlank() || line.trim().startsWith("//"))
            {
                index++;
                continue;
            }

            String[] split = line.trim().split("\\s+");
            if (!isAddArmourKey(split) || split.length > 2)
                break;

            index++;
            if (split.length < 2 || split[1].isBlank())
                continue;

            String pieceLine = String.join(" ", Arrays.copyOfRange(split, 1, split.length));
            if (entry == null)
                entry = new ArmourBoxEntry(ResourceUtils.sanitize(split[1]), StringUtils.EMPTY, contentPack);
            parseArmourLine(entry, armorSlot, pieceLine, file, contentPack);
            armorSlot++;
        }

        if (entry != null)
            pages.add(entry);
        return Math.max(index, lineIndex + 1);
    }

    protected static ArmourBoxEntry createArmourBoxEntry(String[] split, @Nullable IContentProvider contentPack)
    {
        String name = String.join(" ", Arrays.copyOfRange(split, 2, split.length));
        return new ArmourBoxEntry(split[1], name, contentPack);
    }

    /** @return the index of the first line after the four armour pieces this page consumed */
    protected int readArmourPieces(ArmourBoxEntry entry, TypeFile file, int lineIndex, IContentProvider contentPack)
    {
        List<String> lines = file.getLines();
        int armorSlot = 0;
        int offset = 1;

        while (armorSlot < 4 && lineIndex + offset < lines.size())
        {

            String line = lines.get(lineIndex + offset);
            offset++;

            if (line == null || line.startsWith("//"))
                continue;

            parseArmourLine(entry, armorSlot, line, file, contentPack);
            armorSlot++;
        }
        return lineIndex + offset;
    }

    protected void parseArmourLine(ArmourBoxEntry entry, int armorSlot, String line, TypeFile file, IContentProvider contentPack)
    {
        String[] lineSplit = line.split("\\s+");
        String armorShortName = PaintedType.sanitize(lineSplit[0]);
        entry.setArmor(armorSlot, armorShortName, file, line);
        entry.requiredStackRefs.get(armorSlot).addAll(RecipeParser.parseItemThenAmountReferences(lineSplit, 1, contentPack, file, "armour recipe " + line));
    }

    public void resolveDeferredReferences()
    {
        pages.forEach(ArmourBoxEntry::resolveDeferredReferences);
    }

    public void validateRecipeIngredients()
    {
        pages.forEach(ArmourBoxEntry::validateRecipeIngredients);
    }

    public ResourceLocation getGuiTexture()
    {
        return loadGuiTextureLocation(guiTexturePath, FlansModTextures.TEXTURE_GUI_ARMORBOX);
    }

    /** Each instance of this class refers to one page full of recipes, that is, one full set of armour */
    public static class ArmourBoxEntry
    {
        @Getter
        final String shortName;
        final String name;
        final String[] armors = new String[4];
        final ArmorType[] resolvedArmors = new ArmorType[4];
        final boolean[] armorResolved = new boolean[4];
        final boolean[] missingArmorLogged = new boolean[4];
        final boolean[] outputStacksValidated = new boolean[4];
        final boolean[] requiredStacksResolved = new boolean[4];
        final TypeFile[] armorSourceFiles = new TypeFile[4];
        final String[] armorSourceLines = new String[4];
        final List<List<RecipeIngredient>> requiredStackRefs = new ArrayList<>(4);
        @Nullable
        final IContentProvider contentPack;

        public ArmourBoxEntry(String s, String s1, @Nullable IContentProvider contentPack)
        {
            shortName = s;
            name = s1;
            this.contentPack = contentPack;
            for (int i = 0; i < 4; i++)
                requiredStackRefs.add(new ArrayList<>());
        }

        /** The page title; boxes written without one are named after the first armour piece they offer. */
        public String getName()
        {
            if (StringUtils.isNotBlank(name))
                return name;
            ArmorType first = getArmorType(0);
            return first != null ? first.getName() : shortName;
        }

        public void setArmor(int armorSlot, String armorShortName, TypeFile file, String sourceLine)
        {
            if (armorSlot < 0 || armorSlot >= armors.length)
                return;

            armors[armorSlot] = armorShortName;
            armorSourceFiles[armorSlot] = file;
            armorSourceLines[armorSlot] = sourceLine;
            armorResolved[armorSlot] = false;
            resolvedArmors[armorSlot] = null;
            missingArmorLogged[armorSlot] = false;
            outputStacksValidated[armorSlot] = false;
            requiredStacksResolved[armorSlot] = false;
        }

        @Nullable
        public ArmorType getArmorType(int armorSlot)
        {
            if (armorSlot < 0 || armorSlot >= armors.length)
                return null;

            String armorShortName = armors[armorSlot];
            if (armorShortName == null || armorShortName.isBlank())
                return null;

            if (!armorResolved[armorSlot])
            {
                InfoType type = PaintedType.resolveType(armorShortName, contentPack);
                if (type instanceof ArmorType armorType)
                    resolvedArmors[armorSlot] = armorType;
                armorResolved[armorSlot] = true;
            }

            if (resolvedArmors[armorSlot] == null && !missingArmorLogged[armorSlot])
            {
                TypeFile sourceFile = armorSourceFiles[armorSlot];
                String sourceLine = armorSourceLines[armorSlot];
                if (sourceFile != null)
                    logError("Unable to find armor item '" + armorShortName + "' for ArmorBox, skipping entry: " + sourceLine, sourceFile);
                missingArmorLogged[armorSlot] = true;
            }

            return resolvedArmors[armorSlot];
        }

        /** @return a new stack of the piece in the paintjob the box names, or an empty one */
        public ItemStack createStack(int armorSlot)
        {
            PaintedType piece = getArmorType(armorSlot) == null ? null : PaintedType.resolve(armors[armorSlot], contentPack);
            return piece == null ? ItemStack.EMPTY : piece.createStack();
        }

        protected void resolveDeferredReferences()
        {
            for (int i = 0; i < armors.length; i++)
                getArmorType(i);
        }

        protected void validateRecipeIngredients()
        {
            for (int i = 0; i < armors.length; i++)
                validateOutputStack(i);
            getRequiredStacks();
        }

        private void validateOutputStack(int armorSlot)
        {
            if (armorSlot < 0 || armorSlot >= outputStacksValidated.length || outputStacksValidated[armorSlot])
                return;

            ArmorType armorType = getArmorType(armorSlot);
            if (armorType != null && ModUtils.getItemStack(armorType).isEmpty())
                logMissingOutputStack(armorSlot, armorType);
            outputStacksValidated[armorSlot] = true;
        }

        public List<List<ItemStack>> getRequiredStacks()
        {
            List<List<ItemStack>> requiredStacks = new ArrayList<>(4);
            for (int armorSlot = 0; armorSlot < requiredStackRefs.size(); armorSlot++)
                requiredStacks.add(resolveRequiredStacks(armorSlot));
            return requiredStacks;
        }

        private List<ItemStack> resolveRequiredStacks(int armorSlot)
        {
            List<ItemStack> stacks = new ArrayList<>();
            if (armorSlot < 0 || armorSlot >= requiredStackRefs.size())
                return stacks;

            for (RecipeIngredient recipeItem : requiredStackRefs.get(armorSlot))
            {
                ItemStack stack = recipeItem.resolve();
                if (!stack.isEmpty())
                {
                    stacks.add(stack);
                    continue;
                }

                if (!requiredStacksResolved[armorSlot])
                    logMissingRequiredStack(armorSlot, recipeItem);
            }
            requiredStacksResolved[armorSlot] = true;
            return stacks;
        }

        private void logMissingRequiredStack(int armorSlot, RecipeIngredient recipeItem)
        {
            TypeFile sourceFile = armorSourceFiles[armorSlot];
            if (sourceFile == null)
                return;

            String armorShortName = armors[armorSlot];
            String sourceLine = armorSourceLines[armorSlot];
            logError("Could not resolve ArmorBox recipe ingredient '" + recipeItem.getItemName() + "' (amount " + recipeItem.getAmount() + ") for armor item '" + armorShortName
                + "', skipping ingredient. Source line: " + sourceLine, sourceFile);
        }

        private void logMissingOutputStack(int armorSlot, ArmorType armorType)
        {
            TypeFile sourceFile = armorSourceFiles[armorSlot];
            if (sourceFile == null)
                return;

            String armorShortName = armors[armorSlot];
            String sourceLine = armorSourceLines[armorSlot];
            logError(
                "Could not create ArmorBox output item stack for armor item '" + armorShortName + "' (resolved type '" + armorType.getShortName() + "'), skipping output. Source line: " + sourceLine,
                sourceFile);
        }
    }
}
