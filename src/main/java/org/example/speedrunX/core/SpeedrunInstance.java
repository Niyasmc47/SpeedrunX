package org.example.speedrunX.core;

import org.bukkit.World;
import org.bukkit.Difficulty;
import org.example.speedrunX.models.RunMode;
import org.example.speedrunX.models.RunPlayer;
import org.example.speedrunX.models.RunStatus;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * Central object representing one active speedrun.
 * Thread-safe reads are guaranteed via CopyOnWriteArrayList for players and
 * volatile fields for status/timestamps.
 */
public class SpeedrunInstance {

    // ── Identity ──────────────────────────────────────────────────────────────
    private final UUID instanceId;
    private final String worldName;
    private final long seed;
    private final RunMode mode;
    private final Difficulty difficulty;

    // ── Worlds (set after generation) ─────────────────────────────────────────
    private volatile World overworldWorld;
    private volatile World netherWorld;
    private volatile World endWorld;

    // ── Players ───────────────────────────────────────────────────────────────
    private final CopyOnWriteArrayList<RunPlayer> players;

    // ── State ─────────────────────────────────────────────────────────────────
    private volatile RunStatus status;

    // ── Timestamps (epoch millis, null = not yet occurred) ────────────────────
    private volatile long startTime;
    private volatile Long endTime;
    private volatile Long firstDeathTime;
    private volatile Long firstNetherEntryTime;
    private volatile Long firstEndEntryTime;
    private volatile Long dragonKillTime;

    // ─────────────────────────────────────────────────────────────────────────

    public SpeedrunInstance(UUID instanceId, long seed, RunMode mode,
                            Difficulty difficulty, List<RunPlayer> players) {
        this.instanceId  = instanceId;
        this.seed        = seed;
        this.mode        = mode;
        this.difficulty  = difficulty;
        this.players     = new CopyOnWriteArrayList<>(players);
        this.worldName   = "speedrun_" + instanceId.toString().substring(0, 8);
        this.status      = RunStatus.STARTING;
    }

    // ── Player helpers ────────────────────────────────────────────────────────

    public Optional<RunPlayer> getPlayer(UUID uuid) {
        return players.stream()
                .filter(p -> p.getPlayerUuid().equals(uuid))
                .findFirst();
    }

    public List<RunPlayer> getAlivePlayers() {
        return players.stream()
                .filter(RunPlayer::isAlive)
                .collect(Collectors.toList());
    }

    public boolean allPlayersDead() {
        return players.stream().noneMatch(RunPlayer::isAlive);
    }

    /**
     * Marks a player as dead, records timestamp, and sets the global
     * firstDeathTime if this is the first death in the run.
     */
    public void markPlayerDead(UUID uuid, long time) {
        getPlayer(uuid).ifPresent(p -> {
            p.setAlive(false);
            p.setDeathTime(time);
        });
        if (firstDeathTime == null) {
            firstDeathTime = time;
        }
    }

    // ── Getters ───────────────────────────────────────────────────────────────

    public UUID getInstanceId()              { return instanceId; }
    public String getWorldName()             { return worldName; }
    public long getSeed()                    { return seed; }
    public RunMode getMode()                 { return mode; }
    public Difficulty getDifficulty()        { return difficulty; }
    public List<RunPlayer> getPlayers()      { return Collections.unmodifiableList(players); }
    public RunStatus getStatus()             { return status; }
    public World getOverworldWorld()         { return overworldWorld; }
    public World getNetherWorld()            { return netherWorld; }
    public World getEndWorld()               { return endWorld; }
    public long getStartTime()               { return startTime; }
    public Long getEndTime()                 { return endTime; }
    public Long getFirstDeathTime()          { return firstDeathTime; }
    public Long getFirstNetherEntryTime()    { return firstNetherEntryTime; }
    public Long getFirstEndEntryTime()       { return firstEndEntryTime; }
    public Long getDragonKillTime()          { return dragonKillTime; }

    // ── Setters ───────────────────────────────────────────────────────────────

    public void setStatus(RunStatus status)                    { this.status = status; }
    public void setOverworldWorld(World w)                     { this.overworldWorld = w; }
    public void setNetherWorld(World w)                        { this.netherWorld = w; }
    public void setEndWorld(World w)                           { this.endWorld = w; }
    public void setStartTime(long t)                           { this.startTime = t; }
    public void setEndTime(Long t)                             { this.endTime = t; }
    public void setFirstDeathTime(Long t)                      { this.firstDeathTime = t; }
    public void setFirstNetherEntryTime(Long t)               { this.firstNetherEntryTime = t; }
    public void setFirstEndEntryTime(Long t)                  { this.firstEndEntryTime = t; }
    public void setDragonKillTime(Long t)                     { this.dragonKillTime = t; }
}
