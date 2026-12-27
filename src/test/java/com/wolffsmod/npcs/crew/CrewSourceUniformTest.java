package com.wolffsmod.npcs.crew;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import org.junit.jupiter.api.Test;

import net.minecraft.util.RandomSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CrewSourceUniformTest
{
    @Test
    void crewsKeepTheirUniformUntilTheClassChanges()
    {
        CrewSource source = CrewSource.NONE.withClass("heer", "rifle").withUniform("Winter");

        assertEquals("Winter", CrewSource.load(source.save()).uniform());
        assertEquals("Winter", source.withSkin(2).withClass("heer", "rifle").uniform());
        assertEquals("", source.withClass("heer", "gunner").uniform());
    }

    @Test
    void recruitsWearTheChosenUniformOrARandomOne()
    {
        IPlayerClass rifle = mock(IPlayerClass.class);
        RandomSource random = RandomSource.create(1L);
        when(rifle.getArmourVariants()).thenReturn(List.of(new ArmourVariant("Feldgrau", "Feldgrau"), new ArmourVariant("Winter", "Winter"), new ArmourVariant("Forest", "Camouflage")));
        when(rifle.chooseUniform("", "", null)).thenReturn("Feldgrau");
        for (String variant : List.of("Feldgrau", "Winter", "Forest"))
            when(rifle.chooseUniform(variant, "", null)).thenReturn(variant);
        when(rifle.chooseUniform("Winter", "", random)).thenReturn("Winter");
        when(rifle.chooseUniform("", "", random)).thenReturn("Forest");
        FlanSoldierSelection usual = new FlanSoldierSelection(null, rifle, 0, "Feldgrau");

        assertEquals("Feldgrau", CrewSource.NONE.dress(usual, random).uniform());
        assertEquals("Winter", CrewSource.NONE.withUniform("Winter").dress(usual, random).uniform());
        assertEquals("Forest", CrewSource.NONE.withUniform(CrewSource.RANDOM_UNIFORM).dress(usual, random).uniform());
    }
}
