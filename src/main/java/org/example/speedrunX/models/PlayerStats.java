package org.example.speedrunX.models;

/**
 * Snapshot of a player's aggregate stats from the player_stats table.
 * Stored in the placeholder cache keyed by player UUID.
 */
public class PlayerStats {

    private final int    totalRuns;
    private final int    totalWins;
    private final int    totalDeaths;
    private final Long   fastestTime;   // millis; null = no win yet
    private final Long   averageTime;   // millis; null = no win yet

    public PlayerStats(int totalRuns, int totalWins, int totalDeaths,
                       Long fastestTime, Long averageTime) {
        this.totalRuns   = totalRuns;
        this.totalWins   = totalWins;
        this.totalDeaths = totalDeaths;
        this.fastestTime = fastestTime;
        this.averageTime = averageTime;
    }

    public int  getTotalRuns()    { return totalRuns; }
    public int  getTotalWins()    { return totalWins; }
    public int  getTotalDeaths()  { return totalDeaths; }
    public Long getFastestTime()  { return fastestTime; }
    public Long getAverageTime()  { return averageTime; }

    /** Win-rate percentage (0–100), or 0 if no runs yet. */
    public int getWinRate() {
        if (totalRuns == 0) return 0;
        return (int) Math.round((totalWins * 100.0) / totalRuns);
    }

    /** Singleton representing "no data yet" — avoids null checks in callers. */
    public static final PlayerStats EMPTY = new PlayerStats(0, 0, 0, null, null);
}
