package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.teams.FlansTeams;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import com.flansmodultimate.api.teams.ITeamsLiveRound;
import com.wolffsmod.npcs.model.FlanModelNpcs;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * Keeps each team's force at what the round's settings ask for, and decides which fallen bots may come back: slots are
 * added and retired as the settings and the players change, squads are raised and lost, and every spawn is weighed
 * against the unit budgets and the side's tickets. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BotPopulation
{
    /** Brings every team's force in line with the settings, then queues the fallen bots that may come back. */
    static void upkeep(MinecraftServer server, BotBattle battle, long now, RandomGenerator random)
    {
        BotSettings settings = battle.getSettings();
        if (!settings.isEnabled())
        {
            battle.getSlots().values().forEach(slot -> slot.setRetired(true));
            battle.getSquads().values().forEach(squad -> squad.setDisbanded(true));
            return;
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ITeam team : battle.getGround().teams())
            counts.put(team.getShortName(), settings.team(team.getShortName()).getCount());
        Map<String, Integer> targets = rubberBand(battle, ForcePlanner.infantryTargets(settings.getMode(), settings.getTotal(), counts, playersPerTeam(server)));
        // The commander and squads name their classes, so they take the slots of limited ones before loose infantry does.
        CommanderBots.keep(battle);
        for (ITeam team : battle.getGround().teams())
        {
            BotSettings.TeamForce force = settings.team(team.getShortName());
            int target = targets.getOrDefault(team.getShortName(), 0);
            keepSquads(battle, team, force, target, random);
            keepInfantry(battle, team, force, target, random);
            keepVehicles(battle, team, force);
        }
        battle.setOpening(false);
        for (BotSlot slot : battle.getSlots().values())
        {
            if (!slot.isRetired() && slot.getEntity() == null && !slot.isQueued() && now >= slot.getRespawnAt() && canSpawn(battle, slot))
            {
                slot.setQueued(true);
                battle.getQueue().add(slot.getId());
            }
        }
    }

    /**
     * Calls soldiers off the field whose limited class a player took. They come back as another class at once, without
     * costing a ticket or a unit of a budget; those that never come back leave for good. Fallen soldiers of the class give it
     * up first, then loose infantry and squad members, the newest first, and a commander last.
     */
    static void recall(BotBattle battle)
    {
        if (!battle.getSettings().isEnabled())
            return;
        for (ITeam team : battle.getGround().teams())
        {
            BotClassLimits own = BotClassLimits.joining(battle, team, 0);
            for (IPlayerClass playerClass : team.getClasses())
            {
                int surrendered = own.surrendered(playerClass.getShortName());
                if (surrendered == 0)
                    continue;
                battle.getSlots().values().stream().filter(slot -> BotClassLimits.counts(slot, team) && slot.getRole().equals(playerClass.getShortName()))
                    .sorted(Comparator.comparing(BotPopulation::isInField).thenComparing(slot -> slot.getSource() == BotSlot.Source.COMMANDER)
                        .thenComparing(Comparator.comparingInt(BotSlot::getId).reversed()))
                    .limit(surrendered).filter(BotPopulation::isInField).forEach(BotPopulation::recall);
            }
        }
    }

    private static void recall(BotSlot slot)
    {
        if (slot.getSource() == BotSlot.Source.INFANTRY || slot.getSource() == BotSlot.Source.SQUAD)
            slot.setRecalled(true);
        else
            slot.setRetired(true);
    }

    private static boolean isInField(BotSlot slot)
    {
        return slot.getEntity() != null && slot.getDiedAt() == 0;
    }

    /** Players fighting for each team, by short name. */
    static Map<String, Integer> playersPerTeam(MinecraftServer server)
    {
        Map<String, Integer> players = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            FlansTeams.getTeam(player).ifPresent(team -> players.merge(team.getShortName(), 1, Integer::sum));
        return players;
    }

    private static void keepInfantry(BotBattle battle, ITeam team, BotSettings.TeamForce force, int target, RandomGenerator random)
    {
        List<BotSlot> active = active(battle, team.getShortName(), BotSlot.Source.INFANTRY, -1);
        retireExtra(active, target);
        Map<String, Integer> fielded = new HashMap<>();
        // Keep living, older allocations first when the target shrinks or a cap is lowered.
        List<BotSlot> retained = active.stream().filter(slot -> !slot.isRetired()).sorted(Comparator.comparing((BotSlot slot) -> slot.getEntity() == null).thenComparingInt(BotSlot::getId)).toList();
        for (BotSlot slot : retained)
        {
            int used = fielded.getOrDefault(slot.getRole(), 0);
            if (used >= force.classCapacity(slot.getRole(), target))
                slot.setRetired(true);
            else
                fielded.merge(slot.getRole(), 1, Integer::sum);
        }
        BotClassLimits own = BotClassLimits.ofInfantry(battle, team, target);
        for (BotSlot slot : retained)
        {
            if (!mustChangeClass(slot, own))
                continue;
            fielded.merge(slot.getRole(), -1, Integer::sum);
            String playerClass = pickInfantryClass(battle, team, force, own, fielded, target, random);
            if (playerClass.isEmpty())
                slot.setRetired(true);
            else
            {
                changeClass(slot, playerClass);
                fielded.merge(playerClass, 1, Integer::sum);
            }
        }
        int kept = fielded.values().stream().mapToInt(Integer::intValue).sum();
        splitLooseSquads(battle, team.getShortName());
        for (int i = kept; i < target; i++)
        {
            String playerClass = pickInfantryClass(battle, team, force, own, fielded, target, random);
            if (playerClass.isEmpty())
                break;
            BotSlot slot = battle.newSlot(team.getShortName(), BotSlot.Source.INFANTRY, -1);
            slot.setRole(playerClass);
            fielded.merge(playerClass, 1, Integer::sum);
            BotSquad squad = looseSquad(battle, team.getShortName());
            squad.getSlots().add(slot.getId());
            slot.setSquad(squad.getId());
        }
        mergeLooseSquads(battle, team.getShortName());
    }

    /**
     * A class for loose infantry within the operator's caps and the classes' own limits.
     *
     * @param fielded
     *            the loose infantry already fielded, by class
     */
    private static String pickInfantryClass(BotBattle battle, ITeam team, BotSettings.TeamForce force, BotClassLimits own, Map<String, Integer> fielded, int target, RandomGenerator random)
    {
        if (force.getClassLimits().isEmpty())
            return pickClass(battle, team, force, own::hasSlot, random);
        return pickClass(classes(team, force), force.getClassWeights(), fielded,
            playerClass -> fielded.getOrDefault(playerClass, 0) < force.classCapacity(playerClass, target) && own.hasSlot(playerClass), random);
    }

    /**
     * Whether a soldier off the field must come in as another class: a fallen one whose class has fewer slots now, or one that
     * found every class full. A living one keeps its class until it falls or is recalled.
     */
    private static boolean mustChangeClass(BotSlot slot, BotClassLimits own)
    {
        return !slot.isRetired() && slot.getEntity() == null && !slot.isQueued() && (slot.getRole().isEmpty() || own.isExceeded(slot.getRole()));
    }

    /** Gives a soldier off the field another class, and another name, since names may belong to a class. */
    private static void changeClass(BotSlot slot, String playerClass)
    {
        slot.setRole(playerClass);
        slot.setName("");
        slot.setNameBinding(null);
    }

    /** Reassigns excess members when a team's configured size is reduced. */
    private static void splitLooseSquads(BotBattle battle, String team)
    {
        int size = battle.getSettings().squadSize(team);
        List<BotSquad> loose = battle.getSquads().values().stream().filter(squad -> !squad.isDisbanded() && squad.getTransport() == null && squad.getTeam().equals(team) && squad.getSource() == BotSlot.Source.INFANTRY).toList();
        for (BotSquad squad : loose)
        {
            Iterator<Integer> members = squad.getSlots().iterator();
            while (liveMembers(battle, squad) > size && members.hasNext())
            {
                BotSlot slot = battle.getSlots().get(members.next());
                if (slot != null && !slot.isRetired())
                {
                    BotSquad destination = looseSquad(battle, team);
                    members.remove();
                    destination.getSlots().add(slot.getId());
                    slot.setSquad(destination.getId());
                }
            }
        }
    }

    /** The loose infantry squad of a team that still has room, raised when none has. */
    private static BotSquad looseSquad(BotBattle battle, String team)
    {
        int size = battle.getSettings().squadSize(team);
        return battle.getSquads().values().stream()
            .filter(squad -> !squad.isDisbanded() && squad.getTransport() == null && squad.getTeam().equals(team) && squad.getSource() == BotSlot.Source.INFANTRY && liveMembers(battle, squad) < size).findFirst()
            .orElseGet(() -> battle.newSquad(team, BotRole.INFANTRY, BotSlot.Source.INFANTRY, -1, ""));
    }

    /**
     * Folds loose infantry squads that shrank below half their size into the team's other loose squads with room, so that
     * players joining and bots leaving do not leave a scatter of one-man squads behind.
     */
    private static void mergeLooseSquads(BotBattle battle, String team)
    {
        int size = battle.getSettings().squadSize(team);
        List<BotSquad> loose = battle.getSquads().values().stream().filter(squad -> !squad.isDisbanded() && squad.getTransport() == null && squad.getTeam().equals(team) && squad.getSource() == BotSlot.Source.INFANTRY)
            .sorted(Comparator.comparingInt(BotSquad::getId)).toList();
        for (int from = loose.size() - 1; from > 0; from--)
        {
            BotSquad small = loose.get(from);
            if (liveMembers(battle, small) * 2 >= size)
                continue;
            for (int into = 0; into < from && liveMembers(battle, small) > 0; into++)
                moveMembers(battle, small, loose.get(into), size);
        }
    }

    /** Moves the members of one squad who are still in the force into another, as long as it has room. */
    private static void moveMembers(BotBattle battle, BotSquad from, BotSquad into, int size)
    {
        Iterator<Integer> members = from.getSlots().iterator();
        while (members.hasNext() && liveMembers(battle, into) < size)
        {
            BotSlot slot = battle.getSlots().get(members.next());
            if (slot != null && !slot.isRetired())
            {
                members.remove();
                into.getSlots().add(slot.getId());
                slot.setSquad(into.getId());
            }
        }
    }

    private static long liveMembers(BotBattle battle, BotSquad squad)
    {
        return squad.getSlots().stream().map(battle.getSlots()::get).filter(slot -> slot != null && !slot.isRetired()).count();
    }

    /**
     * Raises the squads of each squad entry. A squad of an entry without a budget gets its fallen members back one by one;
     * one of an entry with a budget fights until it is wiped out, and the next squad takes its place while the budget
     * lasts.
     */
    private static void keepSquads(BotBattle battle, ITeam team, BotSettings.TeamForce force, int infantry, RandomGenerator random)
    {
        String name = team.getShortName();
        for (BotSquad squad : battle.getSquads().values())
        {
            boolean outdated = squad.getSource() == BotSlot.Source.SQUAD && squad.getTeam().equals(name)
                && (squad.getEntry() >= force.getSquads().size() || !force.getSquads().get(squad.getEntry()).template().equals(squad.getTemplate()));
            if (outdated)
                disband(battle, squad);
        }
        for (int entry = 0; entry < force.getSquads().size(); entry++)
        {
            int index = entry;
            SquadTemplates.get().find(force.getSquads().get(entry).template()).ifPresent(template -> keepSquadEntry(battle, team, force, index, template, infantry, random));
        }
        BotClassLimits own = BotClassLimits.ofInfantry(battle, team, infantry);
        for (BotSlot slot : battle.getSlots().values())
        {
            if (slot.getSource() != BotSlot.Source.SQUAD || !slot.getTeam().equals(name) || !mustChangeClass(slot, own))
                continue;
            // Without an open class it waits for one, instead of coming back as the class that is full.
            changeClass(slot, pickClass(battle, team, force, own::hasSlot, random));
        }
    }

    private static void keepSquadEntry(BotBattle battle, ITeam team, BotSettings.TeamForce force, int entry, SquadTemplate template, int infantry, RandomGenerator random)
    {
        String name = team.getShortName();
        BotSettings.SquadEntry setting = force.getSquads().get(entry);
        if (setting.budget() > 0)
            squadsOf(battle, name, entry).stream().filter(squad -> wipedOut(battle, squad)).forEach(squad -> disband(battle, squad));
        List<BotSquad> squads = squadsOf(battle, name, entry);
        int raised = squads.size();
        while (raised < setting.count() && (setting.budget() == 0 || battle.count(battle.getSquadDeployments(), name, entry) < setting.budget()))
        {
            raise(battle, team, force, entry, template, infantry, random);
            raised++;
        }
        for (int i = setting.count(); i < squads.size(); i++)
            disband(battle, squads.get(i));
    }

    private static void raise(BotBattle battle, ITeam team, BotSettings.TeamForce force, int entry, SquadTemplate template, int infantry, RandomGenerator random)
    {
        BotSquad squad = battle.newSquad(team.getShortName(), BotRole.INFANTRY, BotSlot.Source.SQUAD, entry, template.id());
        List<String> offered = classes(team, force);
        BotClassLimits own = BotClassLimits.ofInfantry(battle, team, infantry + template.roster().size());
        for (String playerClass : template.roster())
        {
            BotSlot slot = battle.newSlot(team.getShortName(), BotSlot.Source.SQUAD, entry);
            slot.setRole(offered.contains(playerClass) && own.hasSlot(playerClass) ? playerClass : pickClass(battle, team, force, own::hasSlot, random));
            slot.setSquad(squad.getId());
            squad.getSlots().add(slot.getId());
        }
        battle.increment(battle.getSquadDeployments(), team.getShortName(), entry);
    }

    private static void keepVehicles(BotBattle battle, ITeam team, BotSettings.TeamForce force)
    {
        String name = team.getShortName();
        for (BotSlot slot : battle.getSlots().values())
        {
            boolean outdated = slot.getSource() == BotSlot.Source.VEHICLE && slot.getTeam().equals(name)
                && (!battle.getSettings().isVehiclesEnabled() || slot.getEntry() >= force.getVehicles().size() || !force.getVehicles().get(slot.getEntry()).type().equals(slot.getRole()));
            if (outdated)
                slot.setRetired(true);
        }
        if (!battle.getSettings().isVehiclesEnabled())
            return;
        for (int entry = 0; entry < force.getVehicles().size(); entry++)
        {
            BotSettings.VehicleEntry setting = force.getVehicles().get(entry);
            Optional<BotRole> role = FlanModelNpcs.type(setting.type()).map(type -> BotRole.of(type.getKind(), type.getInfoType()));
            if (role.isEmpty())
                continue;
            List<BotSlot> active = active(battle, name, BotSlot.Source.VEHICLE, entry);
            for (int i = active.size(); i < setting.count(); i++)
            {
                BotSlot slot = battle.newSlot(name, BotSlot.Source.VEHICLE, entry);
                slot.setRole(setting.type());
                BotSquad squad = battle.newSquad(name, role.get(), BotSlot.Source.VEHICLE, entry, "");
                squad.getSlots().add(slot.getId());
                slot.setSquad(squad.getId());
            }
            retireExtra(active, setting.count());
        }
    }

    private static List<BotSlot> active(BotBattle battle, String team, BotSlot.Source source, int entry)
    {
        return battle.getSlots().values().stream().filter(slot -> !slot.isRetired() && slot.getTeam().equals(team) && slot.getSource() == source && slot.getEntry() == entry).toList();
    }

    private static List<BotSquad> squadsOf(BotBattle battle, String team, int entry)
    {
        return battle.getSquads().values().stream().filter(squad -> !squad.isDisbanded() && squad.getTeam().equals(team) && squad.getSource() == BotSlot.Source.SQUAD && squad.getEntry() == entry)
            .toList();
    }

    /** Retires the slots beyond a target, the fallen ones first, then the newest. */
    private static void retireExtra(List<BotSlot> active, int target)
    {
        if (active.size() <= target)
            return;
        List<BotSlot> order = new ArrayList<>(active);
        order.sort(Comparator.comparing((BotSlot slot) -> slot.getEntity() != null).thenComparing(Comparator.comparingInt(BotSlot::getId).reversed()));
        for (int i = 0; i < active.size() - target; i++)
            order.get(i).setRetired(true);
    }

    private static void disband(BotBattle battle, BotSquad squad)
    {
        squad.setDisbanded(true);
        squad.getSlots().stream().map(battle.getSlots()::get).filter(Objects::nonNull).forEach(slot -> slot.setRetired(true));
    }

    /** Whether every member of a squad has fallen and none is about to come back. */
    private static boolean wipedOut(BotBattle battle, BotSquad squad)
    {
        return squad.getSlots().stream().map(battle.getSlots()::get).filter(Objects::nonNull).allMatch(slot -> slot.getSpawns() > 0 && slot.getEntity() == null && !slot.isQueued() && !slot.isRecalled());
    }

    /**
     * A class of the team for a new soldier, spread over the classes by the settings' weights: every class weighs the same
     * while none is listed. The soldiers the team already fields are counted, so even a small force has every class it can
     * fit instead of whatever a draw happened to give it. A class whose own limit is reached is left out.
     */
    static String pickClass(BotBattle battle, ITeam team, BotSettings.TeamForce force, RandomGenerator random)
    {
        return pickClass(battle, team, force, BotClassLimits.joining(battle, team, 1)::hasSlot, random);
    }

    /** A class for a crew member. Crews are not counted, so a class with a limit of its own is only picked when there is no other. */
    static String pickCrewClass(BotBattle battle, ITeam team, BotSettings.TeamForce force, RandomGenerator random)
    {
        BotClassLimits own = BotClassLimits.joining(battle, team, 1);
        String playerClass = pickClass(battle, team, force, candidate -> !own.isLimited(candidate), random);
        return playerClass.isEmpty() ? pickClass(battle, team, force, candidate -> true, random) : playerClass;
    }

    private static String pickClass(BotBattle battle, ITeam team, BotSettings.TeamForce force, Predicate<String> open, RandomGenerator random)
    {
        Map<String, Integer> fielded = new HashMap<>();
        for (BotSlot slot : battle.getSlots().values())
            if (!slot.isRetired() && slot.getTeam().equals(team.getShortName()) && slot.getSource() != BotSlot.Source.VEHICLE)
                fielded.merge(slot.getRole(), 1, Integer::sum);
        return pickClass(classes(team, force), force.getClassWeights(), fielded, open, random);
    }

    /** @return the classes the team may field in the uniform its force is given */
    static List<String> classes(ITeam team, BotSettings.TeamForce force)
    {
        return BotUniforms.dressed(team, force).getClasses().stream().map(IPlayerClass::getShortName).toList();
    }

    /**
     * The class the next soldier takes so that the classes keep to their weights: the one that would be furthest below its
     * share with that soldier, at random among equals. Classes without weight are left out unless none has any.
     *
     * @param fielded
     *            soldiers already fielded, by class
     * @return the class, or empty when there is none
     */
    static String pickClass(List<String> classes, Map<String, Integer> weights, Map<String, Integer> fielded, RandomGenerator random)
    {
        return pickClass(classes, weights, fielded, playerClass -> true, random);
    }

    /** Picks among the classes still open without enabling zero-weight classes when every weighted class is full. */
    private static String pickClass(List<String> classes, Map<String, Integer> weights, Map<String, Integer> fielded, Predicate<String> open, RandomGenerator random)
    {
        boolean weighted = classes.stream().anyMatch(playerClass -> weights.getOrDefault(playerClass, 0) > 0);
        List<String> best = new ArrayList<>();
        double lowest = Double.MAX_VALUE;
        for (String playerClass : classes)
        {
            int weight = weighted ? weights.getOrDefault(playerClass, 0) : 1;
            if (weight <= 0 || !open.test(playerClass))
                continue;
            double share = (fielded.getOrDefault(playerClass, 0) + 1D) / weight;
            if (share < lowest)
            {
                lowest = share;
                best.clear();
            }
            if (share == lowest)
                best.add(playerClass);
        }
        return best.isEmpty() ? "" : best.get(random.nextInt(best.size()));
    }

    // --- Spending ---

    /** Whether the budgets and tickets let a slot spawn now. */
    static boolean canSpawn(BotBattle battle, BotSlot slot)
    {
        if (slot.isRetired())
            return false;
        BotSettings.TeamForce force = battle.getSettings().team(slot.getTeam());
        switch (slot.getSource())
        {
            case COMMANDER -> {
                return CommanderBots.canSpawn(battle, slot);
            }
            case INFANTRY -> {
                if (!slot.isRecalled() && force.getBudget() > 0 && battle.getInfantrySpawns().getOrDefault(slot.getTeam(), 0) >= force.getBudget())
                    return false;
            }
            case CARGO -> {
                // Transports bring cargo to the front; it never comes back on its own.
                return false;
            }
            case VOLUNTEER -> {
                // A volunteer joined as it was; the battle has nothing to bring it back with.
                return false;
            }
            case SQUAD -> {
                // Every class was full when the member was raised; it waits for a slot.
                if (slot.getRole().isEmpty())
                    return false;
                // A squad with a budget is lost as a whole: its members do not come back one by one.
                boolean budgeted = slot.getEntry() < force.getSquads().size() && force.getSquads().get(slot.getEntry()).budget() > 0;
                if (budgeted && slot.getSpawns() > 0 && !slot.isRecalled())
                    return false;
            }
            case VEHICLE -> {
                if (!battle.getSettings().isVehiclesEnabled() || slot.getEntry() >= force.getVehicles().size())
                    return false;
                int budget = force.getVehicles().get(slot.getEntry()).budget();
                if (budget > 0 && battle.count(battle.getVehicleSpawns(), slot.getTeam(), slot.getEntry()) >= budget)
                    return false;
            }
        }
        return canAfford(battle, slot);
    }

    /** Whether the side has the tickets a spawn of the slot costs. */
    static boolean canAfford(BotBattle battle, BotSlot slot)
    {
        int cost = ticketCost(battle, slot);
        return BotRespawnBudget.limit(battle) <= 0 || cost <= 0 || ticketsLeft(battle, battle.sideOf(slot.getTeam())) >= cost;
    }

    /** Gives the sides that trail on score extra infantry, as the round's rubber band says; never in Assault, scored by losses. */
    private static Map<String, Integer> rubberBand(BotBattle battle, Map<String, Integer> targets)
    {
        int percent = battle.getSettings().getRubberBand();
        Optional<ITeamsLiveRound> live = battle.getGround().round();
        if (percent <= 0 || live.isEmpty() || live.get().getAttackingSide().isPresent())
            return targets;
        Map<String, Integer> sides = new HashMap<>();
        targets.keySet().forEach(team -> sides.put(team, battle.sideOf(team)));
        Map<Integer, Integer> scores = new HashMap<>();
        for (int side = 0; side < battle.getGround().sideCount(); side++)
            scores.put(side, live.get().getScore(side));
        return ForcePlanner.rubberBand(targets, sides, scores, live.get().getRound().getScoreLimit(), percent);
    }

    /** Records a spawn against the budgets and the side's tickets. */
    static void charge(BotBattle battle, BotSlot slot)
    {
        int cost = ticketCost(battle, slot);
        int side = battle.sideOf(slot.getTeam());
        if (BotRespawnBudget.limit(battle) > 0 && cost > 0)
            battle.getTickets().put(side, ticketsLeft(battle, side) - cost);
        if (slot.getSource() == BotSlot.Source.INFANTRY && !slot.isRecalled())
            battle.getInfantrySpawns().merge(slot.getTeam(), 1, Integer::sum);
        else if (slot.getSource() == BotSlot.Source.VEHICLE)
            battle.increment(battle.getVehicleSpawns(), slot.getTeam(), slot.getEntry());
        battle.getSidesThatFought().add(side);
    }

    /** Tickets a spawn costs: none for the first spawn of the force the round started with, or after leaving for a player. */
    static int ticketCost(BotBattle battle, BotSlot slot)
    {
        if (slot.isRecalled() || slot.isInitial() && slot.getSpawns() == 0)
            return 0;
        if (slot.getSource() != BotSlot.Source.VEHICLE)
            return 1;
        List<BotSettings.VehicleEntry> vehicles = battle.getSettings().team(slot.getTeam()).getVehicles();
        return slot.getEntry() < vehicles.size() ? vehicles.get(slot.getEntry()).ticketCost() : 1;
    }

    static int ticketsLeft(BotBattle battle, int side)
    {
        return battle.getTickets().computeIfAbsent(side, ignored -> battle.getSettings().getTickets());
    }

    /** Whether the side can still put a bot in the field, now or once a respawn timer runs out. */
    @SuppressWarnings("BooleanMethodIsAlwaysInverted") // Reads as the rule asks it; both endings by attrition test the opposite.
    static boolean canStillField(BotBattle battle, int side)
    {
        boolean slotsLeft = battle.getSlots().values().stream().anyMatch(slot -> battle.sideOf(slot.getTeam()) == side && (slot.getEntity() != null || canSpawn(battle, slot)));
        if (slotsLeft)
            return true;
        // A squad entry with budget left raises another squad as soon as the last one is lost.
        for (ITeam team : battle.getGround().teamsOfSide(side))
        {
            List<BotSettings.SquadEntry> entries = battle.getSettings().team(team.getShortName()).getSquads();
            for (int entry = 0; entry < entries.size(); entry++)
            {
                BotSettings.SquadEntry setting = entries.get(entry);
                if (setting.count() > 0 && (setting.budget() == 0 || battle.count(battle.getSquadDeployments(), team.getShortName(), entry) < setting.budget()))
                    return true;
            }
        }
        return false;
    }
}
