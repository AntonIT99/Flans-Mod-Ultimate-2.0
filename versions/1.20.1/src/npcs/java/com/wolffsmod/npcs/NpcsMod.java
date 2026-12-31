package com.wolffsmod.npcs;

import com.flansmodultimate.api.commandcentre.FlansCommandCentre;
import com.flansmodultimate.api.projectiles.FlansProjectiles;
import com.mojang.logging.LogUtils;
import com.wolffsmod.npcs.combat.NpcPosture;
import com.wolffsmod.npcs.combat.NpcVehicleCombat;
import com.wolffsmod.npcs.drivers.NpcDrivers;
import com.wolffsmod.npcs.services.NpcServices;
import com.wolffsmod.npcs.model.FlanModelEntities;
import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.platform.HiddenMapIconsSource;
import com.wolffsmod.npcs.platform.network.NpcNetworkPlatform;
import com.wolffsmod.npcs.scripting.FlansScriptApi;
import com.wolffsmod.npcs.tactics.NpcThreats;
import com.wolffsmod.npcs.teams.BattleEras;
import com.wolffsmod.npcs.teams.BattlesSection;
import com.wolffsmod.npcs.teams.EvilMachines;
import com.wolffsmod.npcs.teams.FriendlyFire;
import com.wolffsmod.npcs.teams.NpcSuppression;
import com.wolffsmod.npcs.teams.PredefinedFactions;
import com.wolffsmod.npcs.teams.TeamsBots;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Entrypoint of Flan's Ultimate 2: NPC Vehicles &amp; Soldiers, which lets Custom NPCs soldiers use Flan's Mod
 * Ultimate vehicles and weapons. Both mods are mandatory dependencies declared in the module's mod metadata. Game
 * events reach the module through {@code platform.NpcsGameEvents}.
 */
@Mod(NpcsMod.MOD_ID)
public class NpcsMod
{
    public static final String MOD_ID = "wolffsmodnpcs";
    public static final Logger log = LogUtils.getLogger();

    @SuppressWarnings("java:S1118")
    public NpcsMod(FMLJavaModLoadingContext context)
    {
        IEventBus modEventBus = context.getModEventBus();
        context.registerConfig(ModConfig.Type.COMMON, NpcsCommonConfig.SPEC);
        modEventBus.addListener(FlanModelEntities::registerEntityTypes);
        modEventBus.addListener(FlanModelEntities::registerAttributes);
        modEventBus.addListener(HiddenMapIconsSource::register);
        NpcNetwork.register();
        NpcNetworkPlatform.init(modEventBus);
        TeamsBots.register();
        FlansProjectiles.addSuppressionListener(NpcThreats.INSTANCE);
        FlansProjectiles.addSuppressionListener(NpcSuppression.INSTANCE);
        FlansProjectiles.addArmorImpactListener(NpcVehicleCombat::impact);
        FriendlyFire.register();
        EvilMachines.register();
        NpcDrivers.register();
        NpcServices.register();
        BattleEras.register();
        PredefinedFactions.register();
        NpcPosture.register();
        FlansCommandCentre.addSection(BattlesSection.KEY, BattlesSection::build);
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(FlansScriptApi::register));
    }
}
