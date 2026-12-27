package com.wolffsmod.npcs.services;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;

/**
 * One line of a service NPC's list.
 *
 * @param label
 *            what players read; empty shows the name of the content
 * @param content
 *            what is offered: a vehicle's short name, a squad, a class or an ammunition item, depending on the kind
 * @param amount
 *            shells of a fire mission; 1 elsewhere
 * @param priceItem
 *            item id of the price, empty when free
 * @param priceCount
 *            items it costs, 0 when free
 * @param spot
 *            a chauffeur's destination
 */
public record ServiceOffer(String label, String content, int amount, String priceItem, int priceCount, @Nullable ServiceSpot spot)
{
    public static final int MAX_AMOUNT = 64;
    public static final int MAX_PRICE = 2304;
    private static final int MAX_TEXT = 512;

    public ServiceOffer
    {
        label = limited(label);
        content = limited(content);
        priceItem = limited(priceItem);
        amount = Math.max(1, Math.min(MAX_AMOUNT, amount));
        priceCount = Math.max(0, Math.min(MAX_PRICE, priceCount));
    }

    public static ServiceOffer empty()
    {
        return new ServiceOffer("", "", 1, "", 0, null);
    }

    private static String limited(@Nullable String text)
    {
        String trimmed = text == null ? "" : text.trim();
        return trimmed.length() > MAX_TEXT ? trimmed.substring(0, MAX_TEXT) : trimmed;
    }

    public ServiceOffer withLabel(String text)
    {
        return new ServiceOffer(text, content, amount, priceItem, priceCount, spot);
    }

    public ServiceOffer withContent(String text)
    {
        return new ServiceOffer(label, text, amount, priceItem, priceCount, spot);
    }

    public ServiceOffer withAmount(int number)
    {
        return new ServiceOffer(label, content, number, priceItem, priceCount, spot);
    }

    public ServiceOffer withPriceItem(String item)
    {
        return withPrice(item, priceCount);
    }

    public ServiceOffer withPrice(String item, int count)
    {
        return new ServiceOffer(label, content, amount, item, count, spot);
    }

    public ServiceOffer withSpot(@Nullable ServiceSpot place)
    {
        return new ServiceOffer(label, content, amount, priceItem, priceCount, place);
    }

    CompoundTag save()
    {
        CompoundTag tag = new CompoundTag();
        tag.putString("Label", label);
        tag.putString("Content", content);
        tag.putInt("Amount", amount);
        tag.putString("PriceItem", priceItem);
        tag.putInt("PriceCount", priceCount);
        if (spot != null)
            tag.put("Spot", spot.save());
        return tag;
    }

    static ServiceOffer load(CompoundTag tag)
    {
        return new ServiceOffer(tag.getString("Label"), tag.getString("Content"), tag.getInt("Amount"), tag.getString("PriceItem"), tag.getInt("PriceCount"),
            tag.contains("Spot") ? ServiceSpot.load(tag.getCompound("Spot")) : null);
    }
}
