package org.example.speedrunX.placeholders;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.example.speedrunX.managers.DatabaseManager;
import org.example.speedrunX.managers.InstanceManager;
import org.example.speedrunX.models.PlayerStats;
import org.example.speedrunX.models.TopPlayerEntry;
import org.example.speedrunX.utils.MessageUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * PlaceholderAPI expansion for SpeedrunX.
 *
 * <p>Since PAPI's {@code onRequest} is always called on the main thread,
 * this class maintains an in-memory cache that is refreshed asynchronously
 * every N seconds (configurable via {@code placeholders.cache_refresh_seconds}).
 *
 * <p>Placeholder identifier: {@code speedrunx}
 * Register with: {@code /papi ecloud download SpeedrunX} (if published),
 * or automatically on plugin startup when PAPI is present.
 */
public class SpeedrunXExpansion extends PlaceholderExpansion {

    private static final int TOP_SIZE   = 5;
    private static final String NA      = "N/A";
    private static final String LOADING = "...";

    private final JavaPlugin      plugin;
    private final DatabaseManager db;
    private final InstanceManager instanceManager;

    // ── Caches ────────────────────────────────────────────────────────────────

    /** Per-player stats cache: UUID → PlayerStats */
    private final Map<UUID, PlayerStats> statsCache = new ConcurrentHashMap<>();

    /** Global leaderboard cache (top 5 by wins). */
    private final List<TopPlayerEntry> leaderboard = new CopyOnWriteArrayList<>();

    /** Whether the initial cache population has completed. */
    private volatile boolean leaderboardReady = false;

    // ─────────────────────────────────────────────────────────────────────────

    public SpeedrunXExpansion(JavaPlugin plugin, DatabaseManager db,
                              InstanceManager instanceManager) {
        this.plugin          = plugin;
        this.db              = db;
        this.instanceManager = instanceManager;
    }

    // ── PlaceholderExpansion metadata ─────────────────────────────────────────

    @Override public @NotNull String getIdentifier() { return "speedrunx"; }
    @Override public @NotNull String getAuthor()     { return "SpeedrunX"; }
    @Override public @NotNull String getVersion()    { return plugin.getDescription().getVersion(); }
    @Override public boolean persist()               { return true; }
    @Override public boolean canRegister()           { return true; }

    // ── Cache refresh scheduler ───────────────────────────────────────────────

    /**
     * Starts the periodic cache refresh task.
     * Call this once after registering the expansion.
     */
    public void startRefreshTask(int intervalSeconds) {
        // Initial population
        refreshLeaderboard();

        new BukkitRunnable() {
            @Override
            public void run() {
                refreshLeaderboard();
                // Also refresh any online players already cached
                new ArrayList<>(statsCache.keySet()).forEach(SpeedrunXExpansion.this::refreshPlayer);
            }
        }.runTaskTimerAsynchronously(plugin, intervalSeconds * 20L, intervalSeconds * 20L);
    }

    private void refreshLeaderboard() {
        db.fetchTopPlayers(TOP_SIZE).thenAccept(results -> {
            leaderboard.clear();
            leaderboard.addAll(results);
            leaderboardReady = true;
        });
    }

    private void refreshPlayer(UUID uuid) {
        db.fetchPlayerStats(uuid).thenAccept(stats -> statsCache.put(uuid, stats));
    }

    // ── Placeholder resolution ────────────────────────────────────────────────

    @Override
    public @Nullable String onPlaceholderRequest(Player player, @NotNull String identifier) {

        // ── Server stats (no player context needed) ───────────────────────────
        if (identifier.equals("active_runs")) {
            return String.valueOf(instanceManager.getActiveInstances().size());
        }

        // ── Leaderboard ───────────────────────────────────────────────────────
        // Pattern: top_<rank>_<field>  e.g. top_1_name, top_2_wins, top_3_fastest
        if (identifier.startsWith("top_")) {
            return resolveLeaderboard(identifier);
        }

        // ── Per-player stats ──────────────────────────────────────────────────
        if (player == null) return NA;

        // Ensure player is cached; trigger async load on first request
        if (!statsCache.containsKey(player.getUniqueId())) {
            statsCache.put(player.getUniqueId(), PlayerStats.EMPTY); // prevent duplicate fetches
            refreshPlayer(player.getUniqueId());
            return LOADING; // show "..." briefly while first load happens
        }

        return resolvePlayerStat(statsCache.get(player.getUniqueId()), identifier);
    }

    // ── Leaderboard resolver ──────────────────────────────────────────────────

    private String resolveLeaderboard(String identifier) {
        if (!leaderboardReady) return LOADING;

        // top_<rank>_<field>
        String[] parts = identifier.split("_", 3);
        if (parts.length != 3) return NA;

        int rank;
        try {
            rank = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return NA;
        }

        if (rank < 1 || rank > TOP_SIZE) return NA;
        if (leaderboard.size() < rank) return NA; // not enough players yet

        TopPlayerEntry entry = leaderboard.get(rank - 1);
        return switch (parts[2]) {
            case "name"    -> entry.getName();
            case "wins"    -> String.valueOf(entry.getWins());
            case "fastest" -> entry.getFastestTime() != null
                    ? MessageUtil.formatDuration(entry.getFastestTime()) : NA;
            default -> NA;
        };
    }

    // ── Per-player stat resolver ──────────────────────────────────────────────

    private String resolvePlayerStat(PlayerStats stats, String identifier) {
        return switch (identifier) {
            case "runs"     -> String.valueOf(stats.getTotalRuns());
            case "wins"     -> String.valueOf(stats.getTotalWins());
            case "deaths"   -> String.valueOf(stats.getTotalDeaths());
            case "fastest"  -> stats.getFastestTime() != null
                    ? MessageUtil.formatDuration(stats.getFastestTime()) : NA;
            case "winrate"  -> stats.getWinRate() + "%";
            default         -> NA;
        };
    }
}
