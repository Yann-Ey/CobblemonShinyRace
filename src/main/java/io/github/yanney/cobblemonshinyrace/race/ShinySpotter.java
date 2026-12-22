package io.github.yanney.cobblemonshinyrace.race;

import com.cobblemon.mod.common.api.entity.Despawner;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.game.Show;
import io.github.yanney.cobblemonshinyrace.network.NoticePayload;
import io.github.yanney.cobblemonshinyrace.game.GameStats;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Suit chaque shiny sauvage : annonce, rayon de lumière, flèche, et bilan (capturé, volé ou raté).
 * Un shiny appartient à celui qui le capture : on retient qui l'a fait apparaître pour savoir si c'est un vol.
 */
public final class ShinySpotter {
    /** Attente avant de compter un shiny disparu comme raté : la capture est parfois signalée un peu après. */
    private static final int GRACE_TICKS = 100;
    private static final int BEAM_EVERY_TICKS = 10;

    private static final class Tracked {
        PokemonEntity entity;
        /** Joueur dont la chance a fait apparaître ce shiny. */
        UUID finder;
        int goneTicks;
    }

    private static final Map<UUID, Tracked> TRACKED = new LinkedHashMap<>();

    private ShinySpotter() {}

    public static void reset() {
        TRACKED.clear();
    }

    /** Un Pokémon sauvage vient d'apparaître à cause de ce joueur. */
    public static void onSpawn(PokemonEntity entity, ServerPlayer finder) {
        Pokemon pokemon = entity.getPokemon();
        if (!pokemon.getShiny() || entity.getOwnerUUID() != null || TRACKED.containsKey(pokemon.getUuid())) return;
        Tracked t = new Tracked();
        t.entity = entity;
        t.finder = finder.getUUID();
        TRACKED.put(pokemon.getUuid(), t);
        GameStats.seen(finder);
        keepAlive(entity);
        RaceConfig.RaceSettings cfg = RaceConfig.get().race;
        if (Race.chance(finder) > cfg.quietAboveChance) return;
        for (ServerPlayer p : finder.getServer().getPlayerList().getPlayers()) {
            boolean mine = p == finder;
            if (!mine && (p.level() != entity.level() || p.distanceTo(entity) > cfg.rivalAlertDistance)) continue;
            Component name = pokemon.getSpecies().getTranslatedName();
            int distance = Math.round(p.distanceTo(entity));
            Component text = mine ? Component.translatable("notice.cobblemonshinyrace.spotted", name)
                    : Component.translatable("notice.cobblemonshinyrace.rival", name);
            Show.notice(p, mine ? NoticePayload.SPARKLE : NoticePayload.FACE, mine ? null : finder, text, (mine ? Component.translatable("shiny.cobblemonshinyrace.spotted", name, distance)
                    : Component.translatable("shiny.cobblemonshinyrace.rival", finder.getDisplayName(), name, distance))
                    .withStyle(mine ? ChatFormatting.YELLOW : ChatFormatting.GOLD));
            p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.MASTER, 1.5f, 1.4f);
        }
    }

    /** Empêche Cobblemon de faire disparaître ce Pokémon pendant le délai réglé, puis rend la main à sa règle normale. */
    private static void keepAlive(PokemonEntity entity) {
        Despawner<PokemonEntity> normal = entity.getDespawner();
        int until = entity.tickCount + RaceConfig.get().race.shinyLifetimeSeconds * 20;
        entity.setDespawner(new Despawner<>() {
            @Override
            public void beginTracking(PokemonEntity e) {
                normal.beginTracking(e);
            }

            @Override
            public boolean shouldDespawn(PokemonEntity e) {
                return e.tickCount >= until && normal.shouldDespawn(e);
            }
        });
    }

    static void onCaptured(Pokemon pokemon, ServerPlayer player) {
        Tracked t = TRACKED.remove(pokemon.getUuid());
        if (!pokemon.getShiny()) return;
        GameStats.captured(player);
        Component name = pokemon.getSpecies().getTranslatedName();
        if (t != null && !t.finder.equals(player.getUUID())) {
            GameStats.stolen(player);
            Show.notice(player, Component.translatable("notice.cobblemonshinyrace.stolen", name).withStyle(ChatFormatting.RED),
                    Component.translatable("shiny.cobblemonshinyrace.stolen", player.getDisplayName(), name,
                    GameStats.name(t.finder)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            for (ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
                p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.MASTER, 0.6f, 1.4f);
            }
        } else if (Race.chance(player) <= RaceConfig.get().race.quietAboveChance) {
            Show.notice(player, Component.translatable("notice.cobblemonshinyrace.captured", name),
                    Component.translatable("shiny.cobblemonshinyrace.captured", player.getDisplayName(), name)
                    .withStyle(ChatFormatting.YELLOW));
        }
    }

    public static void tick(MinecraftServer server) {
        for (Iterator<Tracked> it = TRACKED.values().iterator(); it.hasNext(); ) {
            Tracked t = it.next();
            if (!t.entity.isRemoved()) {
                t.goneTicks = 0;
                continue;
            }
            // Zone déchargée : le Pokémon revient sous la forme d'une nouvelle entité quand un joueur s'en rapproche.
            var reason = t.entity.getRemovalReason();
            if (reason != null && reason.shouldSave()) {
                if (((ServerLevel) t.entity.level()).getEntity(t.entity.getUUID()) instanceof PokemonEntity back) {
                    t.entity = back;
                    keepAlive(back);
                }
                continue;
            }
            if (++t.goneTicks < GRACE_TICKS) continue;
            it.remove();
            GameStats.missed(t.finder);
        }
        if (server.getTickCount() % BEAM_EVERY_TICKS == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                List<PokemonEntity> near = near(p);
                int max = Math.min(near.size(), RaceConfig.get().race.maxBeamsPerPlayer);
                for (PokemonEntity e : near.subList(0, max)) beam(p, e);
            }
        }
    }

    /** Colonne de lumière au-dessus du Pokémon, visible seulement par ce joueur. */
    static void beam(ServerPlayer p, PokemonEntity e) {
        for (int h = 1; h <= RaceConfig.get().race.beamHeight; h += 2) {
            p.serverLevel().sendParticles(p, ParticleTypes.END_ROD, true, e.getX(), e.getY() + e.getBbHeight() + h, e.getZ(),
                    2, 0.05, 0.6, 0.05, 0);
        }
    }

    /** Shiny sauvages à portée de repérage, du plus proche au plus loin. */
    private static List<PokemonEntity> near(ServerPlayer p) {
        int range = RaceConfig.get().race.beamDistance;
        List<PokemonEntity> list = new ArrayList<>();
        for (Tracked t : TRACKED.values()) {
            if (!t.entity.isRemoved() && t.entity.level() == p.level() && t.entity.distanceTo(p) <= range) list.add(t.entity);
        }
        list.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
        return list;
    }

    /** Shiny que la flèche doit montrer à ce joueur, ou null. */
    public static PokemonEntity nearest(ServerPlayer p) {
        List<PokemonEntity> list = near(p);
        return list.isEmpty() ? null : list.get(0);
    }
}
