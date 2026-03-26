package org.example.speedrunX.listeners;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.example.speedrunX.core.SpeedrunInstance;
import org.example.speedrunX.managers.InstanceManager;
import org.example.speedrunX.models.RunEvent;
import org.example.speedrunX.models.RunStatus;
import org.example.speedrunX.utils.ConfigUtil;
import org.example.speedrunX.utils.MessageUtil;

/**
 * Tracks player deaths inside an active run.
 * Applies hardcore elimination / run-end logic when configured.
 */
public class PlayerDeathListener implements Listener {

    private final InstanceManager instanceManager;
    private final JavaPlugin      plugin;

    public PlayerDeathListener(InstanceManager instanceManager, JavaPlugin plugin) {
        this.instanceManager = instanceManager;
        this.plugin          = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();

        instanceManager.getRunByPlayer(player.getUniqueId()).ifPresent(instance -> {
            if (instance.getStatus() != RunStatus.RUNNING) return;

            long now = System.currentTimeMillis();
            instance.markPlayerDead(player.getUniqueId(), now);

            // Persist player row update
            instance.getPlayer(player.getUniqueId()).ifPresent(rp ->
                    instanceManager.getDatabaseManager()
                            .updateRunPlayer(instance.getInstanceId().toString(), rp));

            // Log event
            instanceManager.getDatabaseManager().insertEvent(new RunEvent(
                    instance.getInstanceId().toString(), "PLAYER_DEATH",
                    player.getUniqueId(), now, null));

            MessageUtil.broadcastToRun(instance,
                    "§c[SpeedrunX] " + player.getName() + " has died! ("
                            + instance.getAlivePlayers().size() + " alive)");

            // ── Hardcore handling ──────────────────────────────────────────────
            boolean hardcore = ConfigUtil.isHardcore(plugin);

            if (hardcore && ConfigUtil.isEliminateOnDeath(plugin)) {
                // Set spectator on the next tick (can't change gamemode inside death event)
                org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) player.setGameMode(GameMode.SPECTATOR);
                }, 1L);
                MessageUtil.broadcastToRun(instance,
                        "§c[SpeedrunX] " + player.getName() + " has been §leliminated§r§c!");
            }

            if (hardcore && ConfigUtil.isEndOnDeath(plugin)) {
                // End the entire run immediately
                instanceManager.endRun(instance.getInstanceId(), RunStatus.FAILED);
                return;
            }

            // Non-hardcore: check if all players are now dead
            if (instance.allPlayersDead()) {
                instanceManager.endRun(instance.getInstanceId(), RunStatus.FAILED);
            }
        });
    }
}
