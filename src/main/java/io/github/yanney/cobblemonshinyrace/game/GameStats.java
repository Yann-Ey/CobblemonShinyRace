package io.github.yanney.cobblemonshinyrace.game;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.race.Race;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Compteurs de la partie, annoncés à la fin (shiny vus, capturés, volés, ratés, sacrifiés, défis éclair et duels gagnés). */
public final class GameStats {
    /** Compteurs d'un joueur. */
    public static final class Stats {
        public String name = "?";
        public int seen, captured, stolen, missed, sacrificed, flashWon, duelsWon;
    }

    private static final Map<UUID, Stats> STATS = new LinkedHashMap<>();

    private GameStats() {}

    static JsonElement save() {
        return new Gson().toJsonTree(STATS);
    }

    static void load(JsonElement saved) {
        STATS.clear();
        STATS.putAll(new Gson().fromJson(saved, new TypeToken<LinkedHashMap<UUID, Stats>>() {}));
    }

    public static void reset() {
        STATS.clear();
    }

    public static Stats of(ServerPlayer p) {
        Stats s = STATS.computeIfAbsent(p.getUUID(), id -> new Stats());
        s.name = p.getGameProfile().getName();
        return s;
    }

    public static String name(UUID id) {
        Stats s = STATS.get(id);
        return s == null ? "?" : s.name;
    }

    public static void seen(ServerPlayer p) {
        of(p).seen++;
    }

    public static void captured(ServerPlayer p) {
        of(p).captured++;
    }

    public static void stolen(ServerPlayer p) {
        of(p).stolen++;
    }

    /** Un shiny de ce joueur a disparu ou a été mis K.O. (le joueur est peut-être déconnecté). */
    public static void missed(UUID id) {
        Stats s = STATS.get(id);
        if (s != null) s.missed++;
    }

    public static void sacrificed(ServerPlayer p) {
        of(p).sacrificed++;
    }

    public static void flashWon(ServerPlayer p) {
        of(p).flashWon++;
    }

    public static void duelWon(ServerPlayer p) {
        of(p).duelsWon++;
    }

    /** Bilan dans le chat. */
    public static void announce(MinecraftServer server) {
        if (!RaceConfig.get().game.endOfGameStats) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!p.isSpectator()) of(p);
        if (STATS.isEmpty()) return;
        var list = server.getPlayerList();
        list.broadcastSystemMessage(Component.translatable("stats.cobblemonshinyrace.title").withStyle(ChatFormatting.GOLD), false);
        for (Map.Entry<UUID, Stats> e : STATS.entrySet()) {
            Stats s = e.getValue();
            ServerPlayer p = list.getPlayer(e.getKey());
            list.broadcastSystemMessage(Component.translatable("stats.cobblemonshinyrace.head", s.name,
                    p == null ? "?" : Race.percent(Race.baseChance(p))).withStyle(ChatFormatting.YELLOW), false);
            list.broadcastSystemMessage(Component.translatable("stats.cobblemonshinyrace.line", s.seen, s.captured, s.stolen,
                    s.missed, s.sacrificed), false);
            list.broadcastSystemMessage(Component.translatable("stats.cobblemonshinyrace.line2", s.flashWon, s.duelsWon), false);
        }
    }
}
