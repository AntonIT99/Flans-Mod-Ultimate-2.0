package com.flansmodultimate.client.model;

import com.flansmodultimate.common.types.SpeciesType;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SkinCatalogueTest
{
    @Test
    void skinsAreOfferedToTheSpeciesTheyShow()
    {
        SpeciesType human = species("human", true);
        SpeciesType zabrak = species("Zabrak", true);
        SpeciesType hutt = species("hutt", false);
        try (MockedStatic<SpeciesType> types = mockStatic(SpeciesType.class))
        {
            types.when(SpeciesType::human).thenReturn(human);
            types.when(SpeciesType::values).thenReturn(List.of(zabrak, hutt));

            assertSame(human, SkinCatalogue.speciesOfOverride("Rifleman_2"));
            assertSame(zabrak, SkinCatalogue.speciesOfOverride("zabrak_03"));
            assertSame(human, SkinCatalogue.speciesOfOverride("hutt"), "a body of another shape wears no player skins");
            assertNull(SkinCatalogue.speciesOfOverride("Zombie2"));

            assertSame(human, SkinCatalogue.speciesOfFolder("humanfemale", "alice"));
            assertSame(human, SkinCatalogue.speciesOfFolder("humanmale", "steve"));
            assertSame(human, SkinCatalogue.speciesOfFolder("alex_skins", "alex_1"));
            assertSame(zabrak, SkinCatalogue.speciesOfFolder("zabrakmale", "one"));
            assertNull(SkinCatalogue.speciesOfFolder("elffemale", "elf"));
            assertNull(SkinCatalogue.speciesOfFolder("monsters", "steve"));

            assertEquals("female", SkinCatalogue.genderOfFolder("humanfemale"));
            assertEquals("male", SkinCatalogue.genderOfFolder("humanmale"));
            assertEquals("", SkinCatalogue.genderOfFolder("importantpeople"));
        }
    }

    private static SpeciesType species(String name, boolean humanoid)
    {
        SpeciesType species = mock(SpeciesType.class);
        when(species.getOriginalShortName()).thenReturn(name);
        when(species.isHumanoidBody()).thenReturn(humanoid);
        return species;
    }
}
