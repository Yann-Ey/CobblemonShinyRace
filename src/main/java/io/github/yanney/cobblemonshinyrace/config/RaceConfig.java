package io.github.yanney.cobblemonshinyrace.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import io.github.yanney.cobblemonshinyrace.race.Challenge;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Réglages du mod, lus depuis config/cobblemonshinyrace.json (créé au premier lancement).
 * Tout l'équilibrage vit ici : aucun nombre magique dans le code de jeu.
 */
public class RaceConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    // Avant « instance » : Java remplit les champs statiques dans l'ordre du fichier.
    private static final List<Double> DEFAULT_CHANCES = List.of(0.01, 0.03, 0.10, 0.30, 1.0);
    private static final List<String> DEFAULT_LEGENDARIES = List.of("articuno", "zapdos", "moltres", "mewtwo", "mew", "lugia",
            "hooh", "latias", "latios", "rayquaza", "xerneas", "eternatus", "zarude");
    private static RaceConfig instance = new RaceConfig();

    public GameSettings game = new GameSettings();
    public RaceSettings race = new RaceSettings();
    public TwistSettings twists = new TwistSettings();

    /** Partie : durée, kit, arène. */
    public static class GameSettings {
        public int defaultMinutes = 120;
        public int minMinutes = 60;
        public int maxMinutes = 180;
        public boolean offerStarter = true;
        public boolean giveKit = true;
        public Map<String, Integer> starterKit = new LinkedHashMap<>(Map.of(
                "cobblemon:poke_ball", 10,
                "minecraft:bread", 16,
                "minecraft:wooden_pickaxe", 1));
        public boolean endOfGameStats = true;

        // Arène (reprise du mod gambling : même stade, recollé dans le ciel au-dessus de 0,0)
        public int arenaLevel = 50;
        /** Au stade, seuls les shiny combattent (sans aucun shiny : le premier Pokémon de l'équipe). */
        public boolean shinyOnly = true;
        public boolean healInArena = true;
        public int arenaCountdownSeconds = 10;
        public boolean useArenaStructure = true;
        /** Nom du fichier .nbt (sans extension) dans config/cobblemonshinyrace/arenas/ (ou celui du mod gambling). */
        public String arenaStructure = "arena";
        public int arenaStructureX = 0;
        public int arenaStructureY = -1;
        public int arenaStructureZ = 0;
        public String arenaDimension = "minecraft:overworld";
        public boolean arenaLights = true;
        public boolean autoBattle = true;
        /** Point d'arène manuel (/shiny setarena), utilisé si aucun stade n'est disponible. */
        public boolean arenaSet = false;
        public double arenaX, arenaY, arenaZ;
    }

    /** La course : paliers, défis, sacrifice, défi éclair, repérage des shiny. */
    public static class RaceSettings {
        /** Chance de shiny (0 à 1) obtenue en validant chaque palier, dans l'ordre. Il y a autant de paliers que de valeurs (5). */
        public List<Double> tierChances = new ArrayList<>(DEFAULT_CHANCES);
        /** Nombre de défis tirés au sort par palier. */
        public int challengesPerTier = 3;
        /** Objectif de chaque défi (identifiant → nombre). Les défis absents prennent leur valeur d'origine. */
        public Map<String, Integer> goals = new LinkedHashMap<>();
        /** Relâcher des shiny depuis le PC valide un défi au choix, une fois par palier. */
        public boolean sacrifice = true;
        public int sacrificeCost = 3;

        /** Défi éclair : un petit défi commun, le premier qui le réussit double ses chances un moment. */
        public boolean flash = true;
        public int flashEveryMinutes = 20;
        /** Le défi éclair est annulé si personne ne le réussit dans ce délai. */
        public int flashDurationSeconds = 300;
        public int flashBoostSeconds = 180;
        /** Chance minimale pendant le bonus : sinon doubler 0 % ne donnerait rien. */
        public double flashMinChance = 0.01;
        public int flashCaptures = 3;
        public int flashDefeats = 3;
        /** Types possibles pour « premier à capturer un type… » (des types qu'on trouve partout). */
        public List<String> flashTypes = new ArrayList<>(List.of("water", "grass", "normal", "bug", "flying", "poison"));

        /** Un shiny sauvage ne disparaît pas tout seul pendant ce délai. */
        public int shinyLifetimeSeconds = 120;
        /** Rayon de lumière et flèche : distance maximale, en blocs. */
        public int beamDistance = 96;
        public int beamHeight = 24;
        public int maxBeamsPerPlayer = 3;
        /** Le rival est prévenu si le shiny apparaît à moins de cette distance de lui. */
        public int rivalAlertDistance = 128;
        /** Au-dessus de cette chance, les shiny ne sont plus annoncés un par un dans le chat. */
        public double quietAboveChance = 0.5;
    }

    /** Rebondissements : mini-duel à mi-partie et légendaire shiny de la fin. */
    public static class TwistSettings {
        public boolean midDuel = true;
        /** Moment du mini-duel, en pourcentage de la durée de la partie. */
        public int duelAtPercent = 50;
        /** Niveau des Pokémon pendant le mini-duel (rendu après le duel). */
        public int duelLevel = 30;

        /** Légendaire shiny qui apparaît entre les joueurs après le premier 100 %. */
        public boolean legendary = true;
        public int legendaryLevel = 50;
        /** Délai entre le premier 100 % et l'apparition du légendaire. */
        public int legendaryDelaySeconds = 180;
        /** Personne à 100 % : le légendaire apparaît quand même à ce nombre de minutes de la fin. */
        public int legendaryLatestMinutes = 15;
        /** Le premier à 100 % reçoit une Master Ball. */
        public boolean masterBall = true;
        /** Temps laissé pour finir son équipe une fois le légendaire capturé ou vaincu. */
        public int prepMinutes = 10;
        /** En solo, le légendaire apparaît à cette distance du joueur. */
        public int soloLegendaryDistance = 80;
        /** Légendaires possibles (tous ont un modèle et une couleur shiny dans Cobblemon seul). */
        public List<String> legendaries = new ArrayList<>(DEFAULT_LEGENDARIES);
    }

    private void sanitize() {
        if (game == null) game = new GameSettings();
        if (race == null) race = new RaceSettings();
        if (twists == null) twists = new TwistSettings();
        game.minMinutes = Math.max(1, game.minMinutes);
        game.maxMinutes = Math.max(game.minMinutes, game.maxMinutes);
        game.defaultMinutes = Math.max(game.minMinutes, Math.min(game.maxMinutes, game.defaultMinutes));
        game.arenaLevel = clamp(game.arenaLevel, 1, 100);
        if (race.tierChances == null || race.tierChances.size() != DEFAULT_CHANCES.size()) {
            race.tierChances = new ArrayList<>(DEFAULT_CHANCES);
        }
        race.tierChances.replaceAll(c -> c == null ? 0 : clamp(c, 0, 1));
        race.challengesPerTier = clamp(race.challengesPerTier, 1, 4);
        if (race.goals == null) race.goals = new LinkedHashMap<>();
        for (Challenge c : Challenge.values()) {
            Integer goal = race.goals.get(c.id);
            if (goal == null || goal < 1) race.goals.put(c.id, c.defaultGoal);
        }
        race.sacrificeCost = clamp(race.sacrificeCost, 1, 30);
        race.flashEveryMinutes = clamp(race.flashEveryMinutes, 1, 120);
        race.flashDurationSeconds = clamp(race.flashDurationSeconds, 30, 3600);
        race.flashBoostSeconds = clamp(race.flashBoostSeconds, 10, 3600);
        race.flashMinChance = clamp(race.flashMinChance, 0, 1);
        race.flashCaptures = Math.max(1, race.flashCaptures);
        race.flashDefeats = Math.max(1, race.flashDefeats);
        if (race.flashTypes == null) race.flashTypes = new ArrayList<>();
        race.shinyLifetimeSeconds = clamp(race.shinyLifetimeSeconds, 0, 3600);
        race.beamDistance = clamp(race.beamDistance, 8, 256);
        race.beamHeight = clamp(race.beamHeight, 4, 64);
        race.maxBeamsPerPlayer = clamp(race.maxBeamsPerPlayer, 0, 10);
        twists.duelAtPercent = clamp(twists.duelAtPercent, 10, 90);
        twists.duelLevel = clamp(twists.duelLevel, 1, 100);
        twists.legendaryLevel = clamp(twists.legendaryLevel, 1, 100);
        twists.legendaryDelaySeconds = clamp(twists.legendaryDelaySeconds, 0, 3600);
        twists.legendaryLatestMinutes = clamp(twists.legendaryLatestMinutes, 1, 120);
        twists.prepMinutes = clamp(twists.prepMinutes, 1, 120);
        if (twists.legendaries == null || twists.legendaries.isEmpty()) twists.legendaries = new ArrayList<>(DEFAULT_LEGENDARIES);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Objectif d'un défi (réglable dans la config). */
    public static int goal(Challenge c) {
        return instance.race.goals.getOrDefault(c.id, c.defaultGoal);
    }

    public static RaceConfig get() {
        return instance;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(CobblemonShinyRace.MOD_ID + ".json");
    }

    public static void load() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p)) {
                    RaceConfig loaded = GSON.fromJson(r, RaceConfig.class);
                    if (loaded != null) instance = loaded;
                }
            }
            instance.sanitize();
            save();
        } catch (Exception e) {
            CobblemonShinyRace.LOGGER.error("Impossible de lire {}, valeurs par défaut utilisées", p, e);
            instance = new RaceConfig();
            instance.sanitize();
        }
    }

    /** Borne les valeurs puis enregistre (après un changement depuis le menu). */
    public static void applyAndSave() {
        instance.sanitize();
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(path().getParent());
            try (Writer w = Files.newBufferedWriter(path())) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            CobblemonShinyRace.LOGGER.error("Impossible d'écrire la config", e);
        }
    }
}
