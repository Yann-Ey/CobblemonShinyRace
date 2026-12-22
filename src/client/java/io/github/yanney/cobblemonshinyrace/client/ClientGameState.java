package io.github.yanney.cobblemonshinyrace.client;

import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import io.github.yanney.cobblemonshinyrace.network.HudPayload;
import net.fabricmc.loader.api.FabricLoader;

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
    }

    static void disconnect() {
        hud = null;
    }
}
