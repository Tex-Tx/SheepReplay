package com.tex.sheepreplay.replay;
import com.tex.sheepreplay.util.NMSUtil;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.gui.GuiTracker;
import com.tex.sheepreplay.model.PlayerSnapshot;
import com.tex.sheepreplay.util.Lang;

import java.util.UUID;
/** 回放玩家列表界面 */
public class PlayerListGUI implements Listener {
    private static final String GUI_TITLE = "§6玩家列表";
    private static final int GUI_SIZE = 54;
    private final SheepReplay plugin;
    /** 构造玩家列表界面 */
    public PlayerListGUI(SheepReplay plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    /** 打开玩家列表界面 */
    public static void open(Player player, ReplayInstance instance) {
        SheepReplay plugin = instance.getPlugin();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            java.util.List<PlayerData> playerDataList = preparePlayerData(instance);
            ItemStack[] items = new ItemStack[playerDataList.size()];
            for (int i = 0; i < playerDataList.size(); i++) {
                PlayerData data = playerDataList.get(i);
                ChatColor teamColor;
                try {
                    teamColor = ChatColor.valueOf(data.teamColorName);
                } catch (IllegalArgumentException e) {
                    teamColor = ChatColor.WHITE;
                }
                ItemStack item = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
                SkullMeta meta = (SkullMeta) item.getItemMeta();
                meta.setDisplayName(teamColor + data.teamPrefix + data.playerName);
                boolean en = Lang.isEnglish(player);
                String[] lore = {
                    (en ? "§7Team: " : "§7队伍: ") + (data.teamName != null ? teamColor + data.teamName : "§7" + (en ? "None" : "无")),
                    en ? "§7Right-click to teleport" : "§7右键传送到该玩家",
                    "§8" + data.playerName
                };
                meta.setLore(java.util.Arrays.asList(lore));
                item.setItemMeta(meta);
                if (!NMSUtil.applySnapshotSkin(
                        item, data.playerId, data.playerName, data.skinTexture, data.skinSignature)) {
                }
                items[i] = item;
            }
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) return;
                Inventory gui = Bukkit.createInventory(null, GUI_SIZE, Lang.t(player, GUI_TITLE, "§6Player List"));
                for (int i = 0; i < items.length && i < GUI_SIZE; i++) {
                    gui.setItem(i, items[i]);
                }
                GuiTracker.open(player, GuiTracker.PLAYER_LIST);
                player.openInventory(gui);
            });
        });
    }
    /** 准备玩家数据列表 */
    private static java.util.List<PlayerData> preparePlayerData(ReplayInstance instance) {
        java.util.List<PlayerData> playerDataList = new java.util.ArrayList<>();
        for (UUID playerId : instance.getPlayerSnapshots().keySet()) {
            PlayerSnapshot snapshot = instance.getPlayerSnapshots().get(playerId);
            if (snapshot == null) continue;
            String playerName = snapshot.getPlayerName();
            String teamName = instance.getPlayerTeam(playerId);
            String teamPrefix = "";
            String teamColorName = "WHITE";
            if (teamName != null) {
                teamPrefix = instance.getTeamPrefix(teamName);
                teamColorName = instance.getTeamColor(teamName);
                if (teamColorName == null) teamColorName = "WHITE";
            }
            playerDataList.add(new PlayerData(playerId, playerName, teamName, teamPrefix, teamColorName,
                    snapshot.getSkinTexture(), snapshot.getSkinSignature()));
            if (playerDataList.size() >= GUI_SIZE) break;
        }
        return playerDataList;
    }
    /** 玩家数据内部类 */
    private static class PlayerData {
        final UUID playerId;
        final String playerName;
        final String teamName;
        final String teamPrefix;
        final String teamColorName;
        final String skinTexture;
        final String skinSignature;
        /** 构造玩家数据 */
        PlayerData(UUID playerId, String playerName, String teamName, String teamPrefix, String teamColorName,
                   String skinTexture, String skinSignature) {
            this.playerId = playerId;
            this.playerName = playerName;
            this.teamName = teamName;
            this.teamPrefix = teamPrefix;
            this.teamColorName = teamColorName;
            this.skinTexture = skinTexture;
            this.skinSignature = skinSignature;
        }
    }
    /** 处理列表点击传送事件 */
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        if (!plugin.getReplayManager().isReplaying(player)) return;
        if (!GuiTracker.is(player, GuiTracker.PLAYER_LIST)) return;
        String title = event.getView().getTitle();
        if (!Lang.t(player, GUI_TITLE, "§6Player List").equals(title)) return;
        event.setCancelled(true);
        ItemStack item = event.getCurrentItem();
        if (item == null || item.getType() != Material.SKULL_ITEM) return;
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) return;
        String playerName = null;
        if (meta.hasLore()) {
            java.util.List<String> lore = meta.getLore();
            if (lore.size() >= 3) {
                String line = lore.get(2);
                if (line.startsWith("§8")) {
                    playerName = line.substring(2);
                }
            }
        }
        if (playerName == null) {
            String displayName = meta.getDisplayName();
            playerName = displayName.replaceAll("§[0-9a-fk-or]", "");
        }
        final String finalPlayerName = playerName;
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null) return;
        PlayerSnapshot targetSnapshot = null;
        for (UUID playerId : instance.getPlayerSnapshots().keySet()) {
            PlayerSnapshot snapshot = instance.getPlayerSnapshots().get(playerId);
            if (snapshot != null && snapshot.getPlayerName().equals(finalPlayerName)) {
                targetSnapshot = snapshot;
                break;
            }
        }
        if (targetSnapshot != null) {
            Location targetLoc = new Location(player.getWorld(),
                    targetSnapshot.getX(),
                    targetSnapshot.getY(),
                    targetSnapshot.getZ(),
                    targetSnapshot.getYaw(),
                    targetSnapshot.getPitch());
            player.teleport(targetLoc);
            player.sendMessage(Lang.t(player, "§a已传送到玩家 §e", "§aTeleported to player §e") + finalPlayerName);
        }
    }
}