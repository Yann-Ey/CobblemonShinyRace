package io.github.yanney.cobblemonshinyrace;

import io.github.yanney.cobblemonshinyrace.command.RaceCommands;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.game.ArenaBattles;
import io.github.yanney.cobblemonshinyrace.game.ArenaStructure;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import io.github.yanney.cobblemonshinyrace.game.MidDuel;
import io.github.yanney.cobblemonshinyrace.network.RaceNetworking;
import io.github.yanney.cobblemonshinyrace.race.ChallengeEvents;
import io.github.yanney.cobblemonshinyrace.race.Finale;
import io.github.yanney.cobblemonshinyrace.race.ShinyChance;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Course au 100 % shiny : chaque joueur part à 0 % de chance de shiny et monte par paliers de défis jusqu'à 100 %.
 * Un shiny est à celui qui le capture. Le premier à 100 % déclenche un légendaire shiny, puis combat au stade, shiny uniquement.
 */
public class CobblemonShinyRace implements ModInitializer {
    public static final String MOD_ID = "cobblemonshinyrace";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        RaceConfig.load();
        RaceNetworking.register();
        ArenaBattles.register();
        MidDuel.register();
        ShinyChance.register();
        ChallengeEvents.register();
        Finale.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> RaceCommands.register(dispatcher));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            GameManager.tick(server);
            ArenaStructure.tickPaste(server);
            ArenaStructure.tickLights(server);
            ArenaBattles.tick(server);
            MidDuel.tick(server);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> GameManager.onJoin(handler.player));
        ArenaStructure.register();
        ServerLifecycleEvents.SERVER_STARTED.register(GameManager::restore);
        ServerLifecycleEvents.SERVER_STOPPING.register(GameManager::shutdown);
        PlayerSaves.register();
        LOGGER.info("Cobblemon Shiny Race chargé");
    }
}
