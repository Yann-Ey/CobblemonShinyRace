package io.github.yanney.cobblemonshinyrace.race;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.game.Show;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import io.github.yanney.cobblemonshinyrace.game.GameStats;
import io.github.yanney.cobblemonshinyrace.network.CelebratePayload;
import io.github.yanney.cobblemonshinyrace.network.HudPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * La course : les défis tirés au sort pour la partie et l'avancée de chaque joueur (paliers, progression, sacrifice, bonus).
 * Tout est gardé par identifiant de joueur : se déconnecter puis revenir ne fait rien perdre.
 */
public final class Race {
    /** L'avancée d'un joueur. */
    static final class Runner {
        /** Nombre de paliers validés (0 = 0 % de chance). */
        int tier;
        final Map<Challenge, Integer> progress = new EnumMap<>(Challenge.class);
        final Set<Challenge> done = EnumSet.noneOf(Challenge.class);
        /** Espèces et types déjà comptés pendant le palier en cours. */
        final Set<String> seen = new HashSet<>();
        /** Fabrications déjà faites au début du palier (les compteurs de Minecraft ne repartent pas à zéro). */
        final Map<Challenge, Integer> craftBase = new EnumMap<>(Challenge.class);
        double ridden;
        /** Shiny relâchés, pas encore échangés contre un défi. */
        int released;
        boolean sacrificeUsed;
        long boostUntil;
        /** Plus haut niveau de l'équipe au début du combat en cours. */
        int teamLevelAtBattle;

        private void nextTier() {
            tier++;
            progress.clear();
            done.clear();
            seen.clear();
            craftBase.clear();
            ridden = 0;
            sacrificeUsed = false;
        }
    }

    private static final Map<UUID, Runner> RUNNERS = new HashMap<>();
    /** Défis de la partie : une liste par palier. */
    private static final List<List<Challenge>> DRAWN = new ArrayList<>();
    private static MinecraftServer server;

    private Race() {}

    public static JsonObject save() {
        Gson gson = new Gson();
        JsonObject runners = gson.toJsonTree(RUNNERS).getAsJsonObject();
        // L'horloge du serveur repart de zéro au prochain lancement : on garde la durée restante du bonus.
        RUNNERS.forEach((id, r) -> runners.getAsJsonObject(id.toString())
                .addProperty("boostUntil", Math.max(0, r.boostUntil - server.getTickCount())));
        JsonObject o = new JsonObject();
        o.add("runners", runners);
        o.add("drawn", gson.toJsonTree(DRAWN));
        return o;
    }

    public static void load(MinecraftServer srv, JsonObject saved) {
        Gson gson = new Gson();
        server = srv;
        RUNNERS.clear();
        RUNNERS.putAll(gson.fromJson(saved.get("runners"), new TypeToken<HashMap<UUID, Runner>>() {}));
        for (Runner r : RUNNERS.values()) if (r.boostUntil > 0) r.boostUntil += server.getTickCount();
        DRAWN.clear();
        DRAWN.addAll(gson.fromJson(saved.get("drawn"), new TypeToken<List<List<Challenge>>>() {}));
    }

    /** Nouvelle partie : tire les défis et remet tout le monde à 0 %. */
    public static void reset(MinecraftServer srv, Random random) {
        server = srv;
        RUNNERS.clear();
        DRAWN.clear();
        DRAWN.addAll(draw(random, RaceConfig.get().race.challengesPerTier));
    }

    /** Tirage des défis : pour une même graine, toujours les mêmes. */
    public static List<List<Challenge>> draw(Random random, int perTier) {
        List<List<Challenge>> all = new ArrayList<>();
        for (int tier = 1; tier <= tiers(); tier++) {
            List<Challenge> pool = Challenge.ofTier(tier);
            Collections.shuffle(pool, random);
            all.add(List.copyOf(pool.subList(0, Math.min(perTier, pool.size()))));
        }
        return all;
    }

    public static int tiers() {
        return RaceConfig.get().race.tierChances.size();
    }

    static Runner runner(ServerPlayer p) {
        return RUNNERS.computeIfAbsent(p.getUUID(), id -> new Runner());
    }

    public static int tier(ServerPlayer p) {
        return runner(p).tier;
    }

    public static boolean finished(ServerPlayer p) {
        return runner(p).tier >= tiers();
    }

    /** Défis du palier en cours de ce joueur (liste vide une fois à 100 %). */
    public static List<Challenge> current(ServerPlayer p) {
        int tier = runner(p).tier;
        return tier < DRAWN.size() ? DRAWN.get(tier) : List.of();
    }

