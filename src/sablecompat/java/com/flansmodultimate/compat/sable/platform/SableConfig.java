package com.flansmodultimate.compat.sable.platform;

import com.flansmodultimate.compat.sable.SableTuning;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings of the Sable integration, kept in their own file so they exist only where Sable does. */
final class SableConfig
{
    private static final ModConfigSpec.DoubleValue MASS_UNIT_KG;
    private static final ModConfigSpec.DoubleValue BLAST_BLOCK_IMPULSE;
    private static final ModConfigSpec SPEC;

    static
    {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        MASS_UNIT_KG = builder
            .comment("Kilograms in one unit of Sable mass, of which an ordinary block has one. Scales how hard vehicle weight,",
                "vehicle collisions, recoil and shot impacts push a structure. 0 switches those forces off.")
            .defineInRange("massUnitKg", SableTuning.DEFAULT_MASS_UNIT_KG, 0D, 1000000D);
        BLAST_BLOCK_IMPULSE = builder
            .comment("Impulse an explosion of this mod gives a structure per block it breaks. Sable uses 5 for vanilla explosions.", "0 stops explosions from pushing structures.")
            .defineInRange("blastBlockImpulse", SableTuning.DEFAULT_BLAST_BLOCK_IMPULSE, 0D, 1000D);
        SPEC = builder.build();
    }

    private SableConfig() {}

    static void register(ModContainer container)
    {
        container.registerConfig(ModConfig.Type.SERVER, SPEC, "flansmodultimate-sable-server.toml");
        // Read before a server has loaded the file, and on the client, the defaults apply.
        SableTuning.setMassUnitKg(() -> SPEC.isLoaded() ? MASS_UNIT_KG.get() : SableTuning.DEFAULT_MASS_UNIT_KG);
        SableTuning.setBlastBlockImpulse(() -> SPEC.isLoaded() ? BLAST_BLOCK_IMPULSE.get() : SableTuning.DEFAULT_BLAST_BLOCK_IMPULSE);
    }
}
