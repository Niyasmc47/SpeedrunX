package org.example.speedrunX.utils;

import org.bukkit.plugin.java.JavaPlugin;

/**
 * Typed, null-safe accessors for every config key used by the plugin.
 * Centralising config reads here means a single rename in config.yml only
 * requires a change in this file, nowhere else.
 */
public final class ConfigUtil {

    private ConfigUtil() {}

    // ── Countdown ──────────────────────────────────────────────────────────────
    public static int getCountdown(JavaPlugin p)         { return p.getConfig().getInt("countdown", 60); }

    // ── World ──────────────────────────────────────────────────────────────────
    // (no border — speedruns have unlimited world)
    public static boolean isRevealSeed(JavaPlugin p)     { return p.getConfig().getBoolean("world.reveal_seed", false); }

    // ── Rules ──────────────────────────────────────────────────────────────────
    public static boolean isAllowNether(JavaPlugin p)    { return p.getConfig().getBoolean("rules.allow_nether", true); }
    public static boolean isAllowEnd(JavaPlugin p)       { return p.getConfig().getBoolean("rules.allow_end", true); }
    public static boolean isKeepInventory(JavaPlugin p)  { return p.getConfig().getBoolean("rules.keep_inventory", false); }
    public static boolean isNaturalRegen(JavaPlugin p)   { return p.getConfig().getBoolean("rules.natural_regen", true); }
    public static boolean isPvp(JavaPlugin p)            { return p.getConfig().getBoolean("rules.pvp", false); }

    // ── Hardcore ───────────────────────────────────────────────────────────────
    public static boolean isHardcore(JavaPlugin p)       { return p.getConfig().getBoolean("hardcore.enabled", false); }
    public static boolean isEliminateOnDeath(JavaPlugin p){ return p.getConfig().getBoolean("hardcore.eliminate_on_death", true); }
    public static boolean isEndOnDeath(JavaPlugin p)     { return p.getConfig().getBoolean("hardcore.end_run_on_death", false); }

    // ── Team ───────────────────────────────────────────────────────────────────
    public static boolean isFriendlyFire(JavaPlugin p)   { return p.getConfig().getBoolean("team.friendly_fire", false); }

    // ── Performance ────────────────────────────────────────────────────────────
    public static int getMaxActiveRuns(JavaPlugin p)     { return p.getConfig().getInt("performance.max_active_runs", 3); }
    public static int getPreloadRadius(JavaPlugin p)     { return p.getConfig().getInt("performance.preload_radius", 300); }
    public static int getDeleteWorldAfter(JavaPlugin p)  { return p.getConfig().getInt("performance.delete_world_after", 30); }
    public static int getCacheRefreshSeconds(JavaPlugin p){ return p.getConfig().getInt("placeholders.cache_refresh_seconds", 60); }

    // ── Database ───────────────────────────────────────────────────────────────
    public static String getDbHost(JavaPlugin p)         { return p.getConfig().getString("database.host", "localhost"); }
    public static int    getDbPort(JavaPlugin p)         { return p.getConfig().getInt("database.port", 3306); }
    public static String getDbName(JavaPlugin p)         { return p.getConfig().getString("database.database", "speedrunx"); }
    public static String getDbUser(JavaPlugin p)         { return p.getConfig().getString("database.username", "root"); }
    public static String getDbPass(JavaPlugin p)         { return p.getConfig().getString("database.password", ""); }
}
