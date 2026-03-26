package org.example.speedrunX.models;

/**
 * Represents the game mode of a speedrun, encoding the required player count.
 */
public enum RunMode {
    SOLO(1),
    DUO(2),
    TRIO(3),
    SQUAD(4);

    private final int requiredPlayers;

    RunMode(int requiredPlayers) {
        this.requiredPlayers = requiredPlayers;
    }

    public int getRequiredPlayers() {
        return requiredPlayers;
    }

    /**
     * Case-insensitive parse; returns null if input doesn't match any mode.
     */
    public static RunMode fromString(String input) {
        if (input == null) return null;
        try {
            return valueOf(input.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
