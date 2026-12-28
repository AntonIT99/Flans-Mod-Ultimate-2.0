package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.render.effects.GlowCanvas;
import com.flansmodultimate.client.render.effects.GlowCanvas.Light;
import com.flansmodultimate.common.abilities.AbilityPlantSurge;
import com.flansmodultimate.common.abilities.AbilityRoots;
import com.flansmodultimate.common.types.AbilityType;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Roots that break out of the ground: they creep from the caster to every target and wind up its legs. At high levels they cover all
 * the ground around with thorns, and vines with glowing flowers rise above it. In the end everything withers to dust.
 */
final class RootsEffect extends AbilityEffect
{
    /** The levels from which there are thorns everywhere, and vines and flowers. */
    static final int THICKET_FROM = 4;
    private static final int VINES_FROM = 5;
    private static final int WITHER_TICKS = 22;
    /** Blocks a root creeps in a tick. */
    private static final float CREEP = 1.1F;
    private static final int CREEPER_POINTS = 14;
    private static final int COIL_POINTS = 13;
    private static final int VINE_POINTS = 15;
    private static final int PETALS = 6;
    /** Ticks a root needs to wind up. */
    private static final float WIND_TICKS = 9F;
    /** Bound ones beyond which each gets fewer roots. */
    private static final int MANY = 6;
    private static final float SEEN_TOP = 6F;

    private final int level;
    private final Vec3 feet;
    private final Light colour;
    private final Light halo;
    private final float power;
    private final float range;
    private final boolean allAround;
    private final int lasting;
    private final Shapes.Ground ground;
    private final List<Creeper> creepers = new ArrayList<>();
    private final List<Bond> bonds = new ArrayList<>();
    private final List<Vine> vines = new ArrayList<>();
    private int longest;

    /** A root along the ground, which sets out after some ticks and gives way when the bond it leads to does, if any. */
    private record Creeper(List<Vec3> points, float from, double width, @Nullable Bond bond)
    {}

    /** A vine that rises from the ground. */
    private record Vine(Vec3 foot, double tall, double lean, float from)
    {}

    /** Somebody the roots hold or slow. */
    private static final class Bond
    {
        private final LivingEntity victim;
        private final boolean firm;
        private final float arrival;
        private int endsAt;

        private Bond(LivingEntity victim, boolean firm, float arrival, int endsAt)
        {
            this.victim = victim;
            this.firm = firm;
            this.arrival = arrival;
            this.endsAt = endsAt;
        }
    }

    // One argument per field of the message
    @SuppressWarnings("java:S107")
    RootsEffect(ClientLevel world, int seed, AbilityType type, int level, Vec3 origin, @Nullable Entity caster, int casterId, int[] targets, float power)
    {
        super(world, seed);
        this.level = level;
        this.power = power;
        feet = caster == null ? origin : new Vec3(origin.x, caster.getY(), origin.z);
        range = type.getRange(level);
        allAround = type.getAngle(level) >= 180F;
        lasting = type.getDurationTicks(level);
        longest = lasting;
        colour = Light.of(type.getColour());
        halo = Light.of(type.getGlowColour());
        ground = new Shapes.Ground(world, feet, feet.y);
        boolean firm = true;
        for (int target : targets)
        {
            // The caster stands between those who are held and those who are slowed.
            if (target == casterId)
                firm = false;
            else if (world.getEntity(target) instanceof LivingEntity victim)
                bind(victim, firm);
        }
        if (allAround)
            cover();
        if (level >= VINES_FROM)
            for (int i = 0; i < 9; i++)
            {
                double around = (i + 0.7D * random.nextDouble()) / 9D * Mth.TWO_PI;
                double out = range * (0.3D + 0.6D * random.nextDouble());
                Vec3 foot = ground.at(Math.cos(around) * out, Math.sin(around) * out);
                if (foot != null)
                    vines.add(new Vine(foot, 4.4D + 1.8D * random.nextDouble(), random.nextDouble() * Mth.TWO_PI, (float) out / CREEP));
            }
    }

    private void bind(LivingEntity victim, boolean firm)
    {
        Vec3 way = victim.position().subtract(feet);
        int ticks = Math.round(lasting * (AbilityPlantSurge.isFertile(victim) ? AbilityPlantSurge.FERTILE : 1F));
        Bond bond = new Bond(victim, firm, (float) way.horizontalDistance() / CREEP, ticks);
        bonds.add(bond);
        longest = Math.max(longest, ticks);
        // The client moves its own player itself.
        if (firm && victim == Minecraft.getInstance().player)
            AbilityRoots.rootClient(victim, ticks);
        for (int i = 0; i < 1 + (firm ? 1 : 0) + level / 3; i++)
            creep(Vec3.ZERO, way, 0F, 0.05D + 0.012D * level, bond);
    }

