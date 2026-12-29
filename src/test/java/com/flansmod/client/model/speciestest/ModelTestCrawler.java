package com.flansmod.client.model.speciestest;

import com.flansmod.client.model.ModelCustomArmour;
import com.flansmod.client.tmt.ModelRendererTurbo;
import org.joml.Vector3f;

import net.minecraft.world.entity.LivingEntity;

/** The whole body of a test species that is not shaped as a player: low, long, and with an arm that has an elbow. */
public class ModelTestCrawler extends ModelCustomArmour
{
    public static final Vector3f SHOULDER = new Vector3f(-6F, 14F, -8F);

    public ModelTestCrawler()
    {
        bodyModel = new ModelRendererTurbo[]{new ModelRendererTurbo(this, 0, 0, 64, 64)};
        bodyModel[0].addBox(-6F, 12F, -10F, 12, 8, 20);
        rightArmModel = new ModelRendererTurbo[]{new ModelRendererTurbo(this, 0, 32, 64, 64)};
        rightArmModel[0].addBox(-2F, 12F, -9F, 2, 5, 2);
        rightForearmModel = new ModelRendererTurbo[]{new ModelRendererTurbo(this, 0, 40, 64, 64)};
        rightForearmModel[0].addBox(-2F, 17F, -9F, 2, 5, 2);
    }

    @Override
    public boolean hasOwnPose()
    {
        return true;
    }

    @Override
    protected void poseUpperBody(LivingEntity wearer)
    {
        attachToBody(rightArm, SHOULDER);
    }
}
