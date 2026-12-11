package com.mcmiddleearth.mapInteraction.map;

import com.mcmiddleearth.mapInteraction.FakeServer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The two bugs of 1.0: an entity left behind at every visit, and chunks loaded by a check that should only look. */
class MapLoadingTest {

    private FakeServer server;
    private Map map;

    @BeforeEach
    void setUp() {
        server = FakeServer.install();
        ConfigurationSection book = YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(getClass().getResourceAsStream("/book.yml")), StandardCharsets.UTF_8))
                .getConfigurationSection("maps.The Red Book");
        map = new Map(book, book);
    }

    @Test
    void checkingAnEmptyHubLoadsNoChunks() {
        for (int i = 0; i < 30; i++) {
            assertFalse(map.areAllChunksLoaded());
        }
        assertEquals(0, server.forcedChunkLoads());
    }

    @Test
    void mapIsReadyOnlyWhenAllChunksAroundItAreLoaded() {
        // The map lies in chunks x 53..54, z 33; the check includes one chunk around it.
        server.loadChunks(52, 55, 32, 34);
        assertTrue(map.areAllChunksLoaded());
        for (int x = 52; x <= 55; x++) {
            for (int z = 32; z <= 34; z++) {
                server.unloadChunk(x, z);
                assertFalse(map.areAllChunksLoaded(), "chunk " + x + "," + z + " missing");
                server.loadChunks(x, x, z, z);
            }
        }
        assertEquals(0, server.forcedChunkLoads());
    }

    @Test
    void nothingIsLeftAfterFiveVisits() {
        for (int visit = 0; visit < 5; visit++) {
            map.loadMap();
            map.unloadMap();
        }
        assertEquals(List.of(), server.left().stream().map(FakeServer.FakeEntity::type).toList());
    }

    @Test
    void nothingWouldBeSavedInACrash() {
        map.loadMap();
        assertFalse(server.left().isEmpty());
        assertTrue(server.left().stream().noneMatch(FakeServer.FakeEntity::persistent));
    }
}
