package com.mcmiddleearth.mapInteraction.map;

import org.bukkit.Location;
import org.bukkit.SoundCategory;

/**
 * Vanilla book sounds for the Red Book, heard by players near it. Sounds are given by name, not
 * by the Sound class, so that the same jar runs on the Paper version of the hub.
 */
public enum BookSound {
    OPEN("item.book.page_turn", 0.7f),
    TURN("item.book.page_turn", 1f),
    CLOSE("item.book.put", 1f);

    private static final float VOLUME = 0.6f;

    private final String sound;
    private final float pitch;

    BookSound(String sound, float pitch) {
        this.sound = sound;
        this.pitch = pitch;
    }

    public void play(Location where) {
        where.getWorld().playSound(where, sound, SoundCategory.BLOCKS, VOLUME, pitch);
    }
}
