package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import lombok.*;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/** The client-side kill feed shown in the corner of the HUD, as in the legacy Teams HUD. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class KillMessageFeed
{
    /** Ticks one message stays on screen. */
    private static final int MESSAGE_LIFETIME = 200;
    private static final List<Entry> MESSAGES = new ArrayList<>();

    /** One kill feed line. The weapon icon is resolved once, when the message arrives. */
    public static final class Entry
    {
        @Getter
        private final Component killer;
        @Getter
        private final Component victim;
        @Getter
        private final boolean headshot;
        @Getter
        private final ItemStack weapon;
        /** Whether the icon is the weapon, and not the destroyed driveable standing in for one the feed does not know. */
        @Getter
        private final boolean weaponKnown;
        @Getter
        private int line;
        private int timer = MESSAGE_LIFETIME;

        private Entry(KillMessageData data)
        {
            killer = Component.literal(data.killerName()).withStyle(data.killerColour());
            InfoType driveable = data.driveableShortName().isEmpty() ? null : InfoType.getInfoType(data.driveableShortName());
            victim = driveable == null ? Component.literal(data.victimName()).withStyle(data.victimColour())
                : driveable.getNameComponent().append(" (" + data.victimName() + ")").withStyle(data.victimColour());
            headshot = data.headshot();
            ItemStack icon = resolveWeapon(data);
            weaponKnown = !icon.isEmpty();
            weapon = weaponKnown || driveable == null ? icon : ModUtils.getItemStack(driveable).orElse(ItemStack.EMPTY);
        }

        /**
         * The icon shows the weapon that scored the kill. When the killer is still holding it,
         * the paintjob they used is copied over so the feed matches what they are carrying.
         */
        private static ItemStack resolveWeapon(KillMessageData data)
        {
            InfoType type = InfoType.getInfoType(data.weaponShortName());
            ItemStack stack = ModUtils.getItemStack(type).orElse(ItemStack.EMPTY);
            if (stack.isEmpty())
                return ItemStack.EMPTY;

            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null)
                return stack;

            for (Player player : minecraft.level.players())
            {
                if (!player.getGameProfile().getName().equals(data.killerName()))
                    continue;
                ItemStack held = player.getMainHandItem();
                if (held.getItem() instanceof IPaintableItem<?> && held.getItem() == stack.getItem() && ItemStackData.has(held))
                    ItemStackData.set(stack, ItemStackData.copy(held));
                break;
            }
            return stack;
        }
    }

    public static void add(KillMessageData data)
    {
        for (Entry entry : MESSAGES)
        {
            entry.line++;
        }
        MESSAGES.add(new Entry(data));
        trim();
    }

    public static void tick()
    {
        MESSAGES.removeIf(entry -> --entry.timer <= 0);
    }

    public static List<Entry> getMessages()
    {
        trim();
        return Collections.unmodifiableList(MESSAGES);
    }

    private static void trim()
    {
        int maxLines = ModClientConfig.killFeedLines();
        MESSAGES.removeIf(entry -> entry.line >= maxLines);
    }

    public static void clear()
    {
        MESSAGES.clear();
    }
}
