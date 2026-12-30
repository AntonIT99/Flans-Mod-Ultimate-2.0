package com.flansmodultimate.common.species;

import com.flansmodultimate.api.species.PlayableSpecies;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/** Tells addons about species in the types of the public API. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesApiSupport
{
    public static List<PlayableSpecies> all()
    {
        return SpeciesType.values().stream().sorted(Comparator.comparing(InfoType::getShortName)).map(SpeciesApiSupport::describe).toList();
    }

    private static PlayableSpecies describe(SpeciesType species)
    {
        String name = species.getShortName();
        Collection<String> looks = species.isArmorBody() ? SpeciesArmors.of(species).stream().map(InfoType::getShortName).toList() : species.getSkinNames();
        // Without skins there is still the one look of a species that is not worn.
        if (looks.isEmpty() && !species.isArmorBody())
            looks = List.of(StringUtils.EMPTY);
        return new PlayableSpecies(name, species.getNameComponent(), species.isArmorBody(), looks.stream().map(look -> new SpeciesChoice(name, look).text()).toList());
    }

    public static String text(BodyState state)
    {
        if (state.species() == null)
            return SpeciesType.HUMAN;
        return new SpeciesChoice(state.species().getShortName(), state.armor() == null ? state.skin() : state.armor().getShortName()).text();
    }

    public static Component lookName(SpeciesChoice choice)
    {
        ArmorType armor = choice.findArmor();
        if (armor != null)
            return armor.getNameComponent();
        return choice.isHuman() || choice.skin().isBlank() ? choice.displayName() : SpeciesChoice.skinName(choice.skin());
    }

    public static ItemStack createBody(SpeciesChoice choice)
    {
        ArmorType armor = choice.findArmor();
        return armor == null ? ItemStack.EMPTY : ModUtils.getItemStack(armor).orElse(ItemStack.EMPTY);
    }

    public static boolean isBody(ItemStack stack)
    {
        return stack.getItem() instanceof CustomArmorItem armor && armor.getConfigType().getBodyState() != null;
    }
}
