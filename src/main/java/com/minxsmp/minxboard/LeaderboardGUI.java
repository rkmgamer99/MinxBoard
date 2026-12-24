package com.minxsmp.minxboard;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;

public class LeaderboardGUI implements Listener {

    private final MinxBoardPlugin plugin;
    private final Map<UUID, String> playerCategory = new HashMap<>();
    private final Map<UUID, Integer> playerPage = new HashMap<>();

    // Slots for player heads (middle rows: 3 rows x 7 columns = 21 per page)
    private static final int[] HEAD_SLOTS = {
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    public LeaderboardGUI(MinxBoardPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, String category, int page) {
        String cat = (category == null || category.isEmpty()) ? "kills" : category.toLowerCase();
        int currentPage = Math.max(0, page);

        playerCategory.put(player.getUniqueId(), cat);
        playerPage.put(player.getUniqueId(), currentPage);

        String title = plugin.getConfig().getString("leaderboard-gui.title", "&#FFAA00&lMinxSMP Leaderboards");
        Inventory inv = Bukkit.createInventory(null, 54, plugin.getDataManager().toComponent(title));

        // Background filler glass
        ItemStack filler = createItem(Material.GRAY_STAINED_GLASS_PANE, " ", Collections.emptyList());
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, filler);
        }

        // Category buttons (top row)
        inv.setItem(1, createCategoryButton("kills", Material.DIAMOND_SWORD, cat));
        inv.setItem(3, createCategoryButton("balance", Material.GOLD_INGOT, cat));
        inv.setItem(5, createCategoryButton("deaths", Material.SKELETON_SKULL, cat));
        inv.setItem(7, createCategoryButton("playtime", Material.CLOCK, cat));

        // Fetch top players (max 105 = 5 pages)
        int maxPlayers = HEAD_SLOTS.length * 5;
        List> topList = plugin.getDataManager().getTopStats(cat, maxPlayers);

        int start = currentPage * HEAD_SLOTS.length;
        int end = Math.min(start + HEAD_SLOTS.length, topList.size());

        // Clear head slots first
        for (int slot : HEAD_SLOTS) {
            inv.setItem(slot, null);
        }

        // Populate player heads
        for (int i = start; i < end; i++) {
            Map.Entry<OfflinePlayer, Double> entry = topList.get(i);
            OfflinePlayer target = entry.getKey();
            String name = target.getName() != null ? target.getName() : "Unknown";
            String formattedValue = plugin.getDataManager().formatStatValue(cat, entry.getValue());
            int rank = i + 1;

            ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) skull.getItemMeta();
            if (meta != null) {
                meta.setOwningPlayer(target);
                meta.displayName(plugin.getDataManager().toComponent("&#FFAA00#" + rank + " &#FFFFFF" + name));

                List<Component> lore = new ArrayList<>();
                String label = switch (cat) {
                    case "balance" -> "&#AAAAAABalance: &#55FF55$" + formattedValue;
                    case "deaths" -> "&#AAAAAADeaths: &#FF5555" + formattedValue;
                    case "playtime" -> "&#AAAAAAPlaytime: &#55FFFF" + formattedValue;
                    default -> "&#AAAAAAKills: &#FF5555" + formattedValue;
                };
                lore.add(plugin.getDataManager().toComponent(""));
                lore.add(plugin.getDataManager().toComponent(label));
                lore.add(plugin.getDataManager().toComponent("&#AAAAAARank: &#FFFF55#" + rank));
                meta.lore(lore);
                skull.setItemMeta(meta);
            }
            inv.setItem(HEAD_SLOTS[i - start], skull);
        }

        // Bottom navigation buttons
        if (currentPage > 0) {
            inv.setItem(45, createItem(Material.ARROW, "&#FFFF55&l← Previous Page",
                    List.of("&#AAAAAAClick to go to page " + currentPage)));
        }

        inv.setItem(49, createItem(Material.BARRIER, "&#FF5555&lClose Menu",
                List.of("&#AAAAAAClick to close")));

        if (end < topList.size()) {
            inv.setItem(53, createItem(Material.ARROW, "&#55FF55&lNext Page →",
                    List.of("&#AAAAAAClick to go to page " + (currentPage + 2))));
        }

        player.openInventory(inv);
    }

    private ItemStack createCategoryButton(String catKey, Material material, String activeCat) {
        String configName = plugin.getConfig().getString("leaderboard-gui.categories." + catKey, "&#FFFFFF" + catKey.toUpperCase());
        boolean isActive = catKey.equalsIgnoreCase(activeCat);
        List<String> lore = new ArrayList<>();
        if (isActive) {
            lore.add("&#55FF55✔ Currently viewing");
        } else {
            lore.add("&#AAAAAAClick to view " + catKey + " leaderboard");
        }
        return createItem(material, configName, lore);
    }

    private ItemStack createItem(Material material, String name, List<String> loreLines) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(plugin.getDataManager().toComponent(name));
            if (loreLines != null && !loreLines.isEmpty()) {
                List<Component> lore = new ArrayList<>();
                for (String line : loreLines) {
                    lore.add(plugin.getDataManager().toComponent(line));
                }
                meta.lore(lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        String title = plugin.getConfig().getString("leaderboard-gui.title", "&#FFAA00&lMinxSMP Leaderboards");
        Component expectedTitle = plugin.getDataManager().toComponent(title);
        if (!event.getView().title().equals(expectedTitle)) return;

        event.setCancelled(true);
        int slot = event.getRawSlot();
        String currentCat = playerCategory.getOrDefault(player.getUniqueId(), "kills");
        int currentPage = playerPage.getOrDefault(player.getUniqueId(), 0);

        switch (slot) {
            case 1 -> open(player, "kills", 0);
            case 3 -> open(player, "balance", 0);
            case 5 -> open(player, "deaths", 0);
            case 7 -> open(player, "playtime", 0);
            case 45 -> {
                if (currentPage > 0) {
                    open(player, currentCat, currentPage - 1);
                }
            }
            case 49 -> player.closeInventory();
            case 53 -> open(player, currentCat, currentPage + 1);
            default -> {}
        }
    }
}