    /** A network of roots over the whole ground. */
    private void cover()
    {
        int trunks = 10 + 3 * level;
        for (int i = 0; i < trunks; i++)
        {
            double around = (i + 0.5D * random.nextDouble()) / trunks * Mth.TWO_PI;
            Vec3 out = new Vec3(Math.cos(around), 0D, Math.sin(around));
            double far = range * (0.6D + 0.4D * random.nextDouble());
            creep(Vec3.ZERO, out.scale(far), 0F, 0.09D + 0.05D * random.nextDouble(), null);
            Vec3 fork = out.scale(far * (0.25D + 0.4D * random.nextDouble()));
            double turned = around + (random.nextBoolean() ? 0.8D : -0.8D);
            creep(fork, fork.add(new Vec3(Math.cos(turned), 0D, Math.sin(turned)).scale(range * 0.35D)), (float) fork.length() / CREEP, 0.055D, null);
        }
    }

    /** Lays a root over the ground between two points given from the feet of the caster. It ends where the ground does. */
    private void creep(Vec3 start, Vec3 end, float from, double width, @Nullable Bond bond)
    {
        Vec3 way = end.subtract(start).multiply(1D, 0D, 1D);
        double length = way.length();
        if (length < 0.5D)
            return;
        Vec3 side = new Vec3(-way.z, 0D, way.x).scale(1D / length);
        double swing = (random.nextDouble() - 0.5D) * length * 0.25D;
        List<Vec3> points = new ArrayList<>(CREEPER_POINTS);
        for (int i = 0; i < CREEPER_POINTS; i++)
        {
            double share = (double) i / (CREEPER_POINTS - 1);
            double aside = Math.sin(share * Math.PI) * swing + (i == 0 || i == CREEPER_POINTS - 1 ? 0D : (random.nextDouble() - 0.5D) * 0.45D);
            Vec3 at = ground.at(start.x + way.x * share + side.x * aside, start.z + way.z * share + side.z * aside);
            if (at == null)
                break;
            // Here and there it dips below the surface.
            points.add(at.add(0D, 0.03D - 0.09D * random.nextDouble(), 0D));
        }
        if (points.size() > 2)
            creepers.add(new Creeper(Shapes.curve(points, 2), from, width, bond));
    }

    @Override
    void freed(Entity entity, AbilityType type)
    {
        for (Bond bond : bonds)
            if (bond.victim == entity && bond.firm && bond.endsAt > age)
            {
                bond.endsAt = age;
                if (entity == Minecraft.getInstance().player)
                    AbilityRoots.release(bond.victim);
            }
    }

    @Override
    int duration()
    {
        return longest + WITHER_TICKS;
    }

    @Override
    Vec3 centre()
    {
        return feet;
    }

    @Override
    void tick()
    {
        for (Bond bond : bonds)
        {
            int since = age - Math.round(bond.arrival);
            if (since >= 0 && since < 4)
                AbilityGround.stir(world, bond.victim.position(), new Vec3(0D, 0.18D, 0D), 4, since == 0);
            if (age > bond.endsAt && age < bond.endsAt + 6)
                dust(bond.victim.position().add(0D, 0.5D, 0D), 0.5D);
        }
        for (Creeper creeper : creepers)
        {
            int place = Math.round((age - creeper.from) * CREEP / 0.8F);
            if (place >= 0 && place < creeper.points.size() && age % 2 == 0)
                AbilityGround.stir(world, creeper.points.get(place), new Vec3(0D, 0.12D, 0D), 2, false);
        }
        if (level >= THICKET_FROM && age > lasting && age < lasting + 10)
            for (int i = 0; i < 6; i++)
            {
                double around = random.nextDouble() * Mth.TWO_PI;
                double out = range * Math.sqrt(random.nextDouble());
                dust(onGround(feet, Math.cos(around) * out, Math.sin(around) * out), 0.4D);
            }
    }

    private void dust(Vec3 at, double reach)
    {
        world.addParticle(ParticleTypes.ASH, at.x + (random.nextDouble() - 0.5D) * reach, at.y + random.nextDouble() * reach, at.z + (random.nextDouble() - 0.5D) * reach, 0D, 0.03D, 0D);
        world.addParticle(ParticleTypes.SMOKE, at.x + (random.nextDouble() - 0.5D) * reach, at.y + random.nextDouble() * reach, at.z + (random.nextDouble() - 0.5D) * reach, 0D, 0.01D, 0D);
    }

