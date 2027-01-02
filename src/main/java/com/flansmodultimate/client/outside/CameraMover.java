package com.flansmodultimate.client.outside;

/** Internal bridge into the vanilla camera, to look from another place for a moment. Render thread. */
public interface CameraMover
{
    CameraPose flansmodultimatePose();

    void flansmodultimateMoveTo(CameraPose pose);
}
