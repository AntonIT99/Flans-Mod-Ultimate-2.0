package com.flansmodultimate.platform.client;

import com.flansmodultimate.FlansMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.geometry.UnbakedGeometryHelper;
import net.minecraftforge.eventbus.api.Event;
import org.joml.Quaternionf;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Version boundary for client frame timing and screen helpers. Client-only. */
public final class ClientPlatform
{
    private ClientPlatform()
    {}

    /** Interpolation factor between the previous and current game tick for the frame being rendered. */
    public static float partialTick()
    {
        return Minecraft.getInstance().getFrameTime();
    }

    /** Real time elapsed since the previous frame, in ticks. */
    public static float realtimeDeltaTicks()
    {
        return Minecraft.getInstance().getDeltaFrameTime();
    }

    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static void renderBackground(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        screen.renderBackground(graphics);
    }

    /** Lets the creative search find what the rebuilt tabs hold now. In this version each tab does so itself when it is rebuilt. */
    @SuppressWarnings({"java:S1172", "java:S1186"}) // Part of the cross-version platform signature
    public static void refreshCreativeSearch(LocalPlayer player)
    {}

    /** The tooltip the game searches for an item of the creative tabs, read while in a world. */
    public static List<Component> creativeSearchTooltip(ItemStack stack)
    {
        return stack.getTooltipLines(null, TooltipFlag.NORMAL.asCreative());
    }

    /** Draws a living entity in a screen, turned towards the given look offset from its position. */
    public static void renderEntityInInventory(GuiGraphics graphics, int x, int y, int scale, float lookX, float lookY, LivingEntity entity)
    {
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x, y, scale, lookX, lookY, entity);
    }

    /** Draws a living entity in a screen turned the way it stands, with its feet at the given place. */
    public static void renderStandingEntity(GuiGraphics graphics, int x, int y, int scale, LivingEntity entity)
    {
        InventoryScreen.renderEntityInInventory(graphics, x, y, scale, new Quaternionf().rotateZ((float) Math.PI), null, entity);
    }

    /** Advances a text field's cursor blink; later versions blink by time and need no tick. */
    public static void tick(EditBox box)
    {
        box.tick();
    }

    /** Puts a text field's cursor at the start of its text without selecting anything. */
    public static void moveCursorToStart(EditBox box)
    {
        box.moveCursorToStart();
    }

    /** Scales a label already turned to the camera so its text reads left to right, as name tags do. */
    public static void scaleCameraFacingLabel(PoseStack pose, float scale)
    {
        pose.scale(-scale, -scale, scale);
    }

    public static float partialTick(RenderLevelStageEvent event)
    {
        return event.getPartialTick();
    }

    /** Vertical mouse-wheel movement of the event. */
    public static double scrollDelta(InputEvent.MouseScrollingEvent event)
    {
        return event.getScrollDelta();
    }

    public static void hideNameTag(RenderNameTagEvent event)
    {
        event.setResult(Event.Result.DENY);
    }

    /** The item or block id of a baked model location, without its variant. */
    public static ResourceLocation modelItemId(ResourceLocation location)
    {
        return ResourceLocation.fromNamespaceAndPath(location.getNamespace(), location.getPath());
    }

    /** The player's skin texture. */
    public static ResourceLocation skinTexture(AbstractClientPlayer player)
    {
        return player.getSkinTextureLocation();
    }

    /**
     * A random sprite from the block model's quads on the given face, else from its unculled quads, else its
     * particle sprite, using the model data the level holds for that position.
     */
    public static TextureAtlasSprite blockFaceSprite(BakedModel model, ClientLevel level, BlockPos pos, BlockState state, Direction side, RandomSource random)
    {
        ModelData modelData = level.getModelDataManager().getAt(pos);
        if (modelData == null)
            modelData = ModelData.EMPTY;
        modelData = model.getModelData(level, pos, state, modelData);

        List<BakedQuad> quads = model.getQuads(state, side, random, modelData, (RenderType) null);
        if (quads.isEmpty())
            quads = model.getQuads(state, null, random, modelData, (RenderType) null);

        return quads.isEmpty() ? model.getParticleIcon(modelData) : quads.get(random.nextInt(quads.size())).getSprite();
    }

    /** The model's particle sprite, without model data. */
    public static TextureAtlasSprite particleIcon(BakedModel model)
    {
        return model.getParticleIcon(ModelData.EMPTY);
    }

    /** The faces of an icon as thick as any flat item, all with the same tint index. */
    public static List<BakedQuad> bakeIcon(TextureAtlasSprite sprite, int tintIndex)
    {
        return UnbakedGeometryHelper.bakeElements(UnbakedGeometryHelper.createUnbakedItemElements(tintIndex, sprite.contents()), material -> sprite, BlockModelRotation.X0_Y0, ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "item_icon"));
    }
}
