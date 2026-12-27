package com.flansmodultimate.common.medicine;

import com.flansmodultimate.common.types.ToolType;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The blood and the open wounds of one player, after the Labjac fork. Bullets open light wounds; many of them become a
 * heavy bleeding, and many of those an internal one that only surgery stops. Blood comes back by itself unless too
 * much is lost.
 */
public final class BleedingState
{
    public static final float FULL_BLOOD = 100F;
    /** Below this blood no longer comes back by itself, only by a transfusion. */
    static final float NO_RECOVERY = 30F;
    private static final float SLOW_RECOVERY = 50F;
    private static final float HEAVY_THRESHOLD = 5F;
    private static final float INTERNAL_THRESHOLD = 25F;
    private static final int FAST_INTERVAL = 60;
    private static final int SLOW_INTERVAL = 120;

    /** How badly the player bleeds, for the screen. */
    public enum Severity
    {
        NONE, LIGHT, HEAVY, INTERNAL
    }

    @Getter
    private float blood = FULL_BLOOD;
    private float light;
    private float heavy;
    private boolean internal;
    /** What clients were told; the server works it out from the wounds. */
    private Severity shown = Severity.NONE;
    private int ticks;
    /** Who caused the latest wound, for the credit when the player bleeds to death. */
    @Getter @Nullable
    private UUID attacker;

    /** Opens a wound; the damage counts times the round's {@code bleedMultiplier}. */
    @SuppressWarnings("java:S1940") // the negated comparison also turns NaN away
    public void wound(float amount, @Nullable UUID attackerId)
    {
        if (!(amount > 0F))
            return;
        light += amount;
        attacker = attackerId;
        worsen();
    }

    /**
     * One tick of bleeding.
     *
     * @return whether the effects of the lost blood are due and the client should hear of the new state
     */
    public boolean tick()
    {
        if (isHealthy())
        {
            ticks = 0;
            attacker = null;
            return false;
        }
        ticks++;
        if (ticks % FAST_INTERVAL != 0)
            return false;
        if (blood > SLOW_RECOVERY)
            blood = Math.min(FULL_BLOOD, blood + 1F);
        if (internal)
        {
            blood -= 2F;
            heavy = Math.max(0F, heavy - 1F);
        }
        if (ticks % SLOW_INTERVAL == 0)
            bleedSlowly();
        blood = Math.max(0F, blood);
        return true;
    }

    private void bleedSlowly()
    {
        if (blood > NO_RECOVERY && blood <= SLOW_RECOVERY)
            blood += 1F;
        if (light > 0F)
        {
            blood -= 3F;
            light = Math.max(0F, light - 1F);
        }
        if (heavy > 0F)
        {
            blood -= 2F;
            heavy = Math.max(0F, heavy - 1F);
        }
        worsen();
    }

    private void worsen()
    {
        if (light > HEAVY_THRESHOLD)
            heavy = Math.max(heavy, light - HEAVY_THRESHOLD);
        if (heavy > INTERNAL_THRESHOLD)
            internal = true;
    }

    /**
     * Treats the wounds with a medical tool, and gives blood if it holds any.
     *
     * @return whether there was anything to treat
     */
    public boolean treat(ToolType tool)
    {
        boolean treated = false;
        if (tool.isSurgery() && getSeverity() != Severity.NONE)
        {
            light = heavy = 0F;
            internal = false;
            blood = Math.max(1F, blood - 1F);
            treated = true;
        }
        if (tool.isSuperBandAid() && (light > 0F || heavy > 0F))
        {
            light = heavy = 0F;
            treated = true;
        }
        if (tool.isBandAid() && light > 0F)
        {
            light = 0F;
            treated = true;
        }
        if (tool.isTransfusion() && tool.getHealAmount() > 0 && blood < FULL_BLOOD)
        {
            blood = Math.min(FULL_BLOOD, blood + tool.getHealAmount());
            treated = true;
        }
        return treated;
    }

    /** Draws blood with a needle, which leaves a light wound; refused when it would leave the player unable to recover. */
    public boolean draw(int amount)
    {
        if (amount <= 0 || blood - amount <= NO_RECOVERY)
            return false;
        blood -= amount;
        wound(3F, null);
        return true;
    }

    public Severity getSeverity()
    {
        if (internal)
            return Severity.INTERNAL;
        if (heavy > 0F)
            return Severity.HEAVY;
        return light > 0F ? Severity.LIGHT : shown;
    }

    public boolean isBledOut()
    {
        return blood <= 0F;
    }

    public boolean isHealthy()
    {
        return blood >= FULL_BLOOD && getSeverity() == Severity.NONE;
    }

    public void reset()
    {
        blood = FULL_BLOOD;
        light = heavy = 0F;
        internal = false;
        shown = Severity.NONE;
        ticks = 0;
        attacker = null;
    }

    /** On the client: takes over what the server said. */
    public void show(float serverBlood, Severity severity)
    {
        reset();
        blood = serverBlood;
        shown = severity;
    }
}
