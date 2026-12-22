package io.github.yanney.cobblemonshinyrace.network;

import io.github.yanney.cobblemonshinyrace.game.GameSetup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** Paquets : menu de début de partie, feux d'artifice, tableau de course, scènes et notifications. */
public final class RaceNetworking {
    private RaceNetworking() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(OpenSetupPayload.TYPE, OpenSetupPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(CelebratePayload.TYPE, CelebratePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(HudPayload.TYPE, HudPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ScenePayload.TYPE, ScenePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NoticePayload.TYPE, NoticePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(StartGamePayload.TYPE, StartGamePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StartGamePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            player.getServer().execute(() -> GameSetup.receive(player, payload));
        });
    }
}
