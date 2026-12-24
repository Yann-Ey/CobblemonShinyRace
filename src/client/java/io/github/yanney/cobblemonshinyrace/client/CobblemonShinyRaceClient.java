package io.github.yanney.cobblemonshinyrace.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.yanney.cobblemonshinyrace.network.CelebratePayload;
import io.github.yanney.cobblemonshinyrace.network.HudPayload;
import io.github.yanney.cobblemonshinyrace.network.NoticePayload;
import io.github.yanney.cobblemonshinyrace.network.OpenSetupPayload;
import io.github.yanney.cobblemonshinyrace.network.ScenePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Côté client : menu de départ, affichage de course, repère des shiny et feux d'artifice. */
public class CobblemonShinyRaceClient implements ClientModInitializer {
    static final KeyMapping HUD_KEY = new KeyMapping("key.cobblemonshinyrace.hud", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H, "key.categories.cobblemonshinyrace");

    @Override
    public void onInitializeClient() {
        BattleKey.register();
        ClientPlayNetworking.registerGlobalReceiver(OpenSetupPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new SetupScreen(payload))));
        ClientPlayNetworking.registerGlobalReceiver(HudPayload.TYPE, (payload, context) ->
                context.client().execute(() -> ClientGameState.onHud(payload)));
        ClientPlayNetworking.registerGlobalReceiver(CelebratePayload.TYPE, (payload, context) ->
                context.client().execute(() -> Celebration.start(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenePayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    Scenes.play(payload);
                    BrollMarks.scene(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(NoticePayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    Notices.add(payload);
                    BrollMarks.notice(payload);
                }));
        KeyBindingHelper.registerKeyBinding(HUD_KEY);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Celebration.tick(client);
            while (HUD_KEY.consumeClick()) ClientGameState.toggleHud();
        });
        WorldRenderEvents.LAST.register(RaceHud::captureCamera);
        HudRenderCallback.EVENT.register(RaceHud::render);
        HudRenderCallback.EVENT.register(Scenes::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientGameState.disconnect());
    }
}
