package com.mcmiddleearth.mapInteraction.map;

import com.mcmiddleearth.mapInteraction.place.WarpFiles;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** The book shows the places it finds in the warp files, and a click sends the player there. */
class MapPlacesTest {

    @TempDir
    Path folder;

    private long shown(TestBook book, String type) {
        return book.server.left().stream().filter(entity -> entity.type().equals(type)).count();
    }

    @Test
    void loadingTheMapReadsThePlacesAgain() {
        TestBook book = new TestBook(folder);
        book.map.loadMap();
        assertEquals(1, book.placeRefreshes);
    }

    @Test
    void aPageShowsThePlacesThatAreFound() throws IOException {
        WarpFiles.warp(folder, "rivendell.yml", "Rivendell", "PUBLIC", "world: world, x: 200, y: 60, z: 300");
        TestBook book = new TestBook(folder);
        book.map.loadMap();

        Player nicky = book.server.player("Nicky");
        book.server.setNear(nicky);
        book.map.open(nicky);
        book.server.tick(70);

        assertEquals(1, shown(book, "ItemDisplay"));   // Rivendell; Helms Deep has no warp
        assertEquals(1, shown(book, "TextDisplay"));   // the link to page Two
    }

    @Test
    void clickingAPlaceTravelsToItsServerAndWorld() throws IOException {
        WarpFiles.warp(folder, "helms deep.yml", "Helm's Deep", "PUBLIC", "middleearth",
                "world: rohan, x: 700.5, y: 60, z: 800.25, yaw: -90.0, pitch: 10.0");
        TestBook book = new TestBook(folder);
        Player nicky = book.server.player("Nicky");
        book.map.loadMap();
        book.server.setNear(nicky);
        book.map.open(nicky);
        book.server.tick(70);

        var marker = book.map.getMarker(new Position(book.map).setMapPosition(700.5, 800.25));
        assertNotNull(marker);
        marker.handleInteract(nicky);

        List<String> teleport = connectMessage(book.server.pluginMessages(nicky).getLast(), 5);
        assertEquals(List.of("tppos", "middleearth", "Nicky", "rohan", "700.5;60.0;800.25;-90.0;10.0"), teleport);
    }

    @Test
    void theWayBackIsSentBeforeThePlayerLeaves() throws IOException {
        WarpFiles.warp(folder, "rivendell.yml", "Rivendell", "PUBLIC", "world: world, x: 200, y: 60, z: 300");
        TestBook book = new TestBook(folder);
        Player nicky = book.server.player("Nicky");
        book.map.loadMap();
        book.server.setNear(nicky);
        book.map.open(nicky);
        book.server.tick(70);

        book.map.getMarker(new Position(book.map).setMapPosition(200, 300)).handleInteract(nicky);

        List<String> kinds = book.server.pluginMessages(nicky).stream()
                .map(message -> {
                    try {
                        return connectMessage(message, 1).getFirst();
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                }).toList();
        assertEquals(List.of("title", "message", "tppos"), kinds);
        // Nothing in chat on the hub: the player would not see it under the join messages.
        assertEquals(List.of(), book.server.chat(nicky));
    }

    /** The first strings of a message to MCME-Connect: its kind, then its fields. */
    static List<String> connectMessage(byte[] message, int strings) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(message));
        String[] result = new String[strings];
        for (int i = 0; i < strings; i++) {
            result[i] = in.readUTF();
        }
        return List.of(result);
    }
}
