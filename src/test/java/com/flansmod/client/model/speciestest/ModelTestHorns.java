package com.flansmod.client.model.speciestest;

import com.flansmod.client.model.ModelCustomArmour;
import com.flansmod.client.tmt.ModelRendererTurbo;

/** The extra parts of a humanoid test species: horns on the head and a spike on the right arm. */
public class ModelTestHorns extends ModelCustomArmour
{
    public ModelTestHorns()
    {
        headModel = new ModelRendererTurbo[]{new ModelRendererTurbo(this, 0, 0, 64, 32)};
        headModel[0].addBox(-3F, -10F, -1F, 6, 2, 2);
        rightArmModel = new ModelRendererTurbo[]{new ModelRendererTurbo(this, 0, 8, 64, 32)};
        rightArmModel[0].addBox(-4F, 0F, -1F, 1, 4, 2);
    }
}
