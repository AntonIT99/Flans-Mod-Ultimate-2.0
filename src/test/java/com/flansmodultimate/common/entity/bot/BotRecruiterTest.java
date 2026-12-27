package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.common.types.BotType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.util.RandomSource;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BotRecruiterTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "recruits"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static PlayerClass playerClass(String name, String... lines)
    {
        List<String> text = new ArrayList<>(List.of("Name " + name, "ShortName " + name));
        text.addAll(List.of(lines));
        PlayerClass type = new PlayerClass();
        type.load(new TypeFile(name, EnumType.PLAYER_CLASS, PACK, text));
        return type;
    }

    private static Team team(String name)
    {
        Team type = new Team();
        type.load(new TypeFile(name, EnumType.TEAM, PACK, List.of("Name " + name, "ShortName " + name)));
        return type;
    }

    private static BotProfile botType(String shortName, boolean hostile)
    {
        // The registered name is looked up in the content of a running game.
        BotType type = new BotType()
        {
            @Override
            public String getShortName()
            {
                return shortName;
            }
        };
        type.load(new TypeFile(shortName, EnumType.BOT, PACK, List.of("ShortName " + shortName, "evil " + hostile)));
        return new BotProfile.OfType(type);
    }

    private static BotProfile soldier(PlayerClass playerClass, @Nullable Team team)
    {
        return new BotProfile.OfClass(playerClass, team, "", BotSkill.REGULAR, BotProfile.NO_SKIN, false);
    }

    @Test
    void squadsMixTheClassesOfTheirTeam()
    {
        List<PlayerClass> classes = List.of(playerClass("rifleman"), playerClass("gunner"), playerClass("medic"));
        List<PlayerClass> squad = BotRecruiter.compose(classes, 6, RandomSource.create(1L));
        assertEquals(6, squad.size());
        classes.forEach(type -> assertEquals(2, Collections.frequency(squad, type)));
        assertEquals(3, new HashSet<>(BotRecruiter.compose(classes, 3, RandomSource.create(2L))).size());
    }

    @Test
    void squadsKeepToTheClassLimits()
    {
        PlayerClass rifleman = playerClass("rifleman");
        PlayerClass commander = playerClass("commander", "ClassLimit 1");
        List<PlayerClass> squad = BotRecruiter.compose(List.of(commander, rifleman), 8, RandomSource.create(3L));
        assertEquals(8, squad.size());
        assertEquals(1, Collections.frequency(squad, commander));
    }

    @Test
    void squadsStaySmallerWhenEveryClassIsLimited()
    {
        assertEquals(1, BotRecruiter.compose(List.of(playerClass("commander", "ClassLimit 1")), 8, RandomSource.create(4L)).size());
        assertTrue(BotRecruiter.compose(List.of(), 8, RandomSource.create(5L)).isEmpty());
    }

    @Test
    void soldiersOfOneTeamAreComrades()
    {
        Team rome = team("rome");
        Team carthage = team("carthage");
        PlayerClass hastatus = playerClass("hastatus");
        PlayerClass slinger = playerClass("slinger");
        assertTrue(soldier(hastatus, rome).isComrade(soldier(slinger, rome)));
        assertFalse(soldier(slinger, rome).isComrade(soldier(slinger, carthage)));
        assertTrue(soldier(slinger, null).isComrade(soldier(slinger, null)));
        assertFalse(soldier(slinger, null).isComrade(soldier(hastatus, null)));
        assertFalse(soldier(slinger, null).isComrade(soldier(slinger, rome)));
    }

    @Test
    void botTypesKeepTheirOwnRules()
    {
        assertTrue(botType("grenadier", false).isComrade(botType("grenadier", false)));
        assertFalse(botType("grenadier", false).isComrade(botType("rifleman", false)));
        assertTrue(botType("goblin", true).isComrade(botType("orc", true)));
        assertFalse(botType("goblin", true).isComrade(soldier(playerClass("hastatus"), null)));
    }

    @Test
    void skillDecidesHowCleverASoldierIs()
    {
        PlayerClass hastatus = playerClass("hastatus");
        float previous = 0F;
        for (BotSkill skill : BotSkill.values())
        {
            float intelligence = new BotProfile.OfClass(hastatus, null, "", skill, BotProfile.NO_SKIN, true).intelligence();
            assertTrue(intelligence > previous && intelligence <= 300F);
            previous = intelligence;
        }
    }
}
