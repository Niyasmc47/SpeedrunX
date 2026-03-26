package org.example.speedrunX.models;

import java.util.UUID;

/**
 * Represents a single event that occurred during a speedrun (for the run_events table).
 */
public class RunEvent {

    private final String runId;
    private final String eventType;
    private final UUID playerUuid;   // nullable for global events (e.g. dragon death)
    private final long timestamp;
    private final String extraData;  // optional JSON / freeform

    public RunEvent(String runId, String eventType, UUID playerUuid, long timestamp, String extraData) {
        this.runId = runId;
        this.eventType = eventType;
        this.playerUuid = playerUuid;
        this.timestamp = timestamp;
        this.extraData = extraData;
    }

    public String getRunId()       { return runId; }
    public String getEventType()   { return eventType; }
    public UUID getPlayerUuid()    { return playerUuid; }
    public long getTimestamp()     { return timestamp; }
    public String getExtraData()   { return extraData; }
}
