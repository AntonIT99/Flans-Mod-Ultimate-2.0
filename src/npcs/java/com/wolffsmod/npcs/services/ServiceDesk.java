package com.wolffsmod.npcs.services;

import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** How one kind of service NPC serves a player. Server thread. */
interface ServiceDesk
{
    String MESSAGE = "wolffsmodnpcs.service.msg.";

    /** One player at one NPC. */
    record Visit(EntityNPCInterface npc, ServiceSettings settings, ServerPlayer player, ServiceStore store, long now)
    {
        ServerLevel level()
        {
            return (ServerLevel) npc.level();
        }

        void say(String message, Object... args)
        {
            NpcServices.say(npc, player, message, args);
        }

        /** Whether the player still has to wait. */
        boolean waits()
        {
            return store.wait(npc.getUUID(), player.getUUID(), now) > 0L;
        }

        void startCooldown()
        {
            store.startCooldown(npc.getUUID(), player.getUUID(), now, settings.get(ServiceValue.COOLDOWN));
        }

        /** The line under the title: the wait that is left, or else how the service works. */
        Component hint()
        {
            long ticks = store.wait(npc.getUUID(), player.getUUID(), now);
            return ticks > 0L ? Component.translatable(MESSAGE + "wait", NpcServices.time(ticks)) : Component.translatable(settings.getKind().key() + ".hint");
        }

        /** A row for an offer that costs its full price. */
        ServiceMenu.Row row(int index, ServiceOffer offer, Component name, Component tooltip, boolean available)
        {
            Component label = offer.label().isEmpty() ? name : Component.literal(offer.label());
            Component price = ServicePayment.text(offer.priceItem(), offer.priceCount());
            if (!available || waits())
                return new ServiceMenu.Row(index, label, price, tooltip, false);
            boolean affordable = ServicePayment.affordable(player, offer.priceItem(), offer.priceCount());
            return new ServiceMenu.Row(index, label, price, affordable ? tooltip : Component.translatable(MESSAGE + "cannot_pay", price), affordable);
        }
    }

    ServiceMenu menu(Visit visit);

    void choose(Visit visit, int action);
}
