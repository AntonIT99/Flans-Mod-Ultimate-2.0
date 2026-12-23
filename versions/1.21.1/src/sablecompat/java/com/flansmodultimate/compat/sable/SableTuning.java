package com.flansmodultimate.compat.sable;

import lombok.Setter;

import java.util.function.DoubleSupplier;

/** Server-tunable scales between this mod's physical units and Sable's. */
public final class SableTuning
{
    public static final double DEFAULT_MASS_UNIT_KG = 1000D;
    public static final double DEFAULT_BLAST_BLOCK_IMPULSE = 5D;

    @Setter
    private static DoubleSupplier massUnitKg = () -> DEFAULT_MASS_UNIT_KG;

    @Setter
    private static DoubleSupplier blastBlockImpulse = () -> DEFAULT_BLAST_BLOCK_IMPULSE;

    private SableTuning() {}

    /** Kilograms in one unit of Sable mass, of which an ordinary block has one. Zero or less switches vehicle and gunfire forces off. */
    public static double massUnitKg()
    {
        return massUnitKg.getAsDouble();
    }

    /** Impulse a blast gives a structure per block it breaks, as Sable does for a vanilla explosion. */
    public static double blastBlockImpulse()
    {
        return blastBlockImpulse.getAsDouble();
    }
}
