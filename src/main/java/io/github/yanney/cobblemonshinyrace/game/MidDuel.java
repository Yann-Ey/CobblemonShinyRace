package io.github.yanney.cobblemonshinyrace.game;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.battles.BattleBuilder;
import com.cobblemon.mod.common.battles.BattleFormat;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.battles.BattleStartResult;
import com.cobblemon.mod.common.battles.SuccessfulBattleStart;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.network.NoticePayload;
import io.github.yanney.cobblemonshinyrace.network.ScenePayload;
import io.github.yanney.cobblemonshinyrace.race.ShinyTeam;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Mini-duel à mi-partie : les joueurs s'affrontent au niveau fixé par la config, le gagnant prend un shiny au perdant.
 * C'est la seule façon de perdre un shiny déjà capturé.
 */
public final class MidDuel {
    /** Pause entre l'annonce et le début des combats. */
    private static final int ANNOUNCE_TICKS = 100;

    private static final Set<UUID> BATTLES = new HashSet<>();
    /** Paires tirées au sort, pendant leur écran de duel. */
    private static final List<UUID[]> PAIRS = new ArrayList<>();
    /** Attente maximale si un joueur est déjà en combat au moment du duel. */
    private static final int MAX_WAIT_SECONDS = 60;
    private static int startIn = -1;
    private static int waited;
    private static MinecraftServer server;

    private MidDuel() {}

