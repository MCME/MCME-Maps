package com.mcmiddleearth.mapInteraction.place;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.mcmiddleearth.mapInteraction.place.WarpFiles.publicWarp;
import static com.mcmiddleearth.mapInteraction.place.WarpFiles.warp;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceReaderTest {

    @TempDir
    Path folder;

    @Test
    void readsNamePositionServerAndWorld() throws IOException {
        publicWarp(folder, "rivendell.yml", "Rivendell");

        PlaceReader.Result result = PlaceReader.read(folder);

        assertEquals(new Place("Rivendell", "world", "world", 3509.1458610806085, 66.0, -4298.087500512402,
                -170.0f, 36.0f), result.places().get(PlaceName.key("Rivendell")));
        assertEquals(1, result.places().size());
        assertEquals(0, result.problems().size());
    }

    @Test
    void serverAndWorldComeFromTheFile() throws IOException {
        Files.writeString(publicWarp(folder, "minas tirith.yml", "Minas Tirith"),
                Files.readString(folder.resolve("minas tirith.yml"))
                        .replace("server: world", "server: gondor")
                        .replace("world: world", "world: tirith"));

        Place place = PlaceReader.read(folder).places().get(PlaceName.key("Minas Tirith"));

        assertEquals("gondor", place.server());
        assertEquals("tirith", place.world());
    }

    @Test
    void ignoresPrivateWarps() throws IOException {
        publicWarp(folder, "rivendell.yml", "Rivendell");
        warp(folder, "my house.yml", "My House", "PRIVATE", "world: world, x: 1, y: 2, z: 3, yaw: 0, pitch: 0");

        PlaceReader.Result result = PlaceReader.read(folder);

        assertEquals(1, result.places().size());
        assertTrue(result.places().containsKey(PlaceName.key("Rivendell")));
        assertEquals(0, result.problems().size());
    }

    @Test
    void skipsABrokenFile() throws IOException {
        publicWarp(folder, "rivendell.yml", "Rivendell");
        Files.writeString(folder.resolve("broken.yml"), "name: [Unclosed\n  type: : PUBLIC");
        warp(folder, "text.yml", "Text", "PUBLIC", "world: world, x: abc, y: 2, z: 3, yaw: 0, pitch: 0");
        warp(folder, "bad yaw.yml", "Bad Yaw", "PUBLIC", "world: world, x: 1, y: 2, z: 3, yaw: left, pitch: 0");

        PlaceReader.Result result = PlaceReader.read(folder);

        assertEquals(1, result.places().size());
        assertTrue(result.places().containsKey(PlaceName.key("Rivendell")));
        assertEquals(3, result.problems().size(), result.problems().toString());
        assertTrue(result.problems().stream().anyMatch(problem -> problem.contains("broken.yml")));
        assertTrue(result.problems().stream().anyMatch(problem -> problem.contains("text.yml")));
        assertTrue(result.problems().stream().anyMatch(problem -> problem.contains("bad yaw.yml")));
    }

    @Test
    void aFileTheYamlReaderRejectsIsSkipped() throws IOException {
        publicWarp(folder, "rivendell.yml", "Rivendell");
        // A YAML tag makes the reader throw an unchecked exception, not InvalidConfigurationException.
        warp(folder, "tagged.yml", "Tagged", "PUBLIC", "world: world, x: !foo 1, y: 2, z: 3");

        PlaceReader.Result result = PlaceReader.read(folder);

        assertEquals(1, result.places().size());
        assertEquals(1, result.problems().size(), result.problems().toString());
        assertTrue(result.problems().getFirst().contains("tagged.yml"));
    }

    @Test
    void missingYawAndPitchAreZero() throws IOException {
        warp(folder, "bree.yml", "Bree", "PUBLIC", "world: world, x: 1, y: 2, z: 3");

        Place place = PlaceReader.read(folder).places().get(PlaceName.key("Bree"));

        assertEquals(new Place("Bree", "world", "world", 1, 2, 3, 0f, 0f), place);
    }

    @Test
    void aWarpWithoutNameOrPositionIsAProblem() throws IOException {
        warp(folder, "no name.yml", "''", "PUBLIC", "world: world, x: 1, y: 2, z: 3");
        warp(folder, "no z.yml", "No Z", "PUBLIC", "world: world, x: 1, y: 2");

        PlaceReader.Result result = PlaceReader.read(folder);

        assertEquals(0, result.places().size());
        assertEquals(2, result.problems().size(), result.problems().toString());
    }

    @Test
    void sameKeyKeepsTheFirstFileName() throws IOException {
        warp(folder, "a.yml", "Helms Deep", "PUBLIC", "world: world, x: 1, y: 2, z: 3, yaw: 0, pitch: 0");
        warp(folder, "b.yml", "\"Helm's Deep\"", "PUBLIC", "world: world, x: 9, y: 9, z: 9, yaw: 0, pitch: 0");

        PlaceReader.Result result = PlaceReader.read(folder);

        assertEquals("Helms Deep", result.places().get(PlaceName.key("Helm's Deep")).name());
        assertEquals(1.0, result.places().get(PlaceName.key("Helm's Deep")).x());
        assertEquals(1, result.problems().size());
        assertTrue(result.problems().getFirst().contains("b.yml"));
    }

    @Test
    void ignoresOtherFilesAndSubfolders() throws IOException {
        publicWarp(folder, "rivendell.yml", "Rivendell");
        Files.writeString(folder.resolve("notes.txt"), "name: Notes");
        publicWarp(folder.resolve("private-warps"), "secret.yml", "Secret");

        PlaceReader.Result result = PlaceReader.read(folder);

        assertEquals(1, result.places().size());
        assertEquals(0, result.problems().size());
    }

    @Test
    void aMissingFolderCannotBeRead() {
        assertThrows(IOException.class, () -> PlaceReader.read(folder.resolve("not there")));
    }
}
