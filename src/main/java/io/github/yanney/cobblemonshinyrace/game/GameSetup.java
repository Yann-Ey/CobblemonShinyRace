package io.github.yanney.cobblemonshinyrace.game;

import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.network.OpenSetupPayload;
import io.github.yanney.cobblemonshinyrace.network.SetupOption;
import io.github.yanney.cobblemonshinyrace.network.StartGamePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

import static io.github.yanney.cobblemonshinyrace.network.SetupOption.BOOL;
import static io.github.yanney.cobblemonshinyrace.network.SetupOption.MINUTES;
import static io.github.yanney.cobblemonshinyrace.network.SetupOption.NUMBER;
import static io.github.yanney.cobblemonshinyrace.network.SetupOption.PERCENT;
import static io.github.yanney.cobblemonshinyrace.network.SetupOption.SECONDS;

/** Menu de début de partie : les réglages modifiables au clic, lus et écrits dans la config. */
public final class GameSetup {
    /** Réglages « chance du palier N » : chance_1 à chance_5. */
    private static final String CHANCE = "chance_";

    private GameSetup() {}

    private static int b(boolean v) {
        return v ? 1 : 0;
    }

    private static int pct(double v) {
        return (int) Math.round(v * 100);
    }

    public static List<SetupOption> options() {
        RaceConfig c = RaceConfig.get();
        RaceConfig.GameSettings g = c.game;
        RaceConfig.RaceSettings r = c.race;
        RaceConfig.TwistSettings t = c.twists;
        List<SetupOption> o = new ArrayList<>();
        // Partie
        o.add(new SetupOption("duration", "game", "minecraft:clock", MINUTES, g.defaultMinutes, g.minMinutes, g.maxMinutes, 5));
        o.add(new SetupOption("offer_starter", "game", "cobblemon:poke_ball", BOOL, b(g.offerStarter), 0, 1, 1));
        o.add(new SetupOption("kit", "game", "minecraft:bread", BOOL, b(g.giveKit), 0, 1, 1));
        o.add(new SetupOption("end_stats", "game", "minecraft:writable_book", BOOL, b(g.endOfGameStats), 0, 1, 1));
        // Course
        for (int i = 0; i < r.tierChances.size(); i++) {
            o.add(new SetupOption(CHANCE + (i + 1), "race", "minecraft:glowstone_dust", PERCENT, pct(r.tierChances.get(i)), 0, 100, 1));
        }
        o.add(new SetupOption("sacrifice", "race", "minecraft:soul_lantern", BOOL, b(r.sacrifice), 0, 1, 1));
        o.add(new SetupOption("sacrifice_cost", "race", "minecraft:soul_sand", NUMBER, r.sacrificeCost, 1, 10, 1));
        o.add(new SetupOption("flash", "race", "minecraft:lightning_rod", BOOL, b(r.flash), 0, 1, 1));
        o.add(new SetupOption("flash_every", "race", "minecraft:clock", MINUTES, r.flashEveryMinutes, 5, 60, 5));
        // Rebondissements
        o.add(new SetupOption("legendary", "twists", "minecraft:nether_star", BOOL, b(t.legendary), 0, 1, 1));
        o.add(new SetupOption("legendary_level", "twists", "minecraft:experience_bottle", NUMBER, t.legendaryLevel, 1, 100, 5));
        o.add(new SetupOption("master_ball", "twists", "cobblemon:master_ball", BOOL, b(t.masterBall), 0, 1, 1));
        o.add(new SetupOption("prep", "twists", "minecraft:clock", MINUTES, t.prepMinutes, 1, 30, 1));
        o.add(new SetupOption("mid_duel", "twists", "minecraft:iron_sword", BOOL, b(t.midDuel), 0, 1, 1));
        o.add(new SetupOption("duel_percent", "twists", "minecraft:clock", PERCENT, t.duelAtPercent, 10, 90, 5));
        o.add(new SetupOption("duel_level", "twists", "minecraft:experience_bottle", NUMBER, t.duelLevel, 1, 100, 5));
        // Arène
        o.add(new SetupOption("arena_level", "arena", "minecraft:experience_bottle", NUMBER, g.arenaLevel, 1, 100, 5));
        o.add(new SetupOption("shiny_only", "arena", "minecraft:amethyst_shard", BOOL, b(g.shinyOnly), 0, 1, 1));
        o.add(new SetupOption("heal", "arena", "minecraft:glistering_melon_slice", BOOL, b(g.healInArena), 0, 1, 1));
        o.add(new SetupOption("countdown", "arena", "minecraft:note_block", SECONDS, g.arenaCountdownSeconds, 0, 60, 5));
        o.add(new SetupOption("arena_structure", "arena", "minecraft:bricks", BOOL, b(g.useArenaStructure), 0, 1, 1));
        o.add(new SetupOption("auto_battle", "arena", "cobblemon:poke_ball", BOOL, b(g.autoBattle), 0, 1, 1));
        o.add(new SetupOption("arena_lights", "arena", "minecraft:glowstone", BOOL, b(g.arenaLights), 0, 1, 1));
        return o;
    }

