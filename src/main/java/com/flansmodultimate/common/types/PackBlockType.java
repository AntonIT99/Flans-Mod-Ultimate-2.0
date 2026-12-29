package com.flansmodultimate.common.types;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.ParticleEmitter;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static com.flansmodultimate.util.TypeReaderUtils.*;

/** A block of a content pack: an ordinary building block, stairs, a slab, or a prop with a 3D model such as furniture or barbed wire. */
@Getter
@NoArgsConstructor
public class PackBlockType extends BlockType
{
    /** Whether the block shows its 3D model or has the shape and block model of an ordinary block. */
    public enum Shape
    {
        MODEL, CUBE, STAIRS, SLAB
    }

    /** What the block is made of: the defaults for its sounds, its colour on maps, its tool and its note block instrument. */
    public enum Material
    {
        STONE, WOOD, METAL, CLOTH, SAND, GRAVEL, GLASS, GRASS
    }

    /** What the block needs to stay in place. */
    public enum Mount
    {
        FREE, FLOOR, WALL
    }

    /** How a full block turns when it is placed: never, along the clicked axis like a log, or with its front to the placer like a furnace. */
    public enum Orientation
    {
        NONE, AXIS, HORIZONTAL
    }

    /** How the texture of the block is drawn: opaque, with holes, or see-through. */
    public enum RenderLayer
    {
        SOLID, CUTOUT, TRANSLUCENT
    }

    /** The tool that mines the block fastest. */
    public enum Tool
    {
        NONE, PICKAXE, AXE, SHOVEL, HOE
    }

    /** The worst tool material that can mine the block. */
    public enum ToolTier
    {
        WOOD, STONE, IRON, DIAMOND
    }

    /** What a piston does to the block. */
    public enum Piston
    {
        MOVE, PUSH, BREAK, BLOCK
    }

    private static final float MIN_COORDINATE = -16F;
    private static final float MAX_COORDINATE = 32F;
    private static final int MAX_BURN_ODDS = 300;

    private Shape shape = Shape.CUBE;
    private Orientation orientation = Orientation.NONE;
    private RenderLayer renderLayer = RenderLayer.SOLID;
    /** Side that faces the placer, for a block with {@link Orientation#HORIZONTAL}. */
    @Nullable
    private String frontTextureName;
    /** Texture without the frame, for a block that forms one surface with blocks of its own kind beside it; the frame is the outer pixel of the side texture. */
    @Nullable
    private String connectedTextureName;
    /** Textures of the pixels that keep their full brightness in the dark, drawn over the texture of the same face; for a {@link Shape#CUBE}. */
    @Nullable
    private String topGlowTextureName;
    @Nullable
    private String bottomGlowTextureName;
    @Nullable
    private String sideGlowTextureName;
    @Nullable
    private String frontGlowTextureName;
    /** Skin with the pixels of a 3D model that keep their full brightness in the dark, drawn over the usual skin. */
    @Nullable
    private String glowTextureName;
    @Nullable
    private ResourceLocation glowTexture;
    /** Drawn at full brightness whatever the light around it. */
    private boolean emissive;

    private Material material = Material.STONE;
    /** Minecraft block whose sounds the block takes instead of those of its material. */
    @Nullable
    private Block soundSource;
    /** Minecraft block whose map colour the block takes instead of that of its material. */
    @Nullable
    private Block mapColourSource;
    @Nullable
    private NoteBlockInstrument instrument;

    private Mount mount = Mount.FREE;
    private float hardness = 2F;
    private float blastResistance = 2F;
    private int lightLevel;
    private boolean solid = true;

    private Tool tool = Tool.NONE;
    private ToolTier toolTier = ToolTier.WOOD;
    /** Whether the block drops nothing unless it is mined with its tool. */
    private boolean toolRequired;
    /** Item that the block drops, or {@code null} for the block itself. */
    @Nullable
    private String droppedItem;
    private boolean dropless;
    private int minDrops = 1;
    private int maxDrops = 1;
    private int minExperience;
    private int maxExperience;

    private float slipperiness = 0.6F;
    private float speedFactor = 1F;
    private float jumpFactor = 1F;
    /** Share of the falling speed that a landing entity keeps upwards, from 0 to 1. */
    private float bounciness;
    /** Share of the usual fall damage that landing on the block deals. */
    private float fallDamage = 1F;
    private boolean falling;
    private boolean climbable;
    /** Chance that fire consumes the block. */
    private int flammability;
    /** Chance that the block catches fire from a fire beside it. */
    private int fireSpread;
    private Piston piston = Piston.MOVE;
    private int redstonePower;

