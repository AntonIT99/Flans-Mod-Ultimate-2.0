package com.flansmodultimate.common.item;

import com.flansmodultimate.common.types.PackBlockType;

/** Item of a prop with {@code HeldModel True}: a 3D model in the hand and on the ground, its icon elsewhere. */
public class PropItem extends PackBlockItem implements ICustomRendereredItem<PackBlockType>
{
    public PropItem(PackBlockType configType)
    {
        super(configType);
    }

    @Override
    public boolean useCustomRendererInHand()
    {
        return true;
    }

    @Override
    public boolean useCustomRendererOnGround()
    {
        return true;
    }

    @Override
    public boolean useCustomRendererInFrame()
    {
        return false;
    }

    @Override
    public boolean useCustomRendererInGui()
    {
        return false;
    }
}
