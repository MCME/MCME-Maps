package com.mcmiddleearth.mapInteraction.message;

import com.mcmiddleearth.connect.util.ConnectUtil;
import com.mcmiddleearth.mapInteraction.place.Place;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.json.JSONOptions;
import org.bukkit.entity.Player;

/**
 * What a player sees after travelling from the book: a title with the place, and below the join
 * messages a chat line whose "here" runs {@code /hub return}. Both are sent through MCME-Connect
 * with a delay, so they arrive on the other server after the player does.
 */
public final class ReturnMessage {

    private static final String SUBTITLE = "/hub return brings you back to the book";

    /** Title fade in, show and fade out, in ticks. */
    private static final int TITLE_IN = 10, TITLE_SHOW = 100, TITLE_OUT = 20;

    /**
     * The proxy reads the message with its own version of Adventure. The compatibility options
     * write the click event in the form that old and new versions both read; the newest default
     * form would be lost on an older proxy, and the link with it.
     */
    private static final GsonComponentSerializer JSON =
            GsonComponentSerializer.builder().options(JSONOptions.compatibility()).build();

    private ReturnMessage() {
    }

    public static Component chat(String place, String player) {
        return Component.text("Welcome to '", NamedTextColor.AQUA)
                .append(Component.text(place, NamedTextColor.GREEN))
                .append(Component.text("', " + player + "."))
                .append(Component.newline())
                .append(Component.text("Click "))
                .append(Component.text("here", NamedTextColor.GREEN, TextDecoration.BOLD)
                        .clickEvent(ClickEvent.runCommand("/hub return")))
                .append(Component.text(" to go back to the map room."));
    }

    public static String json(Component message) {
        return JSON.serialize(message);
    }

    /** Sends the title and the chat line ahead, addressed to the player on the server of the place. */
    public static void send(Player player, Place place, int titleDelay, int chatDelay) {
        ConnectUtil.sendTitle(player, place.server(), player.getName(), place.name(), SUBTITLE,
                TITLE_IN, TITLE_SHOW, TITLE_OUT, titleDelay * 1000);
        ConnectUtil.sendMessage(player, place.server(), player.getName(), json(chat(place.name(), player.getName())),
                chatDelay * 1000);
    }
}