    /** Applique une valeur venue du menu (bornée par la définition du réglage). */
    private static void apply(List<SetupOption> defs, String key, int value) {
        SetupOption def = null;
        for (SetupOption o : defs) if (o.key().equals(key)) def = o;
        if (def == null) return;
        int v = Math.max(def.min(), Math.min(def.max(), value));
        boolean on = v != 0;
        RaceConfig c = RaceConfig.get();
        RaceConfig.GameSettings g = c.game;
        RaceConfig.RaceSettings r = c.race;
        RaceConfig.TwistSettings t = c.twists;
        switch (key) {
            case "duration" -> g.defaultMinutes = v;
            case "offer_starter" -> g.offerStarter = on;
            case "kit" -> g.giveKit = on;
            case "end_stats" -> g.endOfGameStats = on;
            case "sacrifice" -> r.sacrifice = on;
            case "sacrifice_cost" -> r.sacrificeCost = v;
            case "flash" -> r.flash = on;
            case "flash_every" -> r.flashEveryMinutes = v;
            case "legendary" -> t.legendary = on;
            case "legendary_level" -> t.legendaryLevel = v;
            case "master_ball" -> t.masterBall = on;
            case "prep" -> t.prepMinutes = v;
            case "mid_duel" -> t.midDuel = on;
            case "duel_percent" -> t.duelAtPercent = v;
            case "duel_level" -> t.duelLevel = v;
            case "shiny_only" -> g.shinyOnly = on;
            case "arena_level" -> g.arenaLevel = v;
            case "heal" -> g.healInArena = on;
            case "countdown" -> g.arenaCountdownSeconds = v;
            case "arena_structure" -> g.useArenaStructure = on;
            case "arena_lights" -> g.arenaLights = on;
            case "auto_battle" -> g.autoBattle = on;
            default -> {
                if (key.startsWith(CHANCE)) r.tierChances.set(Integer.parseInt(key.substring(CHANCE.length())) - 1, v / 100.0);
            }
        }
    }

    public static void open(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        MinecraftServer server = player.getServer();
        List<String> names = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) names.add(p.getGameProfile().getName());
        ServerPlayNetworking.send(player, new OpenSetupPayload(options(), names, GameManager.isRunning(),
                (int) GameManager.secondsLeft()));
    }

    /** Réception du menu : enregistre les réglages puis lance ou arrête la partie. Réservé aux opérateurs. */
    public static void receive(ServerPlayer player, StartGamePayload payload) {
        if (!player.hasPermissions(2)) return;
        List<SetupOption> defs = options();
        int n = Math.min(payload.keys().size(), payload.values().size());
        for (int i = 0; i < n; i++) apply(defs, payload.keys().get(i), payload.values().get(i));
        RaceConfig.applyAndSave();
        MinecraftServer server = player.getServer();
        switch (payload.action()) {
            case StartGamePayload.START -> GameManager.start(server, RaceConfig.get().game.defaultMinutes);
            case StartGamePayload.STOP -> GameManager.stop(server, true);
            default -> {}
        }
    }
}
