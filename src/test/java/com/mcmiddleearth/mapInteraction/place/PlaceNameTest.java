package com.mcmiddleearth.mapInteraction.place;

import org.junit.jupiter.api.Test;

import static com.mcmiddleearth.mapInteraction.place.PlaceName.key;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class PlaceNameTest {

    @Test
    void capitalsSpacesHyphensUnderscoresAndApostrophesDoNotCount() {
        assertEquals(key("Helm's Deep"), key("helms-deep"));
        assertEquals(key("Helm's Deep"), key("Helms_Deep"));
        assertEquals(key("Helm’s Deep"), key("HELMS DEEP"));
        assertEquals(key("Ost-in-Edhil"), key("ost in edhil"));
    }

    @Test
    void accentsDoNotCount() {
        assertEquals(key("Lothlórien"), key("Lothlorien"));
        assertEquals(key("Barad-dûr"), key("Barad Dur"));
    }

    @Test
    void otherLettersStillCount() {
        assertNotEquals(key("Fangorn"), key("Fangorn Forest"));
        assertNotEquals(key("Helms Deep"), key("FB_HelmsDeep"));
        assertNotEquals(key("Bree"), key("Breeland"));
    }
}
