package io.github.yanney.cobblemonshinyrace.client;

import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import io.github.yanney.cobblemonshinyrace.network.HudPayload;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Ce que le client sait de la partie : le dernier tableau reçu, et s'il faut l'afficher. */
public final class ClientGameState {
    /** Dernier tableau reçu (null : pas de partie). */
    static HudPayload hud;
    /** Ce fichier existe quand le tableau est caché : le choix de la touche H reste d'un lancement à l'autre. */
    private static final Path HUD_HIDDEN = FabricLoader.getInstance().getConfigDir().resolve("cobblemonshinyrace-tableau-cache");
    /** Tableau affiché ou caché (touche H). */
    static boolean hudVisible = !Files.exists(HUD_HIDDEN);

    /** Durée d'affichage de la feuille des défis quand elle change. */
    private static final long TASKS_SHOWN_MS = 7000;
    /** Défis du dernier paquet, sans leur avancement : sert à repérer un défi validé ou nouveau. */
    private static String tasksSeen = "";
    private static long tasksChangedAt;

    private ClientGameState() {}

    static void toggleHud() {
        hudVisible = !hudVisible;
        try {
            if (hudVisible) Files.deleteIfExists(HUD_HIDDEN);
            else if (!Files.exists(HUD_HIDDEN)) Files.createFile(HUD_HIDDEN);
        } catch (IOException e) {
            CobblemonShinyRace.LOGGER.warn("Choix d'affichage du tableau non enregistré", e);
        }
    }

    static void onHud(HudPayload payload) {
        hud = payload.running() ? payload : null;
        StringBuilder seen = new StringBuilder();
        for (HudPayload.Task t : payload.tasks()) {
            seen.append(t.label().getString()).append(t.goal() > 0 && t.progress() >= t.goal()).append('\n');
        }
        if (!seen.toString().equals(tasksSeen)) tasksChangedAt = Util.getMillis();
        tasksSeen = seen.toString();
    }

    static boolean tasksJustChanged() {
        return Util.getMillis() - tasksChangedAt < TASKS_SHOWN_MS;
    }

    static void disconnect() {
        hud = null;
        tasksSeen = "";
        Scenes.clear();
        Notices.clear();
        PokeArt.clear();
    }
}
