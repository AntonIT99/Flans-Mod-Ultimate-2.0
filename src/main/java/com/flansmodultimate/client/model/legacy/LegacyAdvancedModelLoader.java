package com.flansmodultimate.client.model.legacy;

/** Stands in for Forge 1.7.10's {@code AdvancedModelLoader}; the mesh itself is read on its first draw. */
public final class LegacyAdvancedModelLoader
{
    private LegacyAdvancedModelLoader()
    {}

    public static LegacyModelCustom loadModel(LegacyResourceLocation location)
    {
        return new LegacyObjModel(location);
    }
}
