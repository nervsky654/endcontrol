package ru.endcontrol;

import com.mojang.brigadier.arguments.BoolArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /end - показать состояние, /end true - включить портал, /end false - выключить. */
final class EndCommand {
    /** Уровень прав 2 - операторы (админы). */
    private static final int ADMIN_LEVEL = 2;

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("end")
                .requires(source -> source.hasPermission(ADMIN_LEVEL))
                .executes(context -> showStatus(context.getSource()))
                .then(Commands.argument("enabled", BoolArgumentType.bool())
                        .executes(context -> setEnabled(context.getSource(),
                                BoolArgumentType.getBool(context, "enabled")))));
    }

    private static int showStatus(CommandSourceStack source) {
        boolean enabled = EndState.get(source.getServer()).isEnabled();
        source.sendSuccess(() -> describe(enabled), false);
        return enabled ? 1 : 0;
    }

    private static int setEnabled(CommandSourceStack source, boolean enabled) {
        EndState.get(source.getServer()).setEnabled(enabled);
        // true: сообщить и остальным операторам
        source.sendSuccess(() -> describe(enabled), true);
        return 1;
    }

    private static Component describe(boolean enabled) {
        return Component.literal(enabled ? "Портал в Энд ВКЛЮЧЁН" : "Портал в Энд ВЫКЛЮЧЕН");
    }
}
