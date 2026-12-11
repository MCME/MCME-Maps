package com.mcmiddleearth.mapInteraction.map;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Opening, turning pages, closing and loading, as players use the book on the hub. */
class BookBehaviourTest {

    private final TestBook book = new TestBook();
    private final Player nicky = book.server.player("Nicky");

    /** The labels of the page links on the map. Page One has one link, page Two none. */
    private long linkLabels() {
        return book.server.left().stream()
                .filter(entity -> entity.type().equals("TextDisplay") && !entity.text().startsWith("x:"))
                .count();
    }

    private long coordinateTexts() {
        return book.server.left().stream().filter(entity -> entity.text().startsWith("x:")).count();
    }

    private int played(String animation) {
        return Collections.frequency(book.server.animations(), animation);
    }

    /** Clicks what Nicky looks at, as a right-click does. */
    private void clickAt(double x, double y, double z) {
        book.server.look(nicky, x, y, z);
        Map.RayTraceTarget target = book.map.getRayTraceTarget(nicky);
        assertNotNull(target.marker(), "nothing to click at " + x + ", " + y + ", " + z);
        target.marker().handleInteract(nicky);
    }

    private void clickNextPage() {
        clickAt(867.575, -28.9, 532.2);
    }

    private void clickPreviousPage() {
        clickAt(867.575, -28.9, 532.8);
    }

    private void openTheBook() {
        book.map.loadMap();
        book.server.setNear(nicky);
        clickAt(867.54, -28.9, 532.5);
    }

    @Test
    void aLoadedBookIsClosed() {
        book.map.loadMap();
        assertEquals(1, played("book_and_map:idle"));
        assertEquals(-1, book.map.getCurrentPage());
    }

    @Test
    void markersAppearWhenTheMapHasUnfolded() {
        openTheBook();
        assertEquals(1, played("book_and_map:open"));
        assertEquals(0, linkLabels());
        book.server.tick(69);
        assertEquals(0, linkLabels());
        book.server.tick(1);
        assertEquals(1, linkLabels());
    }

    @Test
    void turningWhileUnfoldingShowsOnlyTheNewPage() {
        openTheBook();
        book.server.tick(20);
        clickNextPage();
        book.server.tick(100);
        assertEquals(0, linkLabels());
        assertEquals(1, book.map.getCurrentPage());
    }

    @Test
    void leavingWhileUnfoldingLeavesNothing() {
        openTheBook();
        book.server.tick(20);
        book.map.close();
        book.server.tick(100);
        assertEquals(0, linkLabels());
    }

    @Test
    void turningGoesRoundBothWays() {
        openTheBook();
        book.server.tick(70);
        clickNextPage();
        assertEquals(1, book.map.getCurrentPage());
        clickNextPage();
        assertEquals(0, book.map.getCurrentPage());
        clickPreviousPage();
        assertEquals(1, book.map.getCurrentPage());
        assertEquals(2, played("book_and_map:page1"));
        assertEquals(1, played("book_and_map:page0"));
        assertEquals(0, linkLabels());
    }

    @Test
    void aPageLinkChangesThePictureToo() {
        openTheBook();
        book.server.tick(70);
        // The link to page Two is in the middle of page One.
        Position link = new Position(book.map).setMapPosition(500, 500);
        clickAt(link.getWorldX(), book.map.getCenter().getY() + 0.05, link.getWorldZ());
        assertEquals(1, book.map.getCurrentPage());
        assertEquals(1, played("book_and_map:page1"));
        assertEquals(0, linkLabels());
    }

    @Test
    void closingTwiceDoesNothingTheSecondTime() {
        openTheBook();
        book.map.close();
        book.map.close();
        assertEquals(2, played("book_and_map:idle"));   // once after loading, once at the first close
        assertEquals(-1, book.map.getCurrentPage());
    }

    @Test
    void theBookClosesOnceWhenEveryoneHasLeft() {
        openTheBook();
        book.server.tick(100);
        assertEquals(0, book.map.getCurrentPage());   // still open while Nicky is near
        book.server.setNear();
        book.server.tick(200);
        assertEquals(-1, book.map.getCurrentPage());
        assertEquals(2, played("book_and_map:idle"));
    }

    @Test
    void aFailedLoadLeavesNothingAndWaits() {
        book.server.breakModels(true);
        book.map.loadMap();
        assertFalse(book.map.isLoaded());
        assertEquals(java.util.List.of(), book.server.left().stream().map(e -> e.type()).toList());
        assertEquals(1, book.errors.size(), book.errors.toString());
        assertFalse(book.map.mayTryLoading());

        book.server.breakModels(false);
        book.server.tick(1199);
        assertFalse(book.map.mayTryLoading());
        book.server.tick(1);
        assertTrue(book.map.mayTryLoading());
        book.map.loadMap();
        assertTrue(book.map.isLoaded());
    }

    @Test
    void aMarkerWithoutItsModelLeavesNothing() {
        book.server.breakModel("book_transparent");
        book.map.loadMap();
        assertEquals(java.util.List.of(), book.server.left().stream().map(e -> e.type()).toList());
        assertEquals(1, book.errors.size(), book.errors.toString());
    }

    @Test
    void leavingForgetsTheCoordinateText() {
        openTheBook();
        book.server.tick(70);
        book.showingCoordinates.add(nicky);
        book.server.look(nicky, 865.5, -28.95, 532.5);
        book.server.tick(5);
        assertEquals(1, coordinateTexts());

        book.server.quit(nicky);
        assertEquals(0, coordinateTexts());

        // Coming back: the coordinates show again, with a new text.
        book.server.setNear(nicky);
        book.server.tick(5);
        assertEquals(1, coordinateTexts());
    }
}