    /** How much is left of something that withers from a time on, from 1 to 0. */
    private static float left(float time, int end)
    {
        return 1F - rise(time, end, (float) end + WITHER_TICKS);
    }

    private static List<Vec3> until(List<Vec3> points, float share)
    {
        return points.subList(0, Math.min(points.size(), Math.round(points.size() * share)));
    }

    @Override
    boolean hasSolids()
    {
        return true;
    }

    @Override
    void renderSolids(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float time)
    {
        Shapes.Branches wood = new Shapes.Branches(poseStack, buffers, camera, world, false);
        for (Creeper creeper : creepers)
            creeper(wood, creeper, time);
        for (Bond bond : bonds)
            bond(wood, bond, time);
        for (Vine vine : vines)
        {
            List<Vec3> stem = stem(vine, time);
            float left = left(time, lasting);
            if (stem.size() > 1 && left > 0F)
                wood.draw(stem, 0.13D * left, 0.03D * left);
        }
        Shapes.Branches leaves = new Shapes.Branches(poseStack, buffers, camera, world, true);
        for (int i = 0; i < vines.size(); i++)
            leaves(leaves, vines.get(i), i, time);
    }

    /** A root that creeps over the ground and sinks back into it at the end. */
    private void creeper(Shapes.Branches wood, Creeper creeper, float time)
    {
        float left = left(time, creeper.bond == null ? lasting : creeper.bond.endsAt);
        float length = creeper.points.size() * 0.8F;
        List<Vec3> shown = until(creeper.points, Mth.clamp((time - creeper.from) * CREEP / length, 0F, 1F));
        if (left <= 0F || shown.size() < 2)
            return;
        List<Vec3> sunk = shown.stream().map(at -> at.add(0D, (left - 1D) * 0.25D, 0D)).toList();
        wood.draw(sunk, creeper.width * left, creeper.width * 0.35D * left);
        if (level >= THICKET_FROM && creeper.bond == null)
            thorns(wood, sunk, creeper.width, left);
    }

    /** The roots around the legs of somebody. */
    private void bond(Shapes.Branches wood, Bond bond, float time)
    {
        float left = left(time, bond.endsAt);
        double width = (bond.firm ? 0.055D : 0.035D) * Math.max(1D, bond.victim.getBbWidth()) * left;
        for (List<Vec3> coil : coils(bond, time))
        {
            wood.draw(coil, width, width * 0.3D);
            if (level >= THICKET_FROM && bond.firm)
                thorns(wood, coil, width, left);
        }
    }

    /** Short spikes along a root. */
    private void thorns(Shapes.Branches wood, List<Vec3> root, double width, float left)
    {
        Random chance = new Random(Arcs.mix(seed, root.size(), Math.round(width * 1000D)));
        for (int i = 2; i < root.size(); i += 3)
        {
            Vec3 out = new Vec3(chance.nextDouble() - 0.5D, 0.45D + 0.5D * chance.nextDouble(), chance.nextDouble() - 0.5D).normalize().scale((0.16D + 0.2D * chance.nextDouble()) * left);
            wood.draw(List.of(root.get(i), root.get(i).add(out)), width * 0.5D, 0.002D);
        }
    }

    /** The roots around the legs of somebody as they are at the time. */
    private List<List<Vec3>> coils(Bond bond, float time)
    {
        float wound = rise(time, bond.arrival, bond.arrival + WIND_TICKS);
        if (wound <= 0F || left(time, bond.endsAt) <= 0F || bond.victim.isRemoved())
            return List.of();
        Vec3 foot = bond.victim.getPosition(Mth.clamp(time - age, 0F, 1F));
        double tall = bond.victim.getBbHeight() * (bond.firm ? 0.42D + 0.05D * level : 0.22D);
        double wide = bond.victim.getBbWidth() * 0.62D;
        int strands = Math.max(2, (bond.firm ? 3 + level / 2 : 2) - (bonds.size() > MANY ? 2 : 0));
        List<List<Vec3>> coils = new ArrayList<>(strands);
        for (int strand = 0; strand < strands; strand++)
        {
            Random chance = new Random(Arcs.mix(seed, bond.victim.getId(), strand));
            double begin = (strand + chance.nextDouble() * 0.6D) / strands * Mth.TWO_PI;
            double turns = (1.1D + chance.nextDouble()) * Mth.TWO_PI * (strand % 2 == 0 ? 1D : -1D);
            double high = tall * (0.65D + 0.35D * chance.nextDouble());
            List<Vec3> line = new ArrayList<>(COIL_POINTS);
            for (int i = 0; i < COIL_POINTS && i <= wound * COIL_POINTS; i++)
            {
                double share = (double) i / (COIL_POINTS - 1);
                double out = wide * (1.7D - 0.85D * Math.min(1D, share * 3D)) + 0.03D * Math.sin(i * 2.3D + strand);
                double angle = begin + turns * share;
                line.add(foot.add(Math.cos(angle) * out, -0.1D + share * high, Math.sin(angle) * out));
            }
            if (line.size() > 1)
                coils.add(line);
        }
        return coils;
    }