    /** Two opposite corners in sixteenths of a block, for a prop placed by a player looking north. */
    private float[] hitbox = {0F, 0F, 0F, 16F, 16F, 16F};
    private float contactDamage;
    /** Share of their speed that living entities lose inside the block, from 0 to 1. */
    private float contactSlowdown;
    private boolean crushable;
    /** Moves the model from the middle of the block's floor, in blocks, for a prop placed by a player looking north. */
    private Vector3f modelOffset = new Vector3f();
    /** Turns the model around its vertical axis, in degrees. */
    private float modelRotation;
    /** Particles of a 3D model; places are in blocks from the lower north-west corner of the block, for a prop placed by a player looking north. */
    private final List<ParticleEmitter> emitters = new ArrayList<>();

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);

        shape = readValue("Shape", StringUtils.isBlank(modelName) ? Shape.CUBE : Shape.MODEL, Shape.class, file);
        orientation = readValue("Orientation", orientation, Orientation.class, file);
        renderLayer = readValue("RenderLayer", renderLayer, RenderLayer.class, file);
        frontTextureName = readResource("FrontTexture", frontTextureName, file);
        connectedTextureName = readResource("ConnectedTexture", connectedTextureName, file);
        topGlowTextureName = readResource("TopGlowTexture", topGlowTextureName, file);
        bottomGlowTextureName = readResource("BottomGlowTexture", bottomGlowTextureName, file);
        sideGlowTextureName = readResource("SideGlowTexture", sideGlowTextureName, file);
        frontGlowTextureName = readResource("FrontGlowTexture", frontGlowTextureName, file);
        glowTextureName = readResource("GlowTexture", glowTextureName, file);
        emissive = readValue("Emissive", emissive, file);

        material = readValue("Material", material, Material.class, file);
        soundSource = readMinecraftBlock("Sounds", file);
        mapColourSource = readMinecraftBlock("MapColour", file);
        if (mapColourSource == null)
            mapColourSource = readMinecraftBlock("MapColor", file);
        instrument = readValue("Instrument", null, NoteBlockInstrument.class, file);

        mount = readValue("Mount", mount, Mount.class, file);
        hardness = readValue("Hardness", hardness, file);
        blastResistance = Math.max(0F, readValue("BlastResistance", Math.max(0F, hardness), file));
        lightLevel = Mth.clamp(readValue("LightLevel", lightLevel, file), 0, 15);
        solid = readValue("Solid", solid, file);

        tool = readValue("Tool", defaultTool(material), Tool.class, file);
        toolTier = readValue("ToolTier", toolTier, ToolTier.class, file);
        toolRequired = tool != Tool.NONE && readValue("ToolRequired", toolTier != ToolTier.WOOD, file);
        readDrops(file);
        readIntValues("Experience", file, 1).ifPresent(values ->
        {
            minExperience = Math.max(0, values[0]);
            maxExperience = Math.max(minExperience, values[values.length - 1]);
        });

        slipperiness = Mth.clamp(readValue("Slipperiness", slipperiness, file), 0F, 1F);
        speedFactor = Math.max(0F, readValue("SpeedFactor", speedFactor, file));
        jumpFactor = Math.max(0F, readValue("JumpFactor", jumpFactor, file));
        bounciness = Mth.clamp(readValue("Bounciness", bounciness, file), 0F, 1F);
        fallDamage = Math.max(0F, readValue("FallDamage", 1F - bounciness, file));
        falling = readValue("Falling", falling, file);
        climbable = readValue("Climbable", climbable, file);
        flammability = Mth.clamp(readValue("Flammability", flammability, file), 0, MAX_BURN_ODDS);
        fireSpread = Mth.clamp(readValue("FireSpread", fireSpread, file), 0, MAX_BURN_ODDS);
        piston = readValue("Piston", piston, Piston.class, file);
        redstonePower = Mth.clamp(readValue("RedstonePower", redstonePower, file), 0, 15);

        readFloatValues("Hitbox", file, hitbox.length).ifPresent(values -> readHitbox(values, file));
        contactDamage = Math.max(0F, readValue("ContactDamage", contactDamage, file));
        contactSlowdown = Mth.clamp(readValue("ContactSlowdown", contactSlowdown, file), 0F, 1F);
        crushable = readValue("Crushable", crushable, file);
        modelOffset = readVector("ModelOffset", modelOffset, file);
        modelRotation = readValue("ModelRotation", modelRotation, file);
        for (String[] values : readValuesInLines("AddEmitter", file).orElse(List.of()))
            readEmitter(values, file);
    }

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        glowTexture = StringUtils.isBlank(glowTextureName) ? null : loadTexture(glowTextureName, this);
    }

    /** Whether the block loses its frame towards blocks of its own kind, such as glass. */
    public boolean isConnected()
    {
        return shape == Shape.CUBE && orientation == Orientation.NONE && StringUtils.isNotBlank(connectedTextureName);
    }

    /** Whether any face of a building block has pixels that glow in the dark. */
    public boolean hasGlowingFaces()
    {
        return shape == Shape.CUBE && !StringUtils.isAllBlank(topGlowTextureName, bottomGlowTextureName, sideGlowTextureName, frontGlowTextureName);
    }

    /** Reads {@code <particle> <ticks> <x> <y> <z> [spreadX spreadY spreadZ [velocityX velocityY velocityZ]]}; lengths in sixteenths of a block. */
    private void readEmitter(String[] values, TypeFile file)
    {
        try
        {
            if (values.length != 5 && values.length != 8 && values.length != 11)
                throw new IllegalArgumentException("wrong number of values");
            emitters.add(new ParticleEmitter(values[0], Integer.parseInt(values[1]), emitterVector(values, 2), emitterVector(values, 5), emitterVector(values, 8), 0F, 1F, 0F, 1F,
                EnumDriveablePart.CORE));
        }
        catch (IllegalArgumentException e)
        {
            logError("AddEmitter needs a particle, the ticks between two of them and its place, optionally followed by the spread and the velocity", file);
        }
    }

    private static Vector3f emitterVector(String[] values, int first)
    {
        if (values.length <= first)
            return new Vector3f();
        return new Vector3f(Float.parseFloat(values[first]) / 16F, Float.parseFloat(values[first + 1]) / 16F, Float.parseFloat(values[first + 2]) / 16F);
    }

    private static Tool defaultTool(Material material)
    {
        return switch (material)
        {
            case STONE, METAL -> Tool.PICKAXE;
            case WOOD -> Tool.AXE;
            case SAND, GRAVEL, GRASS -> Tool.SHOVEL;
            case CLOTH, GLASS -> Tool.NONE;
        };
    }

    /** A block of Minecraft itself; those of other mods may not exist yet when content packs are read. */
    @Nullable
    private static Block readMinecraftBlock(String key, TypeFile file)
    {
        String value = readValue(key, null, file);
        if (value == null)
            return null;
        ResourceLocation id = ResourceLocation.tryParse(value.toLowerCase(Locale.ROOT));
        if (id != null && id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) && BuiltInRegistries.BLOCK.containsKey(id))
            return BuiltInRegistries.BLOCK.get(id);
        logError(key + " needs the ID of a Minecraft block, not '" + value + "'", file);
        return null;
    }

    private void readDrops(TypeFile file)
    {
        String[] values = readValues("Drops", file);
        if (values.length == 0)
            return;
        dropless = values[0].equalsIgnoreCase("None");
        droppedItem = dropless || values[0].equalsIgnoreCase("Self") ? null : values[0];
        try
        {
            if (values.length > 1)
            {
                minDrops = Math.max(0, Integer.parseInt(values[1]));
                maxDrops = Math.max(minDrops, Integer.parseInt(values[values.length > 2 ? 2 : 1]));
            }
        }
        catch (NumberFormatException e)
        {
            logError("Drops needs an item, optionally followed by the lowest and highest amount", file);
        }
    }

    public int rollDrops(RandomSource random)
    {
        return dropless ? 0 : Mth.nextInt(random, minDrops, maxDrops);
    }

    public int rollExperience(RandomSource random)
    {
        return Mth.nextInt(random, minExperience, maxExperience);
    }

    /** Whether the block's icon is drawn: as the flat item of a 3D model, or on the sides and every face that takes their texture. */
    public boolean isIconShown()
    {
        return shape == Shape.MODEL || StringUtils.isBlank(sideTextureName);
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
