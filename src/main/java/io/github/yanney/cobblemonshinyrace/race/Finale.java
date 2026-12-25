package io.github.yanney.cobblemonshinyrace.race;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.gson.JsonObject;
import io.github.yanney.cobblemonshinyrace.CobblemonShinyRace;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.game.Show;
import io.github.yanney.cobblemonshinyrace.network.NoticePayload;
import io.github.yanney.cobblemonshinyrace.game.ArenaZone;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Le final : le premier joueur à 100 % déclenche un légendaire shiny, qui apparaît à mi-chemin entre les joueurs.
 * Le premier qui le capture le garde. Ensuite il reste quelques minutes pour finir son équipe avant le stade.
 */
public final class Finale {
    private enum State { WAITING, COUNTDOWN, ALIVE, OVER }

    /** Le légendaire est ramené à son point d'apparition s'il s'en éloigne sans joueur à proximité. */
    private static final double LEASH = 24, PLAYER_NEAR = 64;
    private static final int GRACE_TICKS = 100;
    /** Marque du légendaire de la partie, gardée avec lui dans le monde. */
    private static final String TAG = "cobblemonshinyrace_finale";
    /** Partie coupée pendant la chasse : le légendaire revient 30 s après la reprise. */
    private static final int RESPAWN_TICKS = 600;

    private static State state = State.WAITING;
    private static int ticks;
    private static int goneTicks;
    private static PokemonEntity legendary;
    private static ServerLevel level;
    private static Vec3 home;

    private Finale() {}

