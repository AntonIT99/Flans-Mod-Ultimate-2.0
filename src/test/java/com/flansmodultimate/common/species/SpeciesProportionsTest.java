package com.flansmodultimate.common.species;

import com.flansmodultimate.api.entity.HumanoidBody;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpeciesProportionsTest
{
    private static final float EPSILON = 0.0001F;

    @Test
    void aBodyWithoutKeysIsThatOfAPlayer()
    {
        SpeciesProportions proportions = read("Height 2");
        assertSame(SpeciesProportions.STANDARD, proportions);
        HumanoidBody shape = HumanoidBody.standard(HumanoidBody.PLAYER_SCALE, 0F);
        assertSame(shape, proportions.applyTo(shape));
    }

    @Test
    void sizeAndPlaceOfAPartAreRead()
    {
        SpeciesProportions proportions = read("PartScale Head 1.5 1.25 1.5", "PartOffset head 0 -1 0.5", "PartScale LEFTARM 1 1.2 1");
        assertEquals(new HumanoidBody.Part(0F, -1F, 0.5F, 1.5F, 1.25F, 1.5F), proportions.head());
        assertEquals(1.2F, proportions.leftArm().scaleY());
        assertEquals(HumanoidBody.Part.STANDARD, proportions.rightArm());

        HumanoidBody.Part drawn = new HumanoidBody.Part(0F, 2F, 0F, 0.5F, 2F, 1F);
        HumanoidBody shape = HumanoidBody.standard(HumanoidBody.PLAYER_SCALE, 0F);
        HumanoidBody changed = proportions.applyTo(new HumanoidBody(shape.scaleX(), shape.scaleY(), shape.scaleZ(), shape.offsetY(), drawn, shape.body(), shape.rightArm(), shape.leftArm(),
            shape.rightLeg(), shape.leftLeg()));
        assertEquals(new HumanoidBody.Part(0F, 1F, 0.5F, 0.75F, 2.5F, 1.5F), changed.head());
        assertEquals(shape.body(), changed.body());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PartScale Tail 1 2 1", "PartScale Head 2 2", "PartScale Head 0 1 1", "PartScale Head NaN 1 1", "PartScale Head 1 x 1", "PartOffset Body 0 1000 0"})
    void anUnreadableLineIsLeftOut(String line)
    {
        assertSame(SpeciesProportions.STANDARD, read(line));
    }

    @Test
    void shotsFindABodyWhoseLimbsReachFurther()
    {
        SpeciesBody wide = body(read("PartScale RightArm 1 3 1"));
        assertTrue(wide.hitRadius() > SpeciesBody.STANDARD.hitRadius());
        assertFalse(wide.isStandard());

        SpeciesBody tall = body(read("PartScale Head 1 3 1"));
        assertEquals((24F + 24F) * HumanoidBody.PLAYER_SCALE / 16F, tall.hitHeight(), EPSILON);
    }

    private static SpeciesBody body(SpeciesProportions proportions)
    {
        return new SpeciesBody(SpeciesBody.PLAYER_HEIGHT, SpeciesBody.PLAYER_EYE_HEIGHT, false, List.of(), proportions);
    }

    private static SpeciesProportions read(String... lines)
    {
        return SpeciesProportions.read(new TypeFile("proportions", EnumType.SPECIES, new ContentPack("test", Path.of("build", "test-packs", "species-proportions")), List.of(lines)));
    }
}
