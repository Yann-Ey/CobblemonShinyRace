package io.github.yanney.cobblemonshinyrace.network;

import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.Optional;

/**
 * Serveur → client, une fois par seconde pendant une partie : de quoi dessiner l'heure, les joueurs et le repère.
 *
 * @param running     false : partie finie, le client cache tout
 * @param secondsLeft temps restant
 * @param nextEvent   {@link #EVENT_ARENA}, {@link #EVENT_DUEL}, {@link #EVENT_DUEL_NOW}, {@link #EVENT_LEGENDARY} ou {@link #EVENT_FLASH}
 * @param eventIn     secondes avant l'événement (ou restantes pour le défi éclair)
 * @param rows        une ligne par joueur
 * @param tasks       défis en cours du joueur qui reçoit ce paquet, puis défi éclair éventuel
 * @param target      shiny montré par le repère
 * @param boss        légendaire en vie, pour la barre de boss
 */
public record HudPayload(boolean running, int secondsLeft, int nextEvent, int eventIn, List<Row> rows, List<Task> tasks,
                         Target target, Optional<Boss> boss) implements CustomPacketPayload {
    public static final int EVENT_ARENA = 0, EVENT_DUEL = 1, EVENT_DUEL_NOW = 2, EVENT_LEGENDARY = 3, EVENT_FLASH = 4;

    /** Un joueur : nom, chance de shiny en millièmes, bonus éclair actif, shiny possédés. */
    public record Row(String name, int permille, boolean boosted, int shinies) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Row::name,
                ByteBufCodecs.VAR_INT, Row::permille,
                ByteBufCodecs.BOOL, Row::boosted,
                ByteBufCodecs.VAR_INT, Row::shinies,
                Row::new);
    }

    /** Un défi : son texte, où on en est, l'objectif. */
    public record Task(Component label, int progress, int goal) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Task> CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, Task::label,
                ByteBufCodecs.VAR_INT, Task::progress,
                ByteBufCodecs.VAR_INT, Task::goal,
                Task::new);
    }

    /** Cible du repère ({@code kind} : {@link #NONE}, {@link #SHINY} ou {@link #LEGENDARY}). */
    public record Target(int kind, int entityId, Component name, double x, double y, double z) {
        public static final int NONE = 0, SHINY = 1, LEGENDARY = 2;
        public static final Target EMPTY = new Target(NONE, -1, Component.empty(), 0, 0, 0);
        public static final StreamCodec<RegistryFriendlyByteBuf, Target> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Target::kind,
                ByteBufCodecs.VAR_INT, Target::entityId,
                ComponentSerialization.STREAM_CODEC, Target::name,
                ByteBufCodecs.DOUBLE, Target::x,
                ByteBufCodecs.DOUBLE, Target::y,
                ByteBufCodecs.DOUBLE, Target::z,
                Target::new);
    }

    /** Barre de boss : le Pokémon et ses PV restants en millièmes. */
    public record Boss(ScenePayload.Mon mon, int health) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Boss> CODEC = StreamCodec.composite(
                ScenePayload.Mon.CODEC, Boss::mon,
                ByteBufCodecs.VAR_INT, Boss::health,
                Boss::new);
    }

    public static final Type<HudPayload> TYPE = new Type<>(CobblemonShinyRace.id("hud"));
    // Plus de 6 champs : StreamCodec.composite ne suffit pas, on écrit l'encodage à la main.
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Row>> ROWS = Row.CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Task>> TASKS = Task.CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<Boss>> BOSS = ByteBufCodecs.optional(Boss.CODEC);
    public static final StreamCodec<RegistryFriendlyByteBuf, HudPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBoolean(p.running);
                buf.writeVarInt(p.secondsLeft);
                buf.writeVarInt(p.nextEvent);
                buf.writeVarInt(p.eventIn);
                ROWS.encode(buf, p.rows);
                TASKS.encode(buf, p.tasks);
                Target.CODEC.encode(buf, p.target);
                BOSS.encode(buf, p.boss);
            },
            buf -> new HudPayload(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    ROWS.decode(buf), TASKS.decode(buf), Target.CODEC.decode(buf), BOSS.decode(buf)));

    public static HudPayload stopped() {
        return new HudPayload(false, 0, EVENT_ARENA, 0, List.of(), List.of(), Target.EMPTY, Optional.empty());
    }

    /** « 57:55 » ou « 1:12:00 ». */
    public static String clock(int seconds) {
        seconds = Math.max(0, seconds);
        return seconds >= 3600 ? String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    /** Millièmes en pourcentage : « 30% » ou « 2,5% ». */
    public static String percent(int permille) {
        return (permille % 10 == 0 ? String.valueOf(permille / 10) : permille / 10 + "," + permille % 10) + "%";
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
