package com.minxsmp.minxboard;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;

public class TabManager {

    private final MinxBoardPlugin plugin;
    private final Set<UUID> disabledPlayers = new HashSet<>();
    private BukkitTask updateTask;

    public TabManager(MinxBoardPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("tab.enabled", true)) {
            return;
        }

        int interval = Math.max(10, plugin.getConfig().getInt("tab.update-interval-ticks", 20));
        updateTask = new BukkitRunnable() {
            @Override
            public void run() {
                updateAll();
            }
        }.runTaskTimer(plugin, 5L, interval);
    }

    public void stop() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
    }

    public void updateAll() {
        if (!plugin.getConfig().getBoolean("tab.enabled", true)) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (disabledPlayers.contains(player.getUniqueId())) {
                resetTab(player);
            } else {
                updatePlayerTab(player);
            }
        }
    }

    public void updatePlayerTab(Player player) {
        // Header
        List<String> headerLines = plugin.getConfig().getStringList("tab.header");
        StringBuilder headerBuilder = new StringBuilder();
        for (int i = 0; i < headerLines.size(); i++) {
            headerBuilder.append(plugin.getDataManager().replacePlaceholders(player, headerLines.get(i)));
            if (i < headerLines.size() - 1) headerBuilder.append("\n");
        }

        // Footer
        List<String> footerLines = plugin.getConfig().getStringList("tab.footer");
        StringBuilder footerBuilder = new StringBuilder();
        for (int i = 0; i < footerLines.size(); i++) {
            footerBuilder.append(plugin.getDataManager().replacePlaceholders(player, footerLines.get(i)));
            if (i < footerLines.size() - 1) footerBuilder.append("\n");
        }

        Component header = plugin.getDataManager().toComponent(headerBuilder.toString());
        Component footer = plugin.getDataManager().toComponent(footerBuilder.toString());
        player.sendPlayerListHeaderAndFooter(header, footer);

        // Player List Name (Format: [RANK] Player Ping)
        String format = plugin.getConfig().getString("tab.player-format", "%rank_prefix% &#FFFFFF%player% %ping_color%%ping%ms");
        String formattedName = plugin.getDataManager().replacePlaceholders(player, format);
        player.playerListName(plugin.getDataManager().toComponent(formattedName));

        // Sort priority using Scoreboard Teams (higher weight = closer to top-left)
        updateSortTeam(player);
    }

    private void updateSortTeam(Player target) {
        int weight = plugin.getDataManager().getRankWeight(target);
        // Invert weight so higher LuckPerms weight gets a smaller alphabetical team name (appears first)
        int sortValue = Math.max(0, 9999 - Math.min(weight, 9999));
        String teamName = String.format("mb_%04d_%s", sortValue, target.getName().toLowerCase());
        if (teamName.length() > 16) {
            teamName = teamName.substring(0, 16);
        }

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Scoreboard board = viewer.getScoreboard();
            if (board == null) continue;

            // Remove target from old mb_ teams
            for (Team existing : new HashSet<>(board.getTeams())) {
                if (existing.getName().startsWith("mb_") && existing.hasEntry(target.getName())) {
                    existing.removeEntry(target.getName());
                }
            }

            Team team = board.getTeam(teamName);
            if (team == null) {
                team = board.registerNewTeam(teamName);
            }
            if (!team.hasEntry(target.getName())) {
                team.addEntry(target.getName());
            }
        }
    }

    public void resetTab(Player player) {
        player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
        player.playerListName(Component.text(player.getName()));
    }

    public boolean toggle(Player player) {
        UUID uuid = player.getUniqueId();
        if (disabledPlayers.contains(uuid)) {
            disabledPlayers.remove(uuid);
            updatePlayerTab(player);
            return true; // Enabled
        } else {
            disabledPlayers.add(uuid);
            resetTab(player);
            return false; // Disabled
        }
    }

    public void reload() {
        stop();
        updateAll();
        start();
    }
}