    /** The stem of a vine, which sways and curls at its tip. */
    private static List<Vec3> stem(Vine vine, float time)
    {
        float grown = rise(time, vine.from, vine.from + 16F);
        grown = 1F - (1F - grown) * (1F - grown);
        List<Vec3> line = new ArrayList<>(VINE_POINTS);
        for (int i = 0; i < VINE_POINTS && grown > 0F; i++)
        {
            double share = (double) i / (VINE_POINTS - 1) * grown;
            double curl = share * share * 0.9D;
            double sway = 0.12D * Math.sin(time * 0.09D + vine.lean + share * 2D) * share;
            double angle = vine.lean + share * 3.6D;
            line.add(vine.foot.add(Math.cos(angle) * (curl + 0.18D * Math.sin(share * 9D)) + sway, share * vine.tall - 0.1D, Math.sin(angle) * (curl + 0.18D * Math.sin(share * 9D)) + sway));
        }
        return line;
    }

    private void leaves(Shapes.Branches green, Vine vine, int index, float time)
    {
        List<Vec3> stem = stem(vine, time);
        float left = left(time, lasting);
        float open = rise(time, vine.from + 8F, vine.from + 20F) * left;
        if (open <= 0F)
            return;
        Random chance = new Random(Arcs.mix(seed, index, 23L));
        for (int i = 2; i < stem.size(); i++)
            for (int side = 0; side < 2; side++)
            {
                double angle = chance.nextDouble() * Mth.TWO_PI;
                Vec3 out = new Vec3(Math.cos(angle), 0.25D - 0.5D * (1F - left), Math.sin(angle)).scale((0.4D + 0.3D * chance.nextDouble()) * open);
                green.leaf(stem.get(i), out, 0.2D * open);
            }
    }

    @Override
    void render(GlowCanvas canvas, float time, float detail)
    {
        veins(canvas, time);
        for (Bond bond : bonds)
            grip(canvas, bond, time);
        float wave = power * fade(time, range / CREEP * 0.5F, range / CREEP + 8F);
        if (allAround && wave > 0.01F)
        {
            ground.wall(canvas, colour, Math.min(range, time * CREEP), time, Math.max(24, Math.round(56F * detail)), wave, 0.8F + 0.25F * level);
            canvas.spot(feet.add(0D, 0.3D, 0D), 2D + 0.4D * level, halo.times(power * fade(time, 0F, 14F) * 0.7F));
        }
        for (int i = 0; i < vines.size(); i++)
            flowers(canvas, vines.get(i), i, time);
        if (level >= 3)
            spores(canvas, time, detail);
    }

    /** Light that runs along the roots as they grow and then beats in them. */
    private void veins(GlowCanvas canvas, float time)
    {
        for (int i = 0; i < creepers.size(); i++)
        {
            Creeper creeper = creepers.get(i);
            float left = left(time, creeper.bond == null ? lasting : creeper.bond.endsAt);
            float length = creeper.points.size() * 0.8F;
            float run = Mth.clamp((time - creeper.from) * CREEP / length, 0F, 1F);
            List<Vec3> shown = until(creeper.points, run);
            if (shown.size() < 2 || left <= 0F)
                continue;
            float strength = power * left * left * (0.22F + 0.12F * Mth.sin(time * 0.22F + i));
            canvas.taper(shown, 0.22D, 0.1D, halo.times(strength), halo.times(strength * 0.6F));
            if (run < 1F)
            {
                Vec3 tip = shown.get(shown.size() - 1);
                canvas.spot(tip, 0.45D, colour.times(power * 0.8F));
                canvas.taper(shown, 0.02D, 0.06D, colour.times(0F), colour.whiter(0.4F).times(power));
            }
        }
    }

