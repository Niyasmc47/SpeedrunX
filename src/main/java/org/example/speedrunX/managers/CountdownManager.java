package org.example.speedrunX.managers;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.example.speedrunX.core.SpeedrunInstance;
import org.example.speedrunX.models.RunStatus;
import org.example.speedrunX.utils.ConfigUtil;
import org.example.speedrunX.utils.MessageUtil;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages the configurable countdown phase for each run.
 *
 * <p>During countdown:
 * <ol>
 *   <li>World creation is triggered on tick 0 (main thread).</li>
 *   <li>Chunks are preloaded gradually via {@link WorldManager#preloadChunks}.</li>
 *   <li>Players receive periodic broadcast messages.</li>
 *   <li>At t=0 the spawn chunk is async-loaded before players are teleported.</li>
 * </ol>
 */
public class CountdownManager {

    private final JavaPlugin      plugin;
    private final InstanceManager instanceManager;
    private final WorldManager    worldManager;

    /** instanceId → active countdown task */
    private final Map<UUID, BukkitTask> countdownTasks = new ConcurrentHashMap<>();

    // ─────────────────────────────────────────────────────────────────────────

    public CountdownManager(JavaPlugin plugin, InstanceManager instanceManager,
                            WorldManager worldManager) {
        this.plugin          = plugin;
        this.instanceManager = instanceManager;
        this.worldManager    = worldManager;
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Starts the countdown for a freshly created {@link SpeedrunInstance}.
     * Always called on the <b>main thread</b>.
     */
    public void beginCountdown(SpeedrunInstance instance) {
        int totalSeconds = ConfigUtil.getCountdown(plugin);

        // ── Step 1: Create all worlds synchronously on main thread ────────────
        boolean worldsOk = worldManager.createWorlds(instance);
        if (!worldsOk) {
            MessageUtil.broadcastToRun(instance,
                    "§c[SpeedrunX] World generation failed. Run cancelled.");
            instanceManager.cancelRun(instance.getInstanceId());
            return;
        }

        // ── Step 2: Apply settings ────────────────────────────────────────────
        worldManager.applyWorldSettings(instance);

        // ── Step 3: Begin chunk preloading (spread across countdown) ──────────
        int radius = ConfigUtil.getPreloadRadius(plugin);
        worldManager.preloadChunks(instance.getOverworldWorld(), radius, null);

        MessageUtil.broadcastToRun(instance,
                "§6[SpeedrunX] §eWorld ready! Run starts in §a" + totalSeconds + "§e seconds.");

        // ── Step 4: Countdown tick ────────────────────────────────────────────
        BukkitTask task = new BukkitRunnable() {
            int remaining = totalSeconds;

            @Override
            public void run() {
                // Safety guard
                if (instance.getStatus() != RunStatus.STARTING) {
                    cancel();
                    countdownTasks.remove(instance.getInstanceId());
                    return;
                }

                if (remaining <= 0) {
                    cancel();
                    countdownTasks.remove(instance.getInstanceId());
                    launchRun(instance);
                    return;
                }

                // Announce at key moments
                if (remaining == totalSeconds || remaining % 15 == 0
                        || (remaining <= 10 && remaining > 0)) {
                    MessageUtil.broadcastToRun(instance,
                            "§6[SpeedrunX] §eStarting in §c" + remaining + "§e second"
                                    + (remaining == 1 ? "" : "s") + "...");
                }
                remaining--;
            }
        }.runTaskTimer(plugin, 20L, 20L); // fires every second

        countdownTasks.put(instance.getInstanceId(), task);
    }

    /** Cancels a pending countdown task (no-op if countdown already ended). */
    public void cancelCountdown(UUID instanceId) {
        BukkitTask task = countdownTasks.remove(instanceId);
        if (task != null) task.cancel();
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Called when the countdown reaches zero.
     *
     * <p>Flow:
     * <ol>
     *   <li>Verify the world object exists.</li>
     *   <li>Get the world's natural spawn (Bukkit sets this per-seed during creation).</li>
     *   <li>Async-load the spawn chunk via Paper API — does NOT block the main thread.</li>
     *   <li>Once the chunk is confirmed loaded, teleport all online players and start the run.</li>
     * </ol>
     */
    private void launchRun(SpeedrunInstance instance) {
        org.bukkit.World world = instance.getOverworldWorld();
        if (world == null) {
            MessageUtil.broadcastToRun(instance,
                    "§c[SpeedrunX] World is unavailable. Run cancelled.");
            instanceManager.cancelRun(instance.getInstanceId());
            return;
        }

        MessageUtil.broadcastToRun(instance,
                "§6[SpeedrunX] §eLoading spawn, prepare yourselves...");

        // World's natural spawn — unique per seed, set by Bukkit when world was created
        Location spawnLoc = world.getSpawnLocation();

        // Paper async chunk load: resolves off main thread, callback fires back on main thread
        world.getChunkAtAsync(spawnLoc).thenAccept(chunk -> {

            // Run may have been cancelled while chunk was loading
            if (instance.getStatus() != RunStatus.STARTING) return;

            // Centre on the block, keep the Y that Bukkit calculated for this seed
            Location safeSpawn = world.getSpawnLocation().clone();
            safeSpawn.setX(safeSpawn.getBlockX() + 0.5);
            safeSpawn.setZ(safeSpawn.getBlockZ() + 0.5);

            long now = System.currentTimeMillis();

            instance.getPlayers().forEach(rp -> {
                rp.setJoinTime(now);
                org.bukkit.entity.Player p = Bukkit.getPlayer(rp.getPlayerUuid());
                if (p != null && p.isOnline()) {
                    p.teleport(safeSpawn);
                    p.sendMessage("§a§l[SpeedrunX] GO! Good luck!");
                } else {
                    // Offline — slot reserved, auto-tp on rejoin
                    plugin.getLogger().info("[SpeedrunX] Player " + rp.getPlayerName()
                            + " is offline at run start — slot reserved.");
                }
            });

            instance.setStatus(RunStatus.RUNNING);
            instance.setStartTime(now);

            if (ConfigUtil.isRevealSeed(plugin)) {
                MessageUtil.broadcastToRun(instance,
                        "§6[SpeedrunX] §aSeed: §f" + instance.getSeed());
            }

            // Persist run then players (FK order: run row must exist before player rows)
            instanceManager.getDatabaseManager()
                    .insertRun(instance)
                    .thenRunAsync(() -> instance.getPlayers().forEach(rp ->
                            instanceManager.getDatabaseManager()
                                    .insertRunPlayer(instance.getInstanceId().toString(), rp)));
        });
    }
}
