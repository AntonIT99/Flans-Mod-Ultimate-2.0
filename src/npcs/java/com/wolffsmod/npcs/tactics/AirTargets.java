package com.wolffsmod.npcs.tactics;

/** When soldiers on foot may fire at aircraft in the air. Landed aircraft are ordinary targets whatever the rule says. */
public enum AirTargets
{
    /** With any weapon. */
    ALWAYS,
    /** Only with a weapon that fires missiles. */
    MISSILES_ONLY,
    /** With no weapon. */
    NEVER;

    /** What an NPC or a round of bots asks for: a rule of its own, or whatever holds without one. Saved by its index, so a new choice goes at the end. */
    public enum Choice
    {
        INHERIT, ALWAYS, MISSILES_ONLY, NEVER;

        /** @return the rule chosen, or the one inherited */
        public AirTargets or(AirTargets inherited)
        {
            return switch (this)
            {
                case INHERIT -> inherited;
                case ALWAYS -> AirTargets.ALWAYS;
                case MISSILES_ONLY -> AirTargets.MISSILES_ONLY;
                case NEVER -> AirTargets.NEVER;
            };
        }
    }
}
