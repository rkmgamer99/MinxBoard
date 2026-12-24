package com.minxsmp.minxboard;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

public class MinxBoardPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private DataManager dataManager;
    private ScoreboardManager scoreboardManager;
    private TabManager tabManager;
    private HologramManager hologramManager;
    private LeaderboardGUI leaderboardGUI;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.dataManager = new DataManager(this);
        this.scoreboardManager = new ScoreboardManager(this);
        this.tabManager = new TabManager(this);
        this.hologramManager = new HologramManager(this);
        this.leaderboardGUI = new LeaderboardGUI(this);

        // Register Events
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(leaderboardGUI, this);

        // Register Commands
        if (getCommand("minxboard") != null) {
            getCommand("minxboard").setExecutor(this);
            getCommand("minxboard").setTabCompleter(this);
        }
        if (getCommand("sb") != null) {
            getCommand("sb").setExecutor(this);
            getCommand("sb").setTabCompleter(this);
        }
        if (getCommand("leaderboard") != null) {
            getCommand("leaderboard").setExecutor(this);
        }

        // Start Tasks
        scoreboardManager.start();
        tabManager.start();
        hologramManager.start();

        // Setup online players (in case of /reload)
        for (Player player : Bukkit.getOnlinePlayers()) {
            scoreboardManager.setupBoard(player);
            tabManager.updatePlayerTab(player);
        }

        getLogger().info("MinxBoard has been enabled successfully!");
    }

    @Override
    public void onDisable() {
        if (scoreboardManager != null) scoreboardManager.stop();
        if (tabManager != null) tabManager.stop();
        if (hologramManager != null) hologramManager.stop();
        getLogger().info("MinxBoard has been disabled.");
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline()) {
                scoreboardManager.setupBoard(player);
                tabManager.updatePlayerTab(player);
            }
        }, 5L);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        scoreboardManager.removeBoard(event.getPlayer());
    }

    public void reloadAll() {
        reloadConfig();
        dataManager.setupHooks();
        scoreboardManager.reload();
        tabManager.reload();
        hologramManager.reload();
    }

    private void sendMsg(CommandSender sender, String path) {
        String prefix = getConfig().getString("messages.prefix", "&#FFAA00&lMinxBoard &#555555» &#FFFFFF");
        String msg = getConfig().getString("messages." + path, path);
        sender.sendMessage(dataManager.toComponent(prefix + msg));
    }

    private void sendRaw(CommandSender sender, String message) {
        String prefix = getConfig().getString("messages.prefix", "&#FFAA00&lMinxBoard &#555555» &#FFFFFF");
        sender.sendMessage(dataManager.toComponent(prefix + message));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase();

        // /leaderboard or /lb
        if (cmd.equals("leaderboard")) {
            if (!(sender instanceof Player player)) {
                sendMsg(sender, "player-only");
                return true;
            }
            if (!player.hasPermission("minxboard.leaderboard")) {
                sendMsg(player, "no-permission");
                return true;
            }
            leaderboardGUI.open(player, "kills", 0);
            return true;
        }

        // /sb <toggle|reload>
        if (cmd.equals("sb")) {
            if (args.length == 0 || args[0].equalsIgnoreCase("toggle")) {
                if (!(sender instanceof Player player)) {
                    sendMsg(sender, "player-only");
                    return true;
                }
                if (!player.hasPermission("minxboard.sb")) {
                    sendMsg(player, "no-permission");
                    return true;
                }
                boolean enabled = scoreboardManager.toggle(player);
                sendMsg(player, enabled ? "sb-enabled" : "sb-disabled");
                return true;
            }
            if (args[0].equalsIgnoreCase("reload")) {
                if (!sender.hasPermission("minxboard.admin")) {
                    sendMsg(sender, "no-permission");
                    return true;
                }
                reloadAll();
                sendMsg(sender, "reloaded");
                return true;
            }
            sendRaw(sender, "&#FFFF55Usage: /sb <toggle|reload>");
            return true;
        }

        // /mb <reload|tab|holo>
        if (cmd.equals("minxboard")) {
            if (args.length == 0) {
                sendRaw(sender, "&#FFFF55Usage: /mb <reload|tab|holo>");
                return true;
            }

            switch (args[0].toLowerCase()) {
                case "reload" -> {
                    if (!sender.hasPermission("minxboard.admin")) {
                        sendMsg(sender, "no-permission");
                        return true;
                    }
                    reloadAll();
                    sendMsg(sender, "reloaded");
                }
                case "tab" -> {
                    if (args.length < 2 || args[1].equalsIgnoreCase("toggle")) {
                        if (!(sender instanceof Player player)) {
                            sendMsg(sender, "player-only");
                            return true;
                        }
                        if (!player.hasPermission("minxboard.tab.toggle")) {
                            sendMsg(player, "no-permission");
                            return true;
                        }
                        boolean enabled = tabManager.toggle(player);
                        sendMsg(player, enabled ? "tab-enabled" : "tab-disabled");
                    } else if (args[1].equalsIgnoreCase("reload")) {
                        if (!sender.hasPermission("minxboard.admin")) {
                            sendMsg(sender, "no-permission");
                            return true;
                        }
                        tabManager.reload();
                        sendMsg(sender, "reloaded");
                    } else {
                        sendRaw(sender, "&#FFFF55Usage: /mb tab <toggle|reload>");
                    }
                }
                case "holo" -> {
                    if (!sender.hasPermission("minxboard.admin")) {
                        sendMsg(sender, "no-permission");
                        return true;
                    }
                    if (!(sender instanceof Player player)) {
                        sendMsg(sender, "player-only");
                        return true;
                    }
                    if (args.length < 2) {
                        sendRaw(sender, "&#FFFF55Usage: /mb holo <create|remove|move|list>");
                        return true;
                    }
                    switch (args[1].toLowerCase()) {
                        case "create" -> {
                            if (args.length < 3 || !hologramManager.isValidType(args[2])) {
                                sendMsg(sender, "holo-invalid-type");
                                return true;
                            }
                            String type = args[2].toLowerCase();
                            hologramManager.createHologram(player.getLocation(), type);
                            String msg = getConfig().getString("messages.holo-created", "&#55FF55Hologram '%type%' created!")
                                    .replace("%type%", type);
                            sendRaw(sender, msg);
                        }
                        case "remove" -> {
                            boolean removed = hologramManager.removeNearest(player.getLocation(), 10.0);
                            sendMsg(sender, removed ? "holo-removed" : "holo-none-found");
                        }
                        case "move" -> {
                            boolean moved = hologramManager.moveNearest(player.getLocation(), 10.0);
                            sendMsg(sender, moved ? "holo-moved" : "holo-none-found");
                        }
                        case "list" -> {
                            Set<String> ids = hologramManager.getHologramIds();
                            if (ids.isEmpty()) {
                                sendRaw(sender, "&#AAAAAANo active holograms found.");
                            } else {
                                sendRaw(sender, "&#FFFF55Active Holograms (" + ids.size() + "):");
                                for (String id : ids) {
                                    sendRaw(sender, " &#555555- &#FFFFFF" + id + " &#AAAAAA(" + hologramManager.getHologramType(id) + ")");
                                }
                            }
                        }
                        default -> sendRaw(sender, "&#FFFF55Usage: /mb holo <create|remove|move|list>");
                    }
                }
                default -> sendRaw(sender, "&#FFFF55Usage: /mb <reload|tab|holo>");
            }
            return true;
        }
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd = command.getName().toLowerCase();
        List<String> completions = new ArrayList<>();

        if (cmd.equals("sb") && args.length == 1) {
            return filter(Arrays.asList("toggle", "reload"), args[0]);
        }

        if (cmd.equals("minxboard")) {
            if (args.length == 1) {
                return filter(Arrays.asList("reload", "tab", "holo"), args[0]);
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("tab")) {
                return filter(Arrays.asList("toggle", "reload"), args[1]);
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("holo")) {
                return filter(Arrays.asList("create", "remove", "move", "list"), args[1]);
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("holo") && args[1].equalsIgnoreCase("create")) {
                return filter(Arrays.asList("spawn", "topkills", "topbalance", "topdeaths", "topplaytime"), args[2]);
            }
        }
        return completions;
    }

    private List<String> filter(List<String> list, String input) {
        List<String> result = new ArrayList<>();
        for (String s : list) {
            if (s.toLowerCase().startsWith(input.toLowerCase())) {
                result.add(s);
            }
        }
        return result;
    }

    public DataManager getDataManager() {
        return dataManager;
    }

    public ScoreboardManager getScoreboardManager() {
        return scoreboardManager;
    }

    public TabManager getTabManager() {
        return tabManager;
    }

    public HologramManager getHologramManager() {
        return hologramManager;
    }

    public LeaderboardGUI getLeaderboardGUI() {
        return leaderboardGUI;
    }
}
