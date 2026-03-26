# SpeedrunX

A production-quality **Paper Minecraft plugin** (1.21.x) that lets players compete in isolated speedrun instances with full stat tracking.

## Features

- **Solo / Duo / Trio / Squad** modes
- **Isolated worlds** per run — unique random seed, overworld + nether + end all separated
- **60-second countdown** with gradual async chunk pre-loading
- **Hardcore mode** — eliminate on death or end the run on first death
- **MySQL stat tracking** (HikariCP connection pool)
- **PlaceholderAPI support** — display stats on hub holograms
- **Config-driven** — no hardcoded values; every game rule is toggleable

## Commands

```
/speedrunX solo [EASY|NORMAL|HARD]
/speedrunX duo <player> [difficulty]
/speedrunX trio <p1> <p2> [difficulty]
/speedrunX squad <p1> <p2> <p3> [difficulty]
```

**Permission:** `speedrunx.use` (default: op)

## Configuration

See [`src/main/resources/config.yml`](src/main/resources/config.yml) for all options.  
Fill in `database.host / username / password` before deploying. The plugin runs without a database — stat tracking is simply disabled.

## PlaceholderAPI Placeholders

| Placeholder | Description |
|---|---|
| `%speedrunx_runs%` | Player's total runs |
| `%speedrunx_wins%` | Player's total wins |
| `%speedrunx_deaths%` | Player's total deaths |
| `%speedrunx_fastest%` | Personal best time |
| `%speedrunx_winrate%` | Win rate % |
| `%speedrunx_top_1_name%` | #1 player by wins |
| `%speedrunx_top_1_wins%` | #1 win count |
| `%speedrunx_top_1_fastest%` | #1 best time |
| `%speedrunx_active_runs%` | Runs in progress |

*(top_1 through top_5 supported)*

## Building

Requires **Java 21** and **Maven**.

```bash
mvn clean package
```

Output: `target/SpeedrunX-1.0-SNAPSHOT.jar`

## Requirements

- Paper 1.21.x
- MySQL (optional — plugin works without it)
- PlaceholderAPI (optional — for hologram placeholders)
