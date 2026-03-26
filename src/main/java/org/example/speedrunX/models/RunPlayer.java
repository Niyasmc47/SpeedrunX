package org.example.speedrunX.models;

import java.util.UUID;

/**
 * Holds per-player state and timestamps for a single speedrun instance.
 * All timestamp fields (millis since epoch) are nullable — null means the
 * event has not yet occurred.
 */
public class RunPlayer {

    private final UUID playerUuid;
    private final String playerName;

    private long joinTime;
    private Long deathTime;
    private Long netherEntryTime;
    private Long endEntryTime;

    private boolean alive = true;
    private boolean winner = false;

    public RunPlayer(UUID playerUuid, String playerName) {
        this.playerUuid = playerUuid;
        this.playerName = playerName;
    }

    // ── Getters ───────────────────────────────────────────────────────────────

    public UUID getPlayerUuid()        { return playerUuid; }
    public String getPlayerName()      { return playerName; }
    public long getJoinTime()          { return joinTime; }
    public Long getDeathTime()         { return deathTime; }
    public Long getNetherEntryTime()   { return netherEntryTime; }
    public Long getEndEntryTime()      { return endEntryTime; }
    public boolean isAlive()           { return alive; }
    public boolean isWinner()          { return winner; }

    // ── Setters ───────────────────────────────────────────────────────────────

    public void setJoinTime(long joinTime)               { this.joinTime = joinTime; }
    public void setDeathTime(Long deathTime)             { this.deathTime = deathTime; }
    public void setNetherEntryTime(Long t)               { this.netherEntryTime = t; }
    public void setEndEntryTime(Long t)                  { this.endEntryTime = t; }
    public void setAlive(boolean alive)                  { this.alive = alive; }
    public void setWinner(boolean winner)                { this.winner = winner; }
}
