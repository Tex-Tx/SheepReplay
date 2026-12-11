package com.tex.sheepreplay.gui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.editing.EditManager;
import com.tex.sheepreplay.editing.EditSession;
import com.tex.sheepreplay.model.EditSegment;
import com.tex.sheepreplay.util.Lang;
import com.tex.sheepreplay.util.NMSUtil;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class EditSegmentsGUI implements Listener {
    private final SheepReplay plugin;
    private static final int[] SEGMENT_SLOTS = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9};
    private static final int SLOT_UPDATE = 26;  
    private static final int SLOT_RETURN = 22;  
    private static final int SLOT_UNDO = 24;    
    private static final String[] NUMBER_TEXTURES = {
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvY2E1MTZmYmFlMTYwNThmMjUxYWVmOWE2OGQzMDc4NTQ5ZjQ4ZjZkNWI2ODNmMTljZjVhMTc0NTIxN2Q3MmNjIn19fQ==",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNDY5OGFkZDM5Y2Y5ZTRlYTkyZDQyZmFkZWZkZWMzYmU4YTdkYWZhMTFmYjM1OWRlNzUyZTlmNTRhZWNlZGM5YSJ9fX0=",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZmQ5ZTRjZDVlMWI5ZjNjOGQ2Y2E1YTFiZjQ1ZDg2ZWRkMWQ1MWU1MzVkYmY4NTVmZTlkMmY1ZDRjZmZjZDIifX19",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZjJhM2Q1Mzg5ODE0MWM1OGQ1YWNiY2ZjODc0NjlhODdkNDhjNWMxZmM4MmZiNGU3MmY3MDE1YTM2NDgwNTgifX19",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZDFmZTM2YzQxMDQyNDdjODdlYmZkMzU4YWU2Y2E3ODA5YjYxYWZmZDYyNDVmYTk4NDA2OTI3NWQxY2JhNzYzIn19fQ==",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvM2FiNGRhMjM1OGI3YjBlODk4MGQwM2JkYjY0Mzk5ZWZiNDQxODc2M2FhZjg5YWZiMDQzNDUzNTYzN2YwYTEifX19",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMjk3NzEyYmEzMjQ5NmM5ZTgyYjIwY2M3ZDE2ZTE2OGIwMzViNmY4OWYzZGYwMTQzMjRlNGQ3YzM2NWRiM2ZiIn19fQ==",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYWJjMGZkYTlmYTFkOTg0N2EzYjE0NjQ1NGFkNjczN2FkMWJlNDhiZGFhOTQzMjQ0MjZlY2EwOTE4NTEyZCJ9fX0=",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZDZhYmM2MWRjYWVmYmQ1MmQ5Njg5YzA2OTdjMjRjN2VjNGJjMWFmYjU2YjhiMzc1NWU2MTU0YjI0YTVkOGJhIn19fQ==",
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvN2FmM2ZkNDczYTY0OGI4NDdjY2RhMWQyMDc0NDc5YmI3NjcyNzcxZGM0MzUyMjM0NjhlZDlmZjdiNzZjYjMifX19"
    };
    private final Map<UUID, Integer> selectedSegment = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> heldSegment = new ConcurrentHashMap<>();
    public EditSegmentsGUI(SheepReplay plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    public void openSegments(Player player) {
        EditManager manager = plugin.getEditManager();
        if (manager == null || !manager.isEditing(player)) {
            return;
        }
        EditSession session = manager.getSession(player.getUniqueId());
        if (session == null) {
            return;
        }
        List<EditSegment> segments = session.getSegments();
        boolean en = Lang.isEnglish(player);
        Inventory inventory = Bukkit.createInventory(null, 27,
                Lang.t(player, "§6编辑片段", "§6Edit Segments"));
        for (int i = 0; i < segments.size() && i < SEGMENT_SLOTS.length; i++) {
            inventory.setItem(SEGMENT_SLOTS[i], createSegmentItem(player, segments.get(i), i));
        }
        inventory.setItem(SLOT_UPDATE, createUpdateItem(player));
        inventory.setItem(SLOT_UNDO, createUndoItem(player));
        inventory.setItem(SLOT_RETURN, createReturnItem(player));
        GuiTracker.open(player, GuiTracker.EDIT_SEGMENTS);
        player.openInventory(inventory);
    }
    private ItemStack createSegmentItem(Player player, EditSegment seg, int index) {
        boolean en = Lang.isEnglish(player);
        int num = seg.getLabel();
        ItemStack item = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        String texture = NUMBER_TEXTURES[(seg.getLabel() - 1) % NUMBER_TEXTURES.length];
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e片段 §f" + num, "§eSegment §f" + num));
        List<String> lore = new ArrayList<>();
        lore.add(en ? "§7Time: §f" + formatTime(seg.getStartTick()) + " - " + formatTime(seg.getEndTick() + 1)
                : "§7时间: §f" + formatTime(seg.getStartTick()) + " - " + formatTime(seg.getEndTick() + 1));
        lore.add(en ? "§7Speed: §b" + formatSpeed(seg.getSpeed()) + "x"
                : "§7倍速: §b" + formatSpeed(seg.getSpeed()) + "x");
        lore.add("");
        Integer heldIdx = heldSegment.get(player.getUniqueId());
        if (heldIdx != null && heldIdx == index) {
            meta.addEnchant(org.bukkit.enchantments.Enchantment.DURABILITY, 1, true);
            lore.add(en ? "§e已拿起，点击另一片段交换位置" : "§e已拿起，点击另一片段交换位置");
        } else {
            lore.add(en ? "§e左键拿起拖动换位" : "§e左键拿起拖动换位");
        }
        lore.add(en ? "§c右键变速 / 删除" : "§c右键变速 / 删除");
        meta.setLore(lore);
        item.setItemMeta(meta);
        NMSUtil.applyCustomSkullTexture(item, texture);
        return item;
    }
    private ItemStack createUpdateItem(Player player) {
        ItemStack item = new ItemStack(Material.EMERALD);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§a更新回放", "§aUpdate Replay"));
        meta.setLore(Arrays.asList(
                Lang.t(player, "§7按当前片段顺序生成新回放并重载试看", "§7Generate new replay by segment order and reload"),
                Lang.t(player, "§7不影响原始回放文件", "§7Does not affect the original replay file")));
        item.setItemMeta(meta);
        return item;
    }
    private ItemStack createReturnItem(Player player) {
        ItemStack item = new ItemStack(Material.WOOD_DOOR);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§c返回", "§cBack"));
        meta.setLore(Arrays.asList(
                Lang.t(player, "§7返回编辑模式（保留当前片段顺序）", "§7Back to editing (current order kept)")));
        item.setItemMeta(meta);
        return item;
    }
    private ItemStack createUndoItem(Player player) {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§b撤销", "§bUndo"));
        meta.setLore(Arrays.asList(
                Lang.t(player, "§7撤销上一步片段操作（裁切/删除/变速/换位）", "§7Undo last segment edit (cut/delete/speed/reorder)")));
        item.setItemMeta(meta);
        return item;
    }
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        String title = event.getView().getTitle();
        if (GuiTracker.is(player, GuiTracker.EDIT_SEGMENTS)
                && Lang.t(player, "§6编辑片段", "§6Edit Segments").equals(title)) {
            handleSegmentsClick(event, player);
        } else if (GuiTracker.is(player, GuiTracker.EDIT_SEGMENT_ACTION)
                && Lang.t(player, "§6片段操作", "§6Segment Action").equals(title)) {
            handleActionClick(event, player);
        }
    }
    private void handleSegmentsClick(InventoryClickEvent event, Player player) {
        int slot = event.getSlot();
        boolean top = event.getClickedInventory() != null
                && event.getClickedInventory().equals(player.getOpenInventory().getTopInventory());
        if (slot == SLOT_UPDATE) {
            event.setCancelled(true);
            revertPick(player);
            plugin.getEditManager().applyUpdate(player);
            player.closeInventory();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> openSegments(player), 1L);
            return;
        }
        if (slot == SLOT_UNDO) {
            event.setCancelled(true);
            revertPick(player);
            if (plugin.getEditManager().undoEdit(player.getUniqueId())) {
                player.sendMessage(Lang.t(player, "§a已撤销上一步片段操作", "§aUndid last segment edit"));
            } else {
                player.sendMessage(Lang.t(player, "§c没有可撤销的操作", "§cNothing to undo"));
            }
            player.closeInventory();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> openSegments(player), 1L);
            return;
        }
        if (slot == SLOT_RETURN) {
            event.setCancelled(true);
            revertPick(player);
            player.closeInventory();
            return;
        }
        if (!top) {
            event.setCancelled(true);
            revertPick(player);
            return;
        }
        boolean isSegmentSlot = isSegmentSlot(slot);
        if (isSegmentSlot) {
            int index = slotIndex(slot);
            Integer held = heldSegment.get(player.getUniqueId());
            if (event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT) {
                event.setCancelled(true);
                revertPick(player);
                openActionGUI(player, index);
                return;
            }
            if (event.getClick() != ClickType.LEFT) {
                event.setCancelled(true);
                return;
            }
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (held == null) {
                if (clicked == null || clicked.getType() == Material.AIR) {
                    return;
                }
                heldSegment.put(player.getUniqueId(), index);
                player.getOpenInventory().setItem(slot, new ItemStack(Material.AIR));
                player.setItemOnCursor(clicked.clone());
                return;
            } else if (held == index) {
                revertPick(player);
                return;
            } else {
                player.setItemOnCursor(null);
                heldSegment.remove(player.getUniqueId());
                plugin.getEditManager().swapSegments(player.getUniqueId(), held, index);
                rerenderSegments(player);
                return;
            }
        }
        event.setCancelled(true);
        revertPick(player);
    }
    @EventHandler
    public void onItemDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (player != null && GuiTracker.is(player, GuiTracker.EDIT_SEGMENTS)
                && heldSegment.containsKey(player.getUniqueId())) {
            event.setCancelled(true);
            revertPick(player);
        }
    }
    private void revertPick(Player player) {
        Integer held = heldSegment.remove(player.getUniqueId());
        if (held == null || held < 0 || held >= SEGMENT_SLOTS.length) {
            player.setItemOnCursor(null);
            return;
        }
        ItemStack cur = player.getItemOnCursor();
        player.setItemOnCursor(null);
        if (cur != null && cur.getType() != Material.AIR) {
            player.getOpenInventory().setItem(SEGMENT_SLOTS[held], cur);
        }
    }
    private void rerenderSegments(Player player) {
        EditSession session = plugin.getEditManager().getSession(player.getUniqueId());
        List<EditSegment> segments = session != null ? session.getSegments() : null;
        int count = segments == null ? 0 : segments.size();
        for (int i = 0; i < SEGMENT_SLOTS.length; i++) {
            player.getOpenInventory().setItem(SEGMENT_SLOTS[i],
                    i < count ? createSegmentItem(player, segments.get(i), i) : new ItemStack(Material.AIR));
        }
        player.updateInventory();
    }
    private void openActionGUI(Player player, int segmentIndex) {
        selectedSegment.put(player.getUniqueId(), segmentIndex);
        boolean en = Lang.isEnglish(player);
        Inventory inventory = Bukkit.createInventory(null, 9,
                Lang.t(player, "§6片段操作", "§6Segment Action"));
        inventory.setItem(0, speedButton(player, 0.5, "§70.5x"));
        inventory.setItem(1, speedButton(player, 1.0, "§f1.0x"));
        inventory.setItem(2, speedButton(player, 1.5, "§e1.5x"));
        inventory.setItem(3, speedButton(player, 2.0, "§c2.0x"));
        ItemStack delItem = new ItemStack(Material.BARRIER);
        ItemMeta delMeta = delItem.getItemMeta();
        delMeta.setDisplayName(Lang.t(player, "§c删除片段", "§cDelete Segment"));
        delMeta.setLore(Arrays.asList(
                Lang.t(player, "§7删除后后续片段自动补位", "§7Later segments shift to fill the gap")));
        delItem.setItemMeta(delMeta);
        inventory.setItem(4, delItem);
        ItemStack backItem = new ItemStack(Material.WOOD_DOOR);
        ItemMeta backMeta = backItem.getItemMeta();
        backMeta.setDisplayName(Lang.t(player, "§c返回", "§cBack"));
        backItem.setItemMeta(backMeta);
        inventory.setItem(8, backItem);
        GuiTracker.open(player, GuiTracker.EDIT_SEGMENT_ACTION);
        player.openInventory(inventory);
    }
    private ItemStack speedButton(Player player, double speed, String label) {
        ItemStack item = new ItemStack(Material.SUGAR);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e设为倍速 ", "§eSet speed ") + label);
        meta.setLore(Arrays.asList(
                Lang.t(player, "§7将该片段播放速度设为 " + formatSpeed(speed) + "x",
                        "§7Set this segment playback speed to " + formatSpeed(speed) + "x")));
        item.setItemMeta(meta);
        return item;
    }
    private void handleActionClick(InventoryClickEvent event, Player player) {
        event.setCancelled(true);
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) {
            return;
        }
        int slot = event.getSlot();
        UUID pid = player.getUniqueId();
        Integer index = selectedSegment.get(pid);
        EditManager manager = plugin.getEditManager();
        if (manager == null || index == null || !manager.isEditing(player)) {
            player.closeInventory();
            return;
        }
        if (slot == 8) {
            openSegments(player);
            return;
        }
        if (slot == 4) {
            manager.deleteSegment(pid, index);
            player.sendMessage(Lang.t(player, "§a已删除片段", "§aSegment deleted"));
            selectedSegment.remove(pid);
            openSegments(player);
            return;
        }
        if (slot >= 0 && slot <= 3) {
            double[] speeds = {0.5, 1.0, 1.5, 2.0};
            manager.setSegmentSpeed(pid, index, speeds[slot]);
            int label = index + 1;
            EditSession s = manager.getSession(pid);
            if (s != null && index >= 0 && index < s.getSegments().size()) {
                label = s.getSegments().get(index).getLabel();
            }
            player.sendMessage(Lang.t(player, "§a片段 " + label + " 倍速已设为 §e" + formatSpeed(speeds[slot]) + "x",
                    "§aSegment " + label + " speed set to §e" + formatSpeed(speeds[slot]) + "x"));
            selectedSegment.remove(pid);
            openSegments(player);
        }
    }
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (GuiTracker.isAny(player, GuiTracker.EDIT_SEGMENTS, GuiTracker.EDIT_SEGMENT_ACTION)) {
            event.setCancelled(true);
        }
    }
    private boolean isSegmentSlot(int slot) {
        for (int s : SEGMENT_SLOTS) {
            if (s == slot) {
                return true;
            }
        }
        return false;
    }
    private int slotIndex(int slot) {
        for (int i = 0; i < SEGMENT_SLOTS.length; i++) {
            if (SEGMENT_SLOTS[i] == slot) {
                return i;
            }
        }
        return -1;
    }
    private String formatTime(int ticks) {
        int totalSeconds = Math.max(0, ticks) / 20;
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }
    private String formatSpeed(double speed) {
        if (speed == (long) speed) {
            return String.valueOf((long) speed);
        }
        return String.valueOf(speed);
    }
}