package com.flansmodultimate.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import org.junit.jupiter.api.Test;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TargetPlaneCommandTest
{
    @Test
    void acceptsEveryFormOfTheCommand()
    {
        for (String arguments : new String[] {"spawn bf109", "spawn \"pack:bf109\" loop", "spawn bf109 figure8 400", "spawn bf109 weave 50 ~ ~30 ~", "clear"})
            assertTrue(parses(arguments, true), arguments);
        for (String arguments : new String[] {"spawn bf109 spiral", "spawn bf109 circle 501", "spawn bf109 circle 49"})
            assertFalse(parses(arguments, true), arguments);
    }

    @Test
    void isForOperatorsOnly()
    {
        assertFalse(parses("clear", false));
        assertFalse(parses("spawn bf109", false));
    }

    @Test
    void startsAheadOfAndAboveTheShooter()
    {
        Vec3 start = TargetPlaneCommand.defaultStart(new Vec3(10D, 64D, 20D), 0F);
        assertEquals(10D, start.x, 1.0E-3D);
        assertEquals(104D, start.y, 1.0E-3D);
        assertEquals(68D, start.z, 1.0E-3D);
    }

    private static boolean parses(String arguments, boolean operator)
    {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        TargetPlaneCommand.register(dispatcher);
        CommandSourceStack source = mock(CommandSourceStack.class);
        when(source.hasPermission(2)).thenReturn(operator);
        ParseResults<CommandSourceStack> results = dispatcher.parse("flansmodultimate targetplane " + arguments, source);
        return !results.getReader().canRead() && results.getExceptions().isEmpty() && results.getContext().getCommand() != null;
    }
}
