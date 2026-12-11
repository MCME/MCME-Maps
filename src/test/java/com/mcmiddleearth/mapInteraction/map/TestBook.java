package com.mcmiddleearth.mapInteraction.map;

import com.mcmiddleearth.mapInteraction.FakeServer;
import com.mcmiddleearth.mapInteraction.place.PlaceStore;
import org.bukkit.entity.Player;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** The book of {@code book.yml} on a fresh fake server, with what it logs kept in lists. */
final class TestBook {

    final FakeServer server = FakeServer.install();
    final List<String> info = new ArrayList<>();
    final List<String> errors = new ArrayList<>();
    final List<String> warnings = new ArrayList<>();
    final PlaceStore places = new PlaceStore(Runnable::run, warnings::add);
    final Set<Player> showingCoordinates = new HashSet<>();
    final Map map;
    int placeRefreshes;

    /** A book that finds no places. */
    TestBook() {
        this(null);
    }

    /** A book whose places are read from this folder each time it is asked to refresh them. */
    TestBook(Path placesFolder) {
        ConfigurationSection book = YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(TestBook.class.getResourceAsStream("/book.yml")), StandardCharsets.UTF_8))
                .getConfigurationSection("maps.The Red Book");
        // Paper makes items through the real server, so the pins have no item here.
        BookContext context = new BookContext(places, () -> {
            placeRefreshes++;
            if (placesFolder != null) {
                places.refresh(placesFolder, List.of("Rivendell", "Helms Deep"));
            }
        }, () -> null, showingCoordinates::contains, info::add, (message, error) -> errors.add(message), 3, 5);
        map = new Map("The Red Book", book, book, context);
    }
}
