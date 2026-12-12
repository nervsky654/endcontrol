package ru.endcontrol;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;

/**
 * Сообщения на языке игрока: русский клиент видит русский текст, остальные - английский.
 * Язык берётся из настроек клиента, поэтому ставить мод игрокам не нужно.
 */
final class Messages {
    static Component blocked(ServerPlayer player) {
        return Component.literal(isRussian(player)
                ? "Портал в Энд отключён"
                : "The End portal is disabled");
    }

    static Component status(CommandSourceStack source, boolean enabled) {
        // Консоль сервера и командные блоки получают русский текст.
        ServerPlayer player = source.getPlayer();
        if (player == null || isRussian(player)) {
            return Component.literal(enabled ? "Портал в Энд ВКЛЮЧЁН" : "Портал в Энд ВЫКЛЮЧЕН");
        }
        return Component.literal(enabled ? "The End portal is ENABLED" : "The End portal is DISABLED");
    }

    private static boolean isRussian(ServerPlayer player) {
        String language = player.getLanguage().toLowerCase(Locale.ROOT);
        // rpr - дореволюционный русский
        return language.startsWith("ru_") || language.equals("rpr");
    }
}
