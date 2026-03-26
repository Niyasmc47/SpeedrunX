package org.example.speedrunX.listeners;

import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.example.speedrunX.core.SpeedrunInstance;
import org.example.speedrunX.managers.InstanceManager;
import org.example.speedrunX.models.RunEvent;
import org.example.speedrunX.models.RunStatus;
import org.example.speedrunX.utils.MessageUtil;

/**
 * Detects Ender Dragon death within a run world and ends the run as SUCCESS.
 */
public class EntityDeathListener implements Listener {

    private final InstanceManager instanceManager;

    public EntityDeathListener(InstanceManager instanceManager) {
        this.instanceManager = instanceManager;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        if (event.getEntityType() != EntityType.ENDER_DRAGON) return;

        World world = event.getEntity().getWorld();

        instanceManager.getActiveInstances().values().stream()
                .filter(inst -> inst.getStatus() == RunStatus.RUNNING)
                .filter(inst -> world.equals(inst.getEndWorld()))
                .findFirst()
                .ifPresent(inst -> {
                    long now = System.currentTimeMillis();
                    inst.setDragonKillTime(now);

                    // Mark all alive players as winners
                    inst.getAlivePlayers().forEach(rp -> rp.setWinner(true));

                    // Log event
                    instanceManager.getDatabaseManager().insertEvent(new RunEvent(
                            inst.getInstanceId().toString(), "DRAGON_KILLED",
                            null, now, null));

                    long elapsed = now - inst.getStartTime();
                    MessageUtil.broadcastToRun(inst,
                            "§6[SpeedrunX] §d🐉 Ender Dragon slain! §aRUN COMPLETE!");
                    MessageUtil.broadcastToRun(inst,
                            "§6[SpeedrunX] §eTime: §f" + MessageUtil.formatDuration(elapsed));

                    instanceManager.endRun(inst.getInstanceId(), RunStatus.FINISHED);
                });
    }
}
