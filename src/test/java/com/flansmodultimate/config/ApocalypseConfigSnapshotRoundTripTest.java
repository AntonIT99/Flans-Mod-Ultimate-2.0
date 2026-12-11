package com.flansmodultimate.config;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.minecraft.network.FriendlyByteBuf;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApocalypseConfigSnapshotRoundTripTest
{
    @ParameterizedTest
    @CsvSource({"false, true", "true, false", "false, false"})
    void roadAndVillageTogglesSurviveSynchronizationWithTheRestOfTheApocalypseConfig(boolean roads, boolean villages) throws ReflectiveOperationException
    {
        RecordComponent[] components = ApocalypseConfigSnapshot.class.getRecordComponents();
        Object[] values = new Object[components.length];
        for (int i = 0; i < components.length; i++)
            values[i] = switch (components[i].getName())
            {
                case "apocalypseRoadsEnabled" -> roads;
                case "apocalypseVillagesEnabled" -> villages;
                default -> sample(components[i]);
            };
        Class<?>[] signature = Arrays.stream(components).map(RecordComponent::getType).toArray(Class<?>[]::new);
        ApocalypseConfigSnapshot original = ApocalypseConfigSnapshot.class.getDeclaredConstructor(signature).newInstance(values);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            ApocalypseConfigSnapshot.write(buffer, original);
            ApocalypseConfigSnapshot decoded = ApocalypseConfigSnapshot.read(buffer);
            assertEquals(original, decoded);
            assertEquals(roads, decoded.apocalypseRoadsEnabled());
            assertEquals(villages, decoded.apocalypseVillagesEnabled());
            // Both neighbours are sampled as true, so a read one place out would silently take one of
            // their values: these pin the two new booleans to their position in the stream.
            assertTrue(decoded.apocalypseWorldgenEnabled());
            assertTrue(decoded.apocalypseMobsEnabled());
            assertEquals(0, buffer.readableBytes());
        }
        finally
        {
            buffer.release();
        }
    }

    private static Object sample(RecordComponent component)
    {
        Class<?> type = component.getType();
        if (component.getName().equals("version"))
            return ApocalypseConfigSnapshot.CURRENT_VERSION;
        if (type == boolean.class)
            return true;
        if (type == int.class)
            return 3;
        if (type == float.class)
            return 1.25F;
        if (type == double.class)
            return 1.25D;
        if (type == String.class)
            return "sample";
        if (type == List.class)
            return List.of("sample");
        if (type.isEnum())
            return type.getEnumConstants()[0];
        throw new IllegalStateException("No sample for " + component);
    }
}
