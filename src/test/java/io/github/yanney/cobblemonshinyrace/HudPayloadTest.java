package io.github.yanney.cobblemonshinyrace;

import io.github.yanney.cobblemonshinyrace.network.HudPayload;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Textes courts du HUD : l'heure et la chance de shiny. */
class HudPayloadTest {
    @Test
    void clockShowsHoursOnlyWhenNeeded() {
        assertEquals("1:59:59", HudPayload.clock(7199));
        assertEquals("57:55", HudPayload.clock(3475));
        assertEquals("0:08", HudPayload.clock(8));
        assertEquals("0:00", HudPayload.clock(-3));
    }

    @Test
    void percentKeepsOneDecimalWhenUseful() {
        assertEquals("30%", HudPayload.percent(300));
        assertEquals("2,5%", HudPayload.percent(25));
        assertEquals("0%", HudPayload.percent(0));
    }
}
