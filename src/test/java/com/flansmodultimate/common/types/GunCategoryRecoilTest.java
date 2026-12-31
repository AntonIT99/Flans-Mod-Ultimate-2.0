package com.flansmodultimate.common.types;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Holds the shipped gun categories to the recoil rule of the category guide, so that no pack value decides how a known weapon kicks. */
class GunCategoryRecoilTest
{
    private static final double HIGHEST_RECOIL = 14D;
    /** Random yaw range as a share of the vertical recoil, one for each weapon class */
    private static final double[] YAW_SHARES = {0.1D, 0.14D, 0.3D, 0.4D, 0.5D, 0.6D, 0.7D};
    private static final Map<String, Double> SHARED = Map.ofEntries(Map.entry("RecoilYaw", 0D), Map.entry("CounterRecoilForce", 0.8D), Map.entry("CounterRecoilForceSneaking", 0.7D),
        Map.entry("CounterRecoilForceProne", 0.49D), Map.entry("CounterRecoilForceSprinting", 0.9D), Map.entry("DecreaseRecoil", 0D), Map.entry("DecreaseRecoilYaw", 0D),
        Map.entry("RecoilSneakingMultiplier", 0.75D), Map.entry("RecoilSneakingMultiplierYaw", 0.65D), Map.entry("RecoilWalkingMultiplier", 1.15D),
        Map.entry("RecoilWalkingMultiplierYaw", 1.1D), Map.entry("RecoilSprintingMultiplier", 1.35D), Map.entry("RecoilSprintingMultiplierYaw", 1.2D));

    private static JsonObject categories;

    @BeforeAll
    static void load() throws IOException
    {
        try (var reader = new InputStreamReader(Objects.requireNonNull(GunCategoryRecoilTest.class.getResourceAsStream("/config/gun_categories.json")), StandardCharsets.UTF_8))
        {
            categories = JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test
    void everyFiringWeaponTakesItsRecoilFromExactlyOneCategory()
    {
        Map<String, List<String>> sources = new HashMap<>();
        Map<String, String> firing = new TreeMap<>();
        for (var category : categories.entrySet())
        {
            JsonObject properties = properties(category.getValue());
            for (JsonElement item : category.getValue().getAsJsonObject().getAsJsonArray("items"))
            {
                String shortName = item.getAsString().toLowerCase(Locale.ROOT);
                if (properties.has("Recoil"))
                    sources.computeIfAbsent(shortName, key -> new ArrayList<>()).add(category.getKey());
                if (properties.has("RoundsPerMin"))
                    firing.put(shortName, category.getKey());
            }
        }

        firing.keySet().removeAll(sources.keySet());
        assertEquals(Map.of(), firing, "weapons without recoil, with the category that makes them fire");
        sources.values().removeIf(names -> names.size() == 1);
        assertEquals(Map.of(), sources, "weapons with recoil from several categories");
    }

    @Test
    void recoilBlocksFollowTheRule()
    {
        List<String> violations = new ArrayList<>();
        for (var category : categories.entrySet())
        {
            JsonObject properties = properties(category.getValue());
            if (!properties.has("Recoil"))
                continue;
            double recoil = properties.get("Recoil").getAsDouble();
            if (recoil < 0D || recoil > HIGHEST_RECOIL)
                violations.add(category.getKey() + ": Recoil " + recoil);
            SHARED.forEach((key, value) ->
            {
                if (!properties.has(key) || properties.get(key).getAsDouble() != value)
                    violations.add(category.getKey() + ": " + key + " is not " + value);
            });
            double yawRange = properties.has("RandomRecoilYawRange") ? properties.get("RandomRecoilYawRange").getAsDouble() : Double.NaN;
            // The file rounds to thousandths
            if (Arrays.stream(YAW_SHARES).noneMatch(share -> Math.abs(yawRange - recoil * share) <= 0.00051D))
                violations.add(category.getKey() + ": RandomRecoilYawRange " + yawRange);
        }
        assertEquals(List.of(), violations);
    }

    private static JsonObject properties(JsonElement category)
    {
        return category.getAsJsonObject().getAsJsonObject("properties");
    }
}
