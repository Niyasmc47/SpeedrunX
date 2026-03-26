package org.example.speedrunX.managers;

import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.example.speedrunX.core.SpeedrunInstance;
import org.example.speedrunX.utils.ConfigUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Handles world creation, configuration, chunk pre-loading, and cleanup.
 *
 * <b>Threading notes</b>:
 * - {@link #createWorlds} must be called on the MAIN thread (Bukkit API requirement).
 * - {@link #unloadAndDeleteWorld} handles the unload on the main thread then
 *   deletes the folder asynchronously.
 */
public class WorldManager {

    private final JavaPlugin plugin;

    public WorldManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    // ── World Creation ────────────────────────────────────────────────────────

    /**
     * Creates the overworld, nether, and end worlds for the given instance.
     * Must be called on the <b>main thread</b>.
     *
     * @return true if all worlds were created successfully.
     */
    public boolean createWorlds(SpeedrunInstance inst) {
        try {
            String base = inst.getWorldName();
            long   seed = inst.getSeed();

            World overworld = new WorldCreator(base)
                    .seed(seed)
                    .environment(World.Environment.NORMAL)
                    .type(WorldType.NORMAL)
                    .createWorld();

            World nether = null;
            if (ConfigUtil.isAllowNether(plugin)) {
                nether = new WorldCreator(base + "_nether")
                        .seed(seed)
                        .environment(World.Environment.NETHER)
                        .createWorld();
            }

            World end = null;
            if (ConfigUtil.isAllowEnd(plugin)) {
                end = new WorldCreator(base + "_the_end")
                        .seed(seed)
                        .environment(World.Environment.THE_END)
                        .createWorld();
            }

            if (overworld == null) {
                plugin.getLogger().severe("[WorldManager] Failed to create overworld for " + base);
                return false;
            }

            inst.setOverworldWorld(overworld);
            inst.setNetherWorld(nether);
            inst.setEndWorld(end);
            return true;

        } catch (Exception e) {
            plugin.getLogger().severe("[WorldManager] Exception creating worlds: " + e.getMessage());
            return false;
        }
    }

    // ── World Settings ────────────────────────────────────────────────────────

    /**
     * Applies border, difficulty, gamerules, and PVP flag to the overworld
     * (and nether/end if present). Must be called on the main thread.
     */
    public void applyWorldSettings(SpeedrunInstance inst) {
        applyToWorld(inst.getOverworldWorld(), inst);
        if (inst.getNetherWorld() != null) applyToWorld(inst.getNetherWorld(), inst);
        if (inst.getEndWorld()    != null) applyToWorld(inst.getEndWorld(), inst);
    }

    private void applyToWorld(World world, SpeedrunInstance inst) {
        if (world == null) return;

        // Difficulty
        world.setDifficulty(inst.getDifficulty());

        // PVP toggle
        world.setPVP(ConfigUtil.isPvp(plugin));

        // Gamerules
        world.setGameRule(GameRule.KEEP_INVENTORY,       ConfigUtil.isKeepInventory(plugin));
        world.setGameRule(GameRule.NATURAL_REGENERATION, ConfigUtil.isNaturalRegen(plugin));
        // Instant respawn helps track deaths properly in hardcore mode
        world.setGameRule(GameRule.DO_IMMEDIATE_RESPAWN, ConfigUtil.isHardcore(plugin));
        // Prevent phantom spawns during short runs
        world.setGameRule(GameRule.DO_INSOMNIA, false);
    }

    // ── Chunk Preloading ──────────────────────────────────────────────────────

    /**
     * Gradually pre-loads chunks around 0,0 in the given world.
     * Loading is spread across multiple ticks (5 chunks per tick) to avoid
     * lag spikes during the countdown. The optional {@code onComplete}
     * callback fires on the main thread once all chunks are queued.
     */
    public void preloadChunks(World world, int radiusBlocks, Runnable onComplete) {
        if (world == null) {
            if (onComplete != null) Bukkit.getScheduler().runTask(plugin, onComplete);
            return;
        }

        int chunkRadius = Math.max(1, radiusBlocks / 16);
        List<int[]> coords = new ArrayList<>();
        for (int x = -chunkRadius; x <= chunkRadius; x++) {
            for (int z = -chunkRadius; z <= chunkRadius; z++) {
                coords.add(new int[]{x, z});
            }
        }

        final int BATCH = 5; // chunks per tick
        AtomicInteger index = new AtomicInteger(0);
        int total = coords.size();

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!Bukkit.getWorlds().contains(world)) {
                    cancel();
                    return;
                }

                int end = Math.min(index.get() + BATCH, total);
                while (index.get() < end) {
                    int[] c = coords.get(index.getAndIncrement());
                    // Paper async chunk load — does NOT block main thread
                    world.getChunkAtAsync(c[0], c[1]);
                }

                if (index.get() >= total) {
                    cancel();
                    if (onComplete != null) {
                        Bukkit.getScheduler().runTask(plugin, onComplete);
                    }
                }
            }
        }.runTaskTimer(plugin, 20L, 2L); // start 1s in, run every 2 ticks
    }

    // ── Cleanup ───────────────────────────────────────────────────────────────

    /**
     * Unloads the world on the main thread (without saving),
     * then deletes its folder asynchronously.
     */
    public void unloadAndDeleteWorld(World world) {
        if (world == null) return;
        String name = world.getName();

        Bukkit.getScheduler().runTask(plugin, () -> {
            // Kick anyone still in this world back to the default world
            World lobby = Bukkit.getWorlds().get(0);
            world.getPlayers().forEach(p -> p.teleport(lobby.getSpawnLocation()));

            boolean unloaded = Bukkit.unloadWorld(world, false /*don't save*/);
            if (!unloaded) {
                plugin.getLogger().warning("[WorldManager] Could not unload world: " + name);
            }

            // Delete folder on async thread
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                File folder = new File(Bukkit.getWorldContainer(), name);
                deleteRecursively(folder);
                plugin.getLogger().info("[WorldManager] Deleted world folder: " + name);
            });
        });
    }

    private void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        file.delete();
    }
}