    private void grip(GlowCanvas canvas, Bond bond, float time)
    {
        float left = left(time, bond.endsAt);
        float caught = rise(time, bond.arrival, bond.arrival + 3F) * fade(time, bond.arrival + 3F, bond.arrival + 16F);
        float partial = Mth.clamp(time - age, 0F, 1F);
        Vec3 foot = bond.victim.getPosition(partial).add(0D, 0.1D, 0D);
        canvas.spot(foot, 0.9D * bond.victim.getBbWidth() + 0.6D, colour.times(power * caught * 0.8F));
        for (List<Vec3> coil : coils(bond, time))
            canvas.path(coil, false, 0.11D, halo.times(power * left * left * (0.25F + 0.1F * Mth.sin(time * 0.25F) + 0.5F * caught)));
        if (bond.firm && AbilityPoses.isOwnView(bond.victim) && left > 0F)
            Shapes.veil(canvas, bond.victim, partial, time * 0.004F, colour.times(power * (0.18F * left + 0.4F * caught)));
    }

    /** Flowers that open along a vine, the greatest one at its tip. */
    private void flowers(GlowCanvas canvas, Vine vine, int index, float time)
    {
        List<Vec3> stem = stem(vine, time);
        float open = rise(time, vine.from + 12F, vine.from + 28F);
        float strength = power * open * left(time, lasting);
        if (strength < 0.01F || stem.size() < VINE_POINTS)
            return;
        Light petal = Light.of(0xFFB4E8).times(0.8F);
        for (int i = 5; i < stem.size(); i += 3)
        {
            boolean tip = i + 3 >= stem.size();
            Vec3 at = stem.get(tip ? stem.size() - 1 : i);
            double size = (tip ? 0.42D : 0.22D) * open;
            Random chance = new Random(Arcs.mix(seed, index, i));
            Vec3 face = new Vec3(chance.nextDouble() - 0.5D, 0.6D, chance.nextDouble() - 0.5D).normalize();
            Vec3 right = face.cross(new Vec3(1D, 0D, 0.3D)).normalize();
            Vec3 up = right.cross(face);
            for (int leaf = 0; leaf < PETALS; leaf++)
            {
                double angle = (double) leaf / PETALS * Mth.TWO_PI + 0.2D * Math.sin(time * 0.05D);
                Vec3 out = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                canvas.line(at, at.add(out.scale(size)).add(face.scale(size * 0.45D)), size * 0.12D, size * 0.42D, colour.whiter(0.6F).times(strength), petal.times(strength * 0.5F));
            }
            canvas.spot(at, size * 1.9D, halo.times(strength * 0.5F));
            canvas.spot(at.add(face.scale(size * 0.2D)), size * 0.4D, Light.of(0xFFF2A0).times(strength * (0.8F + 0.2F * Mth.sin(time * 0.2F + i))));
        }
    }

    /** Points of light that rise from the plants. */
    private void spores(GlowCanvas canvas, float time, float detail)
    {
        float strength = power * rise(time, 6F, 16F) * left(time, lasting);
        if (strength < 0.01F)
            return;
        int count = Math.round((allAround ? 26F * (level - 2) : 14F) * detail);
        for (int i = 0; i < count; i++)
        {
            Random chance = new Random(Arcs.mix(seed, i, 61L));
            Vec3 foot = feet;
            double reach = range;
            if (!allAround)
            {
                if (bonds.isEmpty())
                    return;
                foot = bonds.get(i % bonds.size()).victim.position();
                reach = 1.2D;
            }
            float life = (time / (50F + 40F * chance.nextFloat()) + chance.nextFloat()) % 1F;
            double angle = chance.nextDouble() * Mth.TWO_PI;
            double out = reach * Math.sqrt(chance.nextDouble());
            double drift = 0.35D * Math.sin(time * 0.05D + i);
            canvas.spot(foot.add(Math.cos(angle) * out + drift, life * (level >= VINES_FROM ? SEEN_TOP : 2.2F), Math.sin(angle) * out - drift), 0.04D + 0.03D * chance.nextDouble(),
                (i % 5 == 0 ? Light.of(0xFFF2A0) : colour.whiter(0.3F)).times(strength * Mth.sin(life * Mth.PI)));
        }
    }

    @Override
    Glow glow()
    {
        return new Glow(feet.add(0D, 1D, 0D), allAround ? Math.round((3F + level) * left(age, lasting)) : 0);
    }
}
