package com.flansmodultimate;

import com.flansmodultimate.FlansModCreativeTabs.AddedTab;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.common.types.GunType;
import org.junit.jupiter.api.Test;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AddedCreativeTabTest
{
    private final IContentType weapon = new GunType();
    private final IContentType part = new AttachmentType();
    private final IContentType other = new GunType();

    @Test
    void aDefinitionBelongsToTheFirstSectionThatAcceptsIt()
    {
        AddedTab tab = new AddedTab("tab", List.of(type -> type == weapon, type -> type == weapon || type == part));
        assertEquals(0, tab.sectionOf(weapon));
        assertEquals(1, tab.sectionOf(part));
        assertEquals(-1, tab.sectionOf(other));
    }

    @Test
    void theFirstTabGetsADefinitionAndTheRestStaysInTheStandardTabs()
    {
        AddedTab first = new AddedTab("first", List.of(type -> type == weapon));
        AddedTab second = new AddedTab("second", List.of(type -> type != other));
        List<AddedTab> tabs = List.of(first, second);
        assertSame(first, FlansModCreativeTabs.findAddedTab(weapon, tabs));
        assertSame(second, FlansModCreativeTabs.findAddedTab(part, tabs));
        assertNull(FlansModCreativeTabs.findAddedTab(other, tabs));
    }

    @Test
    void aTabNeedsSections()
    {
        Component title = Component.literal("Empty");
        assertThrows(IllegalArgumentException.class, () -> FlansModCreativeTabs.registerAddedTab("empty", title, () -> ItemStack.EMPTY, List.of()));
    }
}
