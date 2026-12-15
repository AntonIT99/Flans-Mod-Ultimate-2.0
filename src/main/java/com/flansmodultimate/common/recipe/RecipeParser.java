package com.flansmodultimate.common.recipe;

import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.IContentProvider;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.logRecoverable;

public final class RecipeParser
{
    private RecipeParser()
    {}

    /**
     * Reads {@code <amount> <item>} pairs, the order Flan's Mod has always written them in.
     * <p>
     * Hand-written definitions break the order often enough that dropping the rest of the line would cost packs
     * whole recipes, so a pair whose amount is not a number is read the way its tokens can only have been meant:
     * {@code <item> <amount>} when the next token is a number, and an item with an implied amount of one when it
     * is not. Both are reported as recovered rather than failing the line.
     */
    public static List<RecipeIngredient> parseAmountThenItemReferences(String[] split, int firstAmountIndex, @Nullable IContentProvider contentPack, TypeFile file, String context)
    {
        List<RecipeIngredient> ingredients = new ArrayList<>();

        int index = firstAmountIndex;
        while (index < split.length)
        {
            String amountToken = token(split, index);
            if (amountToken.isEmpty())
            {
                index++;
                continue;
            }

            Integer amount = tryParseAmount(amountToken);
            if (amount == null)
            {
                if (looksLikeItemThenAmount(split, index))
                {
                    logRecoverable("Amounts and items are swapped from '" + amountToken + "' onwards in " + context + "; reading the rest item first", file);
                    ingredients.addAll(parseItemThenAmountReferences(split, index, contentPack, file, context));
                    break;
                }
                logRecoverable("No amount for '" + amountToken + "' in " + context + "; using one", file);
                addIngredient(ingredients, amountToken, 1, contentPack, file, context);
                index++;
                continue;
            }

            if (index + 1 >= split.length)
            {
                logRecoverable("Amount '" + amountToken + "' without an item at the end of " + context, file);
                break;
            }

            String itemToken = token(split, index + 1);
            if (itemToken.isEmpty())
                logError("Missing item token in " + context, file);
            else
                addIngredient(ingredients, itemToken, amount, contentPack, file, context);
            index += 2;
        }

        return ingredients;
    }

    /**
     * Whether everything from {@code from} reads as whole {@code <item> <amount>} pairs, which tells an author
     * who wrote the line the other way round apart from one who left a single amount out.
     */
    private static boolean looksLikeItemThenAmount(String[] split, int from)
    {
        int count = split.length - from;
        if (count <= 0 || count % 2 != 0)
            return false;
        for (int index = from; index < split.length; index += 2)
        {
            if (tryParseAmount(token(split, index)) != null || tryParseAmount(token(split, index + 1)) == null)
                return false;
        }
        return true;
    }

    private static void addIngredient(List<RecipeIngredient> ingredients, String itemToken, int amount, @Nullable IContentProvider contentPack, TypeFile file, String context)
    {
        try
        {
            ingredients.add(RecipeIngredient.parse(itemToken, amount, contentPack));
        }
        catch (Exception ex)
        {
            logError("Could not parse " + context + " item '" + itemToken + "'", file, ex);
        }
    }

    private static String token(String[] split, int index)
    {
        return split[index] == null ? "" : split[index].trim();
    }

    @Nullable
    private static Integer tryParseAmount(String rawAmount)
    {
        try
        {
            return Integer.valueOf(rawAmount);
        }
        catch (NumberFormatException ex)
        {
            return null;
        }
    }

    public static List<ItemStack> resolveAmountThenItemPairs(String[] split, int firstAmountIndex, @Nullable IContentProvider contentPack, TypeFile file, String context)
    {
        List<ItemStack> stacks = new ArrayList<>();
        for (RecipeIngredient ingredient : parseAmountThenItemReferences(split, firstAmountIndex, contentPack, file, context))
        {
            ItemStack stack = ingredient.resolve();
            if (stack.isEmpty())
                logError("Could not find item for " + context + ": '" + ingredient.getItemName() + "'", file);
            else
                stacks.add(stack);
        }
        return stacks;
    }

    public static List<ItemStack> resolveItemThenAmountPairs(String[] split, int firstItemIndex, @Nullable IContentProvider contentPack, TypeFile file, String context)
    {
        List<ItemStack> stacks = new ArrayList<>();
        for (RecipeIngredient ingredient : parseItemThenAmountReferences(split, firstItemIndex, contentPack, file, context))
        {
            ItemStack stack = ingredient.resolve();
            if (stack.isEmpty())
                logError("Could not find item for " + context + ": '" + ingredient.getItemName() + "'", file);
            else
                stacks.add(stack);
        }
        return stacks;
    }

    public static List<RecipeIngredient> parseItemThenAmountReferences(String[] split, int firstItemIndex, @Nullable IContentProvider contentPack, TypeFile file, String context)
    {
        List<RecipeIngredient> ingredients = new ArrayList<>();

        for (int itemIndex = firstItemIndex; itemIndex + 1 < split.length; itemIndex += 2)
        {
            int amountIndex = itemIndex + 1;
            String itemToken = split[itemIndex] == null ? "" : split[itemIndex].trim();
            if (itemToken.isEmpty())
            {
                logError("Missing item token in " + context, file);
                continue;
            }

            Integer amount = parseAmount(split[amountIndex], file, context);
            if (amount == null)
                continue;

            try
            {
                ingredients.add(RecipeIngredient.parse(itemToken, amount, contentPack));
            }
            catch (Exception ex)
            {
                logError("Could not parse " + context + " item '" + itemToken + "'", file, ex);
            }
        }

        return ingredients;
    }

    private static Integer parseAmount(String rawAmount, TypeFile file, String context)
    {
        try
        {
            return Integer.parseInt(rawAmount.trim());
        }
        catch (Exception ex)
        {
            logError("Invalid amount '" + rawAmount + "' in " + context, file);
            return null;
        }
    }
}
