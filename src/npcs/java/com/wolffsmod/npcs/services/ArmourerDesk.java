package com.wolffsmod.npcs.services;

import com.wolffsmod.npcs.soldier.FlanSoldierLoadout;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/** Hands out what a player class starts with: weapons, ammunition and armour. It never replaces what the player has. */
final class ArmourerDesk implements ServiceDesk
{
    private static final List<EquipmentSlot> ARMOUR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final int LISTED = 12;

    /** A class's items, apart from the armour that goes straight onto the player's empty armour slots. */
    private record Kit(Map<EquipmentSlot, ItemStack> worn, List<ItemStack> carried)
    {}

    @Override
    public ServiceMenu menu(Visit visit)
    {
        List<ServiceMenu.Row> rows = new ArrayList<>();
        List<ServiceOffer> offers = visit.settings().getOffers();
        for (int index = 0; index < offers.size(); index++)
        {
            ServiceOffer offer = offers.get(index);
            FlanSoldierSelection selection = selection(offer).orElse(null);
            if (selection == null)
            {
                rows.add(visit.row(index, offer, Component.literal(offer.content()), Component.translatable(MESSAGE + "missing_class", offer.content()), false));
                continue;
            }
            Kit kit = kit(selection, visit.player());
            int missing = kit.carried().size() - freeSlots(visit.player());
            Component tooltip = missing > 0 ? Component.translatable(MESSAGE + "no_room", missing) : contents(kit);
            rows.add(visit.row(index, offer, selection.playerClass().getNameComponent(), tooltip, missing <= 0));
        }
        return new ServiceMenu(Component.translatable(visit.settings().getKind().key()), visit.hint(), rows);
    }

    private static Optional<FlanSoldierSelection> selection(ServiceOffer offer)
    {
        return FlanSoldierSelection.resolve(SquadText.team(offer.content()), SquadText.playerClass(offer.content()));
    }

    private static Kit kit(FlanSoldierSelection selection, ServerPlayer player)
    {
        Map<EquipmentSlot, ItemStack> worn = new EnumMap<>(EquipmentSlot.class);
        List<ItemStack> carried = new ArrayList<>();
        for (EquipmentSlot slot : ARMOUR)
        {
            ItemStack piece = FlanSoldierLoadout.classArmour(selection, slot).copy();
            if (piece.isEmpty())
                continue;
            if (player.getItemBySlot(slot).isEmpty())
                worn.put(slot, piece);
            else
                carried.add(piece);
        }
        selection.playerClass().createStartingItems().stream().filter(stack -> !stack.isEmpty()).map(ItemStack::copy).forEach(carried::add);
        return new Kit(worn, carried);
    }

    private static int freeSlots(ServerPlayer player)
    {
        return (int) player.getInventory().items.stream().filter(ItemStack::isEmpty).count();
    }

    private static Component contents(Kit kit)
    {
        List<ItemStack> items = new ArrayList<>(kit.worn().values());
        items.addAll(kit.carried());
        MutableComponent text = Component.translatable("wolffsmodnpcs.service.armourer.contains");
        items.stream().limit(LISTED).forEach(stack -> text.append("\n").append(stack.getCount() > 1 ? stack.getCount() + " × " : "").append(stack.getHoverName()));
        return items.size() > LISTED ? text.append("\n…") : text;
    }

    @Override
    public void choose(Visit visit, int action)
    {
        ServiceOffer offer = visit.settings().getOffers().get(action);
        FlanSoldierSelection selection = selection(offer).orElse(null);
        if (selection == null || !ServicePayment.take(visit.player(), offer.priceItem(), offer.priceCount()))
            return;
        Kit kit = kit(selection, visit.player());
        kit.worn().forEach(visit.player()::setItemSlot);
        kit.carried().forEach(stack -> ServicePayment.give(visit.player(), stack));
        visit.startCooldown();
        visit.say("equipped", selection.playerClass().getNameComponent());
    }
}
