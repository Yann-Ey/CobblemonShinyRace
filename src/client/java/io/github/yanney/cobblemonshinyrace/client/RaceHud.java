package io.github.yanney.cobblemonshinyrace.client;

import com.cobblemon.mod.common.client.CobblemonClient;
import io.github.yanney.cobblemonshinyrace.client.FairGui.Sprite;
import io.github.yanney.cobblemonshinyrace.network.HudPayload;
import io.github.yanney.cobblemonshinyrace.network.ScenePayload;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.List;

/**
 * Ce qui s'affiche par-dessus le jeu pendant une partie, sans panneau :
 * <ul>
 *   <li>en bas à droite, l'heure, puis la tête et la chance de chaque joueur ;</li>
 *   <li>au-dessus du shiny le plus proche ou du légendaire, une étincelle et sa distance ;</li>
 *   <li>en haut, la barre du légendaire tant qu'il est en vie ; à droite, les notifications ;</li>
 *   <li>mes défis sur une feuille, en maintenant la touche de la liste des joueurs (Tab) ou quand ils changent.</li>
 * </ul>
 * La touche H cache tout. En jeu, ni bois ni cadre : la fête foraine est réservée au menu.
 */
final class RaceHud {
    private static final int MAX_ROWS = 4, SHEET = 164;
    /** Zone où le repère peut suivre sa cible : à gauche il y a l'équipe Cobblemon, en bas la barre d'objets. */
    private static final int LEFT = 60, RIGHT = 24, TOP = 48, BOTTOM = 64;

    /** Caméra de la dernière image, pour savoir où une position du monde tombe sur l'écran. */
    private static final Matrix4f VIEW = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;
    /** Arrivée de la barre de boss (0 : pas de boss), dernière image, jauge affichée et trace de ce qui vient d'être perdu. */
    private static long bossSince, bossLast;
    private static float bossHealth, bossGhost;

    private RaceHud() {}

    static void captureCamera(WorldRenderContext context) {
        if (ClientGameState.hud == null) return;
        VIEW.set(context.projectionMatrix()).mul(context.positionMatrix());
        camera = context.camera().getPosition();
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        HudPayload hud = ClientGameState.hud;
        if (mc.options.hideGui || mc.player == null || !ClientGameState.hudVisible || Scenes.playing()) return;
        // En combat, l'interface de Cobblemon prend toute la place.
        if (CobblemonClient.INSTANCE.getBattle() != null) return;
        Notices.render(g, mc.font);
        if (hud == null) {
            bossSince = 0;
            return;
        }
        renderBoss(g, mc.font, hud);
        boolean details = mc.options.keyPlayerList.isDown();
        int top = renderPlayers(g, mc, hud, details);
        if (details || ClientGameState.tasksJustChanged()) renderTasks(g, mc.font, hud.tasks(), top - 6);
        if (hud.target().kind() != HudPayload.Target.NONE) {
            renderTarget(g, mc, hud.target(), delta.getGameTimeDeltaPartialTick(false));
        }
    }

    // ---------------------------------------------------------------- joueurs et défis

