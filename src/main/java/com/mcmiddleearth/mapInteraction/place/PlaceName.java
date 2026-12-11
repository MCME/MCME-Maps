package com.mcmiddleearth.mapInteraction.place;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** How the name of a place in the config is matched with the name of a warp. */
public final class PlaceName {

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}");
    private static final Pattern IGNORED = Pattern.compile("[\\s\\-_'’]");

    private PlaceName() {
    }

    /**
     * Two names match when their keys are equal: capitals, accents, spaces, hyphens, underscores
     * and apostrophes do not count. "Helm's Deep" matches "helms-deep", but "Fangorn" does not
     * match "Fangorn Forest".
     */
    public static String key(String name) {
        String withoutAccents = ACCENTS.matcher(Normalizer.normalize(name, Normalizer.Form.NFD)).replaceAll("");
        return IGNORED.matcher(withoutAccents.toLowerCase(Locale.ROOT)).replaceAll("");
    }
}
