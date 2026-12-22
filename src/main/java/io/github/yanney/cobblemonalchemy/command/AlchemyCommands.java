package io.github.yanney.cobblemonalchemy.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.game.ArenaStructure;
import io.github.yanney.cobblemonalchemy.game.GameManager;
import io.github.yanney.cobblemonalchemy.game.GameSetup;
import io.github.yanney.cobblemonalchemy.game.Hints;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /alchemy menu | start [minutes] | stop
 * /alchemy arena [now|build|save &lt;coin1&gt; &lt;coin2&gt;] | setarena
 * /alchemy debug element &lt;id&gt; | seed &lt;graine&gt;   (tests rapides et plan B en tournage)
 */
public final class AlchemyCommands {
    private AlchemyCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("alchemy")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("menu").executes(ctx -> {
                    GameSetup.open(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("start")
                        .executes(ctx -> {
                            GameManager.start(ctx.getSource().getServer(), AlchemyConfig.get().game.defaultMinutes);
                            return 1;
                        })
                        .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 1440)).executes(ctx -> {
                            int minutes = IntegerArgumentType.getInteger(ctx, "minutes");
                            AlchemyConfig.GameSettings g = AlchemyConfig.get().game;
                            if (minutes < g.minMinutes || minutes > g.maxMinutes) {
                                ctx.getSource().sendSystemMessage(Component.translatable("game.cobblemonalchemy.clamped",
                                        g.minMinutes, g.maxMinutes).withStyle(ChatFormatting.YELLOW));
                            }
                            GameManager.start(ctx.getSource().getServer(), minutes);
                            return 1;
                        })))
                .then(Commands.literal("resume").executes(ctx -> {
                    if (GameManager.resume(ctx.getSource().getServer())) return 1;
                    ctx.getSource().sendFailure(Component.translatable("game.cobblemonalchemy.not_paused"));
                    return 0;
                }))
                .then(Commands.literal("stop").executes(ctx -> {
                    GameManager.stop(ctx.getSource().getServer(), true);
                    return 1;
                }))
                .then(Commands.literal("arena")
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
                                                AlchemyConfig.get().game.arenaDimension = src.getLevel().dimension().location().toString();
                                                AlchemyConfig.save();
                                                src.sendSuccess(() -> Component.translatable("game.cobblemonalchemy.arena.structure_saved",
                                                        size, ArenaStructure.file().getFileName().toString()), true);
                                                return 1;
                                            } catch (ArenaStructure.TooBigException e) {
                                                src.sendFailure(Component.translatable("game.cobblemonalchemy.arena.too_big",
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
                                src.sendFailure(Component.translatable("game.cobblemonalchemy.arena.no_structure",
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
                            src.sendSuccess(() -> Component.translatable("game.cobblemonalchemy.arena.built"), true);
                            return 1;
                        })))
                .then(Commands.literal("setarena").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    AlchemyConfig.GameSettings c = AlchemyConfig.get().game;
                    c.arenaDimension = p.level().dimension().location().toString();
                    c.arenaX = p.getX();
                    c.arenaY = p.getY();
                    c.arenaZ = p.getZ();
                    c.arenaSet = true;
                    AlchemyConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.translatable("game.cobblemonalchemy.arena.saved",
                            String.format(java.util.Locale.ROOT, "%.0f %.0f %.0f", c.arenaX, c.arenaY, c.arenaZ)), true);
                    return 1;
                }))
                .then(Commands.literal("debug")
                        // Débloque un élément sans le chercher.
                        .then(Commands.literal("element")
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(RecipeBook.get().ids(), b))
                                        .executes(ctx -> {
                                            String id = StringArgumentType.getString(ctx, "id");
                                            RecipeBook.Element e = RecipeBook.get().element(id);
                                            if (e == null) {
                                                ctx.getSource().sendFailure(Component.translatable("debug.cobblemonalchemy.no_element", id));
                                                return 0;
                                            }
                                            Workshop.discover(ctx.getSource().getPlayerOrException(), id);
                                            ctx.getSource().sendSuccess(() -> Component.translatable("debug.cobblemonalchemy.element", e.name), false);
                                            return 1;
                                        })))
                        // Envoie un indice à chacun sans attendre.
                        .then(Commands.literal("hint").executes(ctx -> Hints.send(ctx.getSource().getServer())))
                        .then(Commands.literal("seed")
                                .then(Commands.argument("graine", LongArgumentType.longArg()).executes(ctx -> {
                                    long seed = LongArgumentType.getLong(ctx, "graine");
                                    GameManager.forceSeed(seed);
                                    ctx.getSource().sendSuccess(() -> Component.translatable("debug.cobblemonalchemy.seed", seed), true);
                                    return 1;
                                })))));
    }
}
