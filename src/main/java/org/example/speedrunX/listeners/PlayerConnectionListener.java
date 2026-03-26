package org.example.speedrunX.listeners;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.example.speedrunX.core.SpeedrunInstance;
import org.example.speedrunX.managers.CountdownManager;
import org.example.speedrunX.managers.InstanceManager;
import org.example.speedrunX.models.RunStatus;
import org.example.speedrunX.utils.MessageUtil;

/**
 * Handles player disconnect and reconnect behaviour.
 *
 * <ul>
 *   <li><b>STARTING</b>: if a player leaves during countdown, the run is cancelled.</li>
 *   <li><b>RUNNING</b>: the player's slot is kept alive; they can rejoin and will
 *       be teleported back into the run world automatically.</li>
 * </ul>
 */
public class PlayerConnectionListener implements Listener {

    private final InstanceManager  instanceManager;
    private final CountdownManager countdownManager;
    private final JavaPlugin       plugin;

    public PlayerConnectionListener(InstanceManager instanceManager,
                                    CountdownManager countdownManager,
                                    JavaPlugin plugin) {
        this.instanceManager  = instanceManager;
        this.countdownManager = countdownManager;
        this.plugin           = plugin;
    }

    // ── Quit ──────────────────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        instanceManager.getRunByPlayer(event.getPlayer().getUniqueId())
                .ifPresent(instance -> {
                    if (instance.getStatus() == RunStatus.STARTING) {
                        // Cancel the run — someone left before it started
                        MessageUtil.broadcastToRun(instance,
                                "§c[SpeedrunX] " + event.getPlayer().getName()
                                        + " left during countdown — run cancelled.");
                        instanceManager.cancelRun(instance.getInstanceId());

                    } else if (instance.getStatus() == RunStatus.RUNNING) {
                        // Slot reservation: just log the disconnect
                        MessageUtil.broadcastToRun(instance,
                                "§e[SpeedrunX] " + event.getPlayer().getName()
                                        + " disconnected. Their slot is reserved.");
                        plugin.getLogger().info("[SpeedrunX] " + event.getPlayer().getName()
                                + " disconnected mid-run. Slot reserved in instance "
                                + instance.getInstanceId());
                    }
                });
    }

    // ── Join / Rejoin ─────────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        org.bukkit.entity.Player player = event.getPlayer();

        instanceManager.getRunByPlayer(player.getUniqueId()).ifPresent(instance -> {
            if (instance.getStatus() != RunStatus.RUNNING) return;

            // Teleport back into the run world
            org.bukkit.World runWorld = instance.getOverworldWorld();
            if (runWorld == null) return;

            // Slight delay to let the client finish loading in
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.teleport(runWorld.getSpawnLocation().clone().add(0.5, 0, 0.5));
                    player.sendMessage("§a[SpeedrunX] Welcome back! You've been returned to your run.");
                    MessageUtil.broadcastToRun(instance,
                            "§a[SpeedrunX] " + player.getName() + " rejoined the run!");
                }
            }, 20L);
        });
    }
}
