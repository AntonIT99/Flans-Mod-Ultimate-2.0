package com.flansmodultimate.common.raytracing;

/**
 * The parts of a player or humanoid NPC a round can strike. {@link #HEAD} and {@link #BODY} cover the whole head and torso
 * unless {@code splitHeadAndTorsoHitboxes} is enabled: then, as in the Labjac Edition, {@link #HEAD} is the cranium above
 * the eyes, {@link #FACE} and {@link #NAPE} share the head below the eyes, and {@link #BODY} and {@link #BACK} are the
 * front and rear halves of the torso.
 */
public enum EnumHitboxType
{
    LEGS, BODY, HEAD, LEFTARM, RIGHTARM, LEFTITEM, RIGHTITEM, BACK, NAPE, FACE;

    /** @return the whole body part this box belongs to: the head for the face and nape, the body for the back */
    public EnumHitboxType part()
    {
        return switch (this)
        {
            case NAPE, FACE -> HEAD;
            case BACK -> BODY;
            default -> this;
        };
    }

    /** @return whether a hit here counts as a headshot */
    public boolean isHead()
    {
        return part() == HEAD;
    }
}
