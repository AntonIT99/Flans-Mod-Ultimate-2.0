package com.flansmodultimate.common.item;

import com.flansmodultimate.common.types.GunType;
import org.jetbrains.annotations.Nullable;

import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

/** Items of the mod that tests can use without registering them. */
public final class FlanItemStandIns
{
    private FlanItemStandIns()
    {
    }

    public static ReplacedGunItem replacedGun(GunType type, @Nullable String presetName) throws ReflectiveOperationException
    {
        ReplacedGunItem item = mock(ReplacedGunItem.class, CALLS_REAL_METHODS);
        set(item, ReplacedGunItem.class, "paintjob", type.getDefaultPaintjob());
        set(item, ReplacedGunItem.class, "presetName", presetName);
        set(item, GunItem.class, "configType", type);
        return item;
    }

    private static void set(Object target, Class<?> owner, String name, @Nullable Object value) throws ReflectiveOperationException
    {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
