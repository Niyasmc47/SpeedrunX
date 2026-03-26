package org.example.speedrunX.managers;

import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.example.speedrunX.core.SpeedrunInstance;
import org.example.speedrunX.models.RunMode;
import org.example.speedrunX.models.RunPlayer;
import org.example.speedrunX.models.RunStatus;
import org.example.speedrunX.utils.ConfigUtil;
import org.example.speedrunX.utils.MessageUtil;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Central registry of all active SpeedrunInstances.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Enforcing max-run limits</li>
 *   <li>Creating and cancelling runs</li>
 *   <li>Ending runs (success or failure) and persisting results</li>
 *   <li>Tracking which instance each player belongs to</li>
 * </ul>
 */
public class InstanceManager {

    private final JavaPlugin plugin;
    private final DatabaseManager databaseManager;
    private final WorldManager    worldManager;

    // Set after construction to break the circular dependency
    private CountdownManager countdownManager;

    /** instanceId → SpeedrunInstance */
    private final Map<UUID, SpeedrunInstance> activeInstances = new ConcurrentHashMap<>();

    /** playerUuid → instanceId — kept even while player is offline (rejoin support) */
    private final Map<UUID, UUID> playerRunMap = new ConcurrentHashMap<>();

    // ─────────────────────────────────────────────────────────────────────────

    public InstanceManager(JavaPlugin plugin, DatabaseManager dbManager, WorldManager worldManager) {
        this.plugin          = plugin;
        this.databaseManager = dbManager;
        this.worldManager    = worldManager;
    }

    public void setCountdownManager(CountdownManager cm) {
        this.countdownManager = cm;
    }

    // ── Start a run ───────────────────────────────────────────────────────────

    /**
     * Validates limits, builds the {@link SpeedrunInstance}, and kicks off the
     * countdown. Called from the command handler on the main thread.
     */
    public void startRun(CommandSender sender, RunMode mode,
                         List<Player> players, Difficulty difficulty) {

        int maxRuns = ConfigUtil.getMaxActiveRuns(plugin);
        if (activeInstances.size() >= maxRuns) {
            MessageUtil.sendError(sender,
                    "Maximum active runs reached (" + maxRuns + "). Wait for one to finish.");
            return;
        }

        UUID instanceId  = UUID.randomUUID();
        long seed        = ThreadLocalRandom.current().nextLong();

        List<RunPlayer> runPlayers = new ArrayList<>();
        for (Player p : players) {
            runPlayers.add(new RunPlayer(p.getUniqueId(), p.getName()));
        }

        SpeedrunInstance instance =
                new SpeedrunInstance(instanceId, seed, mode, difficulty, runPlayers);

        activeInstances.put(instanceId, instance);
        players.forEach(p -> playerRunMap.put(p.getUniqueId(), instanceId));

        // Announce to all participants
        String playerList = players.stream()
                .map(Player::getName)
                .reduce((a, b) -> a + ", " + b)
                .orElse("");
        MessageUtil.broadcastToRun(instance,
                "§6[SpeedrunX] §eStarting a §a" + mode.name() + " §erun! Players: §f" + playerList);
        if (ConfigUtil.isRevealSeed(plugin)) {
            MessageUtil.broadcastToRun(instance,
                    "§6[SpeedrunX] §eSeed: §f" + seed + " §7| Difficulty: §f" + difficulty.name());
        } else {
            MessageUtil.broadcastToRun(instance,
                    "§6[SpeedrunX] §eDifficulty: §f" + difficulty.name());
        }

        countdownManager.beginCountdown(instance);
    }

    // ── End a run ─────────────────────────────────────────────────────────────

