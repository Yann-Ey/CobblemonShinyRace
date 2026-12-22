package io.github.yanney.cobblemonshinyrace.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.yanney.cobblemonshinyrace.config.RaceConfig;
import io.github.yanney.cobblemonshinyrace.game.ArenaStructure;
import io.github.yanney.cobblemonshinyrace.game.GameManager;
import io.github.yanney.cobblemonshinyrace.game.GameSetup;
import io.github.yanney.cobblemonshinyrace.game.MidDuel;
import io.github.yanney.cobblemonshinyrace.game.Show;
import io.github.yanney.cobblemonshinyrace.race.Finale;
import io.github.yanney.cobblemonshinyrace.race.FlashChallenge;
import io.github.yanney.cobblemonshinyrace.race.Race;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Pour tous : /shiny defis | sacrifice [numéro]
 * Opérateurs : /shiny menu | start [minutes] | stop
 * /shiny arena [now|build|save &lt;coin1&gt; &lt;coin2&gt;] | setarena
 * /shiny debug palier &lt;joueur&gt; &lt;0-5&gt; | eclair | legendaire | duel | seed &lt;graine&gt;   (tests et plan B en tournage)
 */
public final class RaceCommands {
    private RaceCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("shiny")
                // Pour tous les joueurs : leurs défis et le sacrifice
                .then(Commands.literal("defis").executes(ctx -> {
                    if (!running(ctx.getSource())) return 0;
                    Race.showChallenges(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("sacrifice")
                        .executes(ctx -> {
                            if (!running(ctx.getSource())) return 0;
                            Race.offerSacrifice(ctx.getSource().getPlayerOrException());
                            return 1;
                        })
                        .then(Commands.argument("numero", IntegerArgumentType.integer(1, 4)).executes(ctx -> {
                            if (!running(ctx.getSource())) return 0;
                            return Race.sacrifice(ctx.getSource().getPlayerOrException(),
                                    IntegerArgumentType.getInteger(ctx, "numero")) ? 1 : 0;
                        })))
                .then(admin("menu").executes(ctx -> {
                    GameSetup.open(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(admin("start")
                        .executes(ctx -> {
                            GameManager.start(ctx.getSource().getServer(), RaceConfig.get().game.defaultMinutes);
                            return 1;
                        })
                        .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 1440)).executes(ctx -> {
                            int minutes = IntegerArgumentType.getInteger(ctx, "minutes");
                            RaceConfig.GameSettings g = RaceConfig.get().game;
                            if (minutes < g.minMinutes || minutes > g.maxMinutes) {
                                ctx.getSource().sendSystemMessage(Component.translatable("game.cobblemonshinyrace.clamped",
                                        g.minMinutes, g.maxMinutes).withStyle(ChatFormatting.YELLOW));
                            }
                            GameManager.start(ctx.getSource().getServer(), minutes);
                            return 1;
                        })))
                .then(admin("resume").executes(ctx -> {
                    if (GameManager.resume(ctx.getSource().getServer())) return 1;
                    ctx.getSource().sendFailure(Component.translatable("game.cobblemonshinyrace.not_paused"));
                    return 0;
                }))
                .then(admin("stop").executes(ctx -> {
                    GameManager.stop(ctx.getSource().getServer(), true);
                    return 1;
                }))
                .then(admin("arena")
                        .executes(ctx -> {
                            GameManager.arenaCountdown(ctx.getSource().getServer());
                            return 1;
                        })
                        .then(Commands.literal("now").executes(ctx -> {
                            GameManager.endPhase(ctx.getSource().getServer());
                            return 1;
                        }))
                        .then(Commands.literal("save")
                                .then(Commands.argument("from", BlockPosArgument.blockPos())
                                        .then(Commands.argument("to", BlockPosArgument.blockPos()).executes(ctx -> {
                                            CommandSourceStack src = ctx.getSource();
                                            BlockPos from = BlockPosArgument.getLoadedBlockPos(ctx, "from");
                                            BlockPos to = BlockPosArgument.getLoadedBlockPos(ctx, "to");
                                            try {
                                                String size = ArenaStructure.save(src.getLevel(), from, to, src.getPosition());
                                                RaceConfig.get().game.arenaDimension = src.getLevel().dimension().location().toString();
                                                RaceConfig.save();
                                                src.sendSuccess(() -> Component.translatable("game.cobblemonshinyrace.arena.structure_saved",
                                                        size, ArenaStructure.file().getFileName().toString()), true);
                                                return 1;
                                            } catch (ArenaStructure.TooBigException e) {
                                                src.sendFailure(Component.translatable("game.cobblemonshinyrace.arena.too_big",
                                                        e.volume, ArenaStructure.MAX_VOLUME));
                                                return 0;
                                            } catch (Exception e) {
                                                src.sendFailure(Component.literal(String.valueOf(e.getMessage())));
                                                return 0;
                                            }
                                        }))))
                        .then(Commands.literal("build").executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            if (!ArenaStructure.prepare(src.getServer())) {
                                src.sendFailure(Component.translatable("game.cobblemonshinyrace.arena.no_structure",
                                        ArenaStructure.file().toAbsolutePath().normalize() + " / "
                                                + ArenaStructure.gambleFile().toAbsolutePath().normalize()));
                                return 0;
                            }
                            ServerPlayer p = src.getPlayer();
                            if (p != null) {
                                var spawn = ArenaStructure.preparedSpawn();
                                p.teleportTo(ArenaStructure.preparedLevel(), spawn.x, spawn.y, spawn.z, p.getYRot(), p.getXRot());
                            }
                            ArenaStructure.reset();
                            src.sendSuccess(() -> Component.translatable("game.cobblemonshinyrace.arena.built"), true);
                            return 1;
                        })))
                .then(admin("setarena").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    RaceConfig.GameSettings c = RaceConfig.get().game;
                    c.arenaDimension = p.level().dimension().location().toString();
                    c.arenaX = p.getX();
                    c.arenaY = p.getY();
                    c.arenaZ = p.getZ();
                    c.arenaSet = true;
                    RaceConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.translatable("game.cobblemonshinyrace.arena.saved",
                            String.format(java.util.Locale.ROOT, "%.0f %.0f %.0f", c.arenaX, c.arenaY, c.arenaZ)), true);
                    return 1;
                }))
                .then(admin("debug")
                        // Place un joueur à un palier : test rapide, ou reprise après un plantage.
                        .then(Commands.literal("palier")
                                .then(Commands.argument("joueur", EntityArgument.player())
                                        .then(Commands.argument("palier", IntegerArgumentType.integer(0, 5)).executes(ctx -> {
                                            if (!running(ctx.getSource())) return 0;
                                            Race.setTier(EntityArgument.getPlayer(ctx, "joueur"),
                                                    IntegerArgumentType.getInteger(ctx, "palier"));
                                            return 1;
                                        }))))
                        .then(Commands.literal("eclair").executes(ctx -> {
                            if (!running(ctx.getSource())) return 0;
                            FlashChallenge.start(ctx.getSource().getServer());
                            return 1;
                        }))
                        .then(Commands.literal("legendaire").executes(ctx -> {
                            if (!running(ctx.getSource())) return 0;
                            Finale.reset();
                            Finale.countdown(ctx.getSource().getServer(), 5);
                            return 1;
                        }))
                        .then(Commands.literal("duel").executes(ctx -> {
                            MidDuel.announce(ctx.getSource().getServer());
                            return 1;
                        }))
                        .then(Commands.literal("pantheon").executes(ctx -> {
                            Show.hall(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException());
                            return 1;
                        }))
                        .then(Commands.literal("seed")
                                .then(Commands.argument("graine", LongArgumentType.longArg()).executes(ctx -> {
                                    long seed = LongArgumentType.getLong(ctx, "graine");
                                    GameManager.forceSeed(seed);
                                    ctx.getSource().sendSuccess(() -> Component.translatable("debug.cobblemonshinyrace.seed", seed), true);
                                    return 1;
                                })))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return Commands.literal(name).requires(src -> src.hasPermission(2));
    }

    private static boolean running(CommandSourceStack src) {
        if (GameManager.isRunning()) return true;
        src.sendFailure(Component.translatable("game.cobblemonshinyrace.not_running"));
        return false;
    }
}
