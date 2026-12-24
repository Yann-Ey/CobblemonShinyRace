package io.github.yanney.cobblemonshinyrace.client;

import io.github.yanney.cobblemonshinyrace.network.NoticePayload;
import io.github.yanney.cobblemonshinyrace.network.ScenePayload;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.function.BiConsumer;

/** Annonce les grands moments de la partie au mod B-roll, qui les marque pour le montage. Sans lui, il ne se passe rien. */
final class BrollMarks {
    private BrollMarks() {}

    static void scene(ScenePayload scene) {
        switch (scene.kind()) {
            // « 25 % » ou un nom de joueur, seul, ne dit pas ce qui arrive.
            case ScenePayload.SIGN -> mark(key(scene.title()).isEmpty()
                    ? scene.title().getString() + " " + scene.subtitle().getString() : scene.title().getString(), true);
            case ScenePayload.HALL -> mark(scene.title(), true);
            // Il apparaît au loin : le B-roll ne le marquera qu'une fois le joueur devant.
            case ScenePayload.BOSS, ScenePayload.VERSUS -> mark(scene.kind() == ScenePayload.BOSS ? scene.title() : scene.subtitle(), false);
            default -> {}
        }
    }

    static void notice(NoticePayload notice) {
        switch (key(notice.text())) {
            case "notice.cobblemonshinyrace.lost", "notice.cobblemonshinyrace.rival" -> mark(notice.text(), false);
            case "notice.cobblemonshinyrace.captured" -> {
                // Ses propres captures ont déjà leur repère.
                if (!notice.player().equals(Minecraft.getInstance().getUser().getName())) markPlayer(notice, " ");
            }
            case "notice.cobblemonshinyrace.stolen", "notice.cobblemonshinyrace.taken" -> markPlayer(notice, " ");
            case "notice.cobblemonshinyrace.challenge", "notice.cobblemonshinyrace.sacrifice", "notice.cobblemonshinyrace.first",
                 "notice.cobblemonshinyrace.flash_won" -> markPlayer(notice, " : ");
            default -> {}
        }
    }

    private static void markPlayer(NoticePayload notice, String link) {
        mark(notice.player() + link + notice.text().getString(), false);
    }

    private static String key(Component text) {
        return text.getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    private static void mark(Component name, boolean big) {
        mark(name.getString(), big);
    }

    @SuppressWarnings("unchecked")
    private static void mark(String name, boolean big) {
        if (FabricLoader.getInstance().getObjectShare().get("brollstudio:moment") instanceof BiConsumer<?, ?> moment) {
            ((BiConsumer<String, Boolean>) moment).accept(name, big);
        }
    }
}
