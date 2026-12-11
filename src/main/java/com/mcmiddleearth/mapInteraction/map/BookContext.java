package com.mcmiddleearth.mapInteraction.map;

import com.mcmiddleearth.mapInteraction.place.PlaceStore;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * What a book needs from outside: its places, a log, and the settings of the message after
 * travelling. The plugin makes one from its config; tests make one with a fake server.
 *
 * @param places        where the book looks up its places
 * @param refreshPlaces reads the places again, in the background
 * @param pinItem       makes the item that marks a place on the map
 * @param showsCoordinates whether a player has asked to see the map coordinates they look at
 * @param info          writes a line to the log
 * @param error         writes a problem to the log, with its exception or null
 * @param titleDelay    seconds after the click until the title shows on the other server
 * @param chatDelay     seconds after the click until the way back shows in chat
 */
public record BookContext(PlaceStore places, Runnable refreshPlaces, Supplier<ItemStack> pinItem,
                          Predicate<Player> showsCoordinates, Consumer<String> info,
                          BiConsumer<String, Throwable> error, int titleDelay, int chatDelay) {
}
