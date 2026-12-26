package io.github.yanney.cobblemonshinyrace.gametest;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import io.github.yanney.cobblemonshinyrace.game.GameStats;
import io.github.yanney.cobblemonshinyrace.game.MidDuel;
import io.github.yanney.cobblemonshinyrace.race.Challenge;
import io.github.yanney.cobblemonshinyrace.race.ChallengeEvents;
import io.github.yanney.cobblemonshinyrace.race.Finale;
import io.github.yanney.cobblemonshinyrace.race.Race;
import io.github.yanney.cobblemonshinyrace.race.ShinyTeam;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Une partie entière de deux minutes avec deux joueurs simulés et un caméraman : mini-duel (un shiny change de camp),
 * légendaire shiny capturé, téléportation, équipe « shiny uniquement », et combat final joué jusqu'au bout.
 */
public class FullGameTest implements FabricGameTest {
    private static final List<BattleVictoryEvent> VICTORIES = new ArrayList<>();

    /** Le monde se ferme en pleine partie : au retour, tout est retrouvé, et le chrono attend les absents. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "reprise", timeoutTicks = 600)
    public void gameSurvivesRestart(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer a = FakePlayers.join(helper, "Hote", 0), b = FakePlayers.join(helper, "Ami", 1);
        GameManager.start(server, 60);
        helper.runAfterDelay(60, () -> {
            Challenge first = Race.current(a).get(0);
            Race.set(a, first, RaceConfig.goal(first));
            Race.setTier(b, 2);
            List<Challenge> drawn = Race.current(b);
            GameStats.captured(a);
            helper.assertTrue(Race.isDone(a, first), "défi réussi");
            long left = GameManager.secondsLeft();
            GameManager.shutdown(server);
            helper.assertFalse(GameManager.isRunning(), "rien ne tourne une fois le monde fermé");
            server.getPlayerList().remove(b);
            GameManager.restore(server);
            helper.assertTrue(GameManager.isRunning() && GameManager.secondsLeft() == left, "chrono retrouvé : " + GameManager.secondsLeft());
            helper.assertTrue(Race.isDone(a, first) && Race.tier(b) == 2 && Race.current(b).equals(drawn), "défis et paliers retrouvés");
            helper.assertTrue(GameStats.of(a).captured == 1, "compteurs retrouvés");
            helper.runAfterDelay(60, () -> {
                helper.assertTrue(GameManager.secondsLeft() == left, "le chrono doit attendre le joueur absent");
                helper.assertTrue(GameManager.resume(server), "reprise sans attendre");
                helper.assertFalse(GameManager.resume(server), "déjà repartie");
                helper.runAfterDelay(60, () -> {
                    helper.assertTrue(GameManager.secondsLeft() < left, "le chrono doit repartir");
                    GameManager.stop(server, false);
                    GameManager.restore(server);
                    helper.assertFalse(GameManager.isRunning(), "une partie arrêtée ne revient pas");
                    server.getPlayerList().remove(a);
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "partie", timeoutTicks = 300000)
    public void fullGame(GameTestHelper helper) {
        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.LOWEST, (Consumer<BattleVictoryEvent>) VICTORIES::add);
        VICTORIES.clear();
        RaceConfig.GameSettings cfg = RaceConfig.get().game;
        FakePlayers.floor(helper);
        Vec3 arena = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 4)));
        cfg.arenaSet = true;
        cfg.arenaX = arena.x;
        cfg.arenaY = arena.y;
        cfg.arenaZ = arena.z;
        cfg.minMinutes = 1;
        cfg.offerStarter = false;
        RaceConfig.get().twists.duelAtPercent = 10;
        RaceConfig.get().twists.prepMinutes = 1;

        List<ServerPlayer> players = List.of(FakePlayers.join(helper, "Joueur1", 0), FakePlayers.join(helper, "Joueur2", 1));
        for (ServerPlayer p : players) {
            for (String each : new String[]{"machop level=20 shiny=yes", "pikachu level=20 shiny=yes", "squirtle level=20 shiny=no"}) {
                Cobblemon.INSTANCE.getStorage().getParty(p).add(FakePlayers.pokemon(each));
            }
        }
        // Un caméraman en mode spectateur ne doit pas être mis dans un combat.
        ServerPlayer camera = FakePlayers.join(helper, "Camera", 2);
        camera.setGameMode(GameType.SPECTATOR);
        GameManager.start(helper.getLevel().getServer(), 2);
        boolean[] seen = {false, false};
        helper.onEachTick(() -> {
            players.forEach(FakePlayers::play);
            if (seen[0] && !MidDuel.active()) for (ServerPlayer p : players) fallInBattle(helper, p);
            if (VICTORIES.size() == 1 && !MidDuel.active() && !seen[0]) {
                seen[0] = true;
                int a = ShinyTeam.owned(players.get(0)).size(), b = ShinyTeam.owned(players.get(1)).size();
                helper.assertTrue(a + b == 4 && Math.abs(a - b) == 2, "un shiny doit changer de camp : " + a + " et " + b);
            }
            if (Finale.target() != null && !seen[1]) {
                seen[1] = true;
                Pokemon caught = Finale.target().getPokemon();
                Finale.target().discard();
                Cobblemon.INSTANCE.getStorage().getParty(players.get(0)).add(caught);
                ChallengeEvents.onCaptured(players.get(0), caught);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(VICTORIES.size() == 2, "combats gagnés : " + VICTORIES.size() + " sur 2");
            helper.assertTrue(seen[0] && seen[1], "mini-duel ou légendaire manquant");
            helper.assertFalse(GameManager.isRunning(), "la partie doit être finie");
            for (ServerPlayer p : players) {
                helper.assertTrue(p.position().distanceTo(arena) < 8, p.getScoreboardName() + " n'est pas au stade");
                for (Pokemon pk : ShinyTeam.party(p)) {
                    helper.assertTrue(pk.getShiny(), "un Pokémon non shiny au stade");
                    helper.assertTrue(pk.getLevel() == cfg.arenaLevel, "niveau au stade : " + pk.getLevel());
                    // Un combat de la finale ne rapporte rien : un seul point d'expérience suffit à échouer, pas seulement un niveau.
                    helper.assertTrue(pk.getExperience() == pk.getExperienceGroup().getExperience(cfg.arenaLevel),
                            "expérience gagnée au stade : " + pk.getSpecies().getName());
                }
            }
            FakePlayers.leave(players.get(0), players.get(1), camera);
            cfg.arenaSet = false;
            cfg.minMinutes = 60;
            cfg.offerStarter = true;
            RaceConfig.get().twists.duelAtPercent = 50;
            RaceConfig.get().twists.prepMinutes = 10;
        });
    }

    /** Une chute mortelle en plein combat du stade ne doit pas tuer : le combat serait coupé. */
    private static void fallInBattle(GameTestHelper helper, ServerPlayer p) {
        if (BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(p) == null) return;
        p.setInvulnerable(false);
        p.hurt(p.damageSources().fall(), 1000);
        p.setInvulnerable(true);
        helper.assertTrue(p.isAlive(), "personne ne doit mourir au stade");
    }
}
