package org.example.speedrunX.managers;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.plugin.java.JavaPlugin;
import org.example.speedrunX.core.SpeedrunInstance;
import org.example.speedrunX.models.RunEvent;
import org.example.speedrunX.models.RunPlayer;
import org.example.speedrunX.utils.ConfigUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Manages all MySQL operations via a HikariCP connection pool.
 * Every public data method returns a CompletableFuture so callers
 * never block the main thread.
 */
public class DatabaseManager {

    private final JavaPlugin plugin;
    private HikariDataSource dataSource;
    private boolean connected = false;

    /** True when the pool is open and tables exist. */
    public boolean isConnected() { return connected; }

    public DatabaseManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    // ── Initialisation ────────────────────────────────────────────────────────

    /**
     * Builds the HikariCP pool. Call this from an async thread on startup.
     * Does NOT throw — on failure it logs a warning and leaves the plugin in
     * "no-database" mode where all write methods are silent no-ops.
     */
    public void init() {
        try {
            initInternal();
            connected = true;
        } catch (Exception e) {
            plugin.getLogger().warning("[SpeedrunX] Database unavailable: " + e.getMessage());
            plugin.getLogger().warning("[SpeedrunX] Running without database — stat tracking disabled.");
        }
    }

    private void initInternal() throws SQLException {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(String.format("jdbc:mysql://%s:%d/%s?useSSL=false&allowPublicKeyRetrieval=true",
                ConfigUtil.getDbHost(plugin),
                ConfigUtil.getDbPort(plugin),
                ConfigUtil.getDbName(plugin)));
        cfg.setUsername(ConfigUtil.getDbUser(plugin));
        cfg.setPassword(ConfigUtil.getDbPass(plugin));
        cfg.setDriverClassName("com.mysql.cj.jdbc.Driver");

        cfg.setMaximumPoolSize(10);
        cfg.setMinimumIdle(2);
        cfg.setConnectionTimeout(30_000);
        cfg.setIdleTimeout(600_000);
        cfg.setMaxLifetime(1_800_000);

        cfg.addDataSourceProperty("cachePrepStmts",          "true");
        cfg.addDataSourceProperty("prepStmtCacheSize",       "250");
        cfg.addDataSourceProperty("prepStmtCacheSqlLimit",   "2048");
        cfg.addDataSourceProperty("useServerPrepStmts",      "true");

        dataSource = new HikariDataSource(cfg);
    }

    /**
     * Creates all required tables if they don't exist yet.
     * Call after {@link #init()}, still on an async thread.
     * No-op when not connected.
     */
    public void createTables() throws SQLException {
        if (!connected) return;
        try (Connection conn = dataSource.getConnection();
             Statement  stmt = conn.createStatement()) {

            stmt.executeUpdate("""
                CREATE TABLE IF NOT EXISTS runs (
                    run_id                  VARCHAR(36)  NOT NULL PRIMARY KEY,
                    world_name              VARCHAR(64)  NOT NULL,
                    mode                    VARCHAR(10)  NOT NULL,
                    difficulty              VARCHAR(10)  NOT NULL,
                    seed                    BIGINT       NOT NULL,
                    hardcore_enabled        BOOLEAN      NOT NULL DEFAULT FALSE,
                    end_on_death            BOOLEAN      NOT NULL DEFAULT FALSE,
                    status                  VARCHAR(10)  NOT NULL,
                    start_time              BIGINT,
                    end_time                BIGINT,
                    first_death_time        BIGINT,
                    first_nether_entry_time BIGINT,
                    first_end_entry_time    BIGINT,
                    dragon_kill_time        BIGINT
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """);

            stmt.executeUpdate("""
                CREATE TABLE IF NOT EXISTS run_players (
                    id                  INT          NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    run_id              VARCHAR(36)  NOT NULL,
                    player_uuid         VARCHAR(36)  NOT NULL,
                    player_name         VARCHAR(16)  NOT NULL,
                    join_time           BIGINT,
                    death_time          BIGINT,
                    nether_entry_time   BIGINT,
                    end_entry_time      BIGINT,
                    is_alive            BOOLEAN      NOT NULL DEFAULT TRUE,
                    is_winner           BOOLEAN      NOT NULL DEFAULT FALSE,
                    FOREIGN KEY (run_id) REFERENCES runs(run_id) ON DELETE CASCADE
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """);

            stmt.executeUpdate("""
                CREATE TABLE IF NOT EXISTS run_events (
                    event_id    INT          NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    run_id      VARCHAR(36)  NOT NULL,
                    event_type  VARCHAR(64)  NOT NULL,
                    player_uuid VARCHAR(36),
                    timestamp   BIGINT       NOT NULL,
                    extra_data  TEXT,
                    FOREIGN KEY (run_id) REFERENCES runs(run_id) ON DELETE CASCADE
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """);

            stmt.executeUpdate("""
                CREATE TABLE IF NOT EXISTS player_stats (
                    player_uuid  VARCHAR(36) NOT NULL PRIMARY KEY,
                    player_name  VARCHAR(16) NOT NULL,
                    total_runs   INT         NOT NULL DEFAULT 0,
                    total_wins   INT         NOT NULL DEFAULT 0,
                    fastest_time BIGINT,
                    average_time BIGINT,
                    total_deaths INT         NOT NULL DEFAULT 0
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """);
        }
    }

