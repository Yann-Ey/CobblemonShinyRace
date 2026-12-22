package io.github.yanney.cobblemonshinyrace.network;

import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Serveur → client, une fois par seconde pendant une partie : de quoi dessiner le tableau de course et la flèche.
 *
 * @param running     false : partie finie, le client cache tout
 * @param secondsLeft temps restant
 * @param nextEvent   {@link #EVENT_ARENA}, {@link #EVENT_DUEL}, {@link #EVENT_DUEL_NOW}, {@link #EVENT_LEGENDARY} ou {@link #EVENT_FLASH}
 * @param eventIn     secondes avant l'événement (ou restantes pour le défi éclair)
 * @param rows        une ligne par joueur
 * @param tasks       défis en cours du joueur qui reçoit ce paquet, puis défi éclair éventuel
 * @param target      shiny montré par la flèche
 */
public record HudPayload(boolean running, int secondsLeft, int nextEvent, int eventIn, List<Row> rows, List<Task> tasks,
                         Target target) implements CustomPacketPayload {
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

    /** Cible de la flèche ({@code kind} : {@link #NONE}, {@link #SHINY} ou {@link #LEGENDARY}). */
    public record Target(int kind, Component name, double x, double y, double z) {
        public static final int NONE = 0, SHINY = 1, LEGENDARY = 2;
        public static final Target EMPTY = new Target(NONE, Component.empty(), 0, 0, 0);
        public static final StreamCodec<RegistryFriendlyByteBuf, Target> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Target::kind,
                ComponentSerialization.STREAM_CODEC, Target::name,
                ByteBufCodecs.DOUBLE, Target::x,
                ByteBufCodecs.DOUBLE, Target::y,
                ByteBufCodecs.DOUBLE, Target::z,
                Target::new);
    }

    public static final Type<HudPayload> TYPE = new Type<>(CobblemonShinyRace.id("hud"));
    // Plus de 6 champs : StreamCodec.composite ne suffit pas, on écrit l'encodage à la main.
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Row>> ROWS = Row.CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Task>> TASKS = Task.CODEC.apply(ByteBufCodecs.list());
    public static final StreamCodec<RegistryFriendlyByteBuf, HudPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBoolean(p.running);
                buf.writeVarInt(p.secondsLeft);
                buf.writeVarInt(p.nextEvent);
                buf.writeVarInt(p.eventIn);
                ROWS.encode(buf, p.rows);
                TASKS.encode(buf, p.tasks);
                Target.CODEC.encode(buf, p.target);
            },
            buf -> new HudPayload(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    ROWS.decode(buf), TASKS.decode(buf), Target.CODEC.decode(buf)));

    public static HudPayload stopped() {
        return new HudPayload(false, 0, EVENT_ARENA, 0, List.of(), List.of(), Target.EMPTY);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
