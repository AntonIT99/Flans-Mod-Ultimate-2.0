package com.flansmodultimate.client.model;

import com.flansmod.client.model.ModelDriveable;
import com.flansmod.client.tmt.ModelRendererTurbo;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.ArrayUtils;

import java.lang.reflect.Field;

/** Joins the model of an attachment into that of the vehicle that carries it. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class MountedModelParts
{
    /**
     * Adds every part group of an attachment's model to the group of the same name in the vehicle's model, so that a skirt is
     * drawn, tinted and shot off as a skirt of the vehicle. Groups the vehicle's kind of model does not have are left out.
     *
     * @param vehicle
     *            a model of its own, which no vehicle without the attachment is drawn with
     */
    static void join(ModelDriveable vehicle, ModelDriveable attachment)
    {
        for (Class<?> level = attachment.getClass(); level != null && ModelDriveable.class.isAssignableFrom(level); level = level.getSuperclass())
        {
            if (!level.isInstance(vehicle))
                continue;
            for (Field group : level.getDeclaredFields())
            {
                if (group.getType() == ModelRendererTurbo[].class)
                    joinGroup(group, vehicle, attachment);
            }
        }
    }

    @SuppressWarnings("java:S3011") // Only public groups that a model class declares are written, no access is forced
    private static void joinGroup(Field group, ModelDriveable vehicle, ModelDriveable attachment)
    {
        try
        {
            ModelRendererTurbo[] added = (ModelRendererTurbo[]) group.get(attachment);
            if (ArrayUtils.isEmpty(added))
                return;
            group.set(vehicle, ArrayUtils.addAll((ModelRendererTurbo[]) group.get(vehicle), added));
            for (ModelRendererTurbo part : added)
            {
                if (part != null)
                    vehicle.addModelBox(part);
            }
        }
        catch (IllegalAccessException e)
        {
            throw new IllegalStateException("The part groups of driveable models are public", e);
        }
    }
}
