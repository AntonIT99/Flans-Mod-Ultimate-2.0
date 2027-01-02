package com.wolffsmod.npcs.services;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ServiceSettingsTest
{
    @Test
    void customNpcsAloneReadsEveryIdAsNone()
    {
        for (ServiceKind kind : ServiceKind.values())
        {
            assertEquals(0, kind.isJob() ? kind.getId() % 12 : (kind.getId() - 2) % 8, kind.name());
            assertSame(kind, kind.isJob() ? ServiceKind.job(kind.getId()) : ServiceKind.role(kind.getId()));
        }
        for (int own = 0; own <= 11; own++)
            assertNull(ServiceKind.job(own));
        for (int own = 0; own <= 7; own++)
            assertNull(ServiceKind.role(own));
    }

    @Test
    void settingsSurviveSavingAndTheEditorsCopy()
    {
        ServiceSettings settings = new ServiceSettings(ServiceKind.CHAUFFEUR);
        ServiceSpot spot = new ServiceSpot(1.5D, 64D, -3.5D, 90F);
        settings.getOffers().add(new ServiceOffer("Harbour", "", 1, "minecraft:emerald", 3, spot));
        settings.getSpots().add(spot);
        settings.setVehicle("jeep");
        settings.set(ServiceValue.COOLDOWN, 45);

        ServiceSettings copy = settings.copy();
        assertEquals(settings.getOffers(), copy.getOffers());
        assertEquals(List.of(spot), copy.getSpots());
        assertEquals("jeep", copy.getVehicle());
        assertEquals(45, copy.get(ServiceValue.COOLDOWN));

        copy.getOffers().clear();
        assertEquals(1, settings.getOffers().size());
    }

    @Test
    void settingsOfAnotherKindAndNumbersOutOfBoundsAreNotTaken()
    {
        ServiceSettings pool = new ServiceSettings(ServiceKind.MOTOR_POOL);
        pool.set(ServiceValue.COOLDOWN, 7);
        ServiceSettings armourer = new ServiceSettings(ServiceKind.ARMOURER);
        armourer.load(pool.save(new CompoundTag()));
        assertEquals(300, armourer.get(ServiceValue.COOLDOWN));

        pool.set(ServiceValue.REMOVAL, 0);
        assertEquals(1, pool.get(ServiceValue.REMOVAL));
        pool.set(ServiceValue.DELAY, 60);
        assertFalse(pool.save(new CompoundTag()).toString().contains("DELAY"));
    }

    @Test
    void theWorkshopAlwaysHasItsThreeTasks()
    {
        ServiceSettings workshop = new ServiceSettings(ServiceKind.WORKSHOP);
        assertEquals(WorkshopTask.values().length, workshop.getOffers().size());
        workshop.getOffers().clear();
        assertEquals(WorkshopTask.values().length, workshop.copy().getOffers().size());
    }

    @Test
    void offersAreFreeByDefaultAndKeepWithinTheirLimits()
    {
        assertEquals(0, ServiceOffer.empty().priceCount());
        assertEquals("", ServiceOffer.empty().priceItem());
        assertEquals(ServiceOffer.MAX_AMOUNT, ServiceOffer.empty().withAmount(1000).amount());
        assertEquals(0, ServiceOffer.empty().withPrice("minecraft:emerald", -5).priceCount());
    }

    @Test
    void spotsAreReadAsTheEditorWritesThem()
    {
        ServiceSpot spot = new ServiceSpot(10.5D, 70D, -20.5D, -45F);
        assertEquals(spot, ServiceSpot.parse(spot.text()).orElseThrow());
        assertEquals(new ServiceSpot(1D, 2D, 3D, 0F), ServiceSpot.parse(" 1, 2, 3 ").orElseThrow());
        for (String wrong : new String[]{null, "", "1 2", "1 2 x", "NaN 2 3", "1 2 3 4 5", "1 2 9e9"})
            assertTrue(ServiceSpot.parse(wrong).isEmpty(), wrong);
    }

    @Test
    void workIsChargedForTheMissingShareAndNeverForNothing()
    {
        assertEquals(10, WorkshopTask.price(10, 1D));
        assertEquals(5, WorkshopTask.price(10, 0.5D));
        assertEquals(1, WorkshopTask.price(10, 0.01D));
        assertEquals(0, WorkshopTask.price(10, 0D));
        assertEquals(0, WorkshopTask.price(0, 1D));
    }
}
