package com.flansmodultimate.common.types;

import com.flansmodultimate.common.abilities.AbilityBooks;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.common.abilities.AbilitySide;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

/** What an ability book reads from its definition, which abilities it offers and what a spare one is worth. */
class AbilityBookTypeTest
{
    private static final int SLOTS = 8;
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "books"));
    private static final IContentProvider OTHER_PACK = new ContentPack("other", Path.of("build", "test-packs", "other-books"));

    private final AbilityType heal = ability("heal", "Light", PACK);
    private final AbilityType lightning = ability("lightning", "Dark", PACK);
    private final AbilityType leap = ability("leap", "Neutral", PACK);
    private final AbilityType push = ability("push", "Neutral", PACK);
    private final AbilityType foreign = ability("foreign", "Light", OTHER_PACK);

    @Test
    void anEmptyDefinitionLiesInNoChest()
    {
        AbilityBookType book = book();
        assertEquals(AbilitySide.NEUTRAL, book.getSide());
        assertEquals(0F, book.getChestChance());
        assertEquals(0, book.dungeonChance);
        assertEquals(50, book.getSparePoints());
        assertNull(book.getUseSound());
    }

    @Test
    void chancesAndPointsStayWithinTheirLimits()
    {
        assertEquals(0.05F, book("ChestChance 0.05").getChestChance());
        assertEquals(1F, book("ChestChance 5").getChestChance());
        assertEquals(0F, book("ChestChance -1").getChestChance());
        assertEquals(0F, book("ChestChance NaN").getChestChance());
        assertEquals(0, book("SparePoints -5").getSparePoints());
    }

    @Test
    void withoutAListItOffersItsSideAndThenTheNeutralOnesOfItsOwnPack()
    {
        try (MockedStatic<AbilityType> types = Mockito.mockStatic(AbilityType.class))
        {
            types.when(AbilityType::all).thenReturn(List.of(foreign, heal, leap, lightning, push));
            assertEquals(List.of(heal, leap, push), book("Side Light").getOffered());
            assertEquals(List.of(lightning, leap, push), book("Side Dark").getOffered());
            assertEquals(List.of(leap, push), book().getOffered());
        }
    }

    @Test
    void withoutAListItTeachesNoDevices()
    {
        AbilityType device = ability("device", "Light", PACK, "Kind Device");
        try (MockedStatic<AbilityType> types = Mockito.mockStatic(AbilityType.class))
        {
            types.when(AbilityType::all).thenReturn(List.of(device, heal, push));
            assertEquals(List.of(heal, push), book("Side Light").getOffered());
            assertEquals(List.of(push), book().getOffered());
        }
    }

    @Test
    void aListKeepsItsOrderAndSkipsWhatDoesNotExist()
    {
        AbilityBookType book = book("Side Light", "Abilities push missing lightning push");
        assertEquals(List.of(push, lightning), offered(book));
    }

    @Test
    void onlyOneWithNothingLeftToTeachIsWorthPoints()
    {
        AbilityBookType book = book("Side Dark", "SparePoints 40", "Abilities push lightning");
        offered(book);
        AbilityProgress progress = new AbilityProgress();
        progress.learn(push, SLOTS);
        assertTrue(AbilityBooks.teachesSomething(book, progress));
        assertFalse(AbilityBooks.teaches(book, push, progress));
        assertTrue(AbilityBooks.teaches(book, lightning, progress));
        assertFalse(AbilityBooks.teaches(book, heal, progress));
        assertFalse(AbilityBooks.addSparePoints(book, progress));
        assertEquals(0F, progress.getDarkPoints());

        progress.learn(lightning, SLOTS);
        assertFalse(AbilityBooks.teachesSomething(book, progress));
        assertTrue(AbilityBooks.addSparePoints(book, progress));
        assertEquals(40F, progress.getDarkPoints());
        assertEquals(0F, progress.getLightPoints());
    }

    @Test
    void aNeutralOnePaysTheSideWithMorePoints()
    {
        AbilityBookType book = book("SparePoints 40", "Abilities push");
        offered(book);
        AbilityProgress progress = new AbilityProgress();
        progress.learn(push, SLOTS);
        progress.addPoints(AbilitySide.DARK, 10F);
        assertTrue(AbilityBooks.addSparePoints(book, progress));
        assertEquals(50F, progress.getDarkPoints());
        assertEquals(0F, progress.getLightPoints());
    }

    @Test
    void oneThatOffersNothingIsWorthNothing()
    {
        AbilityBookType book = book("Abilities missing");
        assertEquals(List.of(), offered(book));
        assertFalse(AbilityBooks.addSparePoints(book, new AbilityProgress()));
    }

    /** Looks up what it offers, which it keeps from then on. */
    private List<AbilityType> offered(AbilityBookType book)
    {
        try (MockedStatic<InfoType> types = Mockito.mockStatic(InfoType.class))
        {
            types.when(() -> InfoType.getInfoType(eq("push"), any())).thenReturn(push);
            types.when(() -> InfoType.getInfoType(eq("lightning"), any())).thenReturn(lightning);
            return book.getOffered();
        }
    }

    private static AbilityType ability(String shortName, String side, IContentProvider pack, String... lines)
    {
        // The short name of a loaded type comes from the content manager, which there is none of here.
        AbilityType type = spy(new AbilityType());
        doReturn(shortName).when(type).getShortName();
        List<String> definition = new ArrayList<>(List.of("Name " + shortName, "ShortName " + shortName, "Side " + side));
        definition.addAll(List.of(lines));
        type.load(new TypeFile(shortName + ".txt", EnumType.ABILITY, pack, definition));
        return type;
    }

    private static AbilityBookType book(String... lines)
    {
        List<String> definition = new ArrayList<>(List.of("Name Test Book", "ShortName testbook"));
        definition.addAll(List.of(lines));
        AbilityBookType type = new AbilityBookType();
        type.load(new TypeFile("testbook.txt", EnumType.ABILITY_BOOK, PACK, definition));
        return type;
    }
}
