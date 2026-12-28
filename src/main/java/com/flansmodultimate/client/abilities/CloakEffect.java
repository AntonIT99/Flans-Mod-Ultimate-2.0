package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The light bends around the caster: an edge of light runs up the body, and what is above it is gone. A shimmer of the figure stays, faint
 * for others and clearer for the caster and their friends.
 */
final class CloakEffect extends HeldEffect
{
    private static final int FADE_TICKS = 8;
    /** Share of the cover that is gained or lost in a tick. */
    private static final float CLOSE = 0.11F;
    private static final float OPEN = 0.26F;
    private static final float GONE = 0.98F;
    private static final double FARTHEST = 40D;
    /** How clearly the caster and their friends see the figure. */
    private static final float FRIENDLY = 0.55F;
    private static final double EDGE = 0.3D;

    private final Light colour;
    private final Light halo;
    /** How far the cloak has closed, from 0 for not at all to 1 */
    private float cover;
    private float coverBefore;
    private float motion;

    CloakEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, float power)
    {
        super(caster, world, seed, type, level, FADE_TICKS, power);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
    }

    /** Whether nothing of the entity's body is to be drawn. */
    boolean hides(LivingEntity entity)
    {
        return entity == caster && cover >= GONE && !Afterimage.isTaken();
    }

    @Override
    void tick()
    {
        super.tick();
        coverBefore = cover;
        boolean hidden = isRunning() && !links.isEmpty();
        cover = Mth.clamp(cover + (hidden ? CLOSE : -OPEN), 0F, 1F);
        motion += ((float) Math.min(1D, Math.hypot(caster.getX() - caster.xo, caster.getZ() - caster.zo) * 4D) - motion) * 0.3F;
        if (!isRunning())
            cover = Math.min(cover, GONE - 0.01F);
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float partial = partial(time);
        float closed = Mth.lerp(partial, coverBefore, cover);
        if (closed <= 0F)
            return;
        if (AbilityPoses.isOwnView(caster))
        {
            Shapes.veil(canvas, caster, partial, time * 0.012F, colour.times(power * closed * (0.42F + 0.1F * Mth.sin(time * 0.09F))));
            return;
        }
        Vec3 feet = caster.getPosition(partial);
        if (feet.distanceTo(canvas.getCameraPosition()) > FARTHEST)
            return;
        double height = caster.getBbHeight() * 1.08D;
        boolean whole = closed >= GONE;
        float seen = shimmer();
        // Until it has closed, the edge of light does the hiding for the eye.
        double edge = feet.y + height * closed;
        Afterimage.unveiled(caster, partial).render(canvas, (at, rim) -> shade(at, rim, feet, time, seen, whole, edge));
        if (whole)
            return;
        float ring = power * Mth.sin(closed * Mth.PI);
        // The higher the level, the more rings follow the edge.
        for (int i = 0; i < 1 + level / 2; i++)
        {
            List<Vec3> points = Shapes.ring(new Vec3(feet.x, Math.max(feet.y, edge - 0.28D * i), feet.z), caster.getBbWidth() * (0.85D + 0.28D * i), 0.04D + 0.03D * i, time * (i % 2 == 0 ? 0.4D : -0.4D), 30);
            canvas.path(points, true, 0.16D, halo.times(ring * 0.6F / (1 + i)));
            canvas.path(points, true, 0.035D, colour.whiter(0.6F).times(ring / (1 + i)));
        }
    }

    /** The light of the figure at a place: the edge that runs up it, or once it is hidden bands that wander over it. */
    private Light shade(Vec3 at, float rim, Vec3 feet, float time, float seen, boolean whole, double edge)
    {
        if (!whole)
        {
            float near = (float) Mth.clamp(1D - Math.abs(edge - at.y) / EDGE, 0D, 1D);
            return colour.whiter(0.3F * near).times(power * (0.1F * near + rim * 0.4F * near + (at.y < edge ? 0.04F + 0.2F * rim : 0F)));
        }
        double high = at.y - feet.y;
        double bands = Math.sin(high * 7D - time * 0.16D) + 0.8D * Math.sin((at.x - feet.x + at.z - feet.z) * 6D + high * 3D + time * 0.11D);
        float lit = (float) Math.max(0D, bands - 0.6D) * 0.3F + 0.02F + 0.26F * rim;
        return colour.times(power * seen * lit * (0.55F + 0.9F * motion));
    }

    private float shimmer()
    {
        Player viewer = Minecraft.getInstance().player;
        boolean friend = viewer != null && (viewer == caster || viewer.isSpectator() || viewer.isAlliedTo(caster));
        return friend ? Math.max(FRIENDLY, type.getShimmer(level)) : type.getShimmer(level);
    }

    @Override
    Glow glow()
    {
        boolean changing = cover > 0F && cover < GONE;
        return new Glow(caster.getEyePosition(), changing ? 5 : 0);
    }
}
