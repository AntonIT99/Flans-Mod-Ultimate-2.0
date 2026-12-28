package com.flansmodultimate.common.types;

import com.flansmod.common.vector.Vector3f;
import lombok.Getter;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

import java.util.Arrays;

import static com.flansmodultimate.util.TypeReaderUtils.*;

/** A decorative block with a 3D model, such as furniture, sandbags, barbed wire or a wall poster. */
@Getter
@NoArgsConstructor
public class PropType extends InfoType
{
    /** Whether the prop shows its 3D model, or is an ordinary block textured with its icon. */
    public enum Shape
    {
        MODEL, CUBE, STAIRS, SLAB
    }

    /** What the prop is made of: its sounds and its colour on maps. */
    public enum Material
    {
        STONE, WOOD, METAL, CLOTH, SAND, GRAVEL, GLASS, GRASS
    }

    /** What the prop needs to stay in place. */
    public enum Mount
    {
        FREE, FLOOR, WALL
    }

    private static final float MIN_COORDINATE = -16F;
    private static final float MAX_COORDINATE = 32F;

    private Shape shape = Shape.MODEL;
    private Material material = Material.STONE;
    private Mount mount = Mount.FREE;
    private float hardness = 2F;
    private float blastResistance = 2F;
    private int lightLevel;
    private boolean solid = true;
    /** Two opposite corners in sixteenths of a block, for a prop placed by a player looking north. */
    private float[] hitbox = {0F, 0F, 0F, 16F, 16F, 16F};
    private float contactDamage;
    /** Share of their speed that living entities lose inside the prop, from 0 to 1. */
    private float contactSlowdown;
    private boolean crushable;
    /** Moves the model from the middle of the block's floor, in blocks, for a prop placed by a player looking north. */
    private Vector3f modelOffset = new Vector3f();
    /** Turns the model around its vertical axis, in degrees. */
    private float modelRotation;

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);

        shape = readValue("Shape", shape, Shape.class, file);
        material = readValue("Material", material, Material.class, file);
        mount = readValue("Mount", mount, Mount.class, file);
        hardness = readValue("Hardness", hardness, file);
        blastResistance = Math.max(0F, readValue("BlastResistance", Math.max(0F, hardness), file));
        lightLevel = Mth.clamp(readValue("LightLevel", lightLevel, file), 0, 15);
        solid = readValue("Solid", solid, file);
        readFloatValues("Hitbox", file, hitbox.length).ifPresent(values -> readHitbox(values, file));
        contactDamage = Math.max(0F, readValue("ContactDamage", contactDamage, file));
        contactSlowdown = Mth.clamp(readValue("ContactSlowdown", contactSlowdown, file), 0F, 1F);
        crushable = readValue("Crushable", crushable, file);
        modelOffset = readVector("ModelOffset", modelOffset, file);
        modelRotation = readValue("ModelRotation", modelRotation, file);
    }

    private void readHitbox(float[] values, TypeFile file)
    {
        float[] box = Arrays.copyOf(values, hitbox.length);
        for (int i = 0; i < box.length; i++)
            box[i] = Mth.clamp(box[i], MIN_COORDINATE, MAX_COORDINATE);
        // The comparison is negated so that NaN is rejected too.
        if (!(box[0] < box[3] && box[1] < box[4] && box[2] < box[5]))
            logError("Hitbox needs a lower corner followed by a higher corner", file);
        else
            hitbox = box;
    }
}
