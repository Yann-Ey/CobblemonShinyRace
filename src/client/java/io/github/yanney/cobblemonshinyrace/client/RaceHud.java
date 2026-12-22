package io.github.yanney.cobblemonshinyrace.client;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.mojang.math.Axis;
import io.github.yanney.cobblemonshinyrace.network.HudPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * Ce qui s'affiche par-dessus le jeu pendant une partie :
 * <ul>
 *   <li>en bas à droite, le tableau de course : le pourcentage de chaque joueur, mes défis, le prochain événement ;</li>
 *   <li>sous la barre du chrono, une flèche vers le shiny sauvage le plus proche ou le légendaire.</li>
 * </ul>
 * Style « infobulle Minecraft » (fond sombre, liseré doré) pour rester lisible sans cacher le jeu.
 */
final class RaceHud {
    private static final int WIDTH = 150, ROW = 13, TASK_LINE = 9, MAX_ROWS = 4;
    private static final int GOLD = 0xFFFFC83D, WHITE = 0xFFFFFFFF, GREEN = 0xFF80FF90, CYAN = 0xFF60E0FF;

    private RaceHud() {}

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        HudPayload hud = ClientGameState.hud;
        if (hud == null || mc.options.hideGui || mc.player == null || !ClientGameState.hudVisible) return;
        // En combat, Cobblemon affiche son journal au même endroit : on lui laisse la place.
        if (CobblemonClient.INSTANCE.getBattle() != null) return;
        renderBoard(g, mc, hud);
        if (hud.target().kind() != HudPayload.Target.NONE) {
            renderArrow(g, mc, hud.target(), delta.getGameTimeDeltaPartialTick(false));
        }
    }

    // ---------------------------------------------------------------- tableau de course

    private static void renderBoard(GuiGraphics g, Minecraft mc, HudPayload hud) {
        Font font = mc.font;
        int rows = Math.min(hud.rows().size(), MAX_ROWS);
        int taskHeight = 0;
        for (HudPayload.Task t : hud.tasks()) taskHeight += lines(font, t).size() * TASK_LINE + 2;
        int h = 16 + rows * ROW + (taskHeight > 0 ? taskHeight + 3 : 0) + 14;
        int x = g.guiWidth() - WIDTH - 4;
        int y = g.guiHeight() - h - 4;
        box(g, x, y, WIDTH, h);

        g.drawString(font, Component.literal("✦ SHINY").withStyle(ChatFormatting.BOLD), x + 5, y + 4, GOLD);
        String time = "⌚ " + clock(hud.secondsLeft());
        g.drawString(font, time, x + WIDTH - 5 - font.width(time), y + 4, hud.secondsLeft() <= 60 ? 0xFFFF5555 : WHITE);
        g.fill(x + 3, y + 13, x + WIDTH - 3, y + 14, 0x40FFFFFF);

        String me = mc.player.getGameProfile().getName();
        int ry = y + 16;
        for (HudPayload.Row r : hud.rows().subList(0, rows)) {
            renderRow(g, font, r, r.name().equals(me), x, ry);
            ry += ROW;
        }
        if (taskHeight > 0) {
            g.fill(x + 3, ry, x + WIDTH - 3, ry + 1, 0x40FFFFFF);
            ry += 3;
            for (HudPayload.Task t : hud.tasks()) ry = renderTask(g, font, t, x, ry);
        }
        g.fill(x + 3, ry, x + WIDTH - 3, ry + 1, 0x40FFFFFF);
        g.drawString(font, event(mc, hud), x + 5, ry + 3, WHITE);
    }

    /** Nom, shiny possédés et pourcentage, avec une jauge dessous. */
    private static void renderRow(GuiGraphics g, Font font, HudPayload.Row r, boolean mine, int x, int y) {
        if (mine) g.fill(x + 2, y - 1, x + WIDTH - 2, y + ROW - 2, 0x28FFFFFF);
        String percent = percent(r.permille());
        int color = r.boosted() ? CYAN : GOLD;
        g.drawString(font, percent, x + WIDTH - 5 - font.width(percent), y, color);
        String shinies = "✦" + r.shinies();
        g.drawString(font, shinies, x + WIDTH - 40 - font.width(shinies), y, 0xFFFFF0A0);
        g.drawString(font, font.plainSubstrByWidth(r.name(), 78), x + 5, y, WHITE);
        g.fill(x + 5, y + 9, x + WIDTH - 5, y + 10, 0x50FFFFFF);
        // Racine carrée : sinon 1 % et 3 % seraient invisibles sur la jauge.
        int w = Math.round((WIDTH - 10) * Mth.sqrt(Math.min(1000, r.permille()) / 1000f));
        g.fill(x + 5, y + 9, x + 5 + w, y + 10, color);
    }

    private static List<FormattedCharSequence> lines(Font font, HudPayload.Task t) {
        boolean flash = t.goal() == 0;
        boolean done = !flash && t.progress() >= t.goal();
        Component text = Component.literal(flash ? "⚡ " : done ? "✔ " : "○ ").append(t.label());
        if (!flash && !done && t.goal() > 1) text = text.copy().append(" " + t.progress() + "/" + t.goal());
        return font.split(text, WIDTH - 10);
    }

    private static int renderTask(GuiGraphics g, Font font, HudPayload.Task t, int x, int y) {
        int color = t.goal() == 0 ? CYAN : t.progress() >= t.goal() ? GREEN : 0xFFE8E8E8;
        for (FormattedCharSequence line : lines(font, t)) {
            g.drawString(font, line, x + 5, y, color);
            y += TASK_LINE;
        }
        return y + 2;
    }

    private static Component event(Minecraft mc, HudPayload hud) {
        String in = clock(hud.eventIn());
        boolean blink = mc.player.tickCount / 10 % 2 == 0;
        return switch (hud.nextEvent()) {
            case HudPayload.EVENT_DUEL -> Component.translatable("hud.cobblemonshinyrace.duel_in", in).withStyle(ChatFormatting.GOLD);
            case HudPayload.EVENT_DUEL_NOW -> Component.translatable("hud.cobblemonshinyrace.duel_now")
                    .withStyle(blink ? ChatFormatting.GOLD : ChatFormatting.YELLOW);
            case HudPayload.EVENT_LEGENDARY -> Component.translatable("hud.cobblemonshinyrace.legendary_in", in)
                    .withStyle(blink ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.WHITE);
            case HudPayload.EVENT_FLASH -> Component.translatable("hud.cobblemonshinyrace.flash_left", in).withStyle(ChatFormatting.AQUA);
            default -> Component.translatable("hud.cobblemonshinyrace.arena_in", in)
                    .withStyle(hud.eventIn() <= 60 ? ChatFormatting.RED : ChatFormatting.AQUA);
        };
    }

    // ---------------------------------------------------------------- flèche

    private static void renderArrow(GuiGraphics g, Minecraft mc, HudPayload.Target target, float partial) {
        Font font = mc.font;
        var eye = mc.player.getPosition(partial);
        double dx = target.x() - eye.x, dy = target.y() - eye.y, dz = target.z() - eye.z;
        int distance = (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
        boolean legendary = target.kind() == HudPayload.Target.LEGENDARY;
        int color = legendary ? 0xFFE080FF : GOLD;

        Component text = Component.empty().append(target.name()).append(" ✦  " + distance + " m");
        int w = font.width(text) + 24;
        int x = (g.guiWidth() - w) / 2, y = 24;
        box(g, x, y, w, 15);
        g.drawString(font, text, x + 19, y + 4, color);

        // Direction par rapport au regard : 0 = droit devant (flèche vers le haut).
        float toTarget = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float angle = Mth.wrapDegrees(toTarget - mc.player.getViewYRot(partial));
        g.pose().pushPose();
        g.pose().translate(x + 10, y + 7.5f, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        for (int i = 0; i < 5; i++) g.fill(-i, -5 + i, i + 1, -4 + i, color);
        g.fill(-1, 0, 2, 5, color);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- outils de dessin

    /** Fond d'infobulle Minecraft : rectangle sombre et liseré doré. */
    private static void box(GuiGraphics g, int x, int y, int w, int h) {
        int bg = 0xD0100C04, top = 0x90FFD060, bottom = 0x90906010;
        g.fill(x + 1, y, x + w - 1, y + 1, bg);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + w, y + h - 1, bg);
        g.fillGradient(x + 1, y + 1, x + 2, y + h - 1, top, bottom);
        g.fillGradient(x + w - 2, y + 1, x + w - 1, y + h - 1, top, bottom);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, top);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, bottom);
    }

    private static String percent(int permille) {
        return (permille % 10 == 0 ? String.valueOf(permille / 10) : permille / 10 + "," + permille % 10) + " %";
    }

    private static String clock(int seconds) {
        seconds = Math.max(0, seconds);
        return seconds >= 3600 ? String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : String.format("%d:%02d", seconds / 60, seconds % 60);
    }
}