    public static boolean isDone(ServerPlayer p, Challenge c) {
        return runner(p).done.contains(c);
    }

    public static int progress(ServerPlayer p, Challenge c) {
        return isDone(p, c) ? RaceConfig.goal(c) : Math.min(RaceConfig.goal(c), runner(p).progress.getOrDefault(c, 0));
    }

    // ---------------------------------------------------------------- chance de shiny

    /** Chance de shiny de ce joueur sans le bonus du défi éclair (0 à 1). */
    public static double baseChance(ServerPlayer p) {
        int tier = runner(p).tier;
        return tier == 0 ? 0 : RaceConfig.get().race.tierChances.get(Math.min(tier, tiers()) - 1);
    }

    public static boolean boosted(ServerPlayer p) {
        return p.getServer().getTickCount() < runner(p).boostUntil;
    }

    /** Chance de shiny réelle, bonus compris (0 à 1). */
    public static double chance(ServerPlayer p) {
        double base = baseChance(p);
        if (!boosted(p)) return base;
        return Math.min(1, Math.max(base * 2, RaceConfig.get().race.flashMinChance));
    }

    static void boost(ServerPlayer p) {
        runner(p).boostUntil = p.getServer().getTickCount() + RaceConfig.get().race.flashBoostSeconds * 20L;
    }

    // ---------------------------------------------------------------- progression

    static boolean active(ServerPlayer p, Challenge c) {
        return GameManager.isRunning() && !p.isSpectator() && current(p).contains(c) && !isDone(p, c);
    }

    /** Ajoute à un défi qui se compte (captures, victoires…). Sans effet si ce défi n'est pas en cours. */
    public static void add(ServerPlayer p, Challenge c, int amount) {
        if (active(p, c)) set(p, c, runner(p).progress.getOrDefault(c, 0) + amount);
    }

    /** Fixe la valeur d'un défi qui se mesure (niveau, nombre de shiny possédés…). */
    public static void set(ServerPlayer p, Challenge c, int value) {
        if (!active(p, c)) return;
        runner(p).progress.put(c, value);
        if (value >= RaceConfig.goal(c)) complete(p, c);
    }

    /** Compte une chose différente (espèce, type) une seule fois par palier. */
    static void addDistinct(ServerPlayer p, Challenge c, String key) {
        if (active(p, c) && runner(p).seen.add(c.id + ":" + key)) add(p, c, 1);
    }

    public static Component label(Challenge c) {
        return Component.translatable("challenge.cobblemonshinyrace." + c.id, RaceConfig.goal(c));
    }

