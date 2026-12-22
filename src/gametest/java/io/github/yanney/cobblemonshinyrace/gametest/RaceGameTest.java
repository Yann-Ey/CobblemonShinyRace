package io.github.yanney.cobblemonshinyrace.gametest;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.storage.ReleasePokemonEvent;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.BattleBuilder;
import com.cobblemon.mod.common.battles.BattleFormat;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.game.ArenaStructure;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import io.github.yanney.cobblemonshinyrace.game.GameStats;
import io.github.yanney.cobblemonshinyrace.game.MidDuel;
import io.github.yanney.cobblemonshinyrace.race.Challenge;
import io.github.yanney.cobblemonshinyrace.race.ChallengeEvents;
import io.github.yanney.cobblemonshinyrace.race.Finale;
import io.github.yanney.cobblemonshinyrace.race.Race;
import io.github.yanney.cobblemonshinyrace.race.ShinySpotter;
import io.github.yanney.cobblemonshinyrace.race.ShinyTeam;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.List;
import java.util.Random;

import static io.github.yanney.cobblemonshinyrace.gametest.FakePlayers.join;
import static io.github.yanney.cobblemonshinyrace.gametest.FakePlayers.leave;
import static io.github.yanney.cobblemonshinyrace.gametest.FakePlayers.pokemon;

/** Les règles de la course, une par une, sur un vrai serveur. L'état est global : chaque test a son propre « batch ». */
public class RaceGameTest implements FabricGameTest {
    private static final int ROLLS = 2000;

    private static void start(GameTestHelper helper) {
        RaceConfig.get().game.offerStarter = false;
        GameManager.start(helper.getLevel().getServer(), 120);
    }

    /** Lance une partie dont le tirage contient ce défi. */
    private static void startWith(GameTestHelper helper, Challenge wanted) {
        long seed = 0;
        while (!Race.draw(new Random(seed), 3).get(wanted.tier - 1).contains(wanted)) seed++;
        GameManager.forceSeed(seed);
        start(helper);
        GameManager.forceSeed(null);
    }

    private static void end(GameTestHelper helper, ServerPlayer... players) {
        GameManager.stop(helper.getLevel().getServer(), false);
        RaceConfig.get().game.offerStarter = true;
        leave(players);
    }

