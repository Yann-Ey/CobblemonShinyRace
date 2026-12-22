package io.github.yanney.cobblemonshinyrace.client;

import io.github.yanney.cobblemonshinyrace.network.CelebratePayload;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.component.FireworkExplosion;

import java.util.List;

/** Bouquet de feux d'artifice d'un passage de palier : cinq explosions dorées étalées sur deux secondes. */
final class Celebration {
    private static final int BURSTS = 5, EVERY_TICKS = 8;
    private static final IntList COLORS = IntList.of(0xFFD040, 0xFFF4B0, 0x60D8FF);
    private static final IntList FADE = IntList.of(0xFFFFFF);

    private static CelebratePayload at;
    private static int ticks;

    private Celebration() {}

    static void start(CelebratePayload payload) {
        at = payload;
        ticks = 0;
    }

    static void tick(Minecraft client) {
        if (at == null || client.level == null || client.player == null) return;
        if (ticks % EVERY_TICKS == 0) {
            var random = client.level.random;
            FireworkExplosion.Shape shape = random.nextBoolean() ? FireworkExplosion.Shape.STAR : FireworkExplosion.Shape.LARGE_BALL;
            client.level.createFireworks(at.x() + random.nextInt(9) - 4, at.y() + random.nextInt(5), at.z() + random.nextInt(9) - 4,
                    0, 0, 0, List.of(new FireworkExplosion(shape, COLORS, FADE, false, true)));
        }
        if (++ticks >= BURSTS * EVERY_TICKS) at = null;
    }
}
