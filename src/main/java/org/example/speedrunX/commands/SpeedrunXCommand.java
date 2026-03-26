package org.example.speedrunX.commands;

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.example.speedrunX.managers.InstanceManager;
import org.example.speedrunX.models.RunMode;
import org.example.speedrunX.utils.MessageUtil;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Handles the {@code /speedrunX} command.
 *
 * <pre>
 * Usage: /speedrunX &lt;solo|duo|trio|squad&gt; [players...] [EASY|NORMAL|HARD]
 *
 * Examples:
 *   /speedrunX solo
 *   /speedrunX solo HARD
 *   /speedrunX duo Steve
 *   /speedrunX trio Steve Alex HARD
 *   /speedrunX squad Steve Alex Bob HARD
 * </pre>
 *
 * Parse strategy:
 * <ol>
 *   <li>{@code args[0]} → RunMode</li>
 *   <li>If the last remaining arg is a difficulty keyword, pop it.</li>
 *   <li>Remaining args are expected player names (mode.players - 1, since sender counts as one).</li>
 * </ol>
 */
public class SpeedrunXCommand implements CommandExecutor, TabCompleter {

    private static final Set<String> DIFFICULTY_NAMES =
            Set.of("EASY", "NORMAL", "HARD");

    private final InstanceManager instanceManager;

    public SpeedrunXCommand(InstanceManager instanceManager) {
        this.instanceManager = instanceManager;
    }

    // ── CommandExecutor ───────────────────────────────────────────────────────

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {

        // Only players can create runs
        if (!(sender instanceof Player player)) {
            MessageUtil.sendError(sender, "Only players can use this command.");
            return true;
        }

        if (!sender.hasPermission("speedrunx.use")) {
            MessageUtil.sendError(sender, "You don't have permission to use SpeedrunX.");
            return true;
        }

        if (args.length == 0) {
            printUsage(sender);
            return true;
        }

        // ── 1. Parse mode ─────────────────────────────────────────────────────
        RunMode mode = RunMode.fromString(args[0]);
        if (mode == null) {
            MessageUtil.sendError(sender, "Unknown mode '" + args[0] + "'. Use: solo, duo, trio, squad.");
            return true;
        }

        // ── 2. Parse remaining args into player-name list + optional difficulty
        List<String> remaining = new ArrayList<>(Arrays.asList(args).subList(1, args.length));
        Difficulty difficulty = Difficulty.NORMAL;

        if (!remaining.isEmpty()) {
            String last = remaining.get(remaining.size() - 1).toUpperCase();
            if (DIFFICULTY_NAMES.contains(last)) {
                difficulty = Difficulty.valueOf(last);
                remaining.remove(remaining.size() - 1);
            }
        }

        // ── 3. Validate player count ──────────────────────────────────────────
        int neededOthers = mode.getRequiredPlayers() - 1; // sender fills slot 0
        if (remaining.size() != neededOthers) {
            MessageUtil.sendError(sender,
                    mode.name() + " requires " + neededOthers + " additional player(s). "
                            + "You provided " + remaining.size() + ".");
            return true;
        }

        // ── 4. Resolve players ────────────────────────────────────────────────
        List<Player> participants = new ArrayList<>();
        participants.add(player);

        for (String name : remaining) {
            Player target = Bukkit.getPlayerExact(name);
            if (target == null || !target.isOnline()) {
                MessageUtil.sendError(sender, "Player '" + name + "' is not online.");
                return true;
            }
            if (target.equals(player)) {
                MessageUtil.sendError(sender, "You can't add yourself twice.");
                return true;
            }
            if (participants.contains(target)) {
                MessageUtil.sendError(sender, "Duplicate player: " + name);
                return true;
            }
            participants.add(target);
        }

        // ── 5. Check no one is already in a run ───────────────────────────────
        for (Player p : participants) {
            if (instanceManager.isPlayerInRun(p.getUniqueId())) {
                MessageUtil.sendError(sender,
                        p.getName() + " is already in an active run. They must finish first.");
                return true;
            }
        }

        // ── 6. Fire! ──────────────────────────────────────────────────────────
        instanceManager.startRun(sender, mode, participants, difficulty);
        return true;
    }

    // ── TabCompleter ──────────────────────────────────────────────────────────

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        String current = args[args.length - 1].toLowerCase();

        if (args.length == 1) {
            // Suggest modes
            return Arrays.stream(RunMode.values())
                    .map(m -> m.name().toLowerCase())
                    .filter(m -> m.startsWith(current))
                    .collect(Collectors.toList());
        }

        // For subsequent args: suggest online player names + difficulties
        List<String> suggestions = new ArrayList<>();

        DIFFICULTY_NAMES.stream()
                .filter(d -> d.toLowerCase().startsWith(current))
                .map(String::toLowerCase)
                .forEach(suggestions::add);

        Bukkit.getOnlinePlayers().stream()
                .filter(p -> !p.equals(sender))
                .map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(current))
                .forEach(suggestions::add);

        return suggestions;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void printUsage(CommandSender s) {
        s.sendMessage("§6[SpeedrunX] §eUsage:");
        s.sendMessage("§7  /speedrunX solo [EASY|NORMAL|HARD]");
        s.sendMessage("§7  /speedrunX duo <player> [difficulty]");
        s.sendMessage("§7  /speedrunX trio <p1> <p2> [difficulty]");
        s.sendMessage("§7  /speedrunX squad <p1> <p2> <p3> [difficulty]");
    }
}
