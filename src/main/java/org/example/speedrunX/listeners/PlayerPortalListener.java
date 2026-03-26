package org.example.speedrunX.listeners;

import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.plugin.java.JavaPlugin;
import org.example.speedrunX.core.SpeedrunInstance;
import org.example.speedrunX.managers.InstanceManager;
import org.example.speedrunX.models.RunEvent;
import org.example.speedrunX.models.RunStatus;
import org.example.speedrunX.utils.ConfigUtil;
import org.example.speedrunX.utils.MessageUtil;

/**
 * Intercepts portal usage inside a run:
 * <ul>
 *   <li>Redirects destinations to the run's isolated nether/end world.</li>
 *   <li>Blocks portals if nether/end is disabled in config.</li>
 *   <li>Records first nether/end entry timestamps.</li>
 * </ul>
 */
public class PlayerPortalListener implements Listener {

    private final InstanceManager instanceManager;
    private final JavaPlugin      plugin;

    public PlayerPortalListener(InstanceManager instanceManager, JavaPlugin plugin) {
        this.instanceManager = instanceManager;
        this.plugin          = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerPortal(PlayerPortalEvent event) {
        Player player = event.getPlayer();

        instanceManager.getRunByPlayer(player.getUniqueId()).ifPresent(instance -> {
            if (instance.getStatus() != RunStatus.RUNNING) return;

            TeleportCause cause = event.getCause();

            if (cause == TeleportCause.NETHER_PORTAL) {
                handleNether(event, player, instance);
            } else if (cause == TeleportCause.END_PORTAL) {
                handleEnd(event, player, instance);
            }
        });
    }

    // ── Nether ────────────────────────────────────────────────────────────────

    private void handleNether(PlayerPortalEvent event, Player player, SpeedrunInstance instance) {
        if (!ConfigUtil.isAllowNether(plugin)) {
            event.setCancelled(true);
            MessageUtil.sendError(player, "Nether is disabled for this run.");
            return;
        }

        World nether = instance.getNetherWorld();
        if (nether == null) {
            event.setCancelled(true);
            MessageUtil.sendError(player, "Nether world is not available for this run.");
            return;
        }

        // Redirect to run's isolated nether (scale coords 1:8)
        org.bukkit.Location overworldLoc = player.getLocation();
        org.bukkit.Location netherDest = new org.bukkit.Location(
                nether,
                overworldLoc.getX() / 8.0,
                Math.clamp(overworldLoc.getY(), 5, 120),
                overworldLoc.getZ() / 8.0,
                overworldLoc.getYaw(),
                overworldLoc.getPitch()
        );
        event.setTo(netherDest);

        // Record timestamp
        long now = System.currentTimeMillis();
        instance.getPlayer(player.getUniqueId()).ifPresent(rp -> {
            if (rp.getNetherEntryTime() == null) {
                rp.setNetherEntryTime(now);
                instanceManager.getDatabaseManager()
                        .updateRunPlayer(instance.getInstanceId().toString(), rp);

                if (instance.getFirstNetherEntryTime() == null) {
                    instance.setFirstNetherEntryTime(now);
                    MessageUtil.broadcastToRun(instance,
                            "§5[SpeedrunX] " + player.getName() + " entered the Nether first! ("
                                    + org.example.speedrunX.utils.MessageUtil.formatDuration(now - instance.getStartTime()) + ")");
                }
                instanceManager.getDatabaseManager().insertEvent(new RunEvent(
                        instance.getInstanceId().toString(), "NETHER_ENTRY",
                        player.getUniqueId(), now, null));
            }
        });
    }

    // ── End ───────────────────────────────────────────────────────────────────

    private void handleEnd(PlayerPortalEvent event, Player player, SpeedrunInstance instance) {
        if (!ConfigUtil.isAllowEnd(plugin)) {
            event.setCancelled(true);
            MessageUtil.sendError(player, "The End is disabled for this run.");
            return;
        }

        World end = instance.getEndWorld();
        if (end == null) {
            event.setCancelled(true);
            MessageUtil.sendError(player, "End world is not available for this run.");
            return;
        }

        // Redirect to run's isolated end
        org.bukkit.Location endSpawn = end.getSpawnLocation();
        event.setTo(endSpawn);

        long now = System.currentTimeMillis();
        instance.getPlayer(player.getUniqueId()).ifPresent(rp -> {
            if (rp.getEndEntryTime() == null) {
                rp.setEndEntryTime(now);
                instanceManager.getDatabaseManager()
                        .updateRunPlayer(instance.getInstanceId().toString(), rp);

                if (instance.getFirstEndEntryTime() == null) {
                    instance.setFirstEndEntryTime(now);
                    MessageUtil.broadcastToRun(instance,
                            "§d[SpeedrunX] " + player.getName() + " entered The End first! ("
                                    + org.example.speedrunX.utils.MessageUtil.formatDuration(now - instance.getStartTime()) + ")");
                }
                instanceManager.getDatabaseManager().insertEvent(new RunEvent(
                        instance.getInstanceId().toString(), "END_ENTRY",
                        player.getUniqueId(), now, null));
            }
        });
    }
}
