package org.example.speedrunX.utils;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.example.speedrunX.core.SpeedrunInstance;
import org.example.speedrunX.models.RunPlayer;

import java.util.concurrent.TimeUnit;

/**
 * Utility class for consistent chat messaging across the plugin.
 * All public methods are static; this class is not instantiable.
 */
public final class MessageUtil {

    private static final String PREFIX = "§6[SpeedrunX]§r ";

    private MessageUtil() {}

    // ── Delivery helpers ───────────────────────────────────────────────────────

    /** Send a message to every (online) player in the given run. */
    public static void broadcastToRun(SpeedrunInstance instance, String message) {
        for (RunPlayer rp : instance.getPlayers()) {
            Player p = org.bukkit.Bukkit.getPlayer(rp.getPlayerUuid());
            if (p != null && p.isOnline()) {
                p.sendMessage(message);
            }
        }
    }

    /** Informational (yellow) message with plugin prefix. */
    public static void sendInfo(CommandSender sender, String message) {
        sender.sendMessage(PREFIX + "§e" + message);
    }

    /** Error (red) message with plugin prefix. */
    public static void sendError(CommandSender sender, String message) {
        sender.sendMessage(PREFIX + "§c" + message);
    }

    /** Success (green) message with plugin prefix. */
    public static void sendSuccess(CommandSender sender, String message) {
        sender.sendMessage(PREFIX + "§a" + message);
    }

    // ── Formatting ─────────────────────────────────────────────────────────────

    /**
     * Converts a milliseconds duration into a human-readable string.
     * e.g. 3_723_000 → "1h 02m 03s"
     */
    public static String formatDuration(long millis) {
        long totalSeconds = millis / 1000;
        long hours   = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        if (hours > 0) {
            return String.format("%dh %02dm %02ds", hours, minutes, seconds);
        }
        return String.format("%dm %02ds", minutes, seconds);
    }
}
