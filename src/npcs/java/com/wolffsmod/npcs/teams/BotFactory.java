package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.WeaponMount;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.flansmodultimate.api.entity.IBotType;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.eras.IEraContext;
import com.flansmodultimate.api.teams.*;
import com.wolffsmod.npcs.NpcsMod;
import com.wolffsmod.npcs.combat.NpcAmmunition;
import com.wolffsmod.npcs.combat.NpcSkill;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.model.*;
import com.wolffsmod.npcs.mounts.NpcMounts;
import com.wolffsmod.npcs.names.*;
import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.presets.NpcPreset;
import com.wolffsmod.npcs.properties.NpcPresentation;
import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.sim.NpcTuning.Tactic;
import com.wolffsmod.npcs.sim.NpcTuning.Value;
import com.wolffsmod.npcs.soldier.FlanSoldierLoadout;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.soldier.NpcSpecies;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.CustomEntities;
import noppes.npcs.api.NpcAPI;
import noppes.npcs.api.entity.IEntity;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataRanged;
import noppes.npcs.entity.data.DataStats;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/**
 * Makes the NPC of a bot slot: a soldier with a Flan class's loadout, made plain or from the team's Custom NPCs clone, or
 * a vehicle, plane, mecha or AA gun wearing its definition's model, or a soldier crewing such a vehicle. Either way the NPC
 * joins the team's faction, and the round as a combatant when it fights one, never respawns by Custom NPCs' own rules, and is marked as a bot. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BotFactory
{
    /** Custom NPCs' respawn setting for an NPC that stays dead. */
    static final int NEVER_RESPAWN = 3;
    /** Legacy moving type on generated bots, migrated so vehicle combat paths can move their hulls. */
    private static final int STANDING = 0;
    private static final int WANDERING = 1;
    private static final int SHOW_NAME = 0;
    private static final int HIDE_NAME = 1;
    private static final double SPREAD = 1.5D;
    /** Places tried around a spawn point for a soldier to fit. */
    private static final int SPOT_ATTEMPTS = 6;
    private static final double SOLDIER_HALF_WIDTH = 0.3D;
    private static final double SOLDIER_HEIGHT = 1.95D;
    /** Inventory slots of a Custom NPC, which hold spare ammunition. */
    private static final int INVENTORY_SLOTS = 9;
    /** Custom NPCs' best ranged accuracy. */
    private static final int MAX_ACCURACY = 100;
    /** Blocks within which a bot tells the bots of its side who is shooting at it, unless its clone has a radius of its own. */
    static final int ALERT_RADIUS = 48;
    /** Key, in the persistent data, of the level a bot was trained to and the stats it was trained from. */
    private static final String NBT_TRAINING = "WolffsModTraining";
    private static final String NBT_LEVEL = "level";
    private static final String NBT_PRESET = "WolffsModBotPreset";
    private static final String NBT_AIRCRAFT_ALLOCATION = "WolffsModAircraftAllocation";
    private static final String NBT_ACCURACY = "accuracy";
    private static final String NBT_AGGRO = "aggro";
    private static final String NBT_HEALTH = "health";
    private static final String NBT_DELAY_MIN = "delay_min";
    private static final String NBT_DELAY_MAX = "delay_max";

    /**
     * What a bot is made with.
     *
     * @param combatant
     *            whether the bot fights in the Teams round being played, which judges it as one of a team's players; false
     *            for a battle outside rounds
     */
    public record Order(BotSlot slot, ITeam team, int factionId, BotSettings settings, BotSettings.TeamForce force, UUID instance, Vec3 position, @Nullable String nameList, boolean combatant)
    {}

    /** What a bot is to its round. */
    private enum Membership
    {
        SOLDIER, VEHICLE,
        /** A soldier riding in a vehicle bot, which neither fills a place of its own nor counts on capture points. */
        CREW
    }

    /** @return the new soldier, already in the level, or empty when the team offers no class */
    public static Optional<EntityNPCInterface> soldier(ServerLevel level, Order order, RandomGenerator random)
    {
        Vec3 position = order.position();
        return soldier(level, order, order.slot().getRole(), position, random, order.slot().getSource() != BotSlot.Source.CARGO, npc ->
        {
            name(npc, order, random);
            if (order.slot().getSource() == BotSlot.Source.COMMANDER)
            {
                NpcDisplayNames.literalTitle(npc.display, "Commander");
                NpcTuning.of(npc).set(Value.TACTIC, Tactic.CUSTOM_NPCS.ordinal());
            }
            join(npc, order, position, Membership.SOLDIER);
        });
    }

    /**
     * Makes a soldier to crew the vehicle bot of an order, as the team's soldiers are made, with a name of its own.
     *
     * @return the new soldier, already in the level, or empty when the team offers no such class
     */
    public static Optional<EntityNPCInterface> crewman(ServerLevel level, Order order, String playerClass, Vec3 position, RandomGenerator random)
    {
        return soldier(level, order, playerClass, position, random, false, npc ->
        {
            String name = chooseName(npc, order, playerClass, "", random);
            if (name.isEmpty() && !order.force().usesClone())
                NpcDisplayNames.bindName(npc.display, order.team());
            else if (!name.isEmpty())
                npc.display.setName(name);
            join(npc, order, position, Membership.CREW);
        });
    }

    /** @param mounted whether the soldier rides the horse of its class, which one bound for a seat in a vehicle does not */
    private static Optional<EntityNPCInterface> soldier(ServerLevel level, Order order, String className, Vec3 position, RandomGenerator random, boolean mounted, Consumer<EntityNPCInterface> enlist)
    {
        IPlayerClass asked = order.team().getClasses().stream().filter(candidate -> candidate.getShortName().equals(className)).findFirst().map(IPlayerClass.class::cast).orElse(null);
        // The soldiers a troop transport carries are of its bot type, which belongs to no team.
        if (asked == null && order.slot().getSource() == BotSlot.Source.CARGO)
            asked = FlansModApi.getBotType(className).orElse(null);
        // An era window swaps a blocked class for one the team may play; with none left, the bot does not come.
        IEraContext context = BattleEras.contextFor(level, order);
        IPlayerClass playerClass = BattleEras.allowedClass(context, BotUniforms.dressed(order.team(), order.force()), asked);
        if (playerClass == null)
            return Optional.empty();
        EntityNPCInterface npc = fromClone(level, order.force(), position).orElse(null);
        boolean added = npc != null;
        if (npc == null)
        {
            EntityCustomNpc plain = new EntityCustomNpc(CustomEntities.entityCustomNpc, level);
            plain.moveTo(position.x, position.y, position.z, random.nextFloat() * 360F, 0F);
            NpcDisplayNames.literalTitle(plain.display, "");
            npc = plain;
        }
        FlanSoldierSelection selection = new FlanSoldierSelection(playerClass instanceof IBotType ? null : order.team().getBase(), playerClass)
            .withUniform(BotUniforms.choose(context, order, playerClass, level.random)).drawSpecies(level.random);
        // A clone may keep the weapons and armour its maker gave it instead of the class's loadout.
        if (!added || !order.force().isKeepCloneEquipment())
            FlanSoldierLoadout.apply(npc, selection);
        if (!mounted || !added || !order.force().isKeepCloneEquipment())
            NpcMounts.equip(npc, mounted ? playerClass.getHorse().orElse(null) : null, true);
        // A class carries a grenade or two per life, as for a player, so a bot throws them at any enemy it can safely reach
        // rather than saving them for a group the plain NPC default waits for. A clone keeps the strategy its maker chose.
        if (!added)
        {
            NpcSpecies.fillStatistics(npc);
            NpcPresentation.of(npc).setBloodEffects(true);
            npc.ais.canSprint = true;
            NpcTuning.of(npc).set(Value.GRENADE_USE, NpcTuning.Throwing.FREQUENT.ordinal());
            // Riflemen reach as far as their aim lets them hit, marksmen further, and their level's aim narrows that.
            ((NpcWeaponSettings) npc.stats).wolffsmodnpcsWeaponOptions().set(Feature.WEAPON_FIRING_RANGE, true);
        }
        // Only clients know the class skin and whether it needs the 64x32 model, so each client puts it on.
        if (npc instanceof EntityCustomNpc custom && !order.force().usesClone() && selection.wearsClassSkin())
        {
            selection.write(custom.modelData.extra);
            NpcSkins.markClassSkin(custom);
        }
        enlist.accept(npc);
        train(npc, order.settings());
        if (!added)
            level.addFreshEntity(npc);
        npc.setHealth(npc.getMaxHealth());
        return Optional.of(npc);
    }

    /** @return the new vehicle NPC, already in the level, or empty when the definition has no NPC model */
    public static Optional<EntityNPCInterface> vehicle(ServerLevel level, Order order, float yaw, RandomGenerator random)
    {
        Optional<FlanModelEntityType> type = FlanModelNpcs.type(order.slot().getRole());
        if (type.isPresent() && !BattleEras.allows(BattleEras.contextFor(level, order), type.get().getInfoType()))
            return Optional.empty();
        List<Integer> allowed = order.slot().getEntry() >= 0 && order.slot().getEntry() < order.force().getVehicles().size()
            ? order.force().getVehicles().get(order.slot().getEntry()).paintjobs()
            : List.of(0);
        List<Integer> available = type.map(FlanModelEntityType::getInfoType).map(IContentType::getPaintjobVariants).orElse(List.of()).stream().map(com.flansmodultimate.api.content.PaintjobVariant::id)
            .filter(id -> allowed.isEmpty() || allowed.contains(id)).toList();
        int paintjob = available.isEmpty() ? 0 : available.get(random.nextInt(available.size()));
        Optional<EntityCustomNpc> spawned = FlanModelNpcs.spawn(level, order.slot().getRole(), order.position(), yaw, paintjob);
        if (type.isEmpty() || spawned.isEmpty())
            return Optional.empty();
        EntityCustomNpc npc = spawned.get();
        NpcDisplayNames.literalTitle(npc.display, "");
        // The hull used for clearance must already face its validated yaw before the next bot is placed this tick.
        npc.setYBodyRot(yaw);
        npc.yBodyRotO = yaw;
        IContentType definition = type.get().getInfoType();
        BotRole role = BotRole.of(type.get().getKind(), definition);
        applyVehiclePreset(npc);
        NpcTuning tuning = NpcTuning.of(npc);
        switch (role)
        {
            case PLANE -> tuning.set(Value.FLIGHT_TYPE, NpcTuning.Flight.PLANE.ordinal());
            case HELICOPTER -> tuning.set(Value.FLIGHT_TYPE, NpcTuning.Flight.HELICOPTER.ordinal());
            case NAVAL -> tuning.set(Value.TERRAIN, NpcTuning.Terrain.WATERCRAFT.ordinal());
            case ARMOR -> tuning.set(Value.TERRAIN, NpcTuning.Terrain.GROUND.ordinal());
            default -> {
                // AA guns stay where they are placed and need no movement profile.
            }
        }
        Tactic tactic = switch (role)
        {
            case ARMOR -> Tactic.ADVANCE;
            case PLANE -> Tactic.STRAFING_RUN;
            case HELICOPTER -> Tactic.STRAFE;
            case AA -> Tactic.HOLD;
            // A ship keeps the water between itself and its target and brings its broadside round, rather than closing in on it.
            case NAVAL -> Tactic.CIRCLE;
            default -> Tactic.CUSTOM_NPCS;
        };
        tuning.set(Value.TACTIC, tactic.ordinal());
        if (order.slot().getEntry() >= 0 && order.slot().getEntry() < order.force().getVehicles().size())
        {
            var aircraftRole = order.force().getVehicles().get(order.slot().getEntry()).aircraftRole();
            tuning.set(Value.AIRCRAFT_ROLE, aircraftRole.ordinal());
            npc.getPersistentData().putString(NBT_AIRCRAFT_ALLOCATION, aircraftRole.name());
        }
        if (definition != null)
            stockAmmunition(npc, definition);
        // FlanModelNpcs already uses the model's full name, including a definition fallback on dedicated servers.
        order.slot().setName(npc.display.getName());
        order.slot().setNameBinding(NpcDisplayNames.of(npc.display).getName());
        join(npc, order, order.position(), Membership.VEHICLE);
        train(npc, order.settings());
        npc.setHealth(npc.getMaxHealth());
        return Optional.of(npc);
    }

    /**
     * Sets how well a bot fights by the round's difficulty: scales its aim and how far it notices enemies, and gives it the
     * level's reaction, aim settling, lead and damage to players. Its health and rate of fire stay as they were given.
     */
    static void train(EntityNPCInterface npc, BotSettings settings)
    {
        BotTraining difficulty = settings.training();
        DataStats stats = npc.stats;
        DataRanged ranged = stats.ranged;
        // The stats the loadout or clone gave, kept the first time, so that a later level scales them rather than the last level's.
        CompoundTag training = npc.getPersistentData().getCompound(NBT_TRAINING);
        if (!training.contains(NBT_LEVEL))
        {
            training.putInt(NBT_ACCURACY, ranged.getAccuracy());
            training.putInt(NBT_AGGRO, stats.getAggroRange());
            training.putInt(NBT_HEALTH, stats.getMaxHealth());
            training.putInt(NBT_DELAY_MIN, ranged.getDelayMin());
            training.putInt(NBT_DELAY_MAX, ranged.getDelayMax());
        }
        training.putString(NBT_LEVEL, settings.trainingId());
        npc.getPersistentData().put(NBT_TRAINING, training);
        NpcSkill.write(npc, difficulty.skill());
        ranged.setAccuracy(Math.min(MAX_ACCURACY, scaled(training.getInt(NBT_ACCURACY), difficulty.accuracy(), 0)));
        stats.setAggroRange(scaled(training.getInt(NBT_AGGRO), difficulty.aggro(), 1));
        FlansTeams.applyBotHealthOverride(npc, false);
        float share = npc.getMaxHealth() > 0F ? npc.getHealth() / npc.getMaxHealth() : 1F;
        // Health and rate of fire stay as the loadout or clone gave them, which also undoes the scaling of earlier versions.
        stats.setMaxHealth(Math.max(1, training.getInt(NBT_HEALTH)));
        // A bot trained again in the field keeps the share of its health it had.
        npc.setHealth(Math.max(1F, share * stats.getMaxHealth()));
        int fastest = Math.max(1, training.getInt(NBT_DELAY_MIN));
        ranged.setDelay(fastest, Math.max(fastest, training.getInt(NBT_DELAY_MAX)));
        NpcSuppression.rebase(npc, ranged.getAccuracy());
        FlansTeams.applyBotHealthOverride(npc, true);
    }

    /**
     * Trains a bot again when its round's difficulty, or its custom values, have changed since it was trained, as after its
     * settings are saved. An NPC that joined as it was and was never trained is left alone.
     */
    static void keepTrained(EntityNPCInterface npc, BotSettings settings)
    {
        // Repair generated machines once, before training; hand-enlisted NPCs retain their authored settings.
        if (BotTag.read(npc).filter(data -> data.vehicle() && !data.enlisted() && !data.crew()).isPresent() && !npc.getPersistentData().getBoolean(NBT_PRESET) && NpcPreset.model(npc) != null)
        {
            applyVehiclePreset(npc);
            npc.stats.spawnCycle = NEVER_RESPAWN;
            npc.ais.returnToStart = false;
        }
        // Migrate generated bots already saved in an active battle, preserving enlisted NPCs and seated crew.
        if (!NpcMounts.seated(npc) && (NpcPreset.model(npc) == null || NpcPreset.suggested(npc) != NpcPreset.TURRET) && npc.ais.getMovingType() == STANDING && BotTag.read(npc).filter(data -> !data.enlisted()).isPresent())
        {
            npc.ais.setMovingType(WANDERING);
            npc.updateAI = true;
            npc.updateClient = true;
        }
        updateAircraftAllocation(npc, settings);
        CompoundTag training = npc.getPersistentData().getCompound(NBT_TRAINING);
        if (training.contains(NBT_LEVEL) && !training.getString(NBT_LEVEL).equals(settings.trainingId()))
            train(npc, settings);
    }

    private static void updateAircraftAllocation(EntityNPCInterface npc, BotSettings settings)
    {
        BotTag.read(npc).filter(data -> data.vehicle() && !data.enlisted()).ifPresent(data -> BotBattles.of(npc).flatMap(battle -> BotBattles.slotOf(battle, npc)).ifPresent(slot ->
        {
            List<BotSettings.VehicleEntry> entries = settings.team(data.team()).getVehicles();
            if (slot.getEntry() >= 0 && slot.getEntry() < entries.size())
            {
                var role = entries.get(slot.getEntry()).aircraftRole();
                if (!npc.getPersistentData().getString(NBT_AIRCRAFT_ALLOCATION).equals(role.name()))
                {
                    NpcTuning.of(npc).set(Value.AIRCRAFT_ROLE, role.ordinal());
                    npc.getPersistentData().putString(NBT_AIRCRAFT_ALLOCATION, role.name());
                    npc.updateClient = true;
                }
            }
        }));
    }

    /** Applies the full machine preset, including Custom NPCs movement and protections, exactly once per generated life. */
    private static void applyVehiclePreset(EntityNPCInterface npc)
    {
        NpcPreset.suggested(npc).apply(npc);
        npc.getPersistentData().putBoolean(NBT_PRESET, true);
    }

    /** @return the stat scaled by a level's factor, a factor of 1 leaving it exactly as it was */
    static int scaled(int base, float factor, int least)
    {
        return Float.compare(factor, 1F) == 0 ? base : Math.max(least, Math.round(base * factor));
    }

    /**
     * A spot near a position where a soldier fits: a few places around it are tried, then the position itself, which a
     * spawn point keeps clear.
     */
    static Vec3 freeSpot(ServerLevel level, Vec3 base, RandomGenerator random)
    {
        for (int attempt = 0; attempt < SPOT_ATTEMPTS; attempt++)
        {
            Vec3 spot = base.add((random.nextDouble() * 2D - 1D) * SPREAD, 0D, (random.nextDouble() * 2D - 1D) * SPREAD);
            AABB body = new AABB(spot.x - SOLDIER_HALF_WIDTH, spot.y, spot.z - SOLDIER_HALF_WIDTH, spot.x + SOLDIER_HALF_WIDTH, spot.y + SOLDIER_HEIGHT, spot.z + SOLDIER_HALF_WIDTH);
            boolean ground = !level.getBlockState(BlockPos.containing(spot.x, spot.y - 0.5D, spot.z)).getCollisionShape(level, BlockPos.containing(spot.x, spot.y - 0.5D, spot.z)).isEmpty();
            if (level.noCollision(body) && ground)
                return spot;
        }
        return base;
    }

    /**
     * Gives a vehicle the default ammunition of every gun it mounts: the first gun's in its projectile slot, the others' in
     * its inventory, from which it reloads them. Each slot is stocked with as many rounds as {@link NpcAmmunition#stock}
     * allows, so that a bot which uses its ammunition up carries more than one shell per gun. The inventory is never dropped.
     */
    private static void stockAmmunition(EntityCustomNpc npc, IContentType definition)
    {
        List<ItemStack> stocks = new ArrayList<>();
        for (boolean secondary : new boolean[]{false, true})
            for (ItemStack ammunition : FlansEquipment.createDefaultAmmunitionChoices(definition, secondary))
                if (stocks.stream().noneMatch(stock -> NpcPlatform.isSameItemSameData(stock, ammunition)))
                    stocks.add(NpcAmmunition.stock(npc, ammunition));
        for (WeaponMount mount : FlansEntityTypes.getMounts(definition))
        {
            mount.gun().flatMap(FlansEquipment::createDefaultAmmunition).filter(ammunition -> stocks.stream().noneMatch(stock -> NpcPlatform.isSameItemSameData(stock, ammunition)))
                .map(ammunition -> NpcAmmunition.stock(npc, ammunition)).ifPresent(stocks::add);
        }
        for (int i = 0; i < stocks.size() && i <= INVENTORY_SLOTS; i++)
        {
            if (i == 0)
                npc.inventory.setProjectile(NpcAPI.Instance().getIItemStack(stocks.get(0)));
            else
            {
                npc.inventory.drops.put(i - 1, NpcAPI.Instance().getIItemStack(stocks.get(i)));
                npc.inventory.dropchance.put(i - 1, 0F);
            }
        }
    }

    /** Places the team's clone, when it has one that exists. */
    private static Optional<EntityNPCInterface> fromClone(ServerLevel level, BotSettings.TeamForce force, Vec3 position)
    {
        if (!force.usesClone())
            return Optional.empty();
        try
        {
            IEntity<?> spawned = NpcAPI.Instance().getClones().spawn(position.x, position.y, position.z, force.getCloneTab(), force.getCloneName(), NpcAPI.Instance().getIWorld(level));
            if (spawned != null && spawned.getMCEntity() instanceof EntityNPCInterface npc)
                return Optional.of(npc);
        }
        // Custom NPCs throws for a clone that does not exist; the bot is then made plain.
        catch (RuntimeException e)
        {
            NpcsMod.log.warn("Cannot spawn clone {} of tab {} for a Teams bot: {}", force.getCloneName(), force.getCloneTab(), e.getMessage());
        }
        return Optional.empty();
    }

    private static void name(EntityNPCInterface npc, Order order, RandomGenerator random)
    {
        ContentNameBinding retained = order.slot().getNameBinding();
        if (retained != null && retained.literal().equals(order.slot().getName()))
        {
            npc.display.setName(retained.literal());
            NpcDisplayNames.of(npc.display).setName(retained);
            return;
        }
        String name = chooseName(npc, order, order.slot().getRole(), order.slot().getName(), random);
        if (name.isEmpty() && !order.force().usesClone())
            NpcDisplayNames.bindName(npc.display, order.team());
        else if (!name.isEmpty())
            npc.display.setName(name);
        order.slot().setName(npc.display.getName());
        order.slot().setNameBinding(NpcDisplayNames.of(npc.display).getName());
    }

    /** Applies the associated generator and gender while preserving an existing slot's identity across respawns. */
    static String chooseName(EntityNPCInterface npc, Order order, String playerClass, String retainedName, RandomGenerator random)
    {
        String team = order.team().getBase().getShortName();
        SoldierNameAssociations associations = SoldierNameAssociations.current();
        OptionalInt generator = associations.find(team, playerClass);
        if (generator.isPresent())
        {
            int id = generator.getAsInt();
            int gender = associations.gender(team, playerClass);
            npc.display.setMarkovGeneratorId(id);
            npc.display.setMarkovGender(gender);
            return retainedName.isEmpty() ? SoldierNames.generate(id, gender) : retainedName;
        }
        return retainedName.isEmpty() ? generate(order.nameList(), random) : retainedName;
    }

    /** A name from a soldier name list, or empty for a list that does not exist. */
    static String generate(@Nullable String nameList, RandomGenerator random)
    {
        if (nameList == null || nameList.isEmpty())
            return "";
        int index = SoldierNames.ids().indexOf(nameList);
        if (index < 0)
            return "";
        // An eighth of the bots get female names, where the list has them.
        int gender = random.nextInt(8) == 0 ? 1 : 0;
        return SoldierNames.generate(SoldierNames.FIRST_ID + index, gender);
    }

    /** Makes the NPC a bot of the round: its faction, name tag, staying dead, standing when idle, its mark and its team. */
    private static void join(EntityNPCInterface npc, Order order, Vec3 position, Membership membership)
    {
        BotSettings settings = order.settings();
        switch (settings.getNameplates())
        {
            case ALWAYS, ALLIES -> npc.display.setShowName(SHOW_NAME);
            case NEVER -> npc.display.setShowName(HIDE_NAME);
            default -> {
                // Each NPC keeps its own setting.
            }
        }
        npc.setFaction(order.factionId());
        // Custom NPCs only targets the NPCs of factions its faction attacks when this is on: bots seek out enemy bots.
        npc.advanced.attackOtherFactions = true;
        npc.stats.spawnCycle = NEVER_RESPAWN;
        npc.ais.returnToStart = false;
        if (membership != Membership.VEHICLE)
            npc.ais.setMovingType(WANDERING);
        npc.ais.setStartPos(BlockPos.containing(position));
        // Battles away from players carry on, as long as a player is within the NPC's active range.
        ((NpcWeaponSettings) npc.stats).wolffsmodnpcsWeaponOptions().set(Feature.STAY_ACTIVE, true);
        // A bot calls out who is shooting at it to the bots around it, so that one picked off from afar draws their fire.
        NpcTuning tuning = NpcTuning.of(npc);
        if (tuning.get(Value.ALERT_RADIUS) == 0)
            tuning.set(Value.ALERT_RADIUS, ALERT_RADIUS);
        // A soldier walks through the rest of its squad, as the Human preset has it, unless its clone chose otherwise.
        if (membership == Membership.SOLDIER && tuning.collision() == NpcTuning.Collision.EVERYTHING)
            tuning.set(Value.COLLISION, NpcTuning.Collision.PLAYERS.ordinal());
        boolean vehicle = membership == Membership.VEHICLE;
        BotTag.write(npc, new BotTag.Data(order.instance(), order.slot().getId(), order.team().getShortName(), vehicle, settings.getNameplates(), membership == Membership.CREW, false));
        float weight = switch (membership)
        {
            case SOLDIER -> settings.getInfantryCaptureWeight();
            case VEHICLE -> settings.getVehicleCaptureWeight();
            // The vehicle counts for its crew.
            case CREW -> 0F;
        };
        if (order.combatant() && !FlansTeams.assignCombatant(npc, order.team(), weight))
            NpcsMod.log.warn("Teams bot {} could not join team {}", npc.getUUID(), order.team().getShortName());
        npc.updateClient = true;
        npc.updateAI = true;
    }
}
