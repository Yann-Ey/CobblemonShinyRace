package io.github.yanney.cobblemonshinyrace.gametest;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import io.github.yanney.cobblemonshinyrace.game.MidDuel;
import io.github.yanney.cobblemonshinyrace.race.ChallengeEvents;
import io.github.yanney.cobblemonshinyrace.race.Finale;
import io.github.yanney.cobblemonshinyrace.race.ShinyTeam;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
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
}
