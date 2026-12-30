package com.flansmodultimate.platform.entity;

import net.minecraft.advancements.Advancement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Version boundary for advancements: 1.20.1 looks up the advancement itself, 1.21 a holder of it. */
public final class AdvancementPlatform
{
    private AdvancementPlatform()
    {}

    /** Meets a criterion of an advancement for the player; nothing happens if it is met already or a data pack removed it. */
    public static void award(ServerPlayer player, ResourceLocation id, String criterion)
    {
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        if (advancement != null)
            player.getAdvancements().award(advancement, criterion);
    }
}
