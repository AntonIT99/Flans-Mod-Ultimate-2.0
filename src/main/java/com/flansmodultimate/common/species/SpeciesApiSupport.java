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
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Tells addons about species in the types of the public API. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesApiSupport
{
    public static List<PlayableSpecies> all()
    {
        Stream<SpeciesType> created = SpeciesType.human().getSkinNames().isEmpty() ? Stream.empty() : Stream.of(SpeciesType.human());
        return Stream.concat(created, SpeciesType.values().stream().sorted(Comparator.comparing(InfoType::getShortName))).map(SpeciesApiSupport::describe).toList();
    }

    private static PlayableSpecies describe(SpeciesType species)
    {
        String name = species.getShortName();
        Collection<String> looks = species.isArmorBody() ? SpeciesArmors.of(species).stream().map(InfoType::getShortName).toList() : species.getSkinNames();
        // Without skins there is still the one look of a species that is not worn.
        if (looks.isEmpty() && !species.isArmorBody())
            looks = List.of(StringUtils.EMPTY);
        Component label = species == SpeciesType.human() ? Component.translatable("gui.flansmodultimate.species.created_human") : species.getNameComponent();
        return new PlayableSpecies(name, label, species.isArmorBody(), looks.stream().map(look -> new SpeciesChoice(name, look).text()).toList());
    }

    public static String text(BodyState state)
    {
        if (state.species() == null)
            return SpeciesType.HUMAN;
        return new SpeciesChoice(state.species().getShortName(), state.armor() == null ? state.skin() : state.armor().getShortName(), state.look()).text();
    }

    public static SpeciesChoice withRandomLook(SpeciesChoice choice, @Nullable Boolean female, RandomSource random)
    {
        SpeciesType type = choice.isHuman() ? null : choice.findType();
        if (type == null || type.isArmorBody() || !choice.look().isDefault())
            return choice;
        return choice.withLook(female == null ? type.randomLook(random) : type.randomLook(female, random));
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

    public static boolean needsAir(SpeciesChoice choice)
    {
        return choice.isHuman() || Breathing.needsAir(choice.findType());
    }

    public static String ofBody(ItemStack stack)
    {
        return isBody(stack) && stack.getItem() instanceof CustomArmorItem armor ? text(armor.getConfigType().getBodyState()) : StringUtils.EMPTY;
    }

    public static boolean isBody(ItemStack stack)
    {
        return stack.getItem() instanceof CustomArmorItem armor && armor.getConfigType().getBodyState() != null;
    }
}
