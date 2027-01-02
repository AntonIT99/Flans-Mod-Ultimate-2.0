package com.flansmodultimate.client.particle;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ParticleAssetsTest
{
    /** A missing sprite shows up in game as a purple and black square and only as a line in the log. */
    @Test
    void everyListedSpriteExists() throws IOException, URISyntaxException
    {
        List<String> missing = new ArrayList<>();
        Path folder = Path.of(ParticleAssetsTest.class.getResource("/assets/flansmod/particles/flash.json").toURI()).getParent();
        try (Stream<Path> files = Files.list(folder))
        {
            for (Path file : files.toList())
            {
                try (InputStream input = Files.newInputStream(file); InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8))
                {
                    for (JsonElement texture : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("textures"))
                    {
                        String[] id = texture.getAsString().split(":");
                        if (id[0].equals("flansmod") && ParticleAssetsTest.class.getResource("/assets/flansmod/textures/particle/" + id[1] + ".png") == null)
                            missing.add(file.getFileName() + " -> " + id[1]);
                    }
                }
            }
        }
        assertEquals(List.of(), missing);
    }
}
