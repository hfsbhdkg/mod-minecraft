package com.lettersurvival.command;

import com.lettersurvival.game.GameManager;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public class GameCommands {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("startgame")
                        .requires(src -> src.getServer().isSingleplayer() || src.hasPermission(2))
                        .executes(ctx -> {
                            CommandSourceStack source = ctx.getSource();
                            boolean started = GameManager.getInstance().startGame(source.getServer());
                            if (started) {
                                source.getServer().getPlayerList().broadcastSystemMessage(
                                        Component.literal("§a[Letter Survival] §fИгра началась! Каждую минуту будет выпадать случайная буква."),
                                        false
                                );
                                return 1;
                            } else {
                                source.sendFailure(Component.literal("§c[Letter Survival] Игра уже запущена! Используйте /endgame для остановки."));
                                return 0;
                            }
                        })
        );

        dispatcher.register(
                Commands.literal("endgame")
                        .requires(src -> src.getServer().isSingleplayer() || src.hasPermission(2))
                        .executes(ctx -> {
                            CommandSourceStack source = ctx.getSource();
                            boolean stopped = GameManager.getInstance().endGame(source.getServer());
                            if (stopped) {
                                source.getServer().getPlayerList().broadcastSystemMessage(
                                        Component.literal("§c[Letter Survival] §fИгра остановлена. Все исчезнувшие блоки восстановлены."),
                                        false
                                );
                                return 1;
                            } else {
                                source.sendFailure(Component.literal("§e[Letter Survival] Игра сейчас не запущена."));
                                return 0;
                            }
                        })
        );
    }
}