    /** L'heure, la tête et la chance de chacun, et ses shiny quand on demande les détails. Renvoie le haut du bloc. */
    private static int renderPlayers(GuiGraphics g, Minecraft mc, HudPayload hud, boolean details) {
        Font font = mc.font;
        List<HudPayload.Row> rows = hud.rows().subList(0, Math.min(hud.rows().size(), MAX_ROWS));
        String me = mc.player.getGameProfile().getName();
        int w = 0;
        for (HudPayload.Row r : rows) w = Math.max(w, font.width(HudPayload.percent(r.permille())));
        int x = g.guiWidth() - 6 - w, y = g.guiHeight() - 4 - 13 * rows.size();
        for (int i = 0; i < rows.size(); i++) {
            HudPayload.Row r = rows.get(i);
            int ry = y + i * 13;
            int color = r.boosted() ? FairGui.BLUE_SKY : r.name().equals(me) ? FairGui.YELLOW : FairGui.CREAM;
            FairGui.text(g, font, HudPayload.percent(r.permille()), x, ry + 2, color);
            FairGui.face(g, r.name(), x - 14, ry, 1);
            if (details) {
                String n = String.valueOf(r.shinies());
                FairGui.text(g, font, n, x - 20 - font.width(n), ry + 2, FairGui.CREAM);
                FairGui.sprite(g, Sprite.STAR, x - 31 - font.width(n), ry + 1);
            }
        }
        boolean duel = hud.nextEvent() == HudPayload.EVENT_DUEL_NOW;
        int right = g.guiWidth() - 6;
        String time = duel ? Component.translatable("hud.cobblemonshinyrace.duel").getString() : HudPayload.clock(hud.secondsLeft());
        FairGui.text(g, font, time, right - font.width(time), y - 11,
                duel ? FairGui.YELLOW : hud.secondsLeft() <= 60 ? FairGui.RED : FairGui.CREAM);
        y -= 13;
        // Ce qui arrive bientôt : défi éclair en cours ou légendaire en approche.
        boolean flash = hud.nextEvent() == HudPayload.EVENT_FLASH;
        if (flash || hud.nextEvent() == HudPayload.EVENT_LEGENDARY) {
            String in = HudPayload.clock(hud.eventIn());
            FairGui.text(g, font, in, right - font.width(in), y - 11, flash ? FairGui.BLUE_SKY : FairGui.YELLOW);
            Sprite icon = flash ? Sprite.BOLT : Sprite.STAR;
            FairGui.sprite(g, icon, right - font.width(in) - 4 - icon.w, y - 12);
            y -= 13;
        }
        return y;
    }

    private static void renderTasks(GuiGraphics g, Font font, List<HudPayload.Task> tasks, int bottom) {
        if (tasks.isEmpty()) return;
        int h = 8;
        for (HudPayload.Task t : tasks) h += lines(font, t).size() * 10 + 2;
        int x = g.guiWidth() - SHEET - 6, y = bottom - h;
        FairGui.paper(g, x, y, SHEET, h, FairGui.PAPER, 0xFFA79C82);
        FairGui.pin(g, x + SHEET / 2 - 2, y - 1, 0xFFD8443A);
        int ty = y + 6;
        for (HudPayload.Task t : tasks) {
            boolean flash = t.goal() == 0, done = !flash && t.progress() >= t.goal();
            if (flash) {
                FairGui.sprite(g, Sprite.BOLT, x + 5, ty - 1);
            } else {
                g.fill(x + 5, ty, x + 12, ty + 7, FairGui.PAPER_INK);
                g.fill(x + 6, ty + 1, x + 11, ty + 6, done ? FairGui.PAPER_DONE : FairGui.PAPER);
            }
            for (FormattedCharSequence line : lines(font, t)) {
                g.drawString(font, line, x + 16, ty, done ? FairGui.PAPER_DONE : flash ? FairGui.PAPER_VALUE : FairGui.PAPER_INK, false);
                ty += 10;
            }
            ty += 2;
        }
    }

    private static List<FormattedCharSequence> lines(Font font, HudPayload.Task t) {
        Component text = t.label();
        if (t.goal() > 1 && t.progress() < t.goal()) text = text.copy().append(" " + t.progress() + "/" + t.goal());
        return font.split(text, SHEET - 22);
    }

    // ---------------------------------------------------------------- barre de boss

