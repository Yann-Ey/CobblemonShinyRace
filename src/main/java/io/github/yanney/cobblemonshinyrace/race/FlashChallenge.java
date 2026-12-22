package io.github.yanney.cobblemonshinyrace.race;

import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.api.types.ElementalTypes;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.game.Show;
import io.github.yanney.cobblemonshinyrace.network.NoticePayload;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import io.github.yanney.cobblemonshinyrace.game.GameStats;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Défi éclair : de temps en temps, un petit défi commun. Le premier qui le réussit double ses chances un moment. */
public final class FlashChallenge {
    private enum Kind { CATCH_TYPE, CATCH, DEFEAT }

    private static Kind kind;
    private static ElementalType type;
    private static final Map<UUID, Integer> SCORES = new HashMap<>();
    private static int ticksUntilNext;
    private static int ticksLeft;

    private FlashChallenge() {}

    /** Ticks avant le prochain défi éclair ; un défi coupé est remplacé par un autre dès la reprise. */
    public static int save() {
        return kind == null ? ticksUntilNext : 0;
    }

    public static void load(int untilNext) {
        reset();
        ticksUntilNext = untilNext;
    }

    public static void reset() {
        kind = null;
        SCORES.clear();
        ticksUntilNext = RaceConfig.get().race.flashEveryMinutes * 60 * 20;
    }

    public static boolean active() {
        return kind != null;
    }

    public static int secondsLeft() {
        return kind == null ? 0 : ticksLeft / 20;
    }

    public static void tick(MinecraftServer server) {
        if (kind != null) {
            if (--ticksLeft <= 0) {
                kind = null;
                Show.notice(server, NoticePayload.BOLT, Component.translatable("notice.cobblemonshinyrace.flash_lost"),
                        Component.translatable("flash.cobblemonshinyrace.nobody").withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        // Une fois le final lancé, tout le monde court après le légendaire : plus de défi éclair.
        if (!RaceConfig.get().race.flash || Finale.started()) return;
        if (--ticksUntilNext <= 0) start(server);
    }

    /** Lance un défi éclair tout de suite (minuterie ou /shiny debug eclair). */
    public static void start(MinecraftServer server) {
        RaceConfig.RaceSettings cfg = RaceConfig.get().race;
        reset();
        Random random = GameManager.random();
        List<ElementalType> types = cfg.flashTypes.stream().map(ElementalTypes::get).filter(java.util.Objects::nonNull).toList();
        Kind[] kinds = Kind.values();
        kind = types.isEmpty() ? Kind.CATCH : kinds[random.nextInt(kinds.length)];
        type = types.isEmpty() ? null : types.get(random.nextInt(types.size()));
        ticksLeft = cfg.flashDurationSeconds * 20;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Show.sign(p, Component.translatable("flash.cobblemonshinyrace.title").withStyle(ChatFormatting.AQUA), label());
            p.playNotifySound(SoundEvents.TRIDENT_THUNDER.value(), SoundSource.MASTER, 0.7f, 1.3f);
        }
    }

    /** Texte du défi éclair en cours. */
    public static Component label() {
        if (kind == null) return Component.empty();
        return switch (kind) {
            case CATCH_TYPE -> Component.translatable("flash.cobblemonshinyrace.catch_type", type.getDisplayName());
            case CATCH -> Component.translatable("flash.cobblemonshinyrace.catch", RaceConfig.get().race.flashCaptures);
            case DEFEAT -> Component.translatable("flash.cobblemonshinyrace.defeat", RaceConfig.get().race.flashDefeats);
        };
    }

    static void onCapture(ServerPlayer p, Pokemon pokemon) {
        if (kind == Kind.CATCH) score(p, 1, RaceConfig.get().race.flashCaptures);
        if (kind != Kind.CATCH_TYPE) return;
        for (ElementalType t : pokemon.getTypes()) {
            if (t == type) {
                score(p, 1, 1);
                return;
            }
        }
    }

    static void onDefeat(ServerPlayer p, int amount) {
        if (kind == Kind.DEFEAT) score(p, amount, RaceConfig.get().race.flashDefeats);
    }

    private static void score(ServerPlayer p, int amount, int goal) {
        if (SCORES.merge(p.getUUID(), amount, Integer::sum) < goal) return;
        kind = null;
        Race.boost(p);
        GameStats.flashWon(p);
        int seconds = RaceConfig.get().race.flashBoostSeconds;
        for (ServerPlayer other : p.getServer().getPlayerList().getPlayers()) {
            other.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 0.8f, 1.3f);
        }
        Show.notice(p, Component.translatable("notice.cobblemonshinyrace.flash_won"),
                Component.translatable("flash.cobblemonshinyrace.won", p.getDisplayName(), Race.percent(Race.chance(p)), seconds)
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
    }
}
