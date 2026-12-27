package com.pixelbreak.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.pixelbreak.data.PlayerPixelData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class PixelCommands {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // /pixelreset — resets broken blocks count to 0 (full native resolution)
        dispatcher.register(
                Commands.literal("pixelreset")
                        .requires(src -> src.getServer().isSingleplayer() || src.hasPermission(2))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerPixelData.setBlocksBroken(player, 0);
                            PlayerPixelData.syncToPlayer(player);
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("§a[Pixel Break] §fРазрешение сброшено до исходного (0 сломанных блоков)."),
                                    false
                            );
                            return 1;
                        })
        );

        // /pixelset <count> — sets broken blocks count manually
        dispatcher.register(
                Commands.literal("pixelset")
                        .requires(src -> src.getServer().isSingleplayer() || src.hasPermission(2))
                        .then(Commands.argument("count", IntegerArgumentType.integer(0, 100000))
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    int count = IntegerArgumentType.getInteger(ctx, "count");
                                    PlayerPixelData.setBlocksBroken(player, count);
                                    PlayerPixelData.syncToPlayer(player);
                                    ctx.getSource().sendSuccess(
                                            () -> Component.literal("§a[Pixel Break] §fСчётчик сломанных блоков установлен на: §e" + count),
                                            false
                                    );
                                    return 1;
                                }))
        );

        // /pixelstep <value> — sets how fast pixels grow per broken block (default 0.5)
        dispatcher.register(
                Commands.literal("pixelstep")
                        .requires(src -> src.getServer().isSingleplayer() || src.hasPermission(2))
                        .then(Commands.argument("step", DoubleArgumentType.doubleArg(
                                PlayerPixelData.MIN_PIXEL_STEP,
                                PlayerPixelData.MAX_PIXEL_STEP
                        )).executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            double step = DoubleArgumentType.getDouble(ctx, "step");
                            PlayerPixelData.setPixelStep(player, step);
                            PlayerPixelData.syncToPlayer(player);
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("§a[Pixel Break] §fШаг увеличения пикселей за 1 блок: §e" + step),
                                    false
                            );
                            return 1;
                        }))
        );

        // /pixelmode <full|world> — full pixelates world + hand + HUD; world pixelates only 3D world
        dispatcher.register(
                Commands.literal("pixelmode")
                        .then(Commands.literal("full").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerPixelData.setFullScreenMode(player, true);
                            PlayerPixelData.syncToPlayer(player);
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("§a[Pixel Break] §fРежим: §eвесь экран §7(мир + рука + интерфейс)."),
                                    false
                            );
                            return 1;
                        }))
                        .then(Commands.literal("world").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerPixelData.setFullScreenMode(player, false);
                            PlayerPixelData.syncToPlayer(player);
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("§a[Pixel Break] §fРежим: §eтолько мир §7(интерфейс остаётся чётким)."),
                                    false
                            );
                            return 1;
                        }))
        );

        // /pixelhud — toggles the compact resolution counter at the top of the screen
        dispatcher.register(
                Commands.literal("pixelhud")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            boolean next = !PlayerPixelData.isShowHud(player);
                            PlayerPixelData.setShowHud(player, next);
                            PlayerPixelData.syncToPlayer(player);
                            String stateText = next ? "включён" : "выключен";
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("§a[Pixel Break] §fИндикатор разрешения " + stateText + "."),
                                    false
                            );
                            return 1;
                        })
        );
    }
}
