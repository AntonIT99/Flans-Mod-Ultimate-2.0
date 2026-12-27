package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Corner;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityHolds;
import com.flansmodultimate.common.abilities.AbilityLink;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lightning from the hands of the caster to all it reaches and from there on to others, with loose strands that feel their way over
 * the ground and walls. While a storm is gathered, the air around the caster starts to turn and arcs climb up from the ground.
 */
final class LightningEffect extends HeldEffect
{
    private static final int FADE_TICKS = 5;
    private static final float WRITHE_TICKS = 2.2F;
    private static final int RIBBONS = 5;
    private static final int RIBBON_PIECES = 14;
    private static final int MAX_GLOWS = 6;

    /** A strand that hits nobody: where it ended a tick ago and ends now, and whether it touches something there. */
    private static final class Strand
    {
        private Vec3 before;
        private Vec3 now;
        private boolean touching;
    }

    private final Arcs arcs;
    private final Light colour;
    private final Light halo;
    private final double width;
    private final List<Strand> strands = new ArrayList<>();

    LightningEffect(LivingEntity caster, ClientLevel world, int seed, AbilityType type, int level, float power)
    {
        super(caster, world, seed, type, level, FADE_TICKS, power);
        arcs = new Arcs(type);
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        width = 0.03D + 0.011D * level;
        for (int i = 0; i < looseStrands(); i++)
            strands.add(new Strand());
        feel();
        feel();
    }

    private int looseStrands()
    {
        return level >= 4 ? 7 : level;
    }

    /** Level 4 always fills its cone; below that the strands go to whoever is hit. */
    private int shownStrands()
    {
        if (links.isEmpty())
            return strands.size();
        return level >= 4 ? 5 : 0;
    }

