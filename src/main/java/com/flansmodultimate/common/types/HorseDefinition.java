package com.flansmodultimate.common.types;

import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.platform.entity.EntityPlatform;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.horse.Markings;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Locale;

import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/** The {@code Horse} settings of a player class as its definition writes them, before items can be resolved. */
public record HorseDefinition(@Nullable Variant colour, @Nullable Markings markings, String armour, double health, double speed, double jump)
{
    /** Written in place of a colour or of markings that differ from horse to horse. */
    public static final String RANDOM = "random";
    public static final double MIN_HEALTH = 1D;
    public static final double MAX_HEALTH = 1024D;
    public static final double MIN_SPEED = 1D;
    public static final double MAX_SPEED = 40D;
    public static final double MAX_JUMP = 10D;
    /** What a class that only asks for a horse gets. */
    public static final ClassHorse DEFAULT = new ClassHorse(null, null, ItemStack.EMPTY, 24D, 10D, 2D);

    /** Blocks per second a ridden horse gallops at on ordinary ground, for each point of its movement speed attribute. */
    private static final double SPEED_PER_ATTRIBUTE = 20D * 0.98D / (1D - 0.6D * 0.91D);
    private static final double GRAVITY = 0.08D;
    private static final double AIR_DRAG = 0.98D;

    /** The horse a class definition asks for with {@code Horse True}, or null when it goes on foot. */
    @Nullable
    static HorseDefinition read(TypeFile file, String className)
    {
        if (!readValue("Horse", false, file))
            return null;
        String colour = readValue("HorseColour", readValue("HorseColor", RANDOM, file), file);
        String markings = readValue("HorseMarkings", RANDOM, file);
        if (!isColour(colour))
            FlansLog.log.warn("Unknown HorseColour '{}' in player class {}", colour, className);
        if (!isMarkings(markings))
            FlansLog.log.warn("Unknown HorseMarkings '{}' in player class {}", markings, className);
        String armour = readValue("HorseArmour", readValue("HorseArmor", StringUtils.EMPTY, file), file);
        return new HorseDefinition(colour(colour), markings(markings), "none".equalsIgnoreCase(armour) ? StringUtils.EMPTY : armour,
            within(readValue("HorseHealth", DEFAULT.health(), file), MIN_HEALTH, MAX_HEALTH, DEFAULT.health()), within(readValue("HorseSpeed", DEFAULT.speed(), file), MIN_SPEED, MAX_SPEED, DEFAULT.speed()),
            within(readValue("HorseJump", DEFAULT.jumpHeight(), file), 0D, MAX_JUMP, DEFAULT.jumpHeight()));
    }

    ClassHorse resolve(String className)
    {
        return new ClassHorse(colour, markings, armour(armour, className), health, speed, jump);
    }

    /** The horse armour with this item id, or an empty stack for none or for anything a horse cannot wear. */
    public static ItemStack armour(String id, String className)
    {
        if (StringUtils.isBlank(id))
            return ItemStack.EMPTY;
        ItemStack stack = ModUtils.getItemStack(id, 1, 0).orElse(ItemStack.EMPTY);
        if (!stack.isEmpty() && EntityPlatform.isHorseArmor(stack))
            return stack;
        FlansLog.log.warn("'{}' in player class {} is no horse armour", id, className);
        return ItemStack.EMPTY;
    }

    public static boolean isColour(String name)
    {
        return RANDOM.equalsIgnoreCase(name) || colour(name) != null;
    }

    public static boolean isMarkings(String name)
    {
        return RANDOM.equalsIgnoreCase(name) || markings(name) != null;
    }

    /** The coat of this name, or null for a random or unknown one. */
    @Nullable
    public static Variant colour(String name)
    {
        return named(Variant.values(), name);
    }

    /** The markings of this name, or null for random or unknown ones. */
    @Nullable
    public static Markings markings(String name)
    {
        return named(Markings.values(), name);
    }

    /** How a definition and the editor write a colour or markings, null being {@link #RANDOM}. */
    public static String name(@Nullable Enum<?> value)
    {
        return value == null ? RANDOM : value.name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    private static <E extends Enum<E>> E named(E[] values, String name)
    {
        String wanted = StringUtils.remove(name, '_');
        return Arrays.stream(values).filter(value -> StringUtils.remove(value.name(), '_').equalsIgnoreCase(wanted)).findFirst().orElse(null);
    }

    /** The movement speed attribute that makes a ridden horse gallop this many blocks per second. */
    public static double speedAttribute(double blocksPerSecond)
    {
        return blocksPerSecond / SPEED_PER_ATTRIBUTE;
    }

    /** The jump strength attribute that takes a horse this many blocks high with a fully charged jump. */
    public static double jumpAttribute(double blocks)
    {
        double low = 0D;
        double high = 2D;
        for (int i = 0; i < 40; i++)
        {
            double middle = (low + high) / 2D;
            if (jumpHeight(middle) < blocks)
                low = middle;
            else
                high = middle;
        }
        return high;
    }

    /** Height in blocks an entity rises to when it leaves the ground at this vertical speed. */
    static double jumpHeight(double strength)
    {
        double height = 0D;
        for (double speed = strength; speed > 0D; speed = (speed - GRAVITY) * AIR_DRAG)
            height += speed;
        return height;
    }

    private static double within(double value, double minimum, double maximum, double fallback)
    {
        return Double.isFinite(value) ? Mth.clamp(value, minimum, maximum) : fallback;
    }
}