    /**
     * Finalises a run: sets status, broadcasts result, teleports players,
     * persists data to DB, and schedules world deletion.
     */
    public void endRun(UUID instanceId, RunStatus finalStatus) {
        SpeedrunInstance inst = activeInstances.remove(instanceId);
        if (inst == null) return;

        countdownManager.cancelCountdown(instanceId); // no-op if already started
        long now = System.currentTimeMillis();
        inst.setStatus(finalStatus);
        inst.setEndTime(now);

        // ── Broadcast result ──────────────────────────────────────────────────
        String header = finalStatus == RunStatus.FINISHED
                ? "§a§l✔ RUN COMPLETE!" : "§c§l✘ RUN FAILED!";
        MessageUtil.broadcastToRun(inst, "§6[SpeedrunX] " + header);

        if (inst.getStartTime() > 0) {
            long elapsed = now - inst.getStartTime();
            MessageUtil.broadcastToRun(inst,
                    "§6[SpeedrunX] §eTotal time: §f" + MessageUtil.formatDuration(elapsed));
        }

        // ── Teleport players back to lobby ────────────────────────────────────
        World lobby = Bukkit.getWorlds().get(0); // main overworld = lobby
        inst.getPlayers().forEach(rp -> {
            playerRunMap.remove(rp.getPlayerUuid());
            Player p = Bukkit.getPlayer(rp.getPlayerUuid());
            if (p != null && p.isOnline()) {
                p.setGameMode(GameMode.SURVIVAL);
                p.teleport(lobby.getSpawnLocation());
                p.sendMessage("§e[SpeedrunX] You have been returned to the lobby.");
            }
        });

        // ── Persist to DB (async chain: run → players → stats) ───────────────
        databaseManager.updateRun(inst).thenRunAsync(() -> {
            List<org.example.speedrunX.models.RunPlayer> players = inst.getPlayers();
            CompletableFuture<?>[] futures = players.stream()
                    .map(rp -> databaseManager.updateRunPlayer(instanceId.toString(), rp))
                    .toArray(CompletableFuture[]::new);
            CompletableFuture.allOf(futures).join();
        }).thenRunAsync(() -> databaseManager.upsertPlayerStats(inst));

        // ── Schedule world deletion ───────────────────────────────────────────
        int delayTicks = ConfigUtil.getDeleteWorldAfter(plugin) * 20;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            worldManager.unloadAndDeleteWorld(inst.getOverworldWorld());
            if (inst.getNetherWorld() != null) worldManager.unloadAndDeleteWorld(inst.getNetherWorld());
            if (inst.getEndWorld()    != null) worldManager.unloadAndDeleteWorld(inst.getEndWorld());
        }, delayTicks);
    }

    // ── Cancel a run (no DB record) ───────────────────────────────────────────

    public void cancelRun(UUID instanceId) {
        SpeedrunInstance inst = activeInstances.remove(instanceId);
        if (inst == null) return;

        countdownManager.cancelCountdown(instanceId);
        inst.getPlayers().forEach(rp -> playerRunMap.remove(rp.getPlayerUuid()));

        worldManager.unloadAndDeleteWorld(inst.getOverworldWorld());
        if (inst.getNetherWorld() != null) worldManager.unloadAndDeleteWorld(inst.getNetherWorld());
        if (inst.getEndWorld()    != null) worldManager.unloadAndDeleteWorld(inst.getEndWorld());
    }

    // ── Query helpers ─────────────────────────────────────────────────────────

    public Optional<SpeedrunInstance> getRunByPlayer(UUID playerUuid) {
        UUID instId = playerRunMap.get(playerUuid);
        if (instId == null) return Optional.empty();
        return Optional.ofNullable(activeInstances.get(instId));
    }

    public boolean isPlayerInRun(UUID playerUuid) {
        return playerRunMap.containsKey(playerUuid);
    }

    public Map<UUID, SpeedrunInstance> getActiveInstances() {
        return Collections.unmodifiableMap(activeInstances);
    }

    public DatabaseManager getDatabaseManager() { return databaseManager; }

    // ── Shutdown ──────────────────────────────────────────────────────────────

    /** Called from plugin onDisable: gracefully ends all active runs. */
    public void shutdown() {
        new HashSet<>(activeInstances.keySet())
                .forEach(id -> endRun(id, RunStatus.FAILED));
    }
}
