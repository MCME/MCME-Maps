package com.mcmiddleearth.mapInteraction.place;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

import static com.mcmiddleearth.mapInteraction.place.WarpFiles.publicWarp;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceStoreTest {

    @TempDir
    Path root;

    private final List<String> warnings = new ArrayList<>();
    private final PlaceStore store = new PlaceStore(Runnable::run, warnings::add);

    @Test
    void findsAPlaceByItsLooseName() throws IOException {
        Path folder = root.resolve("places");
        publicWarp(folder, "helm's deep.yml", "Helm's Deep");

        store.refresh(folder, List.of("Helms Deep"));

        assertEquals("Helm's Deep", store.find("Helms Deep").orElseThrow().name());
        assertTrue(store.find("Mordor").isEmpty());
        assertEquals(List.of(), warnings);
    }

    @Test
    void readsInTheBackground() throws IOException {
        Path folder = root.resolve("places");
        publicWarp(folder, "rivendell.yml", "Rivendell");
        List<Runnable> later = new ArrayList<>();
        Executor background = later::add;
        PlaceStore store = new PlaceStore(background, warnings::add);

        store.refresh(folder, List.of("Rivendell"));
        assertTrue(store.find("Rivendell").isEmpty());

        later.forEach(Runnable::run);
        assertTrue(store.find("Rivendell").isPresent());
    }

    @Test
    void keepsTheLastPlacesWhenTheFolderIsGone() throws IOException {
        Path folder = root.resolve("places");
        Path file = publicWarp(folder, "rivendell.yml", "Rivendell");
        store.refresh(folder, List.of("Rivendell"));

        Files.delete(file);
        Files.delete(folder);
        store.refresh(folder, List.of("Rivendell"));
        store.refresh(folder, List.of("Rivendell"));

        assertTrue(store.find("Rivendell").isPresent());
        assertEquals(1, warnings.size(), warnings.toString());
    }

    @Test
    void sameForAnEmptyFolder() throws IOException {
        Path folder = root.resolve("places");
        Path file = publicWarp(folder, "rivendell.yml", "Rivendell");
        store.refresh(folder, List.of("Rivendell"));

        Files.delete(file);
        store.refresh(folder, List.of("Rivendell"));

        assertTrue(store.find("Rivendell").isPresent());
        assertEquals(1, warnings.size(), warnings.toString());
    }

    @Test
    void findsPlacesOnceTheFolderAppears() throws IOException {
        Path folder = root.resolve("places");
        store.refresh(folder, List.of("Rivendell", "Bree"));
        assertTrue(store.find("Rivendell").isEmpty());

        publicWarp(folder, "rivendell.yml", "Rivendell");
        publicWarp(folder, "bree.yml", "Bree");
        store.refresh(folder, List.of("Rivendell", "Bree"));

        assertTrue(store.find("Rivendell").isPresent());
        // Only the missing folder is reported, not each place that could not be found in it.
        assertEquals(1, warnings.size(), warnings.toString());
    }

    @Test
    void warnsOnceAboutAMissingPlace() throws IOException {
        Path folder = root.resolve("places");
        publicWarp(folder, "rivendell.yml", "Rivendell");

        store.refresh(folder, List.of("Rivendell", "Mordor"));
        store.refresh(folder, List.of("Rivendell", "Mordor"));
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.getFirst().contains("Mordor"));

        store.forgetWarnings();
        store.refresh(folder, List.of("Rivendell", "Mordor"));
        assertEquals(2, warnings.size(), warnings.toString());
    }

    @Test
    void aBrokenFileIsReportedOnceAndTheRestIsUsed() throws IOException {
        Path folder = root.resolve("places");
        publicWarp(folder, "rivendell.yml", "Rivendell");
        Files.writeString(folder.resolve("broken.yml"), "name: [Unclosed");

        store.refresh(folder, List.of("Rivendell"));
        store.refresh(folder, List.of("Rivendell"));

        assertTrue(store.find("Rivendell").isPresent());
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.getFirst().contains("broken.yml"));
    }

    @Test
    void aFileTheYamlReaderRejectsDoesNotEmptyTheBook() throws IOException {
        Path folder = root.resolve("places");
        publicWarp(folder, "rivendell.yml", "Rivendell");
        WarpFiles.warp(folder, "tagged.yml", "Tagged", "PUBLIC", "world: world, x: !foo 1, y: 2, z: 3");

        store.refresh(folder, List.of("Rivendell"));

        assertTrue(store.find("Rivendell").isPresent());
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.getFirst().contains("tagged.yml"));
    }

    @Test
    void aRenamedWarpIsFoundUnderItsNewNameAtTheNextRefresh() throws IOException {
        Path folder = root.resolve("places");
        Path file = publicWarp(folder, "bree.yml", "Bree");
        store.refresh(folder, List.of());

        Files.delete(file);
        publicWarp(folder, "bree town.yml", "Bree Town");
        store.refresh(folder, List.of());

        assertTrue(store.find("Bree").isEmpty());
        assertTrue(store.find("Bree Town").isPresent());
    }
}
