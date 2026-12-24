package com.minxsmp.minxboard;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;

public class ScoreboardManager {

    private final MinxBoardPlugin plugin;
    private final Set<UUID> disabledPlayers = new HashSet<>();
    private final Map<UUID, Scoreboard> playerBoards = new HashMap<>();
    private BukkitTask updateTask;
    private BukkitTask titleTask;
    private int titleIndex = 0;

    // Invisible unique entries to prevent duplicate lines and flickering
    private static final String[] ENTRIES = {
            "§0§r", "§1§r", "§2§r", "§3§r", "§4§r",
            "§5§r", "§6§r", "§7§r", "§8§r", "§9§r",
            "§a§r", "§b§r", "§c§r", "§d§r", "§e§r"
    };

    public ScoreboardManager(MinxBoardPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("scoreboard.enabled", true)) {
            return;
        }

        int updateInterval = Math.max(5, plugin.getConfig().getInt("update-interval-ticks", 20));
        int titleInterval = Math.max(2, plugin.getConfig().getInt("scoreboard.title-animation-interval-ticks", 10));

        // Update scoreboard lines
        updateTask = new BukkitRunnable() {
            @Override
            public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (!disabledPlayers.contains(player.getUniqueId())) {
                        updateBoard(player);
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, updateInterval);

        // Animate scoreboard title
        titleTask = new BukkitRunnable() {
            @Override
            public void run() {
                List<String> titles = plugin.getConfig().getStringList("scoreboard.titles");
                if (titles.isEmpty()) return;
                titleIndex = (titleIndex + 1) % titles.size();
                Component titleComp = plugin.getDataManager().toComponent(titles.get(titleIndex));

                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (disabledPlayers.contains(player.getUniqueId())) continue;
                    Scoreboard board = playerBoards.get(player.getUniqueId());
                    if (board != null) {
                        Objective obj = board.getObjective("minxboard");
                        if (obj != null) {
                            obj.displayName(titleComp);
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, titleInterval);
    }

    public void stop() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
        if (titleTask != null) {
            titleTask.cancel();
            titleTask = null;
        }
    }

    public void setupBoard(Player player) {
        if (!plugin.getConfig().getBoolean("scoreboard.enabled", true) || disabledPlayers.contains(player.getUniqueId())) {
            removeBoard(player);
            return;
        }

        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        List<String> titles = plugin.getConfig().getStringList("scoreboard.titles");
        String initialTitle = titles.isEmpty() ? "&#FFAA00&lMinxSMP" : titles.get(0);

        Objective obj = board.registerNewObjective("minxboard", Criteria.DUMMY, plugin.getDataManager().toComponent(initialTitle));
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);

        for (int i = 0; i < ENTRIES.length; i++) {
            Team team = board.registerNewTeam("line_" + i);
            team.addEntry(ENTRIES[i]);
        }

        playerBoards.put(player.getUniqueId(), board);
        player.setScoreboard(board);
        updateBoard(player);
    }

    public void updateBoard(Player player) {
        Scoreboard board = playerBoards.get(player.getUniqueId());
        if (board == null) {
            setupBoard(player);
            return;
        }

        Objective obj = board.getObjective("minxboard");
        if (obj == null) return;

        List<String> lines = plugin.getConfig().getStringList("scoreboard.lines");
        int maxLines = Math.min(lines.size(), ENTRIES.length);

        for (int i = 0; i < ENTRIES.length; i++) {
            String entry = ENTRIES[i];
            if (i < maxLines) {
                int score = maxLines - i;
                String rawLine = lines.get(i);
                String parsed = plugin.getDataManager().replacePlaceholders(player, rawLine);
                Team team = board.getTeam("line_" + i);
                if (team != null) {
                    team.prefix(plugin.getDataManager().toComponent(parsed));
                }
                obj.getScore(entry).setScore(score);
            } else {
                board.resetScores(entry);
            }
        }
    }

    public void removeBoard(Player player) {
        playerBoards.remove(player.getUniqueId());
        if (Bukkit.getScoreboardManager() != null) {
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
    }

    public boolean toggle(Player player) {
        UUID uuid = player.getUniqueId();
        if (disabledPlayers.contains(uuid)) {
            disabledPlayers.remove(uuid);
            setupBoard(player);
            return true; // Enabled
        } else {
            disabledPlayers.add(uuid);
            removeBoard(player);
            return false; // Disabled
        }
    }

    public void reload() {
        stop();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!disabledPlayers.contains(player.getUniqueId())) {
                setupBoard(player);
            } else {
                removeBoard(player);
            }
        }
        start();
    }
}
