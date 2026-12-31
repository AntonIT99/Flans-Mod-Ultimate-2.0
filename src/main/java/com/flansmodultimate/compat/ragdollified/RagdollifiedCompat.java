package com.flansmodultimate.compat.ragdollified;

import com.flansmodultimate.platform.PlatformEnvironment;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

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

    /**
     * The angles of a body part turned this way. {@code Quaternionf.getEulerAnglesZYX} of the JOML the game ships gets the angle
     * around the x axis wrong for a part that is also turned around the y axis; the same method of a matrix does not.
     *
     * @param target
     *            takes the angles
     * @return the target
     */
    public static Vector3f partAngles(Quaternionfc rotation, Vector3f target)
    {
        return new Quaternionf(rotation).normalize().get(new Matrix3f()).getEulerAnglesZYX(target);
    }
}
