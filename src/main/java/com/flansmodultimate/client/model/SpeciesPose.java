package com.flansmodultimate.client.model;

import com.flansmodultimate.api.entity.HumanoidBody;
import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.species.SpeciesProportions;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Gives a humanoid model the proportions of the species it is posed for. A model is shared by every entity of its kind and
 * nothing else resets the size and the sideways place of its parts, so what one entity changed is taken back before the next one is posed.
 */
public final class SpeciesPose
{
    private static final int VALUES = 6;

    private final List<ModelPart> parts;
    private final ModelPart hat;
    private final float[] before;
    private boolean changed;

    public SpeciesPose(HumanoidModel<?> model)
    {
        parts = List.of(model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg);
        hat = model.hat;
        before = new float[parts.size() * VALUES];
    }

    /** Takes back what the last entity changed. Call before the model is posed. */
    public void reset()
    {
        if (!changed)
            return;
        changed = false;
        int i = 0;
        for (ModelPart part : parts)
        {
            part.x = before[i++];
            part.y = before[i++];
            part.z = before[i++];
            part.xScale = before[i++];
            part.yScale = before[i++];
            part.zScale = before[i++];
        }
        hat.copyFrom(parts.get(0));
    }

    /** Changes the parts of the model, which must have been posed for the entity. */
    public void apply(LivingEntity entity)
    {
        BodyState state = Species.of(entity);
        SpeciesProportions proportions = state.body().proportions();
        if (proportions.isStandard())
            return;
        List<HumanoidBody.Part> changes = proportions.parts();
        int i = 0;
        for (int index = 0; index < changes.size(); index++)
        {
            ModelPart part = parts.get(index);
            HumanoidBody.Part change = changes.get(index);
            before[i++] = part.x;
            before[i++] = part.y;
            before[i++] = part.z;
            before[i++] = part.xScale;
            before[i++] = part.yScale;
            before[i++] = part.zScale;
            part.x += change.offsetX();
            part.y += change.offsetY();
            part.z += change.offsetZ();
            part.xScale *= change.scaleX();
            part.yScale *= change.scaleY();
            part.zScale *= change.scaleZ();
        }
        hat.copyFrom(parts.get(0));
        changed = true;
    }
}
