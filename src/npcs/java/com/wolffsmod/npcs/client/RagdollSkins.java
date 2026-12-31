package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.client.PlayerSkins;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.CustomEntities;
import noppes.npcs.entity.EntityCustomNpc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/**
 * Finds the skins for the bodies Ragdollified leaves of dead NPCs. It draws every human on the present player model, which
 * an old 2:1 skin does not fit, whatever model the NPC had. Client side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RagdollSkins
{
    /** @return the skin to draw the body of an entity with, which is the given one unless it is an NPC with an old human skin */
    public static ResourceLocation of(int entityId, ResourceLocation texture)
    {
        ClientLevel level = Minecraft.getInstance().level;
        // Skin type 0 is a resource texture; player and URL skins are converted as they are downloaded.
        if (level == null || !(level.getEntity(entityId) instanceof EntityCustomNpc npc) || npc.display.skinType != 0 || !isHuman(npc))
            return texture;
        return PlayerSkins.modernLayout(texture).orElse(texture);
    }

    private static boolean isHuman(EntityCustomNpc npc)
    {
        ResourceLocation model = npc.modelData.getEntityName();
        return model == null || model.equals(EntityType.getKey(CustomEntities.entityNPC64x32));
    }
}
