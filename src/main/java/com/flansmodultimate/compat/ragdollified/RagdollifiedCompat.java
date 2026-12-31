package com.flansmodultimate.compat.ragdollified;

import com.flansmodultimate.platform.PlatformEnvironment;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Optional support for Ragdollified, which draws the bodies of the dead itself. It asks every worn piece of armour for its
 * model, which Flan armour only answers with that mod installed: other mods that ask would draw the armour a second time.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RagdollifiedCompat
{
    public static final String MOD_ID = "ragdollified";

    public static boolean isLoaded()
    {
        return PlatformEnvironment.isModLoaded(MOD_ID);
    }
}
