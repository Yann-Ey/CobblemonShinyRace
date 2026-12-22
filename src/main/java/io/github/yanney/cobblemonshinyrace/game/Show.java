package io.github.yanney.cobblemonshinyrace.game;

import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonshinyrace.network.NoticePayload;
import io.github.yanney.cobblemonshinyrace.network.ScenePayload;
import io.github.yanney.cobblemonshinyrace.network.ScenePayload.Mon;
import io.github.yanney.cobblemonshinyrace.network.ScenePayload.Side;
import io.github.yanney.cobblemonshinyrace.race.ShinyTeam;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Tout ce que la partie montre aux joueurs : enseignes, duel, entrée du légendaire, Panthéon et notifications.
 * Un client sans le mod reçoit à la place un titre ou un message de Minecraft.
 */
public final class Show {
    private Show() {}

    /** Enseigne qui tombe du haut de l'écran. */
    public static void sign(ServerPlayer p, Component title, Component subtitle) {
        send(p, new ScenePayload(ScenePayload.SIGN, title, subtitle, List.of(), List.of()), title, subtitle);
    }

    /** Une seconde du compte à rebours : un grand chiffre, sans rien cacher du jeu. */
    static void count(ServerPlayer p, int seconds, Component subtitle) {
        Component number = Component.literal(String.valueOf(seconds)).withStyle(ChatFormatting.RED);
        send(p, new ScenePayload(ScenePayload.COUNT, number, Component.empty(), List.of(), List.of()), number, subtitle);
    }

    /** Écran de duel ; compter {@link ScenePayload#VERSUS_TICKS} avant de lancer le combat. */
    static void versus(List<ServerPlayer> viewers, ServerPlayer a, ServerPlayer b) {
        Component title = Component.translatable("game.cobblemonshinyrace.battle.title").withStyle(ChatFormatting.RED);
        Component names = Component.translatable("game.cobblemonshinyrace.battle.vs", a.getDisplayName(), b.getDisplayName())
                .withStyle(ChatFormatting.GOLD);
        ScenePayload scene = new ScenePayload(ScenePayload.VERSUS, title, names, List.of(side(a), side(b)), List.of());
        for (ServerPlayer p : viewers) send(p, scene, title, names);
    }

    /** Entrée d'un boss. */
    public static void boss(MinecraftServer server, Pokemon pokemon, Component title, Component subtitle) {
        ScenePayload scene = new ScenePayload(ScenePayload.BOSS, title, subtitle, List.of(), List.of(mon(pokemon)));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) send(p, scene, title, subtitle);
    }

    /** Panthéon : le gagnant, son équipe et les scores de chacun. */
    public static void hall(MinecraftServer server, ServerPlayer winner) {
        List<Side> sides = new ArrayList<>();
        sides.add(side(winner));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (p != winner && !p.isSpectator()) sides.add(side(p));
        List<Mon> team = ShinyTeam.party(winner).stream().map(Show::mon).toList();
        Component title = Component.translatable("scene.cobblemonshinyrace.wins", winner.getGameProfile().getName());
        ScenePayload scene = new ScenePayload(ScenePayload.HALL, title, Component.empty(), sides, team);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            send(p, scene, Component.translatable("game.cobblemonshinyrace.battle.champion").withStyle(ChatFormatting.GOLD),
                    winner.getDisplayName().copy().withStyle(ChatFormatting.YELLOW));
        }
    }

    private static void send(ServerPlayer p, ScenePayload scene, Component title, Component subtitle) {
        if (ServerPlayNetworking.canSend(p, ScenePayload.TYPE)) ServerPlayNetworking.send(p, scene);
        else GameManager.title(p, title, subtitle);
    }

    private static Side side(ServerPlayer p) {
        GameStats.Stats s = GameStats.of(p);
        return new Side(p.getGameProfile().getName(), ShinyTeam.party(p).size(), s.captured, s.flashWon, s.duelsWon);
    }

    public static Mon mon(Pokemon pk) {
        boolean normal = pk.getForm().getName().equals(pk.getSpecies().getStandardForm().getName());
        return new Mon(pk.getSpecies().getTranslatedName(), pk.getSpecies().getResourceIdentifier(),
                normal ? pk.getSpecies().getNationalPokedexNumber() : 0, List.copyOf(pk.getAspects()), pk.getLevel());
    }

    /** Notification à tout le monde ; {@code chat} est la phrase complète pour un client sans le mod. */
    public static void notice(MinecraftServer server, int icon, Component text, Component chat) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) notice(p, icon, null, text, chat);
    }

    /** Notification à tout le monde, avec la tête du joueur concerné. */
    public static void notice(ServerPlayer about, Component text, Component chat) {
        for (ServerPlayer p : about.getServer().getPlayerList().getPlayers()) notice(p, NoticePayload.FACE, about, text, chat);
    }

    public static void notice(ServerPlayer to, int icon, ServerPlayer about, Component text, Component chat) {
        if (!ServerPlayNetworking.canSend(to, NoticePayload.TYPE)) {
            to.sendSystemMessage(chat);
            return;
        }
        ServerPlayNetworking.send(to, new NoticePayload(icon, about == null ? "" : about.getGameProfile().getName(), text));
    }
}
