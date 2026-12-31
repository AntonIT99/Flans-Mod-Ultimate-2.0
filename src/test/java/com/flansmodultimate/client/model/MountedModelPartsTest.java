package com.flansmodultimate.client.model;

import com.flansmod.client.model.ModelPlane;
import com.flansmod.client.model.ModelVehicle;
import com.flansmod.client.tmt.ModelRendererTurbo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MountedModelPartsTest
{
    private static ModelRendererTurbo[] parts(ModelVehicle model, int count)
    {
        ModelRendererTurbo[] parts = new ModelRendererTurbo[count];
        for (int i = 0; i < count; i++)
            parts[i] = new ModelRendererTurbo(model, 0, 0, 64, 64);
        return parts;
    }

    @Test
    void theGroupsOfAnAttachmentJoinTheSameGroupsOfTheVehicle()
    {
        ModelVehicle tank = new ModelVehicle();
        tank.bodyModel = parts(tank, 2);
        ModelVehicle skirts = new ModelVehicle();
        skirts.bodyModel = parts(skirts, 1);
        skirts.leftSkirtModel = parts(skirts, 3);
        MountedModelParts.join(tank, skirts);
        assertEquals(3, tank.bodyModel.length);
        assertSame(skirts.bodyModel[0], tank.bodyModel[2]);
        assertArrayEquals(skirts.leftSkirtModel, tank.leftSkirtModel);
        assertEquals(0, tank.rightSkirtModel.length);
        assertEquals(1, skirts.bodyModel.length, "the attachment's model stays as it is");
    }

    @Test
    void anotherKindOfVehicleTakesOnlyTheGroupsItKnows()
    {
        ModelPlane plane = new ModelPlane();
        ModelVehicle skirts = new ModelVehicle();
        skirts.bodyModel = parts(skirts, 1);
        skirts.leftSkirtModel = parts(skirts, 1);
        assertDoesNotThrow(() -> MountedModelParts.join(plane, skirts));
        assertArrayEquals(skirts.bodyModel, plane.bodyModel);
    }
}
