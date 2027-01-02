package com.flansmodultimate.client.outside;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * State of an effect that exists once for the world the player is in and once for the world outside their ship, see
 * {@link OutsideScene}. Render thread.
 */
public final class SceneLocal<T>
{
    private static final List<SceneLocal<?>> ALL = new ArrayList<>();

    private final Supplier<T> initial;
    private final T own;
    @Nullable
    private T outside;

    public SceneLocal(Supplier<T> initial)
    {
        this.initial = initial;
        own = initial.get();
        ALL.add(this);
    }

    public T get()
    {
        if (!OutsideScene.isActive())
            return own;
        if (outside == null)
            outside = initial.get();
        return outside;
    }

    /** Forgets everything about the world outside. */
    static void forgetOutside()
    {
        ALL.forEach(local -> local.outside = null);
    }
}
