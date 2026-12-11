package com.mcmiddleearth.mapInteraction.map;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.HashMap;

/**
 * "Right-click to open the Red Book" above the hotbar, while a player looks at the closed book.
 * The action bar fades by itself after about 3 seconds, so the hint is sent again while they keep
 * looking, and cleared once when they look away or the book opens.
 */
public final class Hint {

    private static final Component TEXT = Component.text("Right-click to open the Red Book");

    /** Updates (one every 5 ticks) before the hint is sent again: 40 ticks, before it fades. */
    private static final int REPEAT = 8;

    /** For each player who has the hint now: updates since it was last sent. */
    private final HashMap<Player, Integer> shown = new HashMap<>();

    public void update(Player player, boolean atClosedBook) {
        if (atClosedBook) {
            Integer since = shown.get(player);
            if (since == null || since >= REPEAT) {
                player.sendActionBar(TEXT);
                shown.put(player, 1);
            } else {
                shown.put(player, since + 1);
            }
        } else if (shown.remove(player) != null) {
            player.sendActionBar(Component.empty());
        }
    }

    /** For a player who left: nothing to clear, but the next time they are hinted at once. */
    public void forget(Player player) {
        shown.remove(player);
    }
}