    // ── Async wrappers ─────────────────────────────────────────────────────────

    private CompletableFuture<Void> async(ThrowingRunnable task) {
        return CompletableFuture.runAsync(() -> {
            try {
                task.run();
            } catch (Exception e) {
                plugin.getLogger().severe("[DB] Error: " + e.getMessage());
            }
        });
    }

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Exception;
    }

    // ── Runs ──────────────────────────────────────────────────────────────────

    public CompletableFuture<Void> insertRun(SpeedrunInstance inst) {
        if (!connected) return CompletableFuture.completedFuture(null);
        return async(() -> {
            String sql = """
                INSERT INTO runs
                    (run_id, world_name, mode, difficulty, seed,
                     hardcore_enabled, end_on_death, status,
                     start_time)
                VALUES (?,?,?,?,?,?,?,?,?)
            """;
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1,  inst.getInstanceId().toString());
                ps.setString(2,  inst.getWorldName());
                ps.setString(3,  inst.getMode().name());
                ps.setString(4,  inst.getDifficulty().name());
                ps.setLong(5,    inst.getSeed());
                ps.setBoolean(6, ConfigUtil.isHardcore(plugin));
                ps.setBoolean(7, ConfigUtil.isEndOnDeath(plugin));
                ps.setString(8,  inst.getStatus().name());
                ps.setLong(9,    inst.getStartTime());
                ps.executeUpdate();
            }
        });
    }

    public CompletableFuture<Void> updateRun(SpeedrunInstance inst) {
        if (!connected) return CompletableFuture.completedFuture(null);
        return async(() -> {
            String sql = """
                UPDATE runs SET
                    status = ?, end_time = ?,
                    first_death_time = ?, first_nether_entry_time = ?,
                    first_end_entry_time = ?, dragon_kill_time = ?
                WHERE run_id = ?
            """;
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, inst.getStatus().name());
                setNullableLong(ps, 2, inst.getEndTime());
                setNullableLong(ps, 3, inst.getFirstDeathTime());
                setNullableLong(ps, 4, inst.getFirstNetherEntryTime());
                setNullableLong(ps, 5, inst.getFirstEndEntryTime());
                setNullableLong(ps, 6, inst.getDragonKillTime());
                ps.setString(7, inst.getInstanceId().toString());
                ps.executeUpdate();
            }
        });
    }

    // ── Run Players ───────────────────────────────────────────────────────────

    public CompletableFuture<Void> insertRunPlayer(String runId, RunPlayer rp) {
        if (!connected) return CompletableFuture.completedFuture(null);
        return async(() -> {
            String sql = """
                INSERT INTO run_players
                    (run_id, player_uuid, player_name, join_time, is_alive, is_winner)
                VALUES (?,?,?,?,?,?)
            """;
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1,  runId);
                ps.setString(2,  rp.getPlayerUuid().toString());
                ps.setString(3,  rp.getPlayerName());
                ps.setLong(4,    rp.getJoinTime());
                ps.setBoolean(5, rp.isAlive());
                ps.setBoolean(6, rp.isWinner());
                ps.executeUpdate();
            }
        });
    }

    public CompletableFuture<Void> updateRunPlayer(String runId, RunPlayer rp) {
        if (!connected || rp == null) return CompletableFuture.completedFuture(null);
        return async(() -> {
            String sql = """
                UPDATE run_players SET
                    death_time = ?, nether_entry_time = ?,
                    end_entry_time = ?, is_alive = ?, is_winner = ?
                WHERE run_id = ? AND player_uuid = ?
            """;
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                setNullableLong(ps, 1, rp.getDeathTime());
                setNullableLong(ps, 2, rp.getNetherEntryTime());
                setNullableLong(ps, 3, rp.getEndEntryTime());
                ps.setBoolean(4, rp.isAlive());
                ps.setBoolean(5, rp.isWinner());
                ps.setString(6, runId);
                ps.setString(7, rp.getPlayerUuid().toString());
                ps.executeUpdate();
            }
        });
    }

    // ── Events ────────────────────────────────────────────────────────────────

    public CompletableFuture<Void> insertEvent(RunEvent event) {
        if (!connected) return CompletableFuture.completedFuture(null);
        return async(() -> {
            String sql = """
                INSERT INTO run_events (run_id, event_type, player_uuid, timestamp, extra_data)
                VALUES (?,?,?,?,?)
            """;
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, event.getRunId());
                ps.setString(2, event.getEventType());
                if (event.getPlayerUuid() != null) {
                    ps.setString(3, event.getPlayerUuid().toString());
                } else {
                    ps.setNull(3, Types.VARCHAR);
                }
                ps.setLong(4,   event.getTimestamp());
                ps.setString(5, event.getExtraData());
                ps.executeUpdate();
            }
        });
    }

    // ── Player Stats (upsert) ─────────────────────────────────────────────────

    public CompletableFuture<Void> upsertPlayerStats(SpeedrunInstance inst) {
        if (!connected) return CompletableFuture.completedFuture(null);
        return async(() -> {
            long duration = inst.getEndTime() != null
                    ? inst.getEndTime() - inst.getStartTime() : 0L;
            boolean success = inst.getStatus() == org.example.speedrunX.models.RunStatus.FINISHED;

            String sql = """
                INSERT INTO player_stats
                    (player_uuid, player_name, total_runs, total_wins,
                     fastest_time, average_time, total_deaths)
                VALUES (?,?,1,?,?,?,?)
                ON DUPLICATE KEY UPDATE
                    player_name   = VALUES(player_name),
                    total_runs    = total_runs + 1,
                    total_wins    = total_wins + VALUES(total_wins),
                    fastest_time  = IF(VALUES(total_wins) = 1 AND
                                       (fastest_time IS NULL OR VALUES(fastest_time) < fastest_time),
                                       VALUES(fastest_time), fastest_time),
                    average_time  = (average_time * (total_runs) + VALUES(average_time)) / (total_runs + 1),
                    total_deaths  = total_deaths + VALUES(total_deaths)
            """;
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {

                for (org.example.speedrunX.models.RunPlayer rp : inst.getPlayers()) {
                    int deaths = rp.getDeathTime() != null ? 1 : 0;
                    ps.setString(1, rp.getPlayerUuid().toString());
                    ps.setString(2, rp.getPlayerName());
                    ps.setInt(3,    success && rp.isWinner() ? 1 : 0);
                    if (success) { ps.setLong(4, duration); } else { ps.setNull(4, Types.BIGINT); }
                    ps.setLong(5,   duration);
                    ps.setInt(6,    deaths);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    // ── Placeholder Reads ─────────────────────────────────────────────────────

    /**
     * Fetches a single player's aggregate stats from player_stats.
     * Returns {@link org.example.speedrunX.models.PlayerStats#EMPTY} when not connected or no data.
     */
    public CompletableFuture<org.example.speedrunX.models.PlayerStats> fetchPlayerStats(UUID uuid) {
        if (!connected) return CompletableFuture.completedFuture(
                org.example.speedrunX.models.PlayerStats.EMPTY);
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT total_runs, total_wins, total_deaths, fastest_time, average_time "
                    + "FROM player_stats WHERE player_uuid = ?";
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        long fastest = rs.getLong("fastest_time");
                        long average = rs.getLong("average_time");
                        return new org.example.speedrunX.models.PlayerStats(
                                rs.getInt("total_runs"),
                                rs.getInt("total_wins"),
                                rs.getInt("total_deaths"),
                                rs.wasNull() ? null : fastest,
                                rs.wasNull() ? null : average);
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().warning("[DB] fetchPlayerStats error: " + e.getMessage());
            }
            return org.example.speedrunX.models.PlayerStats.EMPTY;
        });
    }

    /**
     * Fetches the top {@code limit} players ordered by wins desc, fastest_time asc.
     */
    public CompletableFuture<List<org.example.speedrunX.models.TopPlayerEntry>> fetchTopPlayers(int limit) {
        List<org.example.speedrunX.models.TopPlayerEntry> empty = new ArrayList<>();
        if (!connected) return CompletableFuture.completedFuture(empty);
        return CompletableFuture.supplyAsync(() -> {
            List<org.example.speedrunX.models.TopPlayerEntry> results = new ArrayList<>();
            String sql = "SELECT player_name, total_wins, fastest_time FROM player_stats "
                    + "ORDER BY total_wins DESC, fastest_time ASC LIMIT ?";
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        long ft = rs.getLong("fastest_time");
                        results.add(new org.example.speedrunX.models.TopPlayerEntry(
                                rs.getString("player_name"),
                                rs.getInt("total_wins"),
                                rs.wasNull() ? null : ft));
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().warning("[DB] fetchTopPlayers error: " + e.getMessage());
            }
            return results;
        });
    }

    // ── Shutdown ──────────────────────────────────────────────────────────────

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            plugin.getLogger().info("[DB] Connection pool closed.");
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void setNullableLong(PreparedStatement ps, int idx, Long value) throws SQLException {
        if (value != null) { ps.setLong(idx, value); }
        else               { ps.setNull(idx, Types.BIGINT); }
    }
}
