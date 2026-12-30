package com.wolffsmod.npcs.teams;

import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.model.NpcSkins;
import com.wolffsmod.npcs.mounts.NpcMounts;
import com.wolffsmod.npcs.names.*;
import com.wolffsmod.npcs.properties.NpcPresentation;
import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.sim.NpcTuning.Value;
import com.wolffsmod.npcs.soldier.FlanSoldierLoadout;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.soldier.NpcSpecies;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.CustomEntities;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.ThreadLocalRandom;

/** Soldiers of a class outside battles, for squads that are hired or called. They fight as bots do but belong to no team. Server thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SquadSoldiers
{
    /** Blocks round the spot the soldiers of one squad are spread over. */
    private static final double SPREAD = 2.5D;

    /** @return the soldier, already in the level, or empty when the class is not installed */
    public static Optional<EntityNPCInterface> create(ServerLevel level, String team, String playerClass, Vec3 spot, int faction)
    {
        FlanSoldierSelection selection = FlanSoldierSelection.resolve(team, playerClass).orElse(null);
        if (selection == null)
            return Optional.empty();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vec3 position = BotFactory.freeSpot(level, spot.add(random.nextDouble(-SPREAD, SPREAD), 0D, random.nextDouble(-SPREAD, SPREAD)), random);
        if (!level.noCollision(CustomEntities.entityCustomNpc.getDimensions().makeBoundingBox(position)))
            position = BotFactory.freeSpot(level, spot, random);
        EntityCustomNpc npc = new EntityCustomNpc(CustomEntities.entityCustomNpc, level);
        npc.moveTo(position.x, position.y, position.z, random.nextFloat() * 360F, 0F);
        NpcDisplayNames.literalTitle(npc.display, "");
        name(npc, selection);
        selection = FlanSoldierLoadout.apply(npc, selection);
        NpcSpecies.fillStatistics(npc);
        NpcMounts.equip(npc, null, true);
        NpcPresentation.of(npc).setBloodEffects(true);
        if (selection.wearsClassSkin())
        {
            selection.write(npc.modelData.extra);
            NpcSkins.markClassSkin(npc);
        }
        NpcTuning tuning = NpcTuning.of(npc);
        tuning.set(Value.GRENADE_USE, NpcTuning.Throwing.FREQUENT.ordinal());
        tuning.set(Value.DUTY, NpcTuning.Duty.FROM_EQUIPMENT.ordinal());
        tuning.set(Value.ALERT_RADIUS, BotFactory.ALERT_RADIUS);
        tuning.set(Value.COLLISION, NpcTuning.Collision.PLAYERS.ordinal());
        ((NpcWeaponSettings) npc.stats).wolffsmodnpcsWeaponOptions().set(Feature.WEAPON_FIRING_RANGE, true);
        npc.setFaction(faction);
        npc.advanced.attackOtherFactions = true;
        npc.stats.spawnCycle = BotFactory.NEVER_RESPAWN;
        npc.ais.canSprint = true;
        npc.ais.returnToStart = false;
        npc.ais.setStartPos(BlockPos.containing(position));
        npc.updateClient = true;
        npc.updateAI = true;
        level.addFreshEntity(npc);
        npc.setHealth(npc.getMaxHealth());
        return Optional.of(npc);
    }

    private static void name(EntityCustomNpc npc, FlanSoldierSelection selection)
    {
        String team = selection.team() == null ? "" : selection.team().getShortName();
        String playerClass = selection.playerClass().getShortName();
        SoldierNameAssociations associations = SoldierNameAssociations.current();
        OptionalInt generator = associations.find(team, playerClass);
        if (generator.isEmpty())
        {
            NpcDisplayNames.bindName(npc.display, selection.playerClass());
            return;
        }
        int gender = associations.gender(team, playerClass);
        npc.display.setMarkovGeneratorId(generator.getAsInt());
        npc.display.setMarkovGender(gender);
        npc.display.setName(SoldierNames.generate(generator.getAsInt(), gender));
    }

    /** Lets a soldier get into the vehicle its leader rides. */
    public static void ridesAlong(EntityNPCInterface npc)
    {
        ((NpcWeaponSettings) npc.stats).wolffsmodnpcsWeaponOptions().set(Feature.DRIVE_DRIVEABLES, true);
    }
}