    private static Item item(String name) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cobblemon", name));
    }

    /** Nombre de shiny tirés par Cobblemon pour ce joueur, comme lors d'une apparition sauvage. */
    private static int shinies(ServerPlayer p) {
        PokemonProperties properties = PokemonProperties.Companion.parse("pidgey level=5");
        int n = 0;
        for (int i = 0; i < ROLLS; i++) if (properties.create(p).getShiny()) n++;
        return n;
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "chance")
    public void eachPlayerKeepsTheirOwnShinyChance(GameTestHelper helper) {
        ServerPlayer a = join(helper, "Zero", 0), b = join(helper, "Cent", 1), c = join(helper, "Trente", 2);
        start(helper);
        Race.setTier(b, 5);
        Race.setTier(c, 4);
        int zero = shinies(a), full = shinies(b), thirty = shinies(c);
        helper.assertTrue(zero == 0, "à 0 %, il y a eu " + zero + " shiny");
        helper.assertTrue(full == ROLLS, "à 100 %, seulement " + full + " shiny sur " + ROLLS);
        // 30 % de 2000 = 600, écart-type 20 : une marge de 125 ne rate jamais par malchance.
        helper.assertTrue(Math.abs(thirty - 600) < 125, "à 30 %, " + thirty + " shiny sur " + ROLLS);
        end(helper, a, b, c);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "paliers")
    public void threeChallengesGiveTheNextTier(GameTestHelper helper) {
        ServerPlayer a = join(helper, "Monte", 0), b = join(helper, "Reste", 1);
        start(helper);
        List<Challenge> first = Race.current(a);
        helper.assertTrue(first.size() == 3 && first.equals(Race.current(b)), "trois défis, les mêmes pour les deux joueurs");
        for (Challenge c : first) Race.add(a, c, RaceConfig.goal(c));
        helper.assertTrue(Race.tier(a) == 1 && Race.baseChance(a) == 0.01, "palier 1 attendu, chance " + Race.baseChance(a));
        helper.assertTrue(Race.tier(b) == 0 && Race.baseChance(b) == 0, "le rival ne doit pas avancer");
        Challenge later = Challenge.ofTier(5).get(0);
        Race.add(a, later, 100);
        helper.assertFalse(Race.isDone(a, later), "un défi du palier 5 a été validé trop tôt");
        end(helper, a, b);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "fabrication", timeoutTicks = 100)
    public void craftedBallsOnlyCountFromTheStartOfTheTier(GameTestHelper helper) {
        ServerPlayer p = join(helper, "Artisan", 0);
        p.awardStat(Stats.ITEM_CRAFTED.get(item("poke_ball")), 50); // fabriquées avant la partie
        startWith(helper, Challenge.CRAFT_BALLS);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(Race.progress(p, Challenge.CRAFT_BALLS) == 0, "les Balls d'avant la partie comptent");
            p.awardStat(Stats.ITEM_CRAFTED.get(item("poke_ball")), 7);
        });
        helper.runAfterDelay(60, () -> {
            int made = Race.progress(p, Challenge.CRAFT_BALLS);
            end(helper, p);
            helper.assertTrue(made == 7, "progression : " + made);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "vol")
    public void aShinyBelongsToTheOneWhoCatchesIt(GameTestHelper helper) {
        ServerPlayer finder = join(helper, "Trouveur", 0), thief = join(helper, "Voleur", 1);
        start(helper);
        PokemonEntity wild = wildShiny(helper, finder);
        helper.assertTrue(GameStats.of(finder).seen == 1, "le shiny doit être compté comme vu");
        helper.assertTrue(ShinySpotter.nearest(thief) == wild, "la flèche du rival doit le montrer");
        ChallengeEvents.onCaptured(thief, wild.getPokemon());
        helper.assertTrue(GameStats.of(thief).stolen == 1 && GameStats.of(thief).captured == 1, "vol non compté");
        PokemonEntity mine = wildShiny(helper, finder);
        ChallengeEvents.onCaptured(finder, mine.getPokemon());
        helper.assertTrue(GameStats.of(finder).stolen == 0 && GameStats.of(finder).captured == 1, "une capture normale n'est pas un vol");
        wild.discard();
        mine.discard();
        end(helper, finder, thief);
        helper.succeed();
    }

    private static PokemonEntity wildShiny(GameTestHelper helper, ServerPlayer finder) {
        PokemonEntity e = PokemonProperties.Companion.parse("pidgey level=5 shiny=yes").createEntity(helper.getLevel());
        e.setPos(finder.position().add(2, 0, 2));
        helper.getLevel().addFreshEntity(e);
        ShinySpotter.onSpawn(e, finder);
        return e;
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "sacrifice")
    public void releasedShiniesValidateOneChallengePerTier(GameTestHelper helper) {
        ServerPlayer p = join(helper, "Sacrifie", 0);
        start(helper);
        var party = Cobblemon.INSTANCE.getStorage().getParty(p);
        for (int i = 0; i < 6; i++) {
            if (i == 2) helper.assertFalse(Race.sacrifice(p, 1), "deux shiny ne suffisent pas");
            CobblemonEvents.POKEMON_RELEASED_EVENT_POST.emit(
                    new ReleasePokemonEvent.Post(p, pokemon("pidgey level=5 shiny=yes"), party));
        }
        Challenge chosen = Race.current(p).get(1);
        helper.assertTrue(Race.sacrifice(p, 2) && Race.isDone(p, chosen), "le défi choisi doit être validé");
        helper.assertFalse(Race.sacrifice(p, 1), "un seul sacrifice par palier");
        helper.assertTrue(GameStats.of(p).sacrificed == 6, "sacrifices mal comptés");
        end(helper, p);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "equipe")
    public void onlyShiniesFightInTheArena(GameTestHelper helper) {
        ServerPlayer p = join(helper, "Equipe", 0), none = join(helper, "SansShiny", 1);
        var storage = Cobblemon.INSTANCE.getStorage();
        storage.getParty(p).add(pokemon("bulbasaur level=30 shiny=no"));
        storage.getParty(p).add(pokemon("pikachu level=12 shiny=yes"));
        storage.getPC(p).add(pokemon("eevee level=20 shiny=yes"));
        ShinyTeam.build(p);
        List<Pokemon> team = ShinyTeam.party(p);
        helper.assertTrue(team.size() == 2 && team.stream().allMatch(Pokemon::getShiny), "2 shiny attendus, équipe de " + team.size());
        int stored = 0;
        for (Pokemon pk : storage.getPC(p)) if (pk != null) stored++;
        helper.assertTrue(stored == 1, "le Pokémon normal doit être au PC, pas perdu");
        storage.getParty(none).add(pokemon("squirtle level=10 shiny=no"));
        storage.getParty(none).add(pokemon("pidgey level=10 shiny=no"));
        ShinyTeam.build(none);
        helper.assertTrue(ShinyTeam.party(none).size() == 1, "sans shiny, on garde seulement le premier Pokémon");
        leave(p, none);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "duel")
    public void duelWinnerTakesOneShiny(GameTestHelper helper) {
        ServerPlayer w = join(helper, "Gagnant", 0), l = join(helper, "Perdant", 1);
        var party = Cobblemon.INSTANCE.getStorage().getParty(l);
        party.add(pokemon("squirtle level=10 shiny=no"));
        MidDuel.takeShiny(w, l, new Random(1));
        helper.assertTrue(ShinyTeam.party(l).size() == 1, "sans shiny, le perdant ne perd rien");
        party.add(pokemon("pikachu level=10 shiny=yes"));
        MidDuel.takeShiny(w, l, new Random(1));
        helper.assertTrue(ShinyTeam.owned(l).isEmpty() && ShinyTeam.owned(w).size() == 1, "le shiny doit changer de camp");
        party.remove(ShinyTeam.party(l).get(0));
        party.add(pokemon("pikachu level=10 shiny=yes"));
        MidDuel.takeShiny(w, l, new Random(1));
        helper.assertTrue(ShinyTeam.party(l).size() == 1, "le dernier Pokémon ne se prend pas");
        leave(w, l);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "legendaire", timeoutTicks = 400)
    public void firstFullChanceSummonsAShinyLegendary(GameTestHelper helper) {
        ServerPlayer a = join(helper, "Premier", 0), b = join(helper, "Second", 1);
        start(helper);
        Race.setTier(a, 5);
        Race.setTier(b, 5);
        Item ball = item("master_ball");
        helper.assertTrue(a.getInventory().countItem(ball) == 1 && b.getInventory().countItem(ball) == 0,
                "seul le premier reçoit la Master Ball");
        Finale.countdown(helper.getLevel().getServer(), 1);
        helper.runAfterDelay(40, () -> {
            PokemonEntity legendary = Finale.target();
            helper.assertTrue(legendary != null && legendary.getPokemon().getShiny(), "aucun légendaire shiny");
            helper.assertTrue(legendary.position().distanceTo(a.position()) < 120, "légendaire trop loin des joueurs");
            ChallengeEvents.onCaptured(b, legendary.getPokemon());
            helper.assertTrue(GameManager.secondsLeft() <= 600, "la partie doit passer aux 10 dernières minutes");
            end(helper, a, b);
            helper.assertTrue(legendary.isRemoved(), "un légendaire sans dresseur doit partir avec la partie");
            helper.succeed();
        });
    }

    /** Un vrai combat contre un sauvage plus fort, gagné par un shiny. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "combat", timeoutTicks = 20000)
    public void winningAWildBattleWithAShinyCounts(GameTestHelper helper) {
        FakePlayers.floor(helper);
        ServerPlayer p = join(helper, "Combat", 0);
        Cobblemon.INSTANCE.getStorage().getParty(p).add(pokemon("mewtwo level=55 shiny=yes moves=psychic"));
        startWith(helper, Challenge.WIN_WITH_SHINY);
        Race.setTier(p, 3);
        PokemonEntity wild = PokemonProperties.Companion.parse("magikarp level=20 shiny=no moves=splash").createEntity(helper.getLevel());
        wild.setPos(p.position().add(2, 0, 2));
        helper.getLevel().addFreshEntity(wild);
        helper.runAfterDelay(20, () -> BattleBuilder.INSTANCE.pve(p, wild, null, BattleFormat.Companion.getGEN_9_SINGLES(),
                false, false, -1f, Cobblemon.INSTANCE.getStorage().getParty(p)));
        helper.onEachTick(() -> FakePlayers.play(p));
        helper.succeedWhen(() -> {
            helper.assertTrue(Race.isDone(p, Challenge.WIN_WITH_SHINY), "victoire avec un shiny non comptée");
            end(helper, p);
        });
    }

    /** Le stade enregistré est recollé à l'identique, y compris le contenu des coffres. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "stade")
    public void savedStadiumIsPastedBack(GameTestHelper helper) throws Exception {
        RaceConfig.GameSettings cfg = RaceConfig.get().game;
        String name = cfg.arenaStructure;
        cfg.arenaStructure = "test-stade";
        ServerLevel level = helper.getLevel();
        helper.setBlock(0, 1, 0, Blocks.STONE);
        helper.setBlock(2, 1, 1, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        helper.setBlock(1, 2, 2, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(new BlockPos(1, 2, 2));
        chest.setItem(3, new ItemStack(item("poke_ball"), 5));
        BlockPos from = helper.absolutePos(new BlockPos(0, 1, 0));
        ArenaStructure.save(level, from, helper.absolutePos(new BlockPos(2, 3, 2)), Vec3.atBottomCenterOf(from.offset(1, 0, 1)));
        helper.assertTrue(ArenaStructure.prepare(level.getServer()), "le stade n'a pas été collé");
        BlockPos origin = BlockPos.containing(ArenaStructure.preparedSpawn()).offset(-1, 0, -1);
        ServerLevel at = ArenaStructure.preparedLevel();
        helper.assertTrue(at.getBlockState(origin).is(Blocks.STONE), "pierre absente en " + origin);
        helper.assertTrue(at.getBlockState(origin.offset(2, 0, 1)).getValue(StairBlock.FACING) == Direction.EAST, "escalier mal tourné");
        helper.assertTrue(at.getBlockEntity(origin.offset(1, 1, 2)) instanceof ChestBlockEntity c && c.getItem(3).getCount() == 5,
                "contenu du coffre perdu");
        ArenaStructure.reset();
        Files.delete(ArenaStructure.file());
        cfg.arenaStructure = name;
        helper.succeed();
    }
}
