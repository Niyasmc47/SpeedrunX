package org.example.speedrunX;

import org.bukkit.plugin.java.JavaPlugin;
import org.example.speedrunX.commands.SpeedrunXCommand;
import org.example.speedrunX.listeners.EntityDeathListener;
import org.example.speedrunX.listeners.PlayerConnectionListener;
import org.example.speedrunX.listeners.PlayerDeathListener;
import org.example.speedrunX.listeners.PlayerPortalListener;
import org.example.speedrunX.managers.CountdownManager;
import org.example.speedrunX.managers.DatabaseManager;
import org.example.speedrunX.managers.InstanceManager;
import org.example.speedrunX.managers.WorldManager;
import org.example.speedrunX.placeholders.SpeedrunXExpansion;
import org.example.speedrunX.utils.ConfigUtil;

/**
 * SpeedrunX — Paper plugin entry point.
 *
 * Wires together all managers and registers commands/listeners.
 * Database initialisation happens off the main thread to avoid blocking startup.
 */
public final class speedrunX extends JavaPlugin {

    private DatabaseManager databaseManager;
    private InstanceManager instanceManager;
    private CountdownManager countdownManager;

    @Override
    public void onEnable() {
        // ── Config ────────────────────────────────────────────────────────────
        saveDefaultConfig();

        // ── Managers ──────────────────────────────────────────────────────────
        databaseManager  = new DatabaseManager(this);
        WorldManager worldManager = new WorldManager(this);
        instanceManager  = new InstanceManager(this, databaseManager, worldManager);
        countdownManager = new CountdownManager(this, instanceManager, worldManager);

        // Break circular dependency: InstanceManager needs CountdownManager reference
        instanceManager.setCountdownManager(countdownManager);

        // ── Database (async) ──────────────────────────────────────────────────
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            databaseManager.init();   // non-throwing — logs warning on failure
            try {
                databaseManager.createTables();
                if (databaseManager.isConnected()) {
                    getLogger().info("Database connected and tables verified.");
                }
            } catch (Exception e) {
                getLogger().warning("Could not create DB tables: " + e.getMessage());
            }
        });

        // ── Commands ──────────────────────────────────────────────────────────
        SpeedrunXCommand cmdHandler = new SpeedrunXCommand(instanceManager);
        var cmd = getCommand("speedrunX");
        if (cmd != null) {
            cmd.setExecutor(cmdHandler);
            cmd.setTabCompleter(cmdHandler);
        }

        // ── Listeners ─────────────────────────────────────────────────────────
        var pm = getServer().getPluginManager();
        pm.registerEvents(new PlayerDeathListener(instanceManager, this),       this);
        pm.registerEvents(new PlayerPortalListener(instanceManager, this),      this);
        pm.registerEvents(new EntityDeathListener(instanceManager),             this);
        pm.registerEvents(new PlayerConnectionListener(instanceManager, countdownManager, this), this);

        // ── PlaceholderAPI (soft-depend) ───────────────────────────────────────
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            SpeedrunXExpansion expansion =
                    new SpeedrunXExpansion(this, databaseManager, instanceManager);
            expansion.register();
            expansion.startRefreshTask(ConfigUtil.getCacheRefreshSeconds(this));
            getLogger().info("PlaceholderAPI hooked — " + expansion.getPlaceholders().size()
                    + " placeholders registered.");
        } else {
            getLogger().info("PlaceholderAPI not found — placeholder support disabled.");
        }

        getLogger().info("SpeedrunX enabled! Ready to run.");
    }

    @Override
    public void onDisable() {
        if (instanceManager != null) {
            instanceManager.shutdown();   // ends all active runs gracefully
        }
        if (databaseManager != null) {
            databaseManager.close();      // closes HikariCP pool
        }
        getLogger().info("SpeedrunX disabled.");
    }
}
