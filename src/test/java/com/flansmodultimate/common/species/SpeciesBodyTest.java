package com.flansmodultimate.common.species;

import com.flansmodultimate.api.entity.HumanoidBody;
import com.flansmodultimate.common.raytracing.EnumHitboxType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.world.phys.AABB;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpeciesBodyTest
{
    private static final float EPSILON = 0.0001F;

    @Test
    void anOrdinaryBodyChangesNothing()
    {
        SpeciesBody body = keys("Name Droid").applyTo(SpeciesBody.STANDARD);

        assertSame(SpeciesBody.STANDARD, body);
        assertEquals(1F, body.collisionScale());
        assertEquals(1F, body.eyeScale(), EPSILON);
        AABB box = new AABB(0D, 0D, 0D, 0.6D, 1.8D, 0.6D);
        assertSame(box, body.enclose(box));
        HumanoidBody shape = HumanoidBody.standard(HumanoidBody.PLAYER_SCALE, 0F);
        assertSame(shape, body.scale(shape));
    }

    @Test
    void aSmallBodyCollidesAtItsOwnSize()
    {
        SpeciesBody body = keys("BodyHeight 0.9", "BodyEyeHeight 0.8").applyTo(SpeciesBody.STANDARD);

        assertEquals(0.5F, body.collisionScale(), EPSILON);
        assertEquals(0.8F, body.eyeScale() * SpeciesBody.PLAYER_EYE_HEIGHT, EPSILON);
    }

    @Test
    void aTallBodyFitsWhereAPlayerFitsUnlessItsHeightIsReal()
    {
        SpeciesBody tall = keys("BodyHeight 3.6").applyTo(SpeciesBody.STANDARD);
        assertEquals(1F, tall.collisionScale());
        assertEquals(3.24F, tall.eyeHeight(), EPSILON);
        assertTrue(tall.eyeScale() * SpeciesBody.PLAYER_EYE_HEIGHT < SpeciesBody.PLAYER_HEIGHT);

        SpeciesBody real = keys("BodyHeight 3.6", "RealHeight True").applyTo(SpeciesBody.STANDARD);
        assertEquals(2F, real.collisionScale(), EPSILON);
        assertEquals(3.24F, real.eyeScale() * SpeciesBody.PLAYER_EYE_HEIGHT, EPSILON);
    }

    @Test
    void aTallBodyIsSearchedForAboveItsCollisionBox()
    {
        SpeciesBody tall = keys("BodyHeight 3.6").applyTo(SpeciesBody.STANDARD);
        AABB reach = tall.enclose(new AABB(-0.3D, 0D, -0.3D, 0.3D, 1.8D, 0.3D));

        assertEquals(3.6D, reach.maxY, EPSILON);
        assertEquals(0D, reach.minY);
        assertEquals(1D, reach.maxX, EPSILON);
        assertTrue(SpeciesBody.getLargestOverhang() >= 1.8F - EPSILON);
    }

    @Test
    void armorChangesOnlyWhatItNames()
    {
        SpeciesHitbox box = new SpeciesHitbox(EnumHitboxType.BODY, -4F, 0F, -2F, 8F, 24F, 4F);
        SpeciesBody species = new SpeciesBody(2F, 1.9F, true, List.of(box), SpeciesProportions.STANDARD);

        assertEquals(species, keys("Name Droid").applyTo(species));

        SpeciesBody resized = keys("BodyHeight 1").applyTo(species);
        assertEquals(0.95F, resized.eyeHeight(), EPSILON);
        assertTrue(resized.realHeight());
        assertTrue(resized.hitboxes().isEmpty());

        assertFalse(keys("RealHeight False").applyTo(species).realHeight());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BodyHeight 0", "BodyHeight -1", "BodyHeight 100", "BodyHeight NaN"})
    void anImpossibleHeightIsIgnored(String line)
    {
        assertSame(SpeciesBody.STANDARD, keys(line).applyTo(SpeciesBody.STANDARD));
    }

    @Test
    void hitBoxesAreGivenInThePixelsOfAModel()
    {
        List<SpeciesHitbox> boxes = keys("BodyHitbox Head -4 8 -4 8 8 8", "BodyHitbox leftarm 4 10 -1 2 8 2").hitboxes();

        assertEquals(List.of(EnumHitboxType.HEAD, EnumHitboxType.LEFTARM), boxes.stream().map(SpeciesHitbox::part).toList());
        assertEquals(HumanoidBody.PLAYER_SCALE, boxes.get(0).top(), EPSILON);
    }

    @ParameterizedTest
    @ValueSource(strings = {"BodyHitbox Head 0 0 0 1 1", "BodyHitbox Tail 0 0 0 1 1 1", "BodyHitbox Head 0 0 0 0 1 1", "BodyHitbox Head x 0 0 1 1 1", "BodyHitbox Head NaN 0 0 1 1 1"})
    void anUnreadableHitBoxIsLeftOut(String line)
    {
        assertTrue(keys(line).hitboxes().isEmpty());
    }

    private static SpeciesBodyKeys keys(String... lines)
    {
        return SpeciesBodyKeys.read(new TypeFile("body", EnumType.ARMOR, new ContentPack("test", Path.of("build", "test-packs", "species-body")), List.of(lines)), "BodyHeight",
            "BodyEyeHeight");
    }
}
