package com.flansmodultimate.compat.customnpcs;

import com.flansmodultimate.common.species.SpeciesLook;
import com.flansmodultimate.common.species.SpeciesOptions;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.vertex.PoseStack;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The body parts of Custom NPCs, such as hair, tails and wings, as further options of every species with the body of a player. Only
 * there while that mod is installed; its classes are touched by {@link CustomNpcsPartsLink} alone. What was picked is kept
 * without the mod, and simply not drawn. Client only.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CustomNpcsParts
{
    private static final String MOD_ID = "customnpcs";
    /** Set once anything goes wrong, so that another version of the mod costs its parts and not the game. */
    private static final AtomicBoolean BROKEN = new AtomicBoolean();

    /** A kind of part, of which one can be worn. */
    public record PartGroup(String option, Component name, List<Part> parts)
    {}

    /** One part, named by the id Custom NPCs has for it. */
    public record Part(String id, Component name)
    {}

    /**
     * Where and how a part is drawn.
     *
     * @param skin
     *            the skin of the wearer, for parts that look like their skin
     * @param walk
     *            how far the wearer has walked
     * @param walkSpeed
     *            how fast they walk, from 0 to 1
     * @param age
     *            the age of the wearer in ticks
     */
    public record Pose(HumanoidModel<?> model, ResourceLocation skin, float walk, float walkSpeed, float age, float partialTicks, int light)
    {}

    public static boolean isAvailable()
    {
        return !BROKEN.get() && PlatformEnvironment.isModLoaded(MOD_ID);
    }

    /** Every kind of part there is, by name. */
    public static List<PartGroup> groups()
    {
        if (!isAvailable())
            return List.of();
        try
        {
            return CustomNpcsPartsLink.groups();
        }
        catch (LinkageError | RuntimeException exception)
        {
            giveUp(exception);
            return List.of();
        }
    }

    /** Whether a look has any of these parts. */
    public static boolean hasParts(SpeciesLook look)
    {
        // Sorted by name, which most looks have nothing of.
        for (String option : look.options().keySet())
            if (option.startsWith(SpeciesOptions.FOREIGN_PREFIX))
                return true;
        return false;
    }

    /**
     * Draws the parts someone has picked.
     *
     * @param covered
     *            whether they wear a helmet, which leaves no room for what grows on the head
     */
    public static void render(SpeciesLook look, LivingEntity entity, PoseStack poseStack, MultiBufferSource buffers, Pose pose, boolean covered)
    {
        if (!isAvailable())
            return;
        try
        {
            for (Map.Entry<String, SpeciesLook.Pick> option : look.options().entrySet())
            {
                ResourceLocation part = option.getKey().startsWith(SpeciesOptions.FOREIGN_PREFIX) ? ResourceLocation.tryParse(option.getValue().name()) : null;
                if (part != null)
                    CustomNpcsPartsLink.render(part, colour(option.getValue()), entity, poseStack, buffers, pose, covered);
            }
        }
        catch (LinkageError | RuntimeException exception)
        {
            giveUp(exception);
        }
    }

    @Nullable
    private static Integer colour(SpeciesLook.Pick pick)
    {
        return pick.colour().isEmpty() ? null : SpeciesOptions.parseColour(pick.colour());
    }

    private static void giveUp(Throwable reason)
    {
        if (!BROKEN.getAndSet(true))
            FlansLog.log.warn("The body parts of Custom NPCs cannot be used for species", reason);
    }
}
