/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.content;

import com.flansmodultimate.FlansModCreativeTabs;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Creative tabs for content that deserves a place of its own, such as one kind of weapon with all its parts. They show
 * paintjobs and ready-made versions, follow era restrictions and can be filtered and sorted like the tabs of the mod itself.
 */
@ApiStatus.Experimental
public final class FlansCreativeTabs
{
    private FlansCreativeTabs()
    {}

    /**
     * Adds a creative tab for a part of the content-pack definitions. Their items move there: the tabs of the mod no longer
     * show them. A definition that several added tabs ask for goes to the one registered first. Call it in the constructor
     * of a mod, on both sides; whether that mod loads before or after Flan's Mod Ultimate makes no difference.
     *
     * @param name
     *            the path of the tab's id in the {@code flansmodultimate} namespace, best beginning with the id of the
     *            calling mod
     * @param title
     *            the title shown above the tab
     * @param icon
     *            makes the stack shown on the tab; called once items are registered
     * @param sections
     *            what the tab holds, in the order it is shown. A definition belongs to the first section that accepts it, and
     *            the items of a section are sorted like those of any tab. Called for every definition with an item once items
     *            are registered, so a section should answer quickly and always the same.
     * @throws IllegalArgumentException
     *             if there are no sections, or a tab has the name already
     */
    public static void register(String name, Component title, Supplier<ItemStack> icon, List<Predicate<IContentType>> sections)
    {
        FlansModCreativeTabs.registerAddedTab(name, title, icon, sections);
    }
}
