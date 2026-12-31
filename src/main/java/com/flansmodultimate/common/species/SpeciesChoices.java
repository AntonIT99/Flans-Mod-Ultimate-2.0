package com.flansmodultimate.common.species;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.abilities.AbilityRounds;
import com.flansmodultimate.common.abilities.AbilitySupport;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.PacketSpeciesChoices;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The species players have without counting their armor. In a round their class decides and their own choice is set aside. The server and the
 * client each keep a table of their own, because both run in one process in single player.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesChoices
{
    private record Entry(SpeciesChoice choice, BodyState state)
    {}

    /** Only players who are something other than human are listed. */
    private static final Map<UUID, Entry> SERVER = new ConcurrentHashMap<>();
    private static final Map<UUID, Entry> CLIENT = new ConcurrentHashMap<>();

    public static BodyState get(Player player)
    {
        // Asked for many times a tick, mostly where everyone is human
        if (SERVER.isEmpty() && CLIENT.isEmpty())
            return BodyState.HUMAN;
        Map<UUID, Entry> table = player.level().isClientSide ? CLIENT : SERVER;
        Entry entry = table.get(player.getUUID());
        return entry == null ? BodyState.HUMAN : entry.state();
    }

    /** Lets the player's choice count or not, whichever fits the moment, and tells the clients when that changed. */
    public static void tick(ServerPlayer player)
    {
        SpeciesChoice wanted = PlayerData.getInstance(player.getUUID()).getClassSpecies();
        if (wanted == null)
            wanted = AbilityRounds.isPlaying(player) ? SpeciesChoice.HUMAN : SpeciesSavedData.get(player.server).get(player.getUUID());
        wanted = allowed(player, wanted);
        if (put(SERVER, player.getUUID(), wanted))
            PacketHandler.sendToAll(new PacketSpeciesChoices(Map.of(player.getUUID(), wanted), false));
    }

    /**
     * The choice as far as the player's alignment allows it at the moment. What they have chosen stays saved, so that it is there
     * again once they lean to the side it belongs to.
     */
    private static SpeciesChoice allowed(ServerPlayer player, SpeciesChoice choice)
    {
        if (choice.look().options().isEmpty())
            return choice;
        SpeciesType type = choice.findType();
        SpeciesLook look = type == null ? choice.look() : type.getOptions().allowed(choice.look(), () -> AbilitySupport.getProgress(player).getAlignment());
        return look == choice.look() ? choice : choice.withLook(look);
    }

    /**
     * What a player is with a class. Where it leaves their look open, they have the one they chose for themselves; the skin of a
     * class comes before that of a human they made.
     *
     * @param uniform
     *            what they wear, with the species they were given
     * @param wish
     *            what they asked for
     */
    public static SpeciesChoice withClass(ServerPlayer player, PlayerClass playerClass, String uniform, String wish)
    {
        SpeciesChoice given = playerClass.getSpecies(uniform);
        SpeciesChoice own = SpeciesSavedData.get(player.server).get(player.getUUID());
        SpeciesChoice wished = ArmourVariants.speciesOf(wish);
        if (wished != null && !wished.look().isDefault() || !own.species().equalsIgnoreCase(given.species()))
            return given;
        // Someone drawn with a skin that is not their own, as for implants, has the one they made if there is one.
        if (!given.isHuman() && given.isHumanSpecies())
            return own.skin().isBlank() ? given.withLook(withBodyOf(own, given)) : playerClass.getSpecies().choose(own, type -> true, null).orElseGet(() -> given.withLook(own.look()));
        if (given.isHuman())
            return playerClass.getSkinOverrideVariants().isEmpty() ? own : given.withLook(SpeciesLook.DEFAULT.withSize(own.look().size()).withFemale(own.look().female()));
        return own.look().isDefault() ? given : given.withLook(own.look());
    }

    /** The look a human was given, with the size of the player's own body, and that of a woman if they have one. */
    private static SpeciesLook withBodyOf(SpeciesChoice own, SpeciesChoice given)
    {
        SpeciesLook sized = given.look().withSize(own.look().size());
        return own.look().female() ? SpeciesType.human().clean(sized.withFemale(true)) : sized;
    }

    /** Tells a player who joins what everyone is. */
    public static void sendTo(ServerPlayer player)
    {
        Map<UUID, SpeciesChoice> all = new HashMap<>();
        SERVER.forEach((id, entry) -> all.put(id, entry.choice()));
        PacketHandler.sendTo(new PacketSpeciesChoices(all, true), player);
    }

    /** Takes over what the server sent: a full table at login, single changes after that. */
    public static void receive(Map<UUID, SpeciesChoice> choices, boolean everyone)
    {
        if (everyone)
            CLIENT.clear();
        choices.forEach((id, choice) -> put(CLIENT, id, choice));
    }

    /** Dresses up a figure that exists on this client alone, such as the one on the selection screen, or lets it go with {@link SpeciesChoice#HUMAN}. */
    public static void show(UUID figure, SpeciesChoice choice)
    {
        put(CLIENT, figure, choice);
    }

    private static boolean put(Map<UUID, Entry> table, UUID player, SpeciesChoice choice)
    {
        Entry before = table.get(player);
        if (choice.isHuman())
            return before != null && table.remove(player) != null;
        if (before != null && before.choice().equals(choice))
            return false;
        table.put(player, new Entry(choice, choice.resolve()));
        return true;
    }

    public static void clearServer()
    {
        SERVER.clear();
    }

    public static void clearClient()
    {
        CLIENT.clear();
    }
}
