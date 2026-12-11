package com.mcmiddleearth.mapInteraction.map;

import com.mcmiddleearth.mapInteraction.FakeServer;
import com.mcmiddleearth.mapInteraction.place.WarpFiles;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Around the book: the hint at the closed book, the sounds, and a log line for each use. */
class HintSoundLogTest {

    private static final String HINT = "Right-click to open the Red Book";

    @TempDir
    Path folder;

    // --- The hint on its own. update() runs every 5 ticks; an action bar fades after about 60.

    @Test
    void hintIsRepeatedWhileLooking() {
        FakeServer server = FakeServer.install();
        Player nicky = server.player("Nicky");
        Hint hint = new Hint();

        for (int i = 0; i < 8; i++) {
            hint.update(nicky, true);
        }
        assertEquals(List.of(HINT), server.actionBars(nicky));
        hint.update(nicky, true);
        assertEquals(List.of(HINT, HINT), server.actionBars(nicky));
    }

    @Test
    void hintIsClearedOnce() {
        FakeServer server = FakeServer.install();
        Player nicky = server.player("Nicky");
        Hint hint = new Hint();

        hint.update(nicky, true);
        hint.update(nicky, false);
        hint.update(nicky, false);

        assertEquals(List.of(HINT, ""), server.actionBars(nicky));
    }

    @Test
    void noHintWhenNotLookingAtTheClosedBook() {
        FakeServer server = FakeServer.install();
        Player nicky = server.player("Nicky");
        Hint hint = new Hint();

        hint.update(nicky, false);
        hint.update(nicky, false);

        assertEquals(List.of(), server.actionBars(nicky));
    }

    @Test
    void aPlayerWhoComesBackIsHintedAtOnce() {
        FakeServer server = FakeServer.install();
        Player nicky = server.player("Nicky");
        Hint hint = new Hint();

        hint.update(nicky, true);
        hint.forget(nicky);
        hint.update(nicky, true);

        assertEquals(List.of(HINT, HINT), server.actionBars(nicky));
    }

    // --- The hint at the book.

    @Test
    void lookingAtTheClosedBookShowsTheHintUntilItOpens() {
        TestBook book = new TestBook();
        Player nicky = book.server.player("Nicky");
        book.map.loadMap();
        book.server.setNear(nicky);

        book.server.look(nicky, 867.54, -28.9, 532.5);
        book.server.tick(5);
        assertEquals(List.of(HINT), book.server.actionBars(nicky));

        book.map.open(nicky);
        book.server.tick(100);
        assertEquals(List.of(HINT, ""), book.server.actionBars(nicky));
    }

    // --- Sounds, at the middle of the map.

    @Test
    void openTurnAndCloseMakeASound() {
        TestBook book = new TestBook();
        Player nicky = book.server.player("Nicky");
        book.map.loadMap();

        book.map.open(nicky);
        book.map.showPage(1, nicky);
        book.map.close();

        assertEquals(List.of("item.book.page_turn", "item.book.page_turn", "item.book.put"), book.server.sounds());
    }

    @Test
    void closingAClosedBookIsSilent() {
        TestBook book = new TestBook();
        book.map.loadMap();
        book.map.close();
        assertEquals(List.of(), book.server.sounds());
    }

    // --- The log: one line per use, all starting the same, so they can be counted.

    @Test
    void openingIsLoggedOnceWithoutAPageLine() {
        TestBook book = new TestBook();
        book.map.loadMap();
        book.map.open(book.server.player("Nicky"));
        assertEquals(List.of("Book use | open | The Red Book | Nicky"), book.info);
    }

    @Test
    void turningIsLoggedWithThePage() {
        TestBook book = new TestBook();
        Player nicky = book.server.player("Nicky");
        book.map.loadMap();
        book.map.open(nicky);
        book.map.showPage("Two", nicky);
        assertEquals("Book use | page | The Red Book | Two | Nicky", book.info.getLast());
    }

    @Test
    void travellingIsLoggedWithThePlace() throws IOException {
        WarpFiles.warp(folder, "rivendell.yml", "Rivendell", "PUBLIC", "world: world, x: 200, y: 60, z: 300");
        TestBook book = new TestBook(folder);
        Player nicky = book.server.player("Nicky");
        book.map.loadMap();
        book.server.setNear(nicky);
        book.map.open(nicky);
        book.server.tick(70);

        book.map.getMarker(new Position(book.map).setMapPosition(200, 300)).handleInteract(nicky);

        assertEquals("Book use | travel | The Red Book | Rivendell | Nicky", book.info.getLast());
    }
}