    public static void register() {
        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.NORMAL, (Consumer<BattleVictoryEvent>) MidDuel::onVictory);
    }

    /** Un duel est annoncé ou en cours : le chrono de la partie est en pause. */
    public static boolean active() {
        return startIn >= 0 || !BATTLES.isEmpty();
    }

    public static void reset() {
        BATTLES.clear();
        PAIRS.clear();
        waited = 0;
        startIn = -1;
    }

    /** Annonce le duel ; les combats commencent quelques secondes plus tard. */
    public static void announce(MinecraftServer srv) {
        server = srv;
        reset();
        startIn = ANNOUNCE_TICKS;
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            Show.sign(p, Component.translatable("duel.cobblemonshinyrace.title").withStyle(ChatFormatting.GOLD),
                    Component.translatable("duel.cobblemonshinyrace.subtitle", RaceConfig.get().twists.duelLevel));
            p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.MASTER, 1f, 1f);
        }
    }

    public static void tick(MinecraftServer srv) {
        server = srv;
        if (!BATTLES.isEmpty() && srv.getTickCount() % 20 == 0) {
            // Combat fini sans vainqueur (fuite, déconnexion) : on l'oublie, la partie reprend.
            BATTLES.removeIf(id -> BattleRegistry.INSTANCE.getBattle(id) == null);
            if (BATTLES.isEmpty()) resume(srv);
        }
        if (startIn < 0) return;
        if (startIn-- > 0) return;
        // Un joueur est encore en combat contre un sauvage : on lui laisse le temps de finir.
        if (waited++ < MAX_WAIT_SECONDS && srv.getPlayerList().getPlayers().stream()
                .anyMatch(p -> BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(p) != null)) {
            startIn = 20;
            return;
        }
        GameManager.reviveAll(srv);
        if (PAIRS.isEmpty()) {
            pair(srv);
            // Le combat attend la fin de l'écran de duel.
            if (!PAIRS.isEmpty()) {
                startIn = ScenePayload.VERSUS_TICKS;
                return;
            }
        }
        startIn = -1;
        startBattles(srv);
        if (BATTLES.isEmpty()) resume(srv);
    }

    private static BattleFormat format(BattleFormat base) {
        return base.copy(base.getMod(), base.getBattleType(), base.getRuleSet(), base.getGen(),
                RaceConfig.get().twists.duelLevel);
    }

    /** Tire les paires au sort et montre l'écran de duel ; un spectateur voit la première paire. */
    private static void pair(MinecraftServer srv) {
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) if (canFight(p)) players.add(p);
        Collections.shuffle(players, GameManager.random());
        for (int i = 0; i + 1 < players.size(); i += 2) {
            ServerPlayer a = players.get(i), b = players.get(i + 1);
            PAIRS.add(new UUID[]{a.getUUID(), b.getUUID()});
            List<ServerPlayer> viewers = new ArrayList<>(List.of(a, b));
            if (i == 0) {
                for (ServerPlayer p : srv.getPlayerList().getPlayers()) if (p.isSpectator()) viewers.add(p);
            }
            Show.versus(viewers, a, b);
        }
    }

    private static void startBattles(MinecraftServer srv) {
        for (UUID[] pair : PAIRS) {
            ServerPlayer a = srv.getPlayerList().getPlayer(pair[0]), b = srv.getPlayerList().getPlayer(pair[1]);
            if (a == null || b == null) continue; // parti pendant l'écran de duel
            record(BattleBuilder.INSTANCE.pvp1v1(a, b, null, null, format(BattleFormat.Companion.getGEN_9_SINGLES()), false, true), srv);
        }
        PAIRS.clear();
    }

    private static void record(BattleStartResult result, MinecraftServer srv) {
        if (result instanceof SuccessfulBattleStart ok) {
            BATTLES.add(ok.getBattle().getBattleId());
        } else {
            srv.getPlayerList().broadcastSystemMessage(Component.translatable("duel.cobblemonshinyrace.error")
                    .withStyle(ChatFormatting.RED), false);
        }
    }

    /** Un spectateur (caméraman) ou un joueur sans Pokémon ne combat pas. */
    static boolean canFight(ServerPlayer p) {
        if (p.isSpectator()) return false;
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(p);
        for (int i = 0; i < 6; i++) if (party.get(i) != null) return true;
        return false;
    }

    private static void resume(MinecraftServer srv) {
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            Show.notice(p, NoticePayload.BALL, null, Component.translatable("notice.cobblemonshinyrace.resume"),
                    Component.translatable("duel.cobblemonshinyrace.resume").withStyle(ChatFormatting.YELLOW));
        }
    }

    private static void onVictory(BattleVictoryEvent event) {
        UUID id = event.getBattle().getBattleId();
        if (!BATTLES.remove(id) || server == null) return;
        List<ServerPlayer> winners = new ArrayList<>();
        List<ServerPlayer> losers = new ArrayList<>();
        for (BattleActor a : event.getWinners()) collect(a, winners);
        for (BattleActor a : event.getLosers()) collect(a, losers);
        Random random = GameManager.random();
        for (int i = 0; i < losers.size() && !winners.isEmpty(); i++) {
            ServerPlayer loser = losers.get(i);
            ServerPlayer winner = winners.get(i % winners.size());
            try {
                takeShiny(winner, loser, random);
            } catch (Exception e) {
                CobblemonShinyRace.LOGGER.error("Mini-duel {} ← {}", winner.getName().getString(), loser.getName().getString(), e);
            }
        }
        for (ServerPlayer w : winners) GameStats.duelWon(w);
        if (BATTLES.isEmpty()) resume(server);
    }

    private static void collect(BattleActor actor, List<ServerPlayer> out) {
        for (UUID u : actor.getPlayerUUIDs()) {
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p != null) out.add(p);
        }
    }

    /**
     * Le gagnant prend un shiny tiré au sort dans l'équipe du perdant (ou dans son PC s'il n'en a pas sur lui).
     * Le perdant garde toujours au moins un Pokémon, sinon il ne pourrait plus jouer.
     */
    public static void takeShiny(ServerPlayer winner, ServerPlayer loser, Random random) {
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(loser);
        List<Pokemon> inParty = ShinyTeam.party(loser);
        boolean onlyOne = inParty.size() < 2;
        inParty.removeIf(pk -> !pk.getShiny());
        List<Pokemon> choices = onlyOne || inParty.isEmpty() ? new ArrayList<>(ShinyTeam.owned(loser)) : inParty;
        if (onlyOne) choices.removeAll(inParty);
        if (choices.isEmpty()) {
            Show.notice(loser, Component.translatable("notice.cobblemonshinyrace.nothing"),
                    Component.translatable("duel.cobblemonshinyrace.nothing", loser.getDisplayName()).withStyle(ChatFormatting.GRAY));
            return;
        }
        Pokemon taken = choices.get(random.nextInt(choices.size()));
        if (!party.remove(taken)) Cobblemon.INSTANCE.getStorage().getPC(loser).remove(taken);
        Cobblemon.INSTANCE.getStorage().getParty(winner).add(taken); // équipe pleine : Cobblemon l'envoie au PC
        Show.notice(winner, Component.translatable("notice.cobblemonshinyrace.taken", taken.getSpecies().getTranslatedName()),
                Component.translatable("duel.cobblemonshinyrace.taken", winner.getDisplayName(),
                taken.getDisplayName(false), loser.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE));
        winner.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
        loser.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.MASTER, 0.6f, 1.4f);
    }
}
