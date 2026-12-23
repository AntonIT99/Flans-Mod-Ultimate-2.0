package com.flansmodultimate.compat.sable.platform;

import com.flansmodultimate.common.driveables.physics.CarrierOperations;
import com.flansmodultimate.compat.sable.SableTuning;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings of the Sable integration, kept in their own file so they exist only where Sable does. */
final class SableConfig
{
    private static final ModConfigSpec.DoubleValue MASS_UNIT_KG;
    private static final ModConfigSpec.DoubleValue BLAST_BLOCK_IMPULSE;
    private static final ModConfigSpec.BooleanValue CARRIER_OPERATIONS;
    private static final ModConfigSpec.DoubleValue ARREST_DECELERATION_MS2;
    private static final ModConfigSpec.DoubleValue CATAPULT_SPEED_FACTOR;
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
        CARRIER_OPERATIONS = builder
            .comment("Whether aircraft with CarrierLandable are arrested when they land on a structure with the throttle below 20%,",
                "and launched by catapult when their pilot holds the throttle forward while they are secured to a deck.")
            .define("carrierOperations", true);
        ARREST_DECELERATION_MS2 = builder.comment("Deceleration of an arrested landing, in m/s^2. The default is 3 g.")
            .defineInRange("arrestDecelerationMs2", CarrierOperations.DEFAULT_ARREST_DECELERATION_MS2, 1D, 200D);
        CATAPULT_SPEED_FACTOR = builder.comment("Speed a catapult launches at, as a multiple of the aircraft's takeoff speed.")
            .defineInRange("catapultSpeedFactor", CarrierOperations.DEFAULT_CATAPULT_SPEED_FACTOR, 1D, 3D);
        SPEC = builder.build();
    }

    private SableConfig() {}

    static void register(ModContainer container)
    {
        container.registerConfig(ModConfig.Type.SERVER, SPEC, "flansmodultimate-sable-server.toml");
        // Read before a server has loaded the file, and on the client, the defaults apply.
        SableTuning.setMassUnitKg(() -> SPEC.isLoaded() ? MASS_UNIT_KG.get() : SableTuning.DEFAULT_MASS_UNIT_KG);
        CarrierOperations.setEnabled(() -> !SPEC.isLoaded() || CARRIER_OPERATIONS.get());
        CarrierOperations.setArrestDecelerationMs2(() -> SPEC.isLoaded() ? ARREST_DECELERATION_MS2.get() : CarrierOperations.DEFAULT_ARREST_DECELERATION_MS2);
        CarrierOperations.setCatapultSpeedFactor(() -> SPEC.isLoaded() ? CATAPULT_SPEED_FACTOR.get() : CarrierOperations.DEFAULT_CATAPULT_SPEED_FACTOR);
        SableTuning.setBlastBlockImpulse(() -> SPEC.isLoaded() ? BLAST_BLOCK_IMPULSE.get() : SableTuning.DEFAULT_BLAST_BLOCK_IMPULSE);
    }
}
