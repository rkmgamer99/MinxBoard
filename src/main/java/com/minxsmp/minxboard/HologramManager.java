package com.minxsmp.minxboard;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class HologramManager {

    private final MinxBoardPlugin plugin;
    private final File holoFile;
    private FileConfiguration holoConfig;
    private final Map<String, UUID> activeHolograms = new HashMap<>();
    private final Map<String, String> hologramTypes = new HashMap<>();
    private BukkitTask updateTask;

    public HologramManager(MinxBoardPlugin plugin) {
        this.plugin = plugin;
        this.holoFile = new File(plugin.getDataFolder(), "holograms.yml");
        loadHolograms();
    }

    public void loadHolograms() {
        if (!holoFile.exists()) {
            try {
                holoFile.getParentFile().mkdirs();
                holoFile.createNewFile();
            } catch (IOException ignored) {}
        }
        holoConfig = YamlConfiguration.loadConfiguration(holoFile);

        activeHolograms.clear();
        hologramTypes.clear();

        if (holoConfig.contains("holograms")) {
            for (String id : holoConfig.getConfigurationSection("holograms").getKeys(false)) {
                String type = holoConfig.getString("holograms." + id + ".type");
                String uuidStr = holoConfig.getString("holograms." + id + ".uuid");
                if (type != null && uuidStr != null) {
                    try {
                        UUID uuid = UUID.fromString(uuidStr);
                        activeHolograms.put(id, uuid);
                        hologramTypes.put(id, type);
                    } catch (IllegalArgumentException ignored) {}
                }
            }
        }
    }

    public void saveHolograms() {
        try {
            holoConfig.save(holoFile);
        } catch (IOException ignored) {}
    }

    public void start() {
        stop();
        int interval = Math.max(20, plugin.getConfig().getInt("holograms.update-interval-ticks", 100));
        updateTask = new BukkitRunnable() {
            @Override
            public void run() {
                updateAll();
            }
        }.runTaskTimer(plugin, 20L, interval);
    }

    public void stop() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
    }

    public boolean isValidType(String type) {
        return switch (type.toLowerCase()) {
            case "spawn", "topkills", "topbalance", "topdeaths", "topplaytime" -> true;
            default -> false;
        };
    }

    public String createHologram(Location location, String type) {
        String id = type.toLowerCase() + "_" + (System.currentTimeMillis() % 100000);
        Location spawnLoc = location.clone().add(0, 1.5, 0);

        TextDisplay display = (TextDisplay) spawnLoc.getWorld().spawnEntity(spawnLoc, EntityType.TEXT_DISPLAY);
        display.setBillboard(Display.Billboard.CENTER);
        display.setAlignment(TextDisplay.TextAlignment.CENTER);
        display.setBackgroundColor(Color.fromARGB(100, 0, 0, 0));
        display.setShadowed(true);
        display.setPersistent(true);
        display.text(plugin.getDataManager().toComponent(buildHologramText(type)));

        activeHolograms.put(id, display.getUniqueId());
        hologramTypes.put(id, type.toLowerCase());

        holoConfig.set("holograms." + id + ".type", type.toLowerCase());
        holoConfig.set("holograms." + id + ".uuid", display.getUniqueId().toString());
        holoConfig.set("holograms." + id + ".world", spawnLoc.getWorld().getName());
        holoConfig.set("holograms." + id + ".x", spawnLoc.getX());
        holoConfig.set("holograms." + id + ".y", spawnLoc.getY());
        holoConfig.set("holograms." + id + ".z", spawnLoc.getZ());
        saveHolograms();

        return id;
    }

    public boolean removeNearest(Location location, double radius) {
        String nearestId = null;
        Entity nearestEntity = null;
        double closestDist = radius;

        for (Map.Entry<String, UUID> entry : new HashMap<>(activeHolograms).entrySet()) {
            Entity entity = Bukkit.getEntity(entry.getValue());
            if (entity instanceof TextDisplay && entity.getWorld().equals(location.getWorld())) {
                double dist = entity.getLocation().distance(location);
                if (dist <= closestDist) {
                    closestDist = dist;
                    nearestId = entry.getKey();
                    nearestEntity = entity;
                }
            }
        }

        if (nearestId != null) {
            if (nearestEntity != null) {
                nearestEntity.remove();
            }
            activeHolograms.remove(nearestId);
            hologramTypes.remove(nearestId);
            holoConfig.set("holograms." + nearestId, null);
            saveHolograms();
            return true;
        }
        return false;
    }

    public boolean moveNearest(Location location, double radius) {
        String nearestId = null;
        Entity nearestEntity = null;
        double closestDist = radius;

        for (Map.Entry<String, UUID> entry : activeHolograms.entrySet()) {
            Entity entity = Bukkit.getEntity(entry.getValue());
            if (entity instanceof TextDisplay && entity.getWorld().equals(location.getWorld())) {
                double dist = entity.getLocation().distance(location);
                if (dist <= closestDist) {
                    closestDist = dist;
                    nearestId = entry.getKey();
                    nearestEntity = entity;
                }
            }
        }

        if (nearestId != null && nearestEntity != null) {
            Location newLoc = location.clone().add(0, 1.5, 0);
            nearestEntity.teleport(newLoc);
            holoConfig.set("holograms." + nearestId + ".world", newLoc.getWorld().getName());
            holoConfig.set("holograms." + nearestId + ".x", newLoc.getX());
            holoConfig.set("holograms." + nearestId + ".y", newLoc.getY());
            holoConfig.set("holograms." + nearestId + ".z", newLoc.getZ());
            saveHolograms();
            return true;
        }
        return false;
    }

    public Set<String> getHologramIds() {
        return Collections.unmodifiableSet(activeHolograms.keySet());
    }

    public String getHologramType(String id) {
        return hologramTypes.getOrDefault(id, "unknown");
    }

    public void updateAll() {
        for (Map.Entry<String, UUID> entry : activeHolograms.entrySet()) {
            Entity entity = Bukkit.getEntity(entry.getValue());
            if (entity instanceof TextDisplay display) {
                String type = hologramTypes.get(entry.getKey());
                if (type != null) {
                    display.text(plugin.getDataManager().toComponent(buildHologramText(type)));
                }
            }
        }
    }

    private String buildHologramText(String type) {
        StringBuilder sb = new StringBuilder();
        String serverIp = plugin.getConfig().getString("server-ip", "play.minxsmp.net");
        int online = Bukkit.getOnlinePlayers().size();
        int limit = plugin.getConfig().getInt("holograms.top-limit", 10);

        if (type.equalsIgnoreCase("spawn")) {
            List<String> lines = plugin.getConfig().getStringList("holograms.spawn.lines");
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i)
                        .replace("%online%", String.valueOf(online))
                        .replace("%ping_color%", "&#55FF55")
                        .replace("%ping%", "45")
                        .replace("%server_ip%", serverIp);
                sb.append(line);
                if (i < lines.size() - 1) sb.append("\n");
            }
            return sb.toString();
        }

        String title = plugin.getConfig().getString("holograms." + type + ".title", "&#FFAA00&lTOP LEADERBOARD");
        String format = plugin.getConfig().getString("holograms." + type + ".line-format", "&#FFAA00#%pos% &#FFFFFF%player% &#555555- &#55FF55%value%");

        sb.append(title).append("\n\n");
        List> top = plugin.getDataManager().getTopStats(type, limit);

        if (top.isEmpty()) {
            sb.append("&#AAAAAAYet to be claimed...");
        } else {
            for (int i = 0; i < top.size(); i++) {
                Map.Entry<OfflinePlayer, Double> e = top.get(i);
                String name = e.getKey().getName() != null ? e.getKey().getName() : "Unknown";
                String val = plugin.getDataManager().formatStatValue(type, e.getValue());
                sb.append(format
                        .replace("%pos%", String.valueOf(i + 1))
                        .replace("%player%", name)
                        .replace("%value%", val));
                if (i < top.size() - 1) sb.append("\n");
            }
        }
        return sb.toString();
    }

    public void reload() {
        stop();
        loadHolograms();
        updateAll();
        start();
    }
}
