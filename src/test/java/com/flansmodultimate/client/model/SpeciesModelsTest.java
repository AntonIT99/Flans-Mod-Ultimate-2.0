package com.flansmodultimate.client.model;

import com.flansmod.client.model.ModelCustomArmour;
import com.flansmod.client.model.speciestest.ModelTestCrawler;
import com.flansmod.client.model.speciestest.ModelTestHorns;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.species.SpeciesBody;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.*;

/** One humanoid species with extra parts and one with a body of its own, as a pack would bring them. */
class SpeciesModelsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void onlyAModelOfAnotherShapeIsTheWholeBody()
    {
        ModelCustomArmour horns = new ModelTestHorns();
        ModelCustomArmour crawler = new ModelTestCrawler();
        SpeciesType horned = species("Horns", false);
        SpeciesType crawling = species("Crawler", true);
        LivingEntity entity = mock(LivingEntity.class);
        try (var models = mockStatic(ModelCache.class); var species = mockStatic(Species.class))
        {
            models.when(() -> ModelCache.getOrLoadSpeciesModel(horned, false)).thenReturn(horns);
            models.when(() -> ModelCache.getOrLoadSpeciesModel(crawling, false)).thenReturn(crawler);
            ModelCustomArmour women = new ModelTestHorns();
            models.when(() -> ModelCache.getOrLoadSpeciesModel(horned, true)).thenReturn(women);
            assertSame(women, SpeciesModels.getModel(horned, true));
            assertSame(horns, SpeciesModels.getModel(horned, false));
            assertNull(SpeciesModels.getModel(species("", false), false));

            species.when(() -> Species.of(entity)).thenReturn(new BodyState(horned, "", SpeciesBody.STANDARD, null));
            assertNull(SpeciesModels.getFreeBody(entity));
            species.when(() -> Species.of(entity)).thenReturn(new BodyState(crawling, "", SpeciesBody.STANDARD, null));
            assertSame(crawler, SpeciesModels.getFreeBody(entity));
        }
    }

    @Test
    void aHeldItemGoesToTheHandOfTheModel()
    {
        ModelCustomArmour crawler = new ModelTestCrawler();
        crawler.young = false;
        LivingEntity entity = mock(LivingEntity.class);
        when(entity.getMainArm()).thenReturn(HumanoidArm.RIGHT);
        HumanoidModel<LivingEntity> player = new HumanoidModel<>(HumanoidModel.createMesh(CubeDeformation.NONE, 0F).getRoot().bake(64, 64));
        player.young = false;
        try (var models = mockStatic(SpeciesModels.class); var animations = mockStatic(EquipmentAnimationSupport.class))
        {
            models.when(() -> SpeciesModels.getFreeBody(entity)).thenReturn(crawler);
            PoseStack held = new PoseStack();
            player.translateToHand(HumanoidArm.RIGHT, held);
            ArmorHands.follow(held, new Matrix4f(), new Matrix3f(), player, entity, HumanoidArm.RIGHT);

            PoseStack expected = new PoseStack();
            crawler.translateToModelHand(expected, HumanoidArm.RIGHT);
            assertTrue(expected.last().pose().getTranslation(new Vector3f()).distance(held.last().pose().getTranslation(new Vector3f())) < 0.0001F);
            animations.verify(() -> EquipmentAnimationSupport.armorPoseSteps(any(), any()));
        }
    }

    @Test
    void firstPersonShowsTheArmAndNothingElse()
    {
        RecordingArms crawler = new RecordingArms();
        HumanoidModel<LivingEntity> player = new HumanoidModel<>(HumanoidModel.createMesh(CubeDeformation.NONE, 0F).getRoot().bake(64, 64));
        player.rightArm.xRot = 0.25F;
        crawler.bendForearm(1F);
        crawler.renderArm(HumanoidArm.RIGHT, player.rightArm, new PoseStack(), mock(VertexConsumer.class, RETURNS_SELF), 0, 0, EnumRenderPass.DEFAULT);

        assertEquals(1, crawler.drawn);
        assertEquals(0.25F, crawler.rightArm.xRot);
        assertEquals(0F, crawler.forearmBend());
    }

    @Test
    void theArmOfAnotherBodyLiesWhereThePlayersIs()
    {
        // Its boxes are far from the shoulder of a player: x -2 to 0, y 12 to 22, z -9 to -7
        ModelCustomArmour crawler = new ModelTestCrawler();
        crawler.setAttachment(null, 1F);
        PoseStack pose = new PoseStack();
        crawler.fitToPlayerArm(HumanoidArm.RIGHT, pose);

        Vector3f hand = pose.last().pose().transformPosition(new Vector3f(-1F, 22F, -8F).div(16F)).mul(16F);
        Vector3f shoulder = pose.last().pose().transformPosition(new Vector3f(-1F, 12F, -8F).div(16F)).mul(16F);
        assertTrue(hand.distance(-1F, 10F, 0F) < 0.001F, hand::toString);
        assertTrue(shoulder.distance(-1F, -2F, 0F) < 0.001F, shoulder::toString);
    }

    @Test
    void aModelWithoutAnArmIsNotMoved()
    {
        PoseStack pose = new PoseStack();
        new ModelTestCrawler().fitToPlayerArm(HumanoidArm.LEFT, pose);
        assertEquals(new Matrix4f(), pose.last().pose());
    }

    private static class RecordingArms extends ModelTestCrawler
    {
        private int drawn;

        private void bendForearm(float angle)
        {
            rightForearm.xRot = angle;
        }

        private float forearmBend()
        {
            return rightForearm.xRot;
        }

        @Override
        @SuppressWarnings("java:S107")
        public void render(ModelRendererTurbo[] models, ModelPart bodyPart, PoseStack poseStack,
            VertexConsumer pBuffer, int packedLight, int packedOverlay, float pRed, float pGreen, float pBlue, float pAlpha, float scale, EnumRenderPass renderPass)
        {
            assertSame(rightArmModel, models);
            assertSame(rightArm, bodyPart);
            drawn++;
        }
    }

    private static SpeciesType species(String model, boolean free)
    {
        SpeciesType type = mock(SpeciesType.class);
        when(type.getModelClassName(anyBoolean())).thenReturn(model);
        when(type.getModelScale()).thenReturn(1F);
        when(type.isFreeBody()).thenReturn(free);
        when(type.isHumanoidBody()).thenReturn(!free);
        return type;
    }
}
