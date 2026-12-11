package com.mcmiddleearth.mapInteraction.message;

import com.mcmiddleearth.mapInteraction.FakeServer;
import com.mcmiddleearth.mapInteraction.place.Place;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReturnMessageTest {

    /** Reads JSON the way MCME-Base does on the proxy. */
    private static Component asTheProxyReadsIt(String json) {
        return GsonComponentSerializer.gson().deserialize(json);
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    /** The texts of all parts that do something when clicked. */
    private static List<String> clickable(Component component, ClickEvent click) {
        List<String> found = new ArrayList<>();
        if (component.clickEvent() != null && component.clickEvent().equals(click)
                && component instanceof TextComponent text) {
            found.add(text.content());
        }
        component.children().forEach(child -> found.addAll(clickable(child, click)));
        return found;
    }

    @Test
    void saysWhereThePlayerIsAndHowToGoBack() {
        assertEquals("Welcome to 'Rivendell', Nicky.\nClick here to go back to the map room.",
                plain(ReturnMessage.chat("Rivendell", "Nicky")));
    }

    @Test
    void hereRunsHubReturnAfterTheTripThroughJson() {
        Component received = asTheProxyReadsIt(ReturnMessage.json(ReturnMessage.chat("Rivendell", "Nicky")));

        assertEquals(List.of("here"), clickable(received, ClickEvent.runCommand("/hub return")));
        assertEquals("Welcome to 'Rivendell', Nicky.\nClick here to go back to the map room.", plain(received));
    }

    @Test
    void aNameWithAnApostropheOrQuotesKeepsTheLink() {
        Component received = asTheProxyReadsIt(ReturnMessage.json(ReturnMessage.chat("Helm's \"Deep\"", "Nicky")));

        assertEquals("Welcome to 'Helm's \"Deep\"', Nicky.\nClick here to go back to the map room.", plain(received));
        assertEquals(List.of("here"), clickable(received, ClickEvent.runCommand("/hub return")));
    }

    @Test
    void sendsTheTitleAndTheChatToThePlayerOnTheServerOfThePlace() throws IOException {
        FakeServer server = FakeServer.install();
        Player nicky = server.player("Nicky");

        ReturnMessage.send(nicky, new Place("Minas Tirith", "gondor", "tirith", 1, 2, 3, 0, 0), 3, 5);

        List<byte[]> sent = server.pluginMessages(nicky);
        assertEquals(2, sent.size());

        DataInputStream title = new DataInputStream(new ByteArrayInputStream(sent.get(0)));
        assertEquals(List.of("title", "gondor", "Nicky", "Minas Tirith", "/hub return brings you back to the book"),
                List.of(title.readUTF(), title.readUTF(), title.readUTF(), title.readUTF(), title.readUTF()));
        // fade in, show and fade out in ticks; then the delay in milliseconds
        assertEquals(List.of(10, 100, 20, 3000), List.of(title.readInt(), title.readInt(), title.readInt(), title.readInt()));

        DataInputStream chat = new DataInputStream(new ByteArrayInputStream(sent.get(1)));
        assertEquals(List.of("message", "gondor", "Nicky"), List.of(chat.readUTF(), chat.readUTF(), chat.readUTF()));
        assertEquals("Welcome to 'Minas Tirith', Nicky.\nClick here to go back to the map room.",
                plain(asTheProxyReadsIt(chat.readUTF())));
        assertEquals(5000, chat.readInt());
    }
}
