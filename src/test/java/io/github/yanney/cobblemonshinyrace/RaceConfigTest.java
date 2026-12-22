package io.github.yanney.cobblemonshinyrace;

import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.race.Challenge;
import io.github.yanney.cobblemonshinyrace.race.Race;
import io.github.yanney.cobblemonshinyrace.race.ShinyChance;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les réglages par défaut suivent la conception, et le tirage des défis est correct. */
class RaceConfigTest {
    private final RaceConfig config = new RaceConfig();

    @Test
    void gameLastsTwoHoursAndCanGoFromOneToThree() {
        assertEquals(120, config.game.defaultMinutes);
        assertEquals(60, config.game.minMinutes);
        assertEquals(180, config.game.maxMinutes);
    }

    @Test
    void chancesRiseToOneHundredPercent() {
        assertEquals(List.of(0.01, 0.03, 0.10, 0.30, 1.0), config.race.tierChances);
    }

    @Test
    void chanceIsConvertedToCobblemonRate() {
        assertEquals(0f, ShinyChance.toRate(0));
        assertEquals(100f, ShinyChance.toRate(0.01), 0.01);
        assertEquals(1f, ShinyChance.toRate(1));
        assertEquals(1f, ShinyChance.toRate(2));
    }

    @Test
    void drawGivesThreeDifferentChallengesPerTierAndDependsOnlyOnTheSeed() {
        var drawn = Race.draw(new Random(5), 3);
        assertEquals(drawn, Race.draw(new Random(5), 3));
        assertEquals(5, drawn.size());
        for (int i = 0; i < 5; i++) {
            assertEquals(3, new HashSet<>(drawn.get(i)).size());
            for (Challenge c : drawn.get(i)) assertEquals(i + 1, c.tier);
        }
        assertTrue(new Random(5).ints(20).mapToObj(s -> Race.draw(new Random(s), 3)).distinct().count() > 10,
                "les parties doivent varier");
    }
}
