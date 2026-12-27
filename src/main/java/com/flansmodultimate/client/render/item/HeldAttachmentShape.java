package com.flansmodultimate.client.render.item;

import com.flansmod.client.model.ModelAttachment;
import com.flansmod.client.tmt.ModelRendererTurbo;
import org.joml.Vector3f;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * The part of an attachment model that is drawn when the attachment is an item of its own rather than mounted on a gun.
 *
 * <p>
 * Attachment models are placed for the gun they belong to, often far from their origin, so an item is centred on its
 * measured bounds. The parts of a switched-on attachment are left out, and so are the laser beams that older packs
 * built into the body of the model.
 *
 * @param parts
 *            the parts to draw
 * @param center
 *            the centre of these parts, in blocks before {@code ModelScale}
 * @param length
 *            their longest side, in blocks before {@code ModelScale}; 0 when there is nothing to draw
 */
public record HeldAttachmentShape(List<ModelRendererTurbo> parts, Vector3f center, float length)
{
    /** Attachments keep their real size between these limits, in blocks */
    static final float MIN_SIZE = 0.25F;
    static final float MAX_SIZE = 1F;
    /** Packs shrink a model to almost nothing for attachments that only remove a part of the gun */
    private static final float INVISIBLE_SIZE = 0.02F;

    private static final double PIXELS_PER_BLOCK = 16D;

    /** Beams are at least this many times as long as they are thick; bayonets and the wires of stocks stay below 35. */
    private static final double BEAM_SLENDERNESS = 60D;
    private static final double GLOWING_BEAM_SLENDERNESS = 20D;
    /** Rails and rods can be as slender as a beam, but only a beam leaves the body behind */
    private static final double BEAM_SHARE_AHEAD = 0.6D;
    private static final double BEAM_BODY_LENGTHS = 1.5D;

    public static HeldAttachmentShape of(ModelAttachment model)
    {
        List<MeasuredPart> measured = new ArrayList<>();
        for (ModelRendererTurbo part : model.getAttachmentModel())
        {
            double[] bounds = part == null ? null : part.restBounds();
            if (bounds != null)
                measured.add(new MeasuredPart(part, bounds));
        }
        removeBeams(measured);

        if (measured.isEmpty())
            return new HeldAttachmentShape(List.of(), new Vector3f(), 0F);

        double[] min = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
        double[] max = {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (MeasuredPart part : measured)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                min[axis] = Math.min(min[axis], part.bounds[axis]);
                max[axis] = Math.max(max[axis], part.bounds[axis + 3]);
            }
        }

        double longest = Math.max(max[0] - min[0], Math.max(max[1] - min[1], max[2] - min[2]));
        Vector3f center = new Vector3f(middle(min[0], max[0]), middle(min[1], max[1]), middle(min[2], max[2]));
        return new HeldAttachmentShape(measured.stream().map(MeasuredPart::part).toList(), center, (float) (longest / PIXELS_PER_BLOCK));
    }

    private static float middle(double min, double max)
    {
        return (float) ((min + max) / 2D / PIXELS_PER_BLOCK);
    }

    private static void removeBeams(List<MeasuredPart> parts)
    {
        double bodyBack = Double.POSITIVE_INFINITY;
        double bodyFront = Double.NEGATIVE_INFINITY;
        for (MeasuredPart part : parts)
        {
            if (!part.isSlender())
            {
                bodyBack = Math.min(bodyBack, part.bounds[0]);
                bodyFront = Math.max(bodyFront, part.bounds[3]);
            }
        }
        if (bodyFront < bodyBack)
            return;

        double front = bodyFront;
        double bodyLength = bodyFront - bodyBack;
        parts.removeIf(part -> part.isSlender() && part.length() >= BEAM_BODY_LENGTHS * bodyLength && part.bounds[3] - front >= BEAM_SHARE_AHEAD * part.length());
    }

    /** The drawn length of the longest side in blocks, or 0 when the attachment has nothing to show as an item. */
    public float drawnSize(float modelScale)
    {
        float size = length * Math.abs(modelScale);
        return size < INVISIBLE_SIZE ? 0F : Mth.clamp(size, MIN_SIZE, MAX_SIZE);
    }

    private record MeasuredPart(ModelRendererTurbo part, double[] bounds)
    {
        double length()
        {
            return bounds[3] - bounds[0];
        }

        boolean isSlender()
        {
            boolean glowing = part.glow || part.glowAdditive || part.glowNoDepthWrite;
            double thickness = Math.max(bounds[4] - bounds[1], bounds[5] - bounds[2]);
            return length() > 0D && length() >= thickness * (glowing ? GLOWING_BEAM_SLENDERNESS : BEAM_SLENDERNESS);
        }
    }
}
