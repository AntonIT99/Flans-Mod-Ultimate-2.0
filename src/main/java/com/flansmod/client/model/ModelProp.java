package com.flansmod.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.model.ModelBase;

/** Model of a prop. After {@link #flipAll()} its origin is the middle of the block's floor and its y axis points up. */
@SuppressWarnings("java:S1104") // Model classes of content packs fill the public array.
public class ModelProp extends ModelBase
{
    public ModelRendererTurbo[] propModel = new ModelRendererTurbo[0];

    public void flipAll()
    {
        for (ModelRendererTurbo part : propModel)
        {
            part.doMirror(false, true, true);
            part.setRotationPoint(part.rotationPointX, -part.rotationPointY, -part.rotationPointZ);
        }
    }

    public void translateAll(float x, float y, float z)
    {
        for (ModelRendererTurbo part : propModel)
        {
            part.rotationPointX += x;
            part.rotationPointY += y;
            part.rotationPointZ += z;
        }
    }
}
