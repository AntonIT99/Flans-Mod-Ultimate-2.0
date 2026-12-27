package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.projectiles.FlansProjectiles;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import com.wolffsmod.npcs.services.ServiceKind;
import com.wolffsmod.npcs.services.ServiceSettings;
import com.wolffsmod.npcs.services.SquadText;
import com.wolffsmod.npcs.teams.SquadTemplate;
import com.wolffsmod.npcs.teams.SquadTemplates;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** The lists a service NPC's settings are picked from. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ServiceChoices
{
    private static final Comparator<ServicePickerScreen.Entry> BY_NAME = Comparator.comparing(entry -> entry.name().getString(), String.CASE_INSENSITIVE_ORDER);

    /**
     * @param written
     *            what the setting holds now, which a squad's further classes are added to
     * @return what a line of this kind can offer; empty for a chauffeur, whose lines are places
     */
    static List<ServicePickerScreen.Entry> content(ServiceKind kind, Supplier<String> written, Consumer<String> choose)
    {
        return switch (kind)
        {
            case MOTOR_POOL -> vehicles(kind, choose);
            case RECRUITER, REINFORCEMENTS -> squads(written, choose);
            case ARMOURER -> classes(choose);
            case FIRE_SUPPORT -> items(stack -> FlansProjectiles.isProjectile(stack) && !FlansProjectiles.isGrenade(stack), choose);
            case CHAUFFEUR, WORKSHOP -> List.of();
        };
    }

    static List<ServicePickerScreen.Entry> vehicles(ServiceKind kind, Consumer<String> choose)
    {
        return FlansModApi.getTypes().stream().filter(type -> ServiceSettings.offersVehicle(kind, type)).map(type -> entry(type, choose)).sorted(BY_NAME).toList();
    }

    private static ServicePickerScreen.Entry entry(IContentType type, Consumer<String> choose)
    {
        Item item = type.getItem();
        // Some packs leave a vehicle without a name.
        Component name = type.getNameComponent().getString().isBlank() ? Component.literal(type.getShortName()) : type.getNameComponent();
        return new ServicePickerScreen.Entry(type.getShortName(), name, item == null ? ItemStack.EMPTY : new ItemStack(item), () -> choose.accept(type.getShortName()));
    }

    static List<ServicePickerScreen.Entry> items(Predicate<ItemStack> wanted, Consumer<String> choose)
    {
        return BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR).map(ItemStack::new).filter(wanted).map(stack ->
        {
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            return new ServicePickerScreen.Entry(id, stack.getHoverName(), stack, () -> choose.accept(id));
        }).sorted(BY_NAME).toList();
    }

    /** Every team's classes, named with their team, and the classes of no team. */
    private static List<ServicePickerScreen.Entry> classes(Consumer<String> choose)
    {
        List<ServicePickerScreen.Entry> entries = new ArrayList<>();
        Set<String> issued = new HashSet<>();
        for (ITeam team : FlansModApi.getTeams())
        {
            for (IPlayerClass playerClass : team.getClasses())
            {
                issued.add(playerClass.getShortName());
                Component name = Component.translatable("wolffsmodnpcs.service.class_of_team", playerClass.getNameComponent(), team.getNameComponent());
                entries.add(entry(SquadText.reference(team.getShortName(), playerClass.getShortName()), name, choose));
            }
        }
        FlansModApi.getPlayerClasses().stream().filter(playerClass -> !issued.contains(playerClass.getShortName()))
            .forEach(playerClass -> entries.add(entry(playerClass.getShortName(), playerClass.getNameComponent(), choose)));
        entries.sort(BY_NAME);
        return entries;
    }

    private static ServicePickerScreen.Entry entry(String id, Component name, Consumer<String> choose)
    {
        return new ServicePickerScreen.Entry(id, name, ItemStack.EMPTY, () -> choose.accept(id));
    }

    /** The squad templates, which replace what is written, and then the classes, each of which adds one soldier. */
    private static List<ServicePickerScreen.Entry> squads(Supplier<String> written, Consumer<String> choose)
    {
        List<ServicePickerScreen.Entry> entries = new ArrayList<>();
        for (SquadTemplate template : SquadTemplates.get().all())
        {
            String squad = SquadText.format(template.members().stream().map(member -> new SquadText.Member(member.count(), "", member.playerClass())).toList());
            entries.add(entry(squad, Component.translatable("wolffsmodnpcs.service.squad_template", template.name()), choose));
        }
        entries.addAll(classes(reference -> choose.accept(SquadText.add(written.get(), reference))));
        return entries;
    }
}
