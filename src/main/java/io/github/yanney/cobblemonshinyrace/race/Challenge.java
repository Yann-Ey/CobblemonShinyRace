package io.github.yanney.cobblemonshinyrace.race;

import java.util.ArrayList;
import java.util.List;

/**
 * Les défis possibles, rangés par palier. À chaque partie, trois défis par palier sont tirés au sort (les mêmes pour tous).
 * Pour en ajouter un : une ligne ici, ses textes « challenge.cobblemonshinyrace.&lt;id&gt; », et son suivi dans {@link ChallengeEvents}.
 */
public enum Challenge {
    CRAFT_BALLS("craft_balls", 1, 16),
    DEFEAT_WILD("defeat_wild", 1, 10),
    LEVEL_15("level_15", 1, 15),
    CATCH_SPECIES("catch_species", 1, 5),

    CATCH_TYPES("catch_types", 2, 6),
    EVOLVE("evolve", 2, 2),
    FISH("fish", 2, 5),
    CRAFT_GREAT_BALLS("craft_great_balls", 2, 4),

    OWN_SHINY("own_shiny", 3, 1),
    STONE_EVOLUTION("stone_evolution", 3, 1),
    RIDE("ride", 3, 1000),
    LEVEL_30("level_30", 3, 30),

    SHINY_TYPES("shiny_types", 4, 3),
    FISH_SHINY("fish_shiny", 4, 1),
    CATCH_NETHER("catch_nether", 4, 1),
    WIN_WITH_SHINY("win_with_shiny", 4, 1),

    OWN_SIX_SHINY("own_six_shiny", 5, 6),
    FINAL_SHINY("final_shiny", 5, 1),
    LEVEL_50("level_50", 5, 50),
    BEAT_STRONGER("beat_stronger", 5, 1);

    public final String id;
    /** Palier (1 à 5) dans lequel ce défi peut être tiré. */
    public final int tier;
    public final int defaultGoal;

    Challenge(String id, int tier, int defaultGoal) {
        this.id = id;
        this.tier = tier;
        this.defaultGoal = defaultGoal;
    }

    public static List<Challenge> ofTier(int tier) {
        List<Challenge> list = new ArrayList<>();
        for (Challenge c : values()) if (c.tier == tier) list.add(c);
        return list;
    }
}
