package com.flansmodultimate.client.input;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.abilities.AbilityClient;
import com.flansmodultimate.client.gui.AbilitiesScreen;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.platform.client.KeyContexts;
import com.mojang.blaze3d.platform.InputConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.flansmodultimate.platform.client.KeyContexts.key;

/** The keys of the ability slots, the key that chooses levels, and the one for the Abilities screen. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityKeys
{
    private static final String CATEGORY = "key.categories." + FlansMod.MOD_ID + ".abilities";
    private static final int UNBOUND = InputConstants.UNKNOWN.getValue();
    /** Keys that neither the game nor this mod uses on foot; the slots beyond the usual four start without one. */
    private static final int[] SLOT_DEFAULTS = {InputConstants.KEY_V, InputConstants.KEY_H, InputConstants.KEY_J, InputConstants.KEY_Y, UNBOUND, UNBOUND, UNBOUND, UNBOUND};

    private static final List<KeyMapping> slotKeys = createSlotKeys();
    private static final KeyMapping levelKey = key("ability.level", InputConstants.KEY_LALT, KeyContexts.IN_GAME, CATEGORY);
    private static final KeyMapping screenKey = key("ability.screen", UNBOUND, KeyContexts.IN_GAME, CATEGORY);
    /** Slots whose press the server was told of and that have not been released since. */
    private static final boolean[] pressed = new boolean[AbilityProgress.MAX_SLOTS];

    private static List<KeyMapping> createSlotKeys()
    {
        List<KeyMapping> keys = new ArrayList<>();
        for (int i = 0; i < SLOT_DEFAULTS.length; i++)
            keys.add(key("ability.slot_" + (i + 1), SLOT_DEFAULTS[i], KeyContexts.IN_GAME, CATEGORY));
        return List.copyOf(keys);
    }

    static void register(Consumer<KeyMapping> register)
    {
        slotKeys.forEach(register);
        register.accept(levelKey);
        register.accept(screenKey);
    }

    /** Whether the key is one that only counts on foot, so that it can share a key with a driveable's controls. */
    static boolean isOnFootOnly(KeyMapping mapping)
    {
        return mapping == levelKey || slotKeys.contains(mapping);
    }

    public static boolean isBound(int slot)
    {
        return !slotKeys.get(slot).isUnbound();
    }

    public static Component slotKeyName(int slot)
    {
        return slotKeys.get(slot).getTranslatedKeyMessage();
    }

    public static Component levelKeyName()
    {
        return levelKey.getTranslatedKeyMessage();
    }

    /** Whether a key pressed in a screen is the one that opens the Abilities screen, which closes it again. */
    public static boolean isScreenKey(int keyCode, int scanCode)
    {
        return screenKey.matches(keyCode, scanCode);
    }

    /** Once per client tick. Without a free hand at the controls of a driveable or in a screen, what is held is let go. */
    static void check(Minecraft mc, boolean onFoot)
    {
        boolean active = onFoot && mc.player != null && mc.screen == null;
        AbilityClient.setChoosingLevel(active && levelKey.isDown());
        for (int slot = 0; slot < slotKeys.size(); slot++)
        {
            KeyMapping slotKey = slotKeys.get(slot);
            boolean clicked = false;
            while (slotKey.consumeClick())
                clicked = true;
            if (pressed[slot] && (!active || !slotKey.isDown()))
            {
                pressed[slot] = false;
                AbilityClient.use(slot, false);
            }
            if (!clicked || !active)
                continue;
            if (AbilityClient.isChoosingLevel())
                AbilityClient.cycleLevel(slot);
            else if (!pressed[slot])
            {
                pressed[slot] = true;
                AbilityClient.use(slot, true);
            }
        }
        if (screenKey.consumeClick() && mc.player != null && mc.screen == null)
            mc.setScreen(new AbilitiesScreen(null));
    }
}
