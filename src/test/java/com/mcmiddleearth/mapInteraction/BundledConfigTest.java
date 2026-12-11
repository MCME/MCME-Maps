package com.mcmiddleearth.mapInteraction;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The config in the jar is the hub's config, with the place corrections of 1.1. */
class BundledConfigTest {

    private final YamlConfiguration config = YamlConfiguration.loadConfiguration(new InputStreamReader(
            Objects.requireNonNull(getClass().getResourceAsStream("/config.yml")), StandardCharsets.UTF_8));

    private ConfigurationSection page(String name) {
        return config.getConfigurationSection("maps.The Red Book.pages." + name);
    }

    private List<String> places(String page) {
        ConfigurationSection warps = page(page).getConfigurationSection("warps");
        return warps == null ? List.of() : new ArrayList<>(warps.getKeys(false));
    }

    private List<String> pages() {
        return new ArrayList<>(config.getConfigurationSection("maps.The Red Book.pages").getKeys(false));
    }

    @Test
    void the28PlacesWithAPinAreEachOnOnePage() {
        List<String> all = new ArrayList<>();
        pages().forEach(page -> all.addAll(places(page)));
        assertEquals(28, all.size(), all.toString());
        assertEquals(28, new HashSet<>(all).size(), all.toString());
    }

    @Test
    void eastEriadorHasOnlyItsOwnPlaces() {
        assertEquals(List.of("Fornost", "Bree", "Weathertop", "Trollshaws", "Tharbad", "Ost-in-Edhil"),
                places("EastEriador"));
    }

    @Test
    void fangornHasTheNameOfItsWarp() {
        assertTrue(places("Rohan").contains("Fangorn Forest"));
        assertFalse(places("Rohan").contains("Fangorn"));
    }

    @Test
    void noPageLinksToAnotherPage() {
        for (String page : pages()) {
            ConfigurationSection links = page(page).getConfigurationSection("links");
            assertTrue(links == null || links.getKeys(false).isEmpty(), page);
        }
    }

    @Test
    void hasNoDatabaseLogin() {
        assertFalse(config.contains("myWarp_Database"));
    }

    @Test
    void placesComeFromThePlacesFolder() {
        assertEquals("places", config.getString("places_folder"));
    }

    @Test
    void theWayBackIsShownAfterThreeAndFiveSeconds() {
        assertEquals(3, config.getInt("return_message.title_delay"));
        assertEquals(5, config.getInt("return_message.chat_delay"));
    }

    @Test
    void isTheBookOnTheHub() {
        assertEquals("newplayer", config.getString("maps.The Red Book.world"));
        assertEquals("LEFT_90", config.getString("maps.The Red Book.rotation"));
    }
}
