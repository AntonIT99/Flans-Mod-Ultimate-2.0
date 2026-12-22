package com.wolffsmod.npcs.presets;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.network.CloneEditPacket;
import com.wolffsmod.npcs.network.CloneEditRequestPacket;
import io.netty.buffer.Unpooled;
import noppes.npcs.controllers.ServerCloneController;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.function.BiConsumer;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CloneEditorTest
{
    private static final long LOADED = 5L;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void requestsNameAServerCloneOrBringThePlayersOwn()
    {
        roundTrip(CloneEditRequestPacket.open(3, "Grenadier", null), CloneEditRequestPacket::write, CloneEditRequestPacket::read);
        roundTrip(CloneEditRequestPacket.open(3, "Grenadier", savedClone()), CloneEditRequestPacket::write, CloneEditRequestPacket::read);
        roundTrip(CloneEditRequestPacket.done(1234), CloneEditRequestPacket::write, CloneEditRequestPacket::read);
    }

    @Test
    void anAnswerIsOpenOnlyWithAnEntityType()
    {
        CloneEditPacket opened = CloneEditPacket.opened(1234, "customnpcs:customnpc", savedClone());
        CloneEditPacket unchanged = CloneEditPacket.closed(1234, null);
        assertTrue(opened.isOpen());
        assertFalse(unchanged.isOpen());
        roundTrip(opened, CloneEditPacket::write, CloneEditPacket::read);
        roundTrip(unchanged, CloneEditPacket::write, CloneEditPacket::read);
        roundTrip(CloneEditPacket.closed(1234, savedClone()), CloneEditPacket::write, CloneEditPacket::read);
    }

    @Test
    void aSaveThatCustomNpcsOnlyLoggedAsFailedIsReported()
    {
        ServerCloneController clones = mock(ServerCloneController.class);
        clones.lastLoaded = LOADED;
        assertFalse(CloneEditor.store(clones, 3, "Grenadier", savedClone()));
        assertEquals(LOADED, clones.lastLoaded);

        doAnswer(call ->
        {
            clones.lastLoaded = LOADED + 1L;
            return null;
        }).when(clones).saveClone(anyInt(), anyString(), any());
        assertTrue(CloneEditor.store(clones, 3, "Grenadier", savedClone()));
        assertEquals(LOADED + 1L, clones.lastLoaded);
        verify(clones, times(2)).saveClone(3, "Grenadier", savedClone());
    }

    private static CompoundTag savedClone()
    {
        CompoundTag clone = new CompoundTag();
        clone.putString("Name", "Grenadier");
        return clone;
    }

    private static <P> void roundTrip(P packet, BiConsumer<P, FriendlyByteBuf> write, Function<FriendlyByteBuf, P> read)
    {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            write.accept(packet, buffer);
            assertEquals(packet, read.apply(buffer));
            assertEquals(0, buffer.readableBytes());
        }
        finally
        {
            buffer.release();
        }
    }
}
