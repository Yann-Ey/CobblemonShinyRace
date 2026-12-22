package io.github.yanney.cobblemonshinyrace.race;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.actor.ActorType;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleStartedEvent;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.api.events.entity.SpawnEvent;
import com.cobblemon.mod.common.api.events.fishing.BobberSpawnPokemonEvent;
import com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent;
import com.cobblemon.mod.common.api.events.pokemon.evolution.EvolutionCompleteEvent;
import com.cobblemon.mod.common.api.events.storage.ReleasePokemonEvent;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.evolution.variants.ItemInteractionEvolution;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** Fait avancer les défis : écoute les événements de Cobblemon, et regarde une fois par seconde ce qui se mesure. */
public final class ChallengeEvents {
    private static final TagKey<Item> TIER_1_BALLS = ballTag("tier_1_poke_balls");
    private static final TagKey<Item> TIER_2_BALLS = ballTag("tier_2_poke_balls");
    /** Au-delà, un déplacement sur une monture est une téléportation, pas une balade. */
    private static final double MAX_RIDE_STEP = 10;

    private static final Map<UUID, Vec3> LAST_RIDE = new HashMap<>();

    private ChallengeEvents() {}

    private static TagKey<Item> ballTag(String name) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("cobblemon", name));
    }

    public static void register() {
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL, (Consumer<PokemonCapturedEvent>) e -> {
            if (GameManager.isRunning()) onCaptured(e.getPlayer(), e.getPokemon());
        });
        CobblemonEvents.EVOLUTION_COMPLETE.subscribe(Priority.NORMAL, (Consumer<EvolutionCompleteEvent>) e -> {
            ServerPlayer p = e.getPokemon().getOwnerPlayer();
            if (p == null || !GameManager.isRunning()) return;
            Race.add(p, Challenge.EVOLVE, 1);
            if (e.getEvolution() instanceof ItemInteractionEvolution) Race.add(p, Challenge.STONE_EVOLUTION, 1);
        });
        CobblemonEvents.BOBBER_SPAWN_POKEMON_POST.subscribe(Priority.NORMAL, (Consumer<BobberSpawnPokemonEvent.Post>) e -> {
            if (GameManager.isRunning() && e.getBobber().getPlayerOwner() instanceof ServerPlayer p) onFished(p, e.getPokemon());
        });
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(Priority.LOWEST, (Consumer<SpawnEvent<PokemonEntity>>) e -> {
            if (GameManager.isRunning() && !e.isCanceled() && e.getCause().getEntity() instanceof ServerPlayer p) {
                ShinySpotter.onSpawn(e.getEntity(), p);
            }
        });
        CobblemonEvents.BATTLE_STARTED_POST.subscribe(Priority.NORMAL, (Consumer<BattleStartedEvent.Post>) e -> {
            if (!GameManager.isRunning()) return;
            for (ServerPlayer p : e.getBattle().getPlayers()) Race.runner(p).teamLevelAtBattle = maxLevel(p);
        });
        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.NORMAL, (Consumer<BattleVictoryEvent>) ChallengeEvents::onVictory);
        CobblemonEvents.POKEMON_RELEASED_EVENT_POST.subscribe(Priority.NORMAL, (Consumer<ReleasePokemonEvent.Post>) e -> {
            if (GameManager.isRunning() && e.getPokemon().getShiny()) Race.released(e.getPlayer());
        });
    }

    /** Une capture : défis, défi éclair, vol éventuel, légendaire. */
    public static void onCaptured(ServerPlayer p, Pokemon pokemon) {
        Finale.onCaptured(pokemon, p);
        ShinySpotter.onCaptured(pokemon, p);
        FlashChallenge.onCapture(p, pokemon);
        Race.addDistinct(p, Challenge.CATCH_SPECIES, pokemon.getSpecies().getName());
        for (ElementalType type : pokemon.getTypes()) Race.addDistinct(p, Challenge.CATCH_TYPES, type.getName());
        if (p.level().dimension() == Level.NETHER) Race.add(p, Challenge.CATCH_NETHER, 1);
    }

    private static void onFished(ServerPlayer p, PokemonEntity entity) {
        // Un appât peut redonner une chance de shiny en dehors de notre calcul : à 0 %, on l'annule.
        if (Race.chance(p) <= 0) entity.getPokemon().setShiny(false);
        ShinySpotter.onSpawn(entity, p);
        Race.add(p, Challenge.FISH, 1);
        if (entity.getPokemon().getShiny()) Race.add(p, Challenge.FISH_SHINY, 1);
    }

    private static void onVictory(BattleVictoryEvent e) {
        if (!GameManager.isRunning() || e.getWasWildCapture()) return;
        int wild = 0, level = 0;
        for (BattleActor loser : e.getLosers()) {
            if (loser.getType() != ActorType.WILD) continue;
            for (BattlePokemon bp : loser.getPokemonList()) {
                wild++;
                level = Math.max(level, bp.getEffectedPokemon().getLevel());
            }
        }
        for (BattleActor winner : e.getWinners()) {
            for (UUID id : winner.getPlayerUUIDs()) {
                ServerPlayer p = GameManager.player(id);
                if (p == null) continue;
                if (wild > 0) {
                    Race.add(p, Challenge.DEFEAT_WILD, wild);
                    FlashChallenge.onDefeat(p, wild);
                    if (level > Race.runner(p).teamLevelAtBattle) Race.add(p, Challenge.BEAT_STRONGER, 1);
                }
                if (foughtWithShiny(winner)) Race.add(p, Challenge.WIN_WITH_SHINY, 1);
            }
        }
    }

    /** Un shiny est vraiment entré en combat (il a fait face à un adversaire). */
    private static boolean foughtWithShiny(BattleActor actor) {
        for (BattlePokemon bp : actor.getPokemonList()) {
            if (bp.getEffectedPokemon().getShiny() && !bp.getFacedOpponents().isEmpty()) return true;
        }
        return false;
    }

    private static int maxLevel(ServerPlayer p) {
        int max = 0;
        for (Pokemon pk : ShinyTeam.party(p)) max = Math.max(max, pk.getLevel());
        return max;
    }

    public static void reset() {
        LAST_RIDE.clear();
    }

    public static void tick(MinecraftServer server) {
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
            if (p.isSpectator()) continue;
            if (server.getTickCount() % 5 == 0) measureRide(p);
            if (server.getTickCount() % 20 == 0) measure(p);
        }
    }

    private static void measureRide(ServerPlayer p) {
        Entity vehicle = p.getRootVehicle();
        if (!(vehicle instanceof PokemonEntity) || !Race.active(p, Challenge.RIDE)) {
            LAST_RIDE.remove(p.getUUID());
            return;
        }
        Vec3 now = vehicle.position();
        Vec3 before = LAST_RIDE.put(p.getUUID(), now);
        if (before == null) return;
        double step = before.distanceTo(now);
        if (step > MAX_RIDE_STEP) return;
        Race.Runner r = Race.runner(p);
        r.ridden += step;
        Race.set(p, Challenge.RIDE, (int) r.ridden);
    }

    /** Défis qui dépendent de ce que le joueur possède en ce moment. */
    private static void measure(ServerPlayer p) {
        // On copie la liste : valider un défi peut faire passer au palier suivant.
        for (Challenge c : List.copyOf(Race.current(p))) {
            if (!Race.active(p, c)) continue;
            switch (c) {
                case LEVEL_15, LEVEL_30, LEVEL_50 -> Race.set(p, c, maxLevel(p));
                case CRAFT_BALLS -> Race.set(p, c, crafted(p, c, TIER_1_BALLS));
                case CRAFT_GREAT_BALLS -> Race.set(p, c, crafted(p, c, TIER_2_BALLS));
                case OWN_SHINY, OWN_SIX_SHINY -> Race.set(p, c, ShinyTeam.owned(p).size());
                case SHINY_TYPES -> Race.set(p, c, shinyTypes(p));
                case FINAL_SHINY -> Race.set(p, c, (int) ShinyTeam.owned(p).stream().filter(ChallengeEvents::fullyEvolved).count());
                default -> {}
            }
        }
    }

    /** Nombre de types principaux différents parmi les shiny possédés. */
    private static int shinyTypes(ServerPlayer p) {
        Set<String> types = new HashSet<>();
        for (Pokemon pk : ShinyTeam.owned(p)) types.add(pk.getPrimaryType().getName());
        return types.size();
    }

    /** Dernier stade d'une vraie lignée : un Pokémon sans évolution du tout ne compte pas. */
    static boolean fullyEvolved(Pokemon pk) {
        return pk.getForm().getEvolutions().isEmpty() && pk.getForm().getPreEvolution() != null;
    }

    /** Balls fabriquées depuis le début du palier, d'après les statistiques de Minecraft. */
    private static int crafted(ServerPlayer p, Challenge c, TagKey<Item> tag) {
        int total = 0;
        for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            total += p.getStats().getValue(Stats.ITEM_CRAFTED.get(item.value()));
        }
        int base = Race.runner(p).craftBase.computeIfAbsent(c, k -> -1);
        if (base < 0) Race.runner(p).craftBase.put(c, base = total);
        return total - base;
    }
}
