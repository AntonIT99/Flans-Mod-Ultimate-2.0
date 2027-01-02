package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.ISeat;
import com.flansmodultimate.api.driveables.MountAim;
import com.flansmodultimate.api.driveables.WeaponMount;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.crew.CrewPost;
import com.wolffsmod.npcs.crew.NpcCrew;
import com.wolffsmod.npcs.model.FlanModelEntity;
import com.wolffsmod.npcs.sim.NpcModels;
import com.wolffsmod.npcs.sim.NpcVehicleState;
import com.wolffsmod.npcs.tactics.NpcVehicleThreats;
import noppes.npcs.entity.EntityNPCInterface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TroopTransportsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aTroopTransportWithoutASquadCarriesAFullHold()
    {
        assertEquals("assault", BotTransports.cargo("assault", true), "a chosen squad comes first");
        assertEquals(BotTransports.TROOP_CARGO, BotTransports.cargo("", true));
        assertEquals("", BotTransports.cargo("", false));
        assertFalse(BotTransports.TROOP_CARGO.matches("[a-z0-9_\\-]+"), "no squad template can take the troop cargo's name");
    }

    @Test
    void holdSeatsAreCrewedAsPassengerSeatsInTeams()
    {
        assertEquals(CrewPost.PASSENGER, BotCrews.classPost(CrewPost.HOLD));
        assertEquals(CrewPost.GUNNER, BotCrews.classPost(CrewPost.GUNNER));
        assertEquals(CrewPost.DRIVER, BotCrews.classPost(CrewPost.DRIVER));
    }

    @Test
    void anEvilMachineGivesItsFactionOnceForEachDefinition()
    {
        assertTrue(EvilMachines.firstTime("", "golem"));
        assertFalse(EvilMachines.firstTime("golem", "golem"), "a faction chosen since is kept");
        assertTrue(EvilMachines.firstTime("golem", "walker"));
    }

    @Test
    void holdSeatsOfPhysicalTransportsCarrySquadsEvenWithAGun()
    {
        ServerLevel level = mock(ServerLevel.class);
        Entity vehicle = mock(Entity.class);
        when(vehicle.level()).thenReturn(level);
        when(vehicle.position()).thenReturn(new Vec3(0D, 64D, 0D));
        when(vehicle.getBoundingBox()).thenReturn(new AABB(-1D, 64D, -1D, 1D, 66D, 1D));
        when(vehicle.getBbWidth()).thenReturn(2F);
        Entity gunner = seat(vehicle, 1, true, false);
        Entity passenger = seat(vehicle, 2, false, false);
        Entity hold = seat(vehicle, 6, true, true);
        List<Entity> entities = List.of(gunner, passenger, hold);
        when(level.getEntities(eq(vehicle), any(AABB.class), any())).thenAnswer(call ->
        {
            Predicate<Entity> filter = call.getArgument(2);
            return entities.stream().filter(filter).toList();
        });
        try (var threats = mockStatic(NpcVehicleThreats.class))
        {
            assertEquals(List.of(2, 6), SquadTransportSeats.seats(vehicle).stream().map(SquadTransportSeats.Seat::index).toList());
        }
    }

    @Test
    void holdSeatsOfVehicleNpcsCarrySquads()
    {
        EntityNPCInterface vehicle = mock(EntityNPCInterface.class);
        when(vehicle.position()).thenReturn(new Vec3(0D, 64D, 0D));
        NpcCrew.Seat driver = npcSeat(0, CrewPost.DRIVER);
        NpcCrew.Seat passenger = npcSeat(3, CrewPost.PASSENGER);
        NpcCrew.Seat hold = npcSeat(8, CrewPost.HOLD);
        NpcVehicleState state = mock(NpcVehicleState.class);
        FlanModelEntity model = mock(FlanModelEntity.class);
        try (var models = mockStatic(NpcModels.class); var crews = mockStatic(NpcCrew.class); var states = mockStatic(NpcVehicleState.class); var threats = mockStatic(NpcVehicleThreats.class))
        {
            models.when(() -> NpcModels.flan(vehicle)).thenReturn(model);
            crews.when(() -> NpcCrew.seats(vehicle)).thenReturn(List.of(driver, passenger, hold));
            states.when(() -> NpcVehicleState.of(vehicle)).thenReturn(state);
            List<SquadTransportSeats.Seat> seats = SquadTransportSeats.seats(vehicle);
            assertEquals(List.of(3, 8), seats.stream().map(SquadTransportSeats.Seat::index).toList());
            assertTrue(seats.stream().allMatch(SquadTransportSeats.Seat::free));
        }
    }

    private static Entity seat(Entity vehicle, int index, boolean gun, boolean hold)
    {
        Entity entity = mock(Entity.class, withSettings().extraInterfaces(ISeat.class));
        ISeat seat = (ISeat) entity;
        when(seat.getSeatIndex()).thenReturn(index);
        when(seat.getDriveable()).thenReturn(vehicle);
        when(seat.getGunType()).thenReturn(gun ? Optional.of(mock(IContentType.class)) : Optional.empty());
        when(seat.isTroopHold()).thenReturn(hold);
        Vec3 position = vehicle.position();
        when(entity.position()).thenReturn(position);
        return entity;
    }

    private static NpcCrew.Seat npcSeat(int index, CrewPost post)
    {
        WeaponMount mount = new WeaponMount(index, post == CrewPost.DRIVER, false, MountAim.REST, MountAim.REST, 1F, 1F, Vec3.ZERO, Vec3.ZERO, Optional.empty());
        return new NpcCrew.Seat(mount, post);
    }
}
