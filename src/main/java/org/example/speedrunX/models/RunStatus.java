package org.example.speedrunX.models;

/**
 * Lifecycle states of a SpeedrunInstance.
 */
public enum RunStatus {
    /** Countdown in progress; world being generated. */
    STARTING,
    /** Players are in-world; run is live. */
    RUNNING,
    /** Dragon killed — run succeeded. */
    FINISHED,
    /** All players dead / hard-core triggered — run failed. */
    FAILED
}
