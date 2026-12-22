package io.github.yanney.cobblemonshinyrace.race;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.pokemon.ShinyChanceCalculationEvent;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Consumer;

/**
 * Remplace le taux de shiny de Cobblemon par celui du joueur qui provoque l'apparition, pendant une partie seulement.
 * Cobblemon raisonne en « 1 chance sur N » (0 = jamais) : on convertit notre pourcentage.
 */
public final class ShinyChance {
    private ShinyChance() {}

    public static void register() {
        // LOWEST : on passe après les autres mods, notre pourcentage est donc toujours celui affiché.
        CobblemonEvents.SHINY_CHANCE_CALCULATION.subscribe(Priority.LOWEST, (Consumer<ShinyChanceCalculationEvent>) event ->
                event.addModificationFunction((rate, player, pokemon) -> GameManager.isRunning() ? oneIn(player) : rate));
    }

    private static float oneIn(ServerPlayer player) {
        return player == null ? 0f : toRate(Race.chance(player));
    }

    /** 0 → 0 (jamais), 0.01 → 100 (1 sur 100), 1 → 1 (toujours). */
    public static float toRate(double chance) {
        return chance <= 0 ? 0f : (float) (1.0 / Math.min(1, chance));
    }
}
