package com.flansmodultimate.client.model.legacy;

/** Stands in for Forge 1.7.10's {@code IModelCustom}: a mesh whose named groups a legacy model draws one by one. */
public interface LegacyModelCustom
{
    String getType();

    void renderAll();

    void renderOnly(String... groupNames);

    void renderPart(String partName);

    void renderAllExcept(String... excludedGroupNames);
}
