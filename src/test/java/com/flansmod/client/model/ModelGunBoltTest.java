package com.flansmod.client.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ModelGunBoltTest
{
    @Test
    void theBoltTurnsAndRunsBackAtOnceByDefault()
    {
        ModelGun model = new ModelGun();
        assertEquals(0.4F, model.getBoltTurn(0.4F));
        assertEquals(0.4F, model.getBoltTravel(0.4F));
    }

    @Test
    void theBoltIsFullyTurnedBeforeItRunsBack()
    {
        ModelGun model = new ModelGun();
        model.boltLiftShare = 0.4F;
        assertEquals(0.5F, model.getBoltTurn(0.2F), 1.0E-6F);
        assertEquals(0F, model.getBoltTravel(0.2F));
        assertEquals(1F, model.getBoltTurn(0.4F));
        assertEquals(0F, model.getBoltTravel(0.4F));
        assertEquals(1F, model.getBoltTurn(0.7F));
        assertEquals(0.5F, model.getBoltTravel(0.7F), 1.0E-6F);
        assertEquals(1F, model.getBoltTravel(1F));
    }
}