    /** Portrait rond, nom, niveau et jauge en gélule, en haut au centre ; elle descend quand le boss arrive. */
    private static void renderBoss(GuiGraphics g, Font font, HudPayload hud) {
        if (hud.boss().isEmpty()) {
            bossSince = 0;
            return;
        }
        HudPayload.Boss boss = hud.boss().get();
        long now = Util.getMillis();
        float health = boss.health() / 1000f;
        if (bossSince == 0) {
            bossSince = now;
            bossHealth = bossGhost = 0;
        }
        float t = (now - bossSince) / 1000f, step = Math.min(.1f, (now - bossLast) / 1000f);
        bossLast = now;
        // La jauge se remplit à l'arrivée, puis suit les PV ; la partie perdue s'efface plus lentement.
        if (t > .3f) bossHealth = Mth.approach(bossHealth, health, step * 1.6f);
        bossGhost = Math.max(bossHealth, bossGhost - step * .35f);
        int x = g.guiWidth() / 2 - 84, y = Math.round(-44 + 50 * Scenes.overshoot(t / .42f));
        ScenePayload.Mon mon = boss.mon();
        FairGui.gauge(g, x + 30, y + 17, 138, 9, bossHealth, bossGhost, 0xFFD07AF0, 0xFF9A3FD0, 0xFF64208F);
        FairGui.round(g, x, y, 36, 36, 10, FairGui.INK);
        FairGui.round(g, x + 1, y + 1, 34, 34, 9, mon.shiny() ? 0xFFFFD45A : FairGui.CREAM);
        PokeArt.of(mon).head(g, x + 2, y + 2, 8);
        FairGui.text(g, font, mon.name().getString(), x + 40, y + 6, FairGui.CREAM);
        String level = String.valueOf(mon.level());
        FairGui.text(g, font, level, x + 166 - font.width(level), y + 6, FairGui.YELLOW);
        if (mon.shiny()) FairGui.sprite(g, Sprite.SPARKLE, x + 27, y - 4);
    }

    // ---------------------------------------------------------------- repère au-dessus de la cible

    private static void renderTarget(GuiGraphics g, Minecraft mc, HudPayload.Target target, float partial) {
        Entity entity = mc.level == null ? null : mc.level.getEntity(target.entityId());
        // Trop loin pour être chargée chez le client : on se fie à la position envoyée chaque seconde.
        Vec3 at = entity == null ? new Vec3(target.x(), target.y() + 1.5, target.z())
                : entity.getPosition(partial).add(0, entity.getBbHeight() + 0.6, 0);
        int distance = (int) Math.round(at.distanceTo(mc.player.getEyePosition(partial)));
        boolean legendary = target.kind() == HudPayload.Target.LEGENDARY;
        String value = distance + " m";

        Vec3 rel = at.subtract(camera);
        Vector4f clip = VIEW.transform(new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1));
        float w = Math.max(0.01f, Math.abs(clip.w));
        int half = mc.font.width(value) / 2 + 2;
        int left = LEFT + half, right = g.guiWidth() - RIGHT - half;
        float px = (clip.x / w + 1) / 2 * g.guiWidth(), py = (1 - clip.y / w) / 2 * g.guiHeight() - 26;
        // Derrière nous : le repère va sur le bord du côté où il faut tourner.
        if (clip.w <= 0) px = clip.x < 0 ? -1 : g.guiWidth() + 1;
        int x = Mth.clamp(Math.round(px), left, right);
        int y = clip.w <= 0 ? g.guiHeight() / 2 - 40 : Mth.clamp(Math.round(py), TOP, g.guiHeight() - BOTTOM);
        y = Notices.below(x + half + 12, y - 11, 36) + 11;
        FairGui.sprite(g, Sprite.SPARKLE, x - 6, y);
        FairGui.centered(g, mc.font, value, x, y + 15, legendary ? FairGui.YELLOW : FairGui.CREAM);
        if (legendary) FairGui.centered(g, mc.font, target.name().getString(), x, y - 11, FairGui.YELLOW);
        if (px < left) arrow(g, x - half - 6, y + 9, -1);
        else if (px > right) arrow(g, x + half + 6, y + 9, 1);
    }

    /** Pointe de flèche cernée d'encre, vers la gauche (-1) ou la droite (1). */
    private static void arrow(GuiGraphics g, int x, int cy, int dir) {
        for (int border = 1; border >= 0; border--) {
            for (int i = -border; i < 5 + border; i++) {
                int reach = Math.max(0, 4 - i) + border;
                int cx = x + dir * i;
                if (i <= 4 + border) g.fill(cx, cy - reach, cx + 1, cy + reach + 1, border == 1 ? FairGui.INK : FairGui.YELLOW);
            }
        }
    }
}