    /** Un légendaire resté dans le monde après un plantage est retiré : la reprise en fait venir un nouveau. */
    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!entity.getTags().contains(TAG) || legendary != null && entity.getUUID().equals(legendary.getUUID())) return;
            MinecraftServer server = world.getServer();
            server.tell(new TickTask(server.getTickCount(), entity::discard));
        });
    }

    public static JsonObject save() {
        JsonObject o = new JsonObject();
        o.addProperty("state", state.name());
        o.addProperty("ticks", ticks);
        if (home != null) {
            o.addProperty("level", level.dimension().location().toString());
            o.addProperty("x", home.x);
            o.addProperty("z", home.z);
        }
        return o;
    }

    public static void load(MinecraftServer server, JsonObject saved) {
        reset();
        state = State.valueOf(saved.get("state").getAsString());
        ticks = saved.get("ticks").getAsInt();
        if (state == State.ALIVE) {
            state = State.COUNTDOWN;
            ticks = RESPAWN_TICKS;
        }
        if (!saved.has("level")) return;
        // Après un plantage, la zone du légendaire est encore gardée chargée.
        level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(saved.get("level").getAsString())));
        home = new Vec3(saved.get("x").getAsDouble(), 0, saved.get("z").getAsDouble());
        release();
    }

    /** Fin ou début de partie : retire le légendaire resté en jeu et libère les zones gardées chargées. */
    public static void reset() {
        if (legendary != null && !legendary.isRemoved() && legendary.getOwnerUUID() == null) legendary.discard();
        release();
        legendary = null;
        state = State.WAITING;
        goneTicks = 0;
    }

    public static boolean started() {
        return state != State.WAITING;
    }

    /** Secondes avant l'apparition du légendaire, ou -1. */
    public static int secondsUntilSpawn() {
        return state == State.COUNTDOWN ? ticks / 20 : -1;
    }

    /** Le légendaire à montrer sur la flèche, ou null. */
    public static PokemonEntity target() {
        return state == State.ALIVE && legendary != null && !legendary.isRemoved() ? legendary : null;
    }

    /** Un joueur vient d'atteindre 100 %. Seul le premier a la Master Ball et lance le compte à rebours. */
    static void onFullChance(ServerPlayer p) {
        RaceConfig.TwistSettings cfg = RaceConfig.get().twists;
        if (state != State.WAITING) return;
        if (cfg.masterBall) {
            BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("cobblemon", "master_ball"))
                    .ifPresent(item -> p.getInventory().placeItemBackInInventory(new ItemStack(item)));
            p.server.saveEverything(true, false, false); // cette Ball est unique : une coupure ne doit pas la perdre
        }
        Show.notice(p, Component.translatable("notice.cobblemonshinyrace.first"), Component.translatable(cfg.masterBall ? "finale.cobblemonshinyrace.first_ball" : "finale.cobblemonshinyrace.first",
                p.getDisplayName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        if (cfg.legendary) countdown(p.getServer(), cfg.legendaryDelaySeconds);
        else over(p.getServer());
    }

    /** Lance le compte à rebours du légendaire (premier 100 %, fin de partie proche ou commande). */
    public static void countdown(MinecraftServer server, int seconds) {
        state = State.COUNTDOWN;
        ticks = seconds * 20;
        Show.notice(server, NoticePayload.STAR, Component.translatable("notice.cobblemonshinyrace.countdown", seconds),
                Component.translatable("finale.cobblemonshinyrace.countdown", seconds).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    public static void tick(MinecraftServer server) {
        RaceConfig.TwistSettings cfg = RaceConfig.get().twists;
        switch (state) {
            case WAITING -> {
                // Sur une partie très courte, on attend au moins la moitié du temps.
                long latest = Math.min(cfg.legendaryLatestMinutes * 60L, GameManager.totalSeconds() / 2);
                if (cfg.legendary && GameManager.secondsLeft() <= latest) countdown(server, 30);
            }
            case COUNTDOWN -> {
                if (--ticks <= 0) spawn(server);
            }
            case ALIVE -> watch(server);
            case OVER -> {}
        }
    }

    private static void spawn(MinecraftServer server) {
        RaceConfig.TwistSettings cfg = RaceConfig.get().twists;
        List<ServerPlayer> players = racers(server);
        if (players.isEmpty()) return;
        level = arenaLevel(server, players);
        BlockPos pos = ground(level, middle(players));
        home = Vec3.atBottomCenterOf(pos);
        String species = cfg.legendaries.get(GameManager.random().nextInt(cfg.legendaries.size()));
        try {
            legendary = PokemonProperties.Companion.parse(species + " level=" + cfg.legendaryLevel + " shiny=yes").createEntity(level);
        } catch (Exception e) {
            CobblemonShinyRace.LOGGER.error("Légendaire inconnu dans la config : {}", species, e);
            over(server);
            return;
        }
        force(true);
        legendary.getPokemon().setShiny(true);
        legendary.setPersistenceRequired();
        legendary.moveTo(home.x, home.y, home.z, 0f, 0f);
        legendary.addTag(TAG);
        level.addFreshEntity(legendary);
        state = State.ALIVE;
        goneTicks = 0;
        Component name = legendary.getPokemon().getSpecies().getTranslatedName();
        CobblemonShinyRace.LOGGER.info("Légendaire shiny {} en {}", species, pos.toShortString());
        Show.boss(server, legendary.getPokemon(),
                Component.translatable("finale.cobblemonshinyrace.title", name).withStyle(ChatFormatting.LIGHT_PURPLE),
                Component.translatable("finale.cobblemonshinyrace.subtitle"));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.MASTER, 0.8f, 1.2f);
        }
        Show.notice(server, NoticePayload.STAR, Component.translatable("notice.cobblemonshinyrace.legendary", name),
                Component.translatable("finale.cobblemonshinyrace.spawned", name, pos.getX(), pos.getY(), pos.getZ())
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
    }

    private static List<ServerPlayer> racers(MinecraftServer server) {
        List<ServerPlayer> list = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!p.isSpectator()) list.add(p);
        return list;
    }

    /** Dimension du légendaire : celle des joueurs s'ils sont ensemble (hors Nether, plafonné), sinon la surface. */
    private static ServerLevel arenaLevel(MinecraftServer server, List<ServerPlayer> players) {
        ServerLevel first = players.get(0).serverLevel();
        boolean together = players.stream().allMatch(p -> p.serverLevel() == first);
        return together && first.dimension() != Level.NETHER ? first : server.overworld();
    }

    /** Point à mi-chemin des joueurs présents dans la dimension choisie ; en solo, à distance du joueur. */
    private static BlockPos middle(List<ServerPlayer> players) {
        List<ServerPlayer> here = players.stream().filter(p -> p.serverLevel() == level).toList();
        if (here.isEmpty()) return level.getSharedSpawnPos();
        double x = 0, z = 0;
        for (ServerPlayer p : here) {
            x += p.getX() / here.size();
            z += p.getZ() / here.size();
        }
        if (here.size() == 1) {
            double angle = GameManager.random().nextDouble() * Math.PI * 2;
            x += Math.cos(angle) * RaceConfig.get().twists.soloLegendaryDistance;
            z += Math.sin(angle) * RaceConfig.get().twists.soloLegendaryDistance;
        }
        return BlockPos.containing(x, 0, z);
    }

    /** Sol le plus proche du point voulu, en évitant l'eau et la lave si possible. */
    private static BlockPos ground(ServerLevel level, BlockPos around) {
        BlockPos best = null;
        for (int radius = 0; radius <= 48; radius += 16) {
            for (int dx = -radius; dx <= radius; dx += 16) {
                for (int dz = -radius; dz <= radius; dz += 16) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    int x = around.getX() + dx, z = around.getZ() + dz;
                    level.getChunk(x >> 4, z >> 4);
                    BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                    // Le stade est peut-être déjà collé au-dessus : jamais sur son toit.
                    Vec3 under = ArenaZone.groundUnder(level, pos);
                    if (under != null) return BlockPos.containing(under);
                    if (best == null) best = pos;
                    if (level.getFluidState(pos.below()).isEmpty()) return pos;
                }
            }
        }
        return best;
    }

    private static void watch(MinecraftServer server) {
        if (!legendary.isRemoved()) {
            goneTicks = 0;
            if (server.getTickCount() % 10 == 0) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (p.serverLevel() == level) ShinySpotter.beam(p, legendary);
                }
            }
            boolean alone = level.getNearestPlayer(legendary, PLAYER_NEAR) == null;
            if (alone && !legendary.isBattling() && legendary.position().distanceTo(home) > LEASH) {
                legendary.teleportTo(home.x, home.y, home.z);
            }
            return;
        }
        var reason = legendary.getRemovalReason();
        if (reason != null && reason.shouldSave()) {
            if (level.getEntity(legendary.getUUID()) instanceof PokemonEntity back) legendary = back;
            return;
        }
        if (++goneTicks < GRACE_TICKS) return;
        Show.notice(server, NoticePayload.STAR, Component.translatable("notice.cobblemonshinyrace.lost",
                legendary.getPokemon().getSpecies().getTranslatedName()), Component.translatable("finale.cobblemonshinyrace.lost", legendary.getPokemon().getSpecies().getTranslatedName())
                .withStyle(ChatFormatting.RED));
        over(server);
    }

    static void onCaptured(Pokemon pokemon, ServerPlayer player) {
        if (state != State.ALIVE || !pokemon.getUuid().equals(legendary.getPokemon().getUuid())) return;
        Component name = pokemon.getSpecies().getTranslatedName();
        for (ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
            Show.sign(p, player.getDisplayName().copy().withStyle(ChatFormatting.GOLD),
                    Component.translatable("finale.cobblemonshinyrace.captured", name));
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
        }
        over(player.getServer());
    }

    /** Le légendaire n'est plus à prendre : dernières minutes de préparation. */
    private static void over(MinecraftServer server) {
        state = State.OVER;
        release();
        int minutes = RaceConfig.get().twists.prepMinutes;
        if (GameManager.shortenTo(minutes * 60L)) {
            Show.notice(server, NoticePayload.BALL, Component.translatable("game.cobblemonshinyrace.warning", minutes),
                    Component.translatable("finale.cobblemonshinyrace.prep", minutes).withStyle(ChatFormatting.YELLOW));
        }
    }

    /** Garde chargée la zone du légendaire, même loin des joueurs. */
    private static void force(boolean on) {
        ChunkPos c = new ChunkPos(BlockPos.containing(home));
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setChunkForced(c.x + dx, c.z + dz, on);
    }

    private static void release() {
        if (level == null || home == null) return;
        force(false);
        home = null;
    }
}
