package com.flansmod.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.model.ModelBase;

/** Model of a prop. After {@link #flipAll()} its origin is the middle of the block's floor and its y axis points up. */
@SuppressWarnings("java:S1104") // Model classes of content packs fill the public array.
public class ModelProp extends ModelBase
{
    public ModelRendererTurbo[] propModel = new ModelRendererTurbo[0];

    /** Fluids and glass show the parts behind them. */
    @Override
    public boolean isSolidDrawnFirst()
    {
        return true;
    }

    /**
     * Moves the parts of the model that are in motion. Called before each prop is drawn, after {@link #flipAll()} has run.
     * All props of a type share one model, so every part that moves must be set each time.
     *
     * @param time
     *            ticks with fractions; props at different places are at different times
     */
    @SuppressWarnings("java:S1186") // Most props stand still.
    public void animate(float time)
    {
    }

    /**
     * Moves the leaves of a door. Called before each door is drawn, after {@link #animate(float)}; like there, every part that moves must be set each time.
     *
     * @param openness
     *            from 0 for a closed door to 1 for an open one
     */
    @SuppressWarnings("java:S1186") // Most props are no doors.
    public void open(float openness)
    {
    }

    /** Turns the parts from {@code first} to {@code last} around their rotation points; angles in degrees. */
    protected void turnParts(int first, int last, float x, float y, float z)
    {
        for (int i = first; i <= last; i++)
        {
            propModel[i].rotateAngleX = (float) Math.toRadians(x);
            propModel[i].rotateAngleY = (float) Math.toRadians(y);
            propModel[i].rotateAngleZ = (float) Math.toRadians(z);
        }
    }

    /** Puts the rotation points of the parts from {@code first} to {@code last} at a height, in sixteenths of a block above the floor. */
    protected void liftParts(int first, int last, float height)
    {
        for (int i = first; i <= last; i++)
            propModel[i].rotationPointY = height;
    }

    /** Puts the rotation points of the parts from {@code first} to {@code last} at a distance to the right of the block's middle, in sixteenths of a block. */
    protected void shiftParts(int first, int last, float x)
    {
        for (int i = first; i <= last; i++)
            propModel[i].rotationPointX = x;
    }

    /** Shows or hides the parts from {@code first} to {@code last}, such as a blinking light. */
    protected void showParts(int first, int last, boolean shown)
    {
        for (int i = first; i <= last; i++)
            propModel[i].showModel = shown;
    }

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