    /** Lets the loose strands wander on. */
    private void feel()
    {
        Vec3 eyes = caster.getEyePosition();
        Vec3 look = caster.getViewVector(1F);
        Vec3 right = look.cross(new Vec3(0D, 1D, 0D));
        right = right.lengthSqr() < 1.0E-4D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 up = right.cross(look);
        double angle = Math.toRadians(type.getAngle(level));
        for (int i = 0; i < strands.size(); i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 3L));
            double phase = chance.nextDouble() * Mth.TWO_PI;
            double around = phase + age * (0.05D + 0.09D * chance.nextDouble()) * (i % 2 == 0 ? 1D : -1D);
            double wide = Math.tan(angle * (0.25D + 0.7D * Math.abs(Math.sin(age * 0.13D + phase * 3D))));
            double reach = type.getRange(level) * (0.7D + 0.3D * Math.sin(age * 0.21D + phase * 5D));
            Vec3 direction = look.add(right.scale(Math.cos(around) * wide)).add(up.scale(Math.sin(around) * wide)).normalize();
            BlockHitResult hit = world.clip(new ClipContext(eyes, eyes.add(direction.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, caster));
            Strand strand = strands.get(i);
            strand.before = strand.now;
            strand.now = hit.getLocation();
            strand.touching = hit.getType() != HitResult.Type.MISS;
        }
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        float partial = partial(time);
        float strength = strength(time) * Arcs.flicker(seed, time);
        if (strength < 0.01F)
            return;
        List<Vec3> hands = AbilityPoses.hands(caster, partial, level >= 2);
        int number = 0;
        for (AbilityLink link : links)
            reach(canvas, hands, link, number++, time, strength, detail);
        for (int i = 0; i < shownStrands(); i++)
        {
            Strand strand = strands.get(i);
            Vec3 end = strand.before.lerp(strand.now, partial);
            List<Vec3> bolt = Arcs.writhe(Arcs.mix(seed, i, 11L), time, WRITHE_TICKS, hands.get(i % hands.size()), end, bends(detail), 0.13D);
            arcs.bolt(canvas, bolt, width * 0.8D, strength * 0.85F, strand.touching ? 0.6F : 0F, detail);
            arcs.branches(canvas, Arcs.mix(seed, i, 12L), time, bolt, 2, type.getRange(level) * 0.22D, width * 0.8D, strength * 0.8F, detail);
            if (strand.touching)
                arcs.burst(canvas, Arcs.mix(seed, i, 13L), time, end, 3, 0.8D, strength * 0.7F, detail);
        }
        hands(canvas, hands, time, strength, detail);
        if (charging)
            gather(canvas, time, partial, detail);
    }

    private static int bends(float detail)
    {
        return detail > 0.6F ? 5 : 4;
    }

    private void reach(GlowCanvas canvas, List<Vec3> hands, AbilityLink link, int number, float time, float strength, float detail)
    {
        Entity target = world.getEntity(link.to());
        Entity from = world.getEntity(link.from());
        if (target == null || from == null)
            return;
        float partial = partial(time);
        Vec3 at = target.getPosition(partial).add(0D, target.getBbHeight() * 0.6D, 0D);
        boolean direct = from == caster;
        List<Vec3> starts = direct ? hands : List.of(from.getPosition(partial).add(0D, from.getBbHeight() * 0.6D, 0D));
        if (link.blocked())
        {
            // The blade is held in front of the one who raises it.
            Vec3 towards = starts.get(0).subtract(at);
            at = at.add(towards.normalize().scale(target.getBbWidth() * 0.5D + 0.45D)).add(0D, target.getBbHeight() * 0.1D, 0D);
        }
        int strandsEach = direct && (level >= 4 || level >= 2 && starts.size() == 1) ? 2 : 1;
        for (int i = 0; i < starts.size() * strandsEach; i++)
        {
            long own = Arcs.mix(seed, link.to(), i);
            Random chance = new Random(own);
            Vec3 end = link.blocked() ? at.add(0D, (chance.nextDouble() - 0.5D) * 0.7D, 0D) : at.add(Arcs.aside(chance, target.getBbWidth() * 0.7D));
            List<Vec3> bolt = Arcs.writhe(own, time, WRITHE_TICKS, starts.get(i % starts.size()), end, bends(detail), i < starts.size() ? 0.09D : 0.16D);
            arcs.bolt(canvas, bolt, direct ? width : width * 0.75D, strength * (i < starts.size() ? 1F : 0.75F), 0.8F, detail);
            arcs.branches(canvas, own, time, bolt, level, 0.5D + end.distanceTo(starts.get(0)) * 0.16D, width, strength * 0.8F, detail);
        }
        if (link.blocked())
            arcs.burst(canvas, Arcs.mix(seed, link.to(), 21L), time, at, 6, 0.75D, strength, detail);
        else
            arcs.crawl(canvas, Arcs.mix(seed, number, 22L), time, target, 3 + level, strength, detail);
    }

    private void hands(GlowCanvas canvas, List<Vec3> hands, float time, float strength, float detail)
    {
        // Right before the player's own eyes the glow would hide what they aim at.
        double size = AbilityPoses.isOwnView(caster) ? 0.13D : 0.2D;
        for (int i = 0; i < hands.size(); i++)
            arcs.burst(canvas, Arcs.mix(seed, i, 31L), time, hands.get(i), 2 + level / 2, size * (1.6D + 0.25D * level), strength * 0.75F, detail);
        if (hands.size() > 1 && level >= 3)
            arcs.bolt(canvas, Arcs.writhe(Arcs.mix(seed, 0L, 32L), time, 1.5F, hands.get(0), hands.get(1), 4, 0.2D), width * 0.5D, strength * 0.7F, 1F, detail);
    }

    /** The storm that is about to break loose. */
    private void gather(GlowCanvas canvas, float time, float partial, float detail)
    {
        float share = rise(time, 0F, AbilityHolds.CHARGE_TICKS);
        float strength = strength(time) * (0.15F + 0.85F * share);
        Vec3 feet = caster.getPosition(partial);
        double reach = 3.4D - 1.2D * share;
        double height = 1.5D + 4.5D * share;

        for (int ribbon = 0; ribbon < RIBBONS; ribbon++)
            ribbon(canvas, feet, (double) ribbon / RIBBONS * Mth.TWO_PI + time * (0.12D + 0.16D * share), reach, height, time, strength * 0.7F);

        Vec3 orb = feet.add(0D, caster.getBbHeight() + 1.1D + 0.5D * share, 0D);
        arcs.shine(canvas, orb, 0.25D + 0.75D * share, strength * Arcs.flicker(seed + 1L, time));
        int climbing = Math.round((4F + 10F * share) * detail);
        for (int i = 0; i < climbing; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 100L + (long) Math.floor(time / 2.5F + i * 0.4F)));
            double angle = chance.nextDouble() * Mth.TWO_PI;
            double out = 1.2D + chance.nextDouble() * (1.5D + 3D * share);
            double ground = AbilityGround.height(world, feet.x + Math.cos(angle) * out, feet.y, feet.z + Math.sin(angle) * out, 2, 3);
            if (Double.isNaN(ground))
                continue;
            Vec3 start = new Vec3(feet.x + Math.cos(angle) * out, ground + 0.05D, feet.z + Math.sin(angle) * out);
            // Some reach the light above, others jump on along the ground.
            boolean up = i % 2 == 0;
            Vec3 end = up ? orb : start.add(Arcs.aside(chance, 2.4D).multiply(1D, 0.15D, 1D));
            arcs.bolt(canvas, GlowCanvas.bolt(chance, start, end, up ? 5 : 3, 0.16D), up ? 0.045D : 0.035D, strength * 0.9F, up ? 1F : 0.2F, detail);
        }
        canvas.spot(feet.add(0D, 0.4D, 0D), 2.5D + 2.5D * share, halo.times(strength * 0.4F));
    }

    /** A strip of glowing air that winds up around the caster. */
    private void ribbon(GlowCanvas canvas, Vec3 feet, double turn, double reach, double height, float time, float strength)
    {
        Corner[] last = null;
        for (int piece = 0; piece <= RIBBON_PIECES; piece++)
        {
            float share = (float) piece / RIBBON_PIECES;
            double angle = turn + share * 3.4D;
            double out = reach * (1D - 0.45D * share);
            Vec3 at = feet.add(Math.cos(angle) * out, height * share, Math.sin(angle) * out);
            Light light = colour.times(strength * Mth.sin(share * Mth.PI) * 0.8F);
            Corner[] next = {new Corner(at, share * 2F - time * 0.04F, 0F, light), new Corner(at.add(0D, 0.55D + 0.5D * share, 0D), share * 2F - time * 0.04F, 0.4F, halo.times(0F))};
            if (last != null)
                canvas.wisps(last[0], next[0], next[1], last[1]);
            last = next;
        }
    }

    @Override
    void tick()
    {
        super.tick();
        feel();
        if (!isRunning())
            return;
        if (charging)
        {
            float share = rise(age, 0F, AbilityHolds.CHARGE_TICKS);
            for (int i = 0; i < 1 + Math.round(4F * share); i++)
            {
                double angle = random.nextDouble() * Mth.TWO_PI;
                double out = 1.5D + random.nextDouble() * 2.5D;
                Vec3 at = caster.position().add(Math.cos(angle) * out, 0D, Math.sin(angle) * out);
                // Around the caster and up, as the air turns.
                AbilityGround.stir(world, at, new Vec3(-Math.sin(angle), 0.6D + share, Math.cos(angle)).scale(0.22D), 2, i == 0);
            }
        }
        for (int i = 0; i < shownStrands(); i++)
            if (strands.get(i).touching && random.nextInt(4) == 0)
                AbilityGround.stir(world, strands.get(i).now, new Vec3(0D, 0.1D, 0D), 2, false);
    }

    @Override
    List<Glow> glows()
    {
        if (!isRunning())
            return List.of();
        List<Glow> glows = new ArrayList<>();
        glows.add(new Glow(caster.getEyePosition().add(caster.getViewVector(1F)), charging ? 15 : 9 + level));
        for (AbilityLink link : links)
        {
            Entity target = world.getEntity(link.to());
            if (target != null && glows.size() < MAX_GLOWS)
                glows.add(new Glow(target.getBoundingBox().getCenter(), 11));
        }
        for (int i = 0; i < shownStrands() && glows.size() < MAX_GLOWS; i++)
            if (strands.get(i).touching)
                glows.add(new Glow(strands.get(i).now, 9));
        return glows;
    }
}
