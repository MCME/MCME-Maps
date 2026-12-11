package com.mcmiddleearth.mapInteraction.map;

/**
 * Log lines for each use of a book. They all start with "Book use |", so uses per day can be
 * counted from the server log, for instance with {@code grep -c "Book use | open"}.
 */
public final class UsageLog {

    private static final String PREFIX = "Book use | ";

    private UsageLog() {
    }

    public static String opened(String book, String player) {
        return PREFIX + "open | " + book + " | " + player;
    }

    public static String page(String book, String page, String player) {
        return PREFIX + "page | " + book + " | " + page + " | " + player;
    }

    public static String travelled(String book, String place, String player) {
        return PREFIX + "travel | " + book + " | " + place + " | " + player;
    }
}
