package com.flansmodultimate.common.driveables.companion;

/** What the owner of a companion aircraft told it to do while nobody sits in it. */
public enum CompanionOrder
{
    /** Nothing yet: it stands where it was left, as any other aircraft. */
    NONE,
    /** Comes to its owner and goes with them. */
    FOLLOW,
    /** Stays where it is, and still defends its owner and itself. */
    STAY;

    public static CompanionOrder byName(String name)
    {
        for (CompanionOrder order : values())
        {
            if (order.name().equals(name))
                return order;
        }
        return NONE;
    }
}