    private static void complete(ServerPlayer p, Challenge c) {
        Runner r = runner(p);
        if (!r.done.add(c)) return;
        List<Challenge> list = current(p);
        Show.notice(p, Component.translatable("notice.cobblemonshinyrace.challenge", r.done.size(), list.size()),
                Component.translatable("race.cobblemonshinyrace.challenge_done", p.getDisplayName(), label(c), r.done.size(),
                        list.size()).withStyle(ChatFormatting.GREEN));
        p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER, 0.8f, 1.2f);
        if (r.done.containsAll(list)) tierUp(p);
    }

    private static void tierUp(ServerPlayer p) {
        Runner r = runner(p);
        r.nextTier();
        Component percent = Component.literal(percent(baseChance(p))).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        CobblemonShinyRace.LOGGER.info("{} passe au palier {} ({})", p.getScoreboardName(), r.tier, percent.getString());
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            Component sub = other == p ? Component.translatable("race.cobblemonshinyrace.tier.you", r.tier, tiers())
                    : Component.translatable("race.cobblemonshinyrace.tier.rival", p.getDisplayName());
            Show.sign(other, percent, sub);
            other.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, other == p ? 1f : 0.8f);
            if (other.level() == p.level() && ServerPlayNetworking.canSend(other, CelebratePayload.TYPE)) {
                ServerPlayNetworking.send(other, new CelebratePayload(p.getX(), p.getY() + 6, p.getZ()));
            }
        }
        if (finished(p)) Finale.onFullChance(p);
        else newChallenges(p);
    }

    /** Place directement un joueur à un palier (commande de secours, et reprise après un plantage). */
    public static void setTier(ServerPlayer p, int tier) {
        Runner r = runner(p);
        r.tier = Math.max(0, Math.min(tiers(), tier)) - 1;
        if (r.tier >= 0) {
            tierUp(p);
        } else {
            r.nextTier();
            newChallenges(p);
        }
    }

    // ---------------------------------------------------------------- sacrifice

    /** Un shiny vient d'être relâché : assez de shiny relâchés donnent un défi au choix. */
    static void released(ServerPlayer p) {
        RaceConfig.RaceSettings cfg = RaceConfig.get().race;
        if (!cfg.sacrifice || finished(p)) return;
        Runner r = runner(p);
        r.released++;
        GameStats.sacrificed(p);
        if (r.released < cfg.sacrificeCost) {
            p.sendSystemMessage(Component.translatable("sacrifice.cobblemonshinyrace.count", r.released, cfg.sacrificeCost)
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        } else {
            offerSacrifice(p);
        }
    }

    /** Liste cliquable des défis restants. */
    public static void offerSacrifice(ServerPlayer p) {
        Runner r = runner(p);
        RaceConfig.RaceSettings cfg = RaceConfig.get().race;
        if (!GameManager.isRunning() || !cfg.sacrifice || finished(p)) return;
        if (r.released < cfg.sacrificeCost) {
            p.sendSystemMessage(Component.translatable("sacrifice.cobblemonshinyrace.count", r.released, cfg.sacrificeCost)
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
        if (r.sacrificeUsed) {
            p.sendSystemMessage(Component.translatable("sacrifice.cobblemonshinyrace.used").withStyle(ChatFormatting.RED));
            return;
        }
        p.sendSystemMessage(Component.translatable("sacrifice.cobblemonshinyrace.choose").withStyle(ChatFormatting.LIGHT_PURPLE));
        List<Challenge> list = current(p);
        for (int i = 0; i < list.size(); i++) {
            if (r.done.contains(list.get(i))) continue;
            String command = "/shiny sacrifice " + (i + 1);
            p.sendSystemMessage(Component.literal(" ▶ ").append(label(list.get(i))).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                    .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))));
        }
    }

    /** Échange les shiny relâchés contre le défi choisi (numéro à partir de 1). Renvoie false si c'est refusé. */
    public static boolean sacrifice(ServerPlayer p, int number) {
        Runner r = runner(p);
        RaceConfig.RaceSettings cfg = RaceConfig.get().race;
        List<Challenge> list = current(p);
        boolean valid = GameManager.isRunning() && cfg.sacrifice && !r.sacrificeUsed && r.released >= cfg.sacrificeCost
                && number >= 1 && number <= list.size() && !r.done.contains(list.get(number - 1));
        if (!valid) {
            offerSacrifice(p);
            return false;
        }
        r.released -= cfg.sacrificeCost;
        r.sacrificeUsed = true;
        Show.notice(p, Component.translatable("notice.cobblemonshinyrace.sacrifice"),
                Component.translatable("sacrifice.cobblemonshinyrace.done", p.getDisplayName(), cfg.sacrificeCost)
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        complete(p, list.get(number - 1));
        return true;
    }

    // ---------------------------------------------------------------- affichage

    /** Nouveaux défis : le mod les montre déjà sur sa feuille, le chat ne sert qu'à un client sans le mod. */
    public static void newChallenges(ServerPlayer p) {
        if (!ServerPlayNetworking.canSend(p, HudPayload.TYPE)) showChallenges(p);
    }

    /** Rappelle les défis en cours dans le chat (/shiny defis). */
    public static void showChallenges(ServerPlayer p) {
        if (finished(p)) {
            p.sendSystemMessage(Component.translatable("race.cobblemonshinyrace.finished").withStyle(ChatFormatting.GOLD));
            return;
        }
        double next = RaceConfig.get().race.tierChances.get(runner(p).tier);
        p.sendSystemMessage(Component.translatable("race.cobblemonshinyrace.list", tier(p) + 1, percent(next))
                .withStyle(ChatFormatting.GOLD));
        for (Challenge c : current(p)) {
            boolean done = isDone(p, c);
            MutableComponent line = Component.literal(done ? " ✔ " : " ○ ").append(label(c));
            if (!done) line.append(" (" + progress(p, c) + "/" + RaceConfig.goal(c) + ")");
            p.sendSystemMessage(line.withStyle(done ? ChatFormatting.GREEN : ChatFormatting.WHITE));
        }
    }

    public static String percent(double chance) {
        double v = chance * 100;
        return (v == Math.rint(v) ? String.valueOf((int) v) : String.format(java.util.Locale.FRANCE, "%.1f", v)) + " %";
    }
}
