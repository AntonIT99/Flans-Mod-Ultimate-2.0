package com.flansmodultimate.client.model;

import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.species.SpeciesBody;
import com.flansmodultimate.common.species.SpeciesProportions;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.world.entity.LivingEntity;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class SpeciesPoseTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aSharedModelIsChangedForOneEntityOnly()
    {
        HumanoidModel<LivingEntity> model = new HumanoidModel<>(HumanoidModel.createMesh(CubeDeformation.NONE, 0F).getRoot().bake(64, 64));
        SpeciesPose pose = new SpeciesPose(model);
        LivingEntity lizard = mock(LivingEntity.class);
        LivingEntity human = mock(LivingEntity.class);
        SpeciesProportions proportions = SpeciesProportions.read(new TypeFile("pose", EnumType.SPECIES, new ContentPack("test", Path.of("build", "test-packs", "species-pose")),
            List.of("PartScale Head 1.5 1.5 1.5", "PartOffset Head 1 -2 0", "PartScale RightArm 1 1.2 1")));
        BodyState state = new BodyState(null, "", new SpeciesBody(SpeciesBody.PLAYER_HEIGHT, SpeciesBody.PLAYER_EYE_HEIGHT, false, List.of(), proportions), null);
        float armHeight = model.rightArm.y;
        try (var species = mockStatic(Species.class))
        {
            species.when(() -> Species.of(lizard)).thenReturn(state);
            species.when(() -> Species.of(human)).thenReturn(BodyState.HUMAN);
            // Drawn many times over, as a model is, it must not grow.
            for (int frame = 0; frame < 3; frame++)
            {
                pose.reset();
                pose.apply(lizard);
                assertEquals(1.5F, model.head.xScale);
                assertEquals(1F, model.head.x);
                assertEquals(-2F, model.head.y);
                assertEquals(1.5F, model.hat.yScale);
                assertEquals(-2F, model.hat.y);
                assertEquals(1.2F, model.rightArm.yScale);
                assertEquals(armHeight, model.rightArm.y);
            }
            pose.reset();
            pose.apply(human);
        }
        assertEquals(1F, model.head.xScale);
        assertEquals(0F, model.head.x);
        assertEquals(0F, model.head.y);
        assertEquals(1F, model.hat.yScale);
        assertEquals(1F, model.rightArm.yScale);
    }
}
