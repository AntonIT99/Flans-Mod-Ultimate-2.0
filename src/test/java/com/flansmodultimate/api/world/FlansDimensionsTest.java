package com.flansmodultimate.api.world;

import com.flansmodultimate.common.world.DayClockHolder;
import com.flansmodultimate.common.world.LevelWeatherHolder;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ServerLevelData;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FlansDimensionsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static ServerLevel level(ServerLevelData data)
    {
        ServerLevel level = mock(ServerLevel.class);
        doReturn(data).when(level).getLevelData();
        return level;
    }

    @Test
    void aDimensionGetsATimeAndWeatherOfItsOwn()
    {
        ServerLevelData data = mock(ServerLevelData.class, withSettings().extraInterfaces(DayClockHolder.class, LevelWeatherHolder.class));
        DayClock clock = mock(DayClock.class);
        LevelWeather weather = mock(LevelWeather.class);
        FlansDimensions.setDayClock(level(data), clock);
        FlansDimensions.setWeather(level(data), weather);
        FlansDimensions.setDayClock(level(data), null);
        verify((DayClockHolder) data).flansmodultimateSetDayClock(clock);
        verify((DayClockHolder) data).flansmodultimateSetDayClock(null);
        verify((LevelWeatherHolder) data).flansmodultimateSetWeather(weather);
    }

    @Test
    void theOverworldKeepsItsOwn()
    {
        ServerLevel overworld = level(mock(ServerLevelData.class));
        assertDoesNotThrow(() -> FlansDimensions.setDayClock(overworld, mock(DayClock.class)));
        assertDoesNotThrow(() -> FlansDimensions.setWeather(overworld, mock(LevelWeather.class)));
        assertNull(LevelWeatherHolder.of(overworld));
    }
}
