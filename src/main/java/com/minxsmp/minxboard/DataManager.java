package com.minxsmp.minxboard;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.cacheddata.CachedMetaData;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DataManager {

    private final MinxBoardPlugin plugin;
    private Economy economy = null;
    private LuckPerms luckPerms = null;
    private final DecimalFormat moneyFormat = new DecimalFormat("#,##0.##");
    private final Pattern hexPattern = Pattern.compile("&#([A-Fa-f0-9]{6})");

    public DataManager(MinxBoardPlugin plugin) {
        this.plugin = plugin;
        setupHooks();
    }

    public void setupHooks() {
        if (Bukkit.getPluginManager().getPlugin("Vault") != null) {
            RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
            if (rsp != null) {
                economy = rsp.getProvider();
            }
        }
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") != null) {
            try {
                luckPerms = LuckPermsProvider.get();
            } catch (Exception ignored) {
                luckPerms = null;
            }
        }
    }

    public String colorize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        Matcher matcher = hexPattern.matcher(text);
        StringBuilder buffer = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                replacement.append('§').append(c);
            }
            matcher.appendReplacement(buffer, replacement.toString());
        }
        matcher.appendTail(buffer);
        return buffer.toString().replace('&', '§');
    }

    public Component toComponent(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(colorize(text));
    }

    public String formatPlaytime(long ticks) {
        long totalSeconds = ticks / 20L;
        long totalMinutes = totalSeconds / 60L;
        long hours = totalMinutes / 60L;
        long days = hours / 24L;

        if (days >= 1) {
            long remHours = hours % 24L;
            return days + "d " + remHours + "h";
        } else if (hours >= 1) {
            long remMinutes = totalMinutes % 60L;
            return hours + "h " + remMinutes + "m";
        } else {
            return totalMinutes + "m";
        }
    }

    public String getFormattedPlaytime(Player player) {
        return formatPlaytime(player.getStatistic(Statistic.PLAY_ONE_MINUTE));
    }

    public int getKills(OfflinePlayer player) {
        try {
            return player.getStatistic(Statistic.PLAYER_KILLS);
        } catch (Exception e) {
            return 0;
        }
    }

    public int getDeaths(OfflinePlayer player) {
        try {
            return player.getStatistic(Statistic.DEATHS);
        } catch (Exception e) {
            return 0;
        }
    }

    public double getBalance(OfflinePlayer player) {
        if (economy != null) {
            try {
                return economy.getBalance(player);
            } catch (Exception ignored) {
                return 0.0;
            }
        }
        return 0.0;
    }

    public String getFormattedBalance(OfflinePlayer player) {
        return moneyFormat.format(getBalance(player));
    }

    public String getRankName(Player player) {
        if (luckPerms != null) {
            User user = luckPerms.getUserManager().getUser(player.getUniqueId());
            if (user != null) {
                String group = user.getPrimaryGroup();
                if (group != null && !group.isEmpty()) {
                    return group.substring(0, 1).toUpperCase() + group.substring(1);
                }
            }
        }
        return player.isOp() ? "Owner" : "Member";
    }

    public String getRankPrefix(Player player) {
        if (luckPerms != null) {
            User user = luckPerms.getUserManager().getUser(player.getUniqueId());
            if (user != null) {
                CachedMetaData metaData = user.getCachedData().getMetaData();
                String prefix = metaData.getPrefix();
                if (prefix != null && !prefix.isEmpty()) {
                    return prefix.trim();
                }
            }
        }
        return player.isOp() ? "&#FF5555[OWNER]" : "&#AAAAAA[MEMBER]";
    }

    public int getRankWeight(Player player) {
        if (luckPerms != null) {
            User user = luckPerms.getUserManager().getUser(player.getUniqueId());
            if (user != null) {
                Group group = luckPerms.getGroupManager().getGroup(user.getPrimaryGroup());
                if (group != null) {
                    return group.getWeight().orElse(0);
                }
            }
        }
        return player.isOp() ? 1000 : 1;
    }

    public String getPingColor(int ping) {
        int goodMax = plugin.getConfig().getInt("tab.ping-colors.good-max", 80);
        int mediumMax = plugin.getConfig().getInt("tab.ping-colors.medium-max", 150);
        if (ping <= goodMax) {
            return plugin.getConfig().getString("tab.ping-colors.good-color", "&#55FF55");
        } else if (ping <= mediumMax) {
            return plugin.getConfig().getString("tab.ping-colors.medium-color", "&#FFFF55");
        } else {
            return plugin.getConfig().getString("tab.ping-colors.high-color", "&#FF5555");
        }
    }

    public String replacePlaceholders(Player player, String text) {
        if (text == null) {
            return "";
        }
        int ping = player.getPing();
        String serverIp = plugin.getConfig().getString("server-ip", "play.minxsmp.net");
        String unclaimedText = plugin.getConfig().getString("scoreboard.unclaimed-text", "Unclaimed");
        String noOwnerText = plugin.getConfig().getString("scoreboard.no-owner-text", "None");

        return text
                .replace("%player%", player.getName())
                .replace("%rank%", getRankName(player))
                .replace("%rank_prefix%", getRankPrefix(player))
                .replace("%money%", getFormattedBalance(player))
                .replace("%kills%", String.valueOf(getKills(player)))
                .replace("%deaths%", String.valueOf(getDeaths(player)))
                .replace("%playtime%", getFormattedPlaytime(player))
                .replace("%ping%", String.valueOf(ping))
                .replace("%ping_color%", getPingColor(ping))
                .replace("%online%", String.valueOf(Bukkit.getOnlinePlayers().size()))
                .replace("%max_players%", String.valueOf(Bukkit.getMaxPlayers()))
                .replace("%server_ip%", serverIp)
                .replace("%claim_name%", unclaimedText)
                .replace("%claim_owner%", noOwnerText)
                .replace("%claim_blocks%", "1,000");
    }

    public List> getTopStats(String type, int limit) {
        Map<OfflinePlayer, Double> stats = new HashMap<>();
        Set<OfflinePlayer> players = new HashSet<>();
        players.addAll(Arrays.asList(Bukkit.getOfflinePlayers()));
        players.addAll(Bukkit.getOnlinePlayers());

        String lowerType = (type == null) ? "" : type.toLowerCase();

        for (OfflinePlayer p : players) {
            if (p.getName() == null) {
                continue;
            }
            double value = 0.0;

            if (lowerType.equals("kills") || lowerType.equals("topkills")) {
                value = getKills(p);
            } else if (lowerType.equals("deaths") || lowerType.equals("topdeaths")) {
                value = getDeaths(p);
            } else if (lowerType.equals("balance") || lowerType.equals("topbalance")) {
                value = getBalance(p);
            } else if (lowerType.equals("playtime") || lowerType.equals("topplaytime")) {
                try {
                    value = p.getStatistic(Statistic.PLAY_ONE_MINUTE);
                } catch (Exception e) {
                    value = 0.0;
                }
            }

            stats.put(p, value);
        }

        List> list = new ArrayList<>(stats.entrySet());
        list.sort(Comparator.comparingDouble(Map.Entry<OfflinePlayer, Double>::getValue).reversed());

        if (list.size() > limit) {
            return list.subList(0, limit);
        }
        return list;
    }

    public String formatStatValue(String type, double value) {
        String lowerType = (type == null) ? "" : type.toLowerCase();
        if (lowerType.equals("balance") || lowerType.equals("topbalance")) {
            return moneyFormat.format(value);
        } else if (lowerType.equals("playtime") || lowerType.equals("topplaytime")) {
            return formatPlaytime((long) value);
        } else {
            return String.valueOf((int) value);
        }
    }
}
