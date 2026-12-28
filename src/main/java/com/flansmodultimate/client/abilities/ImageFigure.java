package com.flansmodultimate.client.abilities;

import com.flansmodultimate.common.entity.ProjectedImage;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * How an image of somebody looks. That of a player has a figure of its own with their skin and all they wear, which walks and strikes by
 * itself. Others lend it their own body, which is turned to where the image looks while it is drawn.
 */
public final class ImageFigure
{
    /** Ticks an image takes to become solid. */
    static final int FORM_TICKS = 9;
    /** Ticks an image is nothing but light when it flickers. */
    private static final int FLICKER_TICKS = 3;
    private static final int STEADY = 34;
    private static final int STEADY_PER_LEVEL = 26;

    private static final Map<ProjectedImage, ImageFigure> FIGURES = new WeakHashMap<>();

    private final ProjectedImage image;
    @Nullable
    private RemotePlayer player;
    private int lastTick = -1;

    private ImageFigure(ProjectedImage image)
    {
        this.image = image;
    }

    /** The parts of a pose that say where somebody looks. */
    private record Turn(float body, float bodyBefore, float head, float headBefore, float pitch, float pitchBefore)
    {
        private static Turn of(LivingEntity entity)
        {
            return new Turn(entity.yBodyRot, entity.yBodyRotO, entity.yHeadRot, entity.yHeadRotO, entity.getXRot(), entity.xRotO);
        }

        private void give(LivingEntity entity)
        {
            entity.yBodyRot = body;
            entity.yBodyRotO = bodyBefore;
            entity.yHeadRot = head;
            entity.yHeadRotO = headBefore;
            entity.setXRot(pitch);
            entity.xRotO = pitchBefore;
        }
    }

    /** Something done with the figure while it has the pose of the image. */
    private interface Use<T>
    {
        T apply(LivingEntity figure);
    }

    /** Draws the image as if it were the one it shows, unless it is only light at the moment. */
    public static void render(ProjectedImage image, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light)
    {
        if (isLight(image))
            return;
        with(image, figure ->
        {
            Minecraft.getInstance().getEntityRenderDispatcher().render(figure, 0D, 0D, 0D, figure.getViewYRot(partialTick), partialTick, poseStack, buffers, light);
            return figure;
        });
    }

    /** @return the shape of the image, or null when this client does not know whom it shows */
    @Nullable
    static Afterimage outline(ProjectedImage image, float partialTick)
    {
        Vec3 at = image.getPosition(partialTick);
        return with(image, figure -> Afterimage.of(figure, at, partialTick));
    }

    /** Whether the image is nothing but light now: at its beginning, and for moments that are rarer the higher the level. */
    static boolean isLight(ProjectedImage image)
    {
        return image.tickCount < FORM_TICKS || (image.tickCount + image.getId() * 13) % (STEADY + STEADY_PER_LEVEL * image.getAbilityLevel()) < FLICKER_TICKS;
    }

    @Nullable
    private static <T> T with(ProjectedImage image, Use<T> use)
    {
        LivingEntity original = image.getOriginal();
        if (original instanceof AbstractClientPlayer source)
            return use.apply(FIGURES.computeIfAbsent(image, ImageFigure::new).player(source));
        if (original == null)
            return null;
        Turn own = Turn.of(original);
        Turn.of(image).give(original);
        try
        {
            return use.apply(original);
        }
        finally
        {
            own.give(original);
        }
    }

    private RemotePlayer player(AbstractClientPlayer source)
    {
        RemotePlayer figure = player;
        if (figure == null)
        {
            figure = new RemotePlayer((ClientLevel) image.level(), source.getGameProfile());
            // The layers of the skin the player shows, among other things
            var values = source.getEntityData().getNonDefaultValues();
            if (values != null)
                figure.getEntityData().assignValues(values);
            player = figure;
        }
        if (lastTick != image.tickCount)
        {
            lastTick = image.tickCount;
            tick(figure, source);
        }
        place(figure);
        return figure;
    }

    private void tick(RemotePlayer figure, AbstractClientPlayer source)
    {
        double step = Math.hypot(image.getX() - image.xo, image.getZ() - image.zo);
        figure.walkAnimation.update((float) Math.min(1D, step * 4D), 0.4F);
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            ItemStack worn = source.getItemBySlot(slot);
            if (figure.getItemBySlot(slot) != worn)
                figure.setItemSlot(slot, worn);
        }
        figure.setPose(source.getPose() == Pose.CROUCHING ? Pose.CROUCHING : Pose.STANDING);
        figure.setShiftKeyDown(source.isShiftKeyDown());
        figure.setSprinting(source.isSprinting());
        figure.setInvisible(false);
    }

    private void place(RemotePlayer figure)
    {
        figure.setPos(image.position());
        figure.xo = image.xo;
        figure.yo = image.yo;
        figure.zo = image.zo;
        figure.xOld = image.xOld;
        figure.yOld = image.yOld;
        figure.zOld = image.zOld;
        figure.xCloak = image.getX();
        figure.yCloak = image.getY();
        figure.zCloak = image.getZ();
        figure.xCloakO = image.xo;
        figure.yCloakO = image.yo;
        figure.zCloakO = image.zo;
        figure.setYRot(image.getYRot());
        figure.yRotO = image.yRotO;
        Turn.of(image).give(figure);
        figure.tickCount = image.tickCount;
        figure.swinging = image.swinging;
        figure.swingTime = image.swingTime;
        figure.attackAnim = image.attackAnim;
        figure.oAttackAnim = image.oAttackAnim;
        figure.hurtTime = image.hurtTime;
        figure.hurtDuration = image.hurtDuration;
    }

    static void clear()
    {
        FIGURES.clear();
    }
}
