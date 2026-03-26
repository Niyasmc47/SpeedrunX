package org.example.speedrunX.models;

/**
 * One entry in the global leaderboard (top players by wins).
 */
public class TopPlayerEntry {

    private final String name;
    private final int    wins;
    private final Long   fastestTime;  // millis; null if never won

    public TopPlayerEntry(String name, int wins, Long fastestTime) {
        this.name        = name;
        this.wins        = wins;
        this.fastestTime = fastestTime;
    }

    public String getName()        { return name; }
    public int    getWins()        { return wins; }
    public Long   getFastestTime() { return fastestTime; }
}
