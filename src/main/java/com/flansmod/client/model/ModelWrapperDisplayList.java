package com.flansmod.client.model;

import com.flansmodultimate.client.model.legacy.LegacyModelCustom;
import com.flansmodultimate.client.model.legacy.LegacyObjModel;

/**
 * The Soviet Flan's Mod wrapper that compiled a Wavefront mesh into display lists. Meshes are written to the frame's
 * buffers now, so it only passes the draws on.
 */
public class ModelWrapperDisplayList implements LegacyModelCustom
{
    private final LegacyObjModel model;

    public ModelWrapperDisplayList(LegacyObjModel model)
    {
        this.model = model;
    }

    @Override
    public String getType()
    {
        return model.getType();
    }

    @Override
    public void renderAll()
    {
        model.renderAll();
    }

    @Override
    public void renderOnly(String... groupNames)
    {
        model.renderOnly(groupNames);
    }

    @Override
    public void renderPart(String partName)
    {
        model.renderPart(partName);
    }

    @Override
    public void renderAllExcept(String... excludedGroupNames)
    {
        model.renderAllExcept(excludedGroupNames);
    }
}
