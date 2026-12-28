package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.AbilityType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Bends the light around the caster. At first that only works while they stand still or sneak, from a level on also while they run. Mobs lose
 * track of whoever they are not close to, and an attack ends it, with more force in the first blow at high levels. A link of the caster to
 * themselves tells the clients that nobody sees them now. Server side.
 */
public final class AbilityCloak implements AbilityStream
{
    /** Ticks until it has closed, and until it closes again after something disturbed it. */
    private static final int GATHER_TICKS = 8;
    private static final int RETURN_TICKS = 14;
    /** Ticks in which the clients let an edge of light run up the body, which is only gone after that. */
    private static final int CLOSE_TICKS = 9;
    /** Blocks per tick up to which somebody counts as standing still; sneaking is slower. */
    private static final double STILL = 0.11D;
    /** Blocks around the caster in which mobs are made to lose track of them, and ticks between two times. */
    private static final double DECEIVED = 40D;
    private static final int DECEIVE_TICKS = 4;

    /** Ticks after the end of a cloak in which a blow still comes as a surprise, as a shot takes a moment to arrive. */
    private static final int AMBUSH_TICKS = 30;

    private static final Map<LivingEntity, AbilityCloak> cloaks = new HashMap<>();
    private static final Map<LivingEntity, Ambush> ambushes = new WeakHashMap<>();

    private final LivingEntity caster;
    private final AbilityType type;
    private final int level;
    private final List<AbilityLink> hiddenLinks;
    private Vec3 last;
    private int seenFor = GATHER_TICKS;
    private int hiddenFor;
    private boolean hidden;
    private boolean revealed;

    /** What the first blow out of hiding adds, up to a tick of the attacker. */
    private record Ambush(float bonus, int until)
    {}

    AbilityCloak(LivingEntity caster, AbilityType type, int level)
    {
        this.caster = caster;
        this.type = type;
        this.level = level;
        hiddenLinks = List.of(new AbilityLink(caster.getId(), caster.getId(), false));
        last = caster.position();
        cloaks.put(caster, this);
    }

    /** Whether somebody fails to see the entity, as a cloak hides it and they are not close enough. */
    public static boolean hides(@Nullable LivingEntity entity, LivingEntity from)
    {
        AbilityCloak cloak = entity == null || cloaks.isEmpty() ? null : cloaks.get(entity);
        return cloak != null && cloak.hidden && from.distanceTo(entity) > cloak.type.getRange(cloak.level) && !AbilitySense.feels(from, entity);
    }

    /** Whoever carries a flag in a round has to be seen. */
    static boolean isFlagCarrier(LivingEntity entity)
    {
        TeamsManager teams = TeamsManager.getInstance();
        return teams.isRoundRunning() && teams.getFlagCarriedBy(entity) != null;
    }

    /** An attack or a shot of the entity gives it away. */
    public static void reveal(LivingEntity entity)
    {
        AbilityCloak cloak = cloaks.isEmpty() ? null : cloaks.get(entity);
        if (cloak == null || cloak.revealed)
            return;
        float bonus = cloak.type.getDamageBonus(cloak.level);
        if (cloak.hidden && bonus > 0F)
            ambushes.put(entity, new Ambush(bonus, entity.tickCount + AMBUSH_TICKS));
        cloak.revealed = true;
        cloak.disturb();
    }

    /** The damage of a blow, which is harder out of hiding; it gives the attacker away, and the victim for a moment. */
    static float strike(LivingEntity victim, @Nullable LivingEntity attacker, float amount)
    {
        AbilityCloak struck = cloaks.get(victim);
        if (struck != null)
            struck.disturb();
        if (attacker == null || attacker == victim)
            return amount;
        reveal(attacker);
        Ambush ambush = ambushes.get(attacker);
        if (ambush == null || attacker.tickCount > ambush.until)
            return amount;
        // Everything that arrives in this tick is the same blow, such as the pellets of one shot.
        ambushes.put(attacker, new Ambush(ambush.bonus, attacker.tickCount));
        return amount * (1F + ambush.bonus);
    }

    private void disturb()
    {
        seenFor = RETURN_TICKS;
        hide(false);
    }

    @Override
    public void tick(int age)
    {
        Vec3 now = caster.position();
        double step = now.subtract(last).horizontalDistance();
        last = now;
        if (step > STILL && !type.worksInMotion(level))
            seenFor = RETURN_TICKS;
        else if (seenFor > 0)
            seenFor--;
        hide(seenFor <= 0);
        if (hidden && age % DECEIVE_TICKS == 0)
            for (Mob mob : caster.level().getEntitiesOfClass(Mob.class, caster.getBoundingBox().inflate(DECEIVED), mob -> hides(caster, mob)))
                AbilityMindTrick.calm(mob, foe -> foe == caster);
    }

    /** Vanilla mobs and other mods go by the invisibility everybody knows, which is that of the potion otherwise. */
    private void hide(boolean away)
    {
        hidden = away;
        hiddenFor = away ? hiddenFor + 1 : 0;
        caster.setInvisible(hiddenFor > CLOSE_TICKS || caster.hasEffect(MobEffects.INVISIBILITY));
    }

    @Override
    public List<AbilityLink> getLinks()
    {
        return hidden ? hiddenLinks : List.of();
    }

    @Override
    public boolean isInterrupted()
    {
        return revealed || isFlagCarrier(caster);
    }

    @Override
    public void end()
    {
        hide(false);
        cloaks.remove(caster, this);
    }

    static void clear()
    {
        cloaks.clear();
        ambushes.clear();
    }
}
