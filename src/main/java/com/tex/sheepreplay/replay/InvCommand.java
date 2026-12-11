package com.tex.sheepreplay.replay;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.gui.GuiTracker;
import com.tex.sheepreplay.model.InventoryItemData;
import com.tex.sheepreplay.model.PlayerSnapshot;
import com.tex.sheepreplay.util.Lang;
import java.util.*;
/** 管理回放中查看玩家背包的界面 */
public class InvCommand implements Listener {
    private final SheepReplay plugin;
    private final Set<UUID> openInventories = new HashSet<>();
    /** 构造方法并注册事件监听器 */
    public InvCommand(SheepReplay plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    /** 打开指定玩家的背包查看界面 */
    public void openInventoryGUI(Player viewer, String targetPlayerName) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(viewer);
        if (instance == null || !instance.isRunning()) {
            viewer.sendMessage(Lang.t(viewer, ChatColor.RED + "你必须在回放中才能使用此命令", ChatColor.RED + "You must be in a replay to use this command"));
            return;
        }
        UUID targetId = null;
        for (Map.Entry<UUID, String> entry : instance.getParticipantNames().entrySet()) {
            if (entry.getValue().equalsIgnoreCase(targetPlayerName)) {
                targetId = entry.getKey();
                break;
            }
        }
        if (targetId == null) {
            viewer.sendMessage(Lang.t(viewer, ChatColor.RED + "未找到玩家: " + targetPlayerName, ChatColor.RED + "Player not found: " + targetPlayerName));
            return;
        }
        PlayerSnapshot snapshot = instance.getCurrentPlayerSnapshot(targetId);
        if (snapshot == null) {
            viewer.sendMessage(Lang.t(viewer, ChatColor.RED + "无法获取玩家数据: " + targetPlayerName, ChatColor.RED + "Could not get player data: " + targetPlayerName));
            return;
        }
        String title = snapshot.getPlayerName();
        Inventory gui = Bukkit.createInventory(null, 54, title);
        fillInventoryGUI(gui, snapshot);
        // 注册 GuiTracker 防止残留的设置GUI状态误处理本界面点击(如背包内羽毛触发飞行速度设置)
        GuiTracker.open(viewer, GuiTracker.INVENTORY_VIEW);
        viewer.openInventory(gui);
        openInventories.add(viewer.getUniqueId());
    }
    /** 按快照数据填充背包界面 */
    private void fillInventoryGUI(Inventory gui, PlayerSnapshot snapshot) {
        for (int i = 0; i < 54; i++) {
            gui.setItem(i, null);
        }
        for (int i = 0; i < 9; i++) {
            InventoryItemData item = snapshot.getInventoryItem(i);
            if (item != null) {
                gui.setItem(i, item.toItemStack());
            }
        }
        for (int i = 9; i < 36; i++) {
            InventoryItemData item = snapshot.getInventoryItem(i);
            if (item != null) {
                gui.setItem(i, item.toItemStack());
            }
        }
        for (int i = 36; i < 40; i++) {
            InventoryItemData item = snapshot.getInventoryItem(i);
            if (item != null) {
                gui.setItem(i, item.toItemStack());
            }
        }
        InventoryItemData offhand = snapshot.getInventoryItem(40);
        if (offhand != null) {
            gui.setItem(40, offhand.toItemStack());
        }
        ItemStack separator = createSeparator();
        for (int i = 45; i < 54; i++) {
            gui.setItem(i, separator);
        }
    }
    /** 创建背包界面的分隔物品 */
    private ItemStack createSeparator() {
        ItemStack item = new ItemStack(Material.STAINED_GLASS_PANE, 1, (short) 7);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.GRAY + " ");
        item.setItemMeta(meta);
        return item;
    }
    /** 禁止查看背包界面时点击 */
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (!openInventories.contains(player.getUniqueId())) {
            return;
        }
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null || !instance.isRunning()) {
            openInventories.remove(player.getUniqueId());
            return;
        }
        event.setCancelled(true);
    }
    /** 禁止查看背包界面时拖拽 */
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (!openInventories.contains(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
    }
    /** 玩家关闭界面时清除记录 */
    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getPlayer();
        if (openInventories.remove(player.getUniqueId())
                && GuiTracker.is(player, GuiTracker.INVENTORY_VIEW)) {
            GuiTracker.clear(player);
        }
    }
    /** 判断玩家是否打开了查看界面 */
    public boolean isOpeningInventory(Player player) {
        return openInventories.contains(player.getUniqueId());
    }
    /** 关闭所有已打开的查看界面 */
    public void closeAll() {
        for (UUID playerId : new ArrayList<>(openInventories)) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                player.closeInventory();
            }
        }
        openInventories.clear();
    }
}