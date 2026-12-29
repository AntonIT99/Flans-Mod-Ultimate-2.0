package com.flansmodultimate.common.paintjob;

import com.flansmodultimate.FlansModItems;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PaintableType;
import com.flansmodultimate.platform.PlatformEnvironment;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Unmodifiable;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

public class Paintjob
{
    public enum EnumPaintjobRarity
    {
        UNKNOWN, COMMON, UNCOMMON, RARE, LEGENDARY,
    }

    private final PaintableType type;
    @Getter
    private final int id;
    @Getter
    private final String displayName;
    @Getter
    private final String icon;
    @Getter
    private final String textureName;
    private final List<Supplier<ItemStack>> dyesNeeded;
    @Getter
    private final ResourceLocation texture;

    @Getter @Setter
    private EnumPaintjobRarity rarity;
    @Getter @Setter
    private boolean addToTables = true;

    private Paintjob(PaintableType type, int id, String displayName, String iconName, String textureName, ResourceLocation texture, List<Supplier<ItemStack>> dyesNeeded)
    {
        this.type = type;
        this.id = id;
        this.displayName = displayName;
        this.icon = iconName;
        this.dyesNeeded = dyesNeeded;
        this.rarity = EnumPaintjobRarity.UNKNOWN;
        this.texture = texture;
        this.textureName = textureName;
    }

    public Paintjob(PaintableType type, int id, String displayName, String iconName, String textureName, List<Supplier<ItemStack>> dyesNeeded)
    {
        this(type, id, displayName, iconName, textureName, (PlatformEnvironment.isClient()) ? InfoType.loadTexture(textureName, type) : null, dyesNeeded);
    }

    /** The name it is shown and referred to by, the texture name when the definition gives it none. */
    public String getName()
    {
        return StringUtils.defaultIfBlank(displayName, textureName);
    }

    /**
     * The name shown to players. Display names are single words, so a pack translates {@code paintjob.flansmod.<name>} for
     * one such as {@code PeaDotSpring}; without a translation the name itself is shown.
     *
     * @return a fresh, unstyled component, empty for a paintjob without a display name
     */
    public MutableComponent getDisplayText()
    {
        return StringUtils.isBlank(displayName) ? Component.empty() : Component.translatableWithFallback("paintjob.flansmod." + displayName.toLowerCase(Locale.ROOT), displayName);
    }

    public boolean isDefault()
    {
        return id == 0;
    }

    public boolean isLegendary()
    {
        return !type.getNonLegendaryPaintjobs().containsKey(id);
    }

    @Unmodifiable
    public List<ItemStack> getDyesNeeded()
    {
        return dyesNeeded.stream().map(Supplier::get).toList();
    }

    public boolean hasDyeCost()
    {
        return getDyesNeeded().stream().anyMatch(stack -> !stack.isEmpty() && stack.getItem() instanceof DyeItem);
    }

    /** One additional rainbow can replaces all ordinary dyes; other mandatory costs remain payable. */
    @Unmodifiable
    public List<ItemStack> getDyesNeeded(boolean useRainbowPaint)
    {
        List<ItemStack> required = getDyesNeeded();
        if (!useRainbowPaint || !hasDyeCost())
            return required;

        List<ItemStack> alternative = new ArrayList<>();
        for (ItemStack stack : required)
        {
            if (!(stack.getItem() instanceof DyeItem))
                alternative.add(stack.copy());
        }
        alternative.add(new ItemStack(FlansModItems.rainbowPaintcan.get()));
        return List.copyOf(alternative);
    }

    @Override
    public boolean equals(Object obj)
    {
        if (!(obj instanceof Paintjob otherPaintjob))
            return false;
        return type.equals(otherPaintjob.type) && id == otherPaintjob.id;
    }

    @Override
    public int hashCode()
    {
        return type.hashCode() ^ id;
    }
}
