package com.tex.sheepreplay.gui;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.GameInfo;
import com.tex.sheepreplay.model.ReplayMetadata;
import com.tex.sheepreplay.util.Lang;
import com.tex.sheepreplay.util.MiniCode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class ReplayGUI implements Listener {
    private final SheepReplay plugin;
    private static final int REPLAY_ITEMS_PER_PAGE = 21;
    private static final String GUI_TITLE = "§6回放系统";
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm");
    private static final long AUTO_REFRESH_TICKS = 40L; 
    private static final int FILTER_ALL = 1;
    private static final int FILTER_BILLING = 2;
    private static final int FILTER_GAME = 3;
    private static final int FILTER_EDIT = 4;
    private static final int[] REPLAY_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
    };
    public ReplayGUI(SheepReplay plugin) {
        this.plugin = plugin;
    }
    private final Map<UUID, Integer> playerPages = new ConcurrentHashMap<>();
    private final Map<UUID, Long> seenCacheVersion = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> playerFilters = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> adminModes = new ConcurrentHashMap<>();
    private final Map<UUID, String> rightClickNames = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> rightClickPages = new ConcurrentHashMap<>();
    public void startAutoRefresh() {
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::refreshOpenGuis, AUTO_REFRESH_TICKS, AUTO_REFRESH_TICKS);
    }
    public void clearPlayerState(UUID playerId) {
        playerPages.remove(playerId);
        seenCacheVersion.remove(playerId);
        playerFilters.remove(playerId);
        adminModes.remove(playerId);
        rightClickNames.remove(playerId);
        rightClickPages.remove(playerId);
    }
    private void refreshOpenGuis() {
        long currentVersion = plugin.getStorageManager().getCacheVersion();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!GuiTracker.is(player, GuiTracker.REPLAY_LIST)) {
                continue;
            }
            if (player.getOpenInventory() == null) {
                continue;
            }
            Inventory top = player.getOpenInventory().getTopInventory();
            if (top == null || top.getSize() != 54) {
                continue;
            }
            String title = ChatColor.stripColor(player.getOpenInventory().getTitle());
            if (title == null || (!title.contains("回放") && !title.contains("Replay System"))) {
                continue;
            }
            Long seen = seenCacheVersion.get(player.getUniqueId());
            if (seen == null || seen.longValue() != currentVersion) {
                openReplayList(player, playerPages.getOrDefault(player.getUniqueId(), 1));
            }
        }
    }
    public void openReplayList(Player player) {
        adminModes.put(player.getUniqueId(), false);
        openReplayList(player, 1);
    }
    public void openAdminReplayList(Player player) {
        adminModes.put(player.getUniqueId(), true);
        playerFilters.put(player.getUniqueId(), FILTER_ALL);
        openReplayList(player, 1);
    }
    public void openReplayList(Player player, int page) {
        List<ReplayMetadata> allReplays = plugin.getStorageManager().listReplays();
        List<ReplayMetadata> filteredReplays = new ArrayList<>();
        int filter = playerFilters.getOrDefault(player.getUniqueId(), FILTER_ALL);
        for (ReplayMetadata metadata : allReplays) {
            if (!isVisibleTo(metadata, player)) {
                continue;
            }
            String name = metadata.getName();
            if (filter == FILTER_BILLING && (name == null || !name.startsWith("billing_"))) {
                continue;
            }
            if (filter == FILTER_GAME && name != null && name.startsWith("billing_")) {
                continue;
            }
            if (filter == FILTER_EDIT && !isEditedReplay(metadata)) {
                continue;
            }
            filteredReplays.add(metadata);
        }
        int totalReplays = filteredReplays.size();
        int totalPages = (int) Math.ceil((double) totalReplays / REPLAY_ITEMS_PER_PAGE);
        page = Math.max(1, Math.min(page, Math.max(1, totalPages)));
        playerPages.put(player.getUniqueId(), page);
        seenCacheVersion.put(player.getUniqueId(), plugin.getStorageManager().getCacheVersion());
        Inventory inventory = Bukkit.createInventory(null, 54,
                Lang.t(player, GUI_TITLE, "§6Replay System") + " §7(§e" + page + "§7/§e" + totalPages + "§7)");
        int startIndex = (page - 1) * REPLAY_ITEMS_PER_PAGE;
        int endIndex = Math.min(startIndex + REPLAY_ITEMS_PER_PAGE, filteredReplays.size());
        for (int i = startIndex; i < endIndex; i++) {
            ReplayMetadata metadata = filteredReplays.get(i);
            ItemStack item = createReplayItem(metadata, player);
            inventory.setItem(REPLAY_SLOTS[i - startIndex], item);
        }
        if (page > 1) {
            ItemStack prevPage = createNavigationItem(Material.ARROW,
                    Lang.t(player, "§e上一页", "§ePrevious Page"),
                    Lang.t(player, "§7点击查看第 " + (page - 1) + " 页", "§7Click to view page " + (page - 1)));
            inventory.setItem(45, prevPage);
        }
        if (page < totalPages) {
            ItemStack nextPage = createNavigationItem(Material.ARROW,
                    Lang.t(player, "§e下一页", "§eNext Page"),
                    Lang.t(player, "§7点击查看第 " + (page + 1) + " 页", "§7Click to view page " + (page + 1)));
            inventory.setItem(53, nextPage);
        }
        inventory.setItem(48, createInfoBookItem(player));
        ItemStack closeItem = createCloseItem(player);
        inventory.setItem(49, closeItem);
        inventory.setItem(50, createLangItem(player));
        inventory.setItem(46, createFilterItem(player));
        GuiTracker.open(player, GuiTracker.REPLAY_LIST);
        player.openInventory(inventory);
    }
    private ItemStack createLangItem(Player player) {
        ItemStack item = new ItemStack(Material.BOOK_AND_QUILL);
        ItemMeta meta = item.getItemMeta();
        boolean en = Lang.isEnglish(player);
        meta.setDisplayName(en ? "§eLanguage: " + Lang.langName(player) : "§e语言: " + Lang.langName(player));
        List<String> lore = new ArrayList<>();
        lore.add(en ? "§7Click to switch language" : "§7点击切换显示语言");
        lore.add(en ? "§7Current: " + Lang.langName(player) : "§7当前: " + Lang.langName(player));
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }
    private ItemStack createInfoBookItem(Player player) {
        boolean en = Lang.isEnglish(player);
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        String systemName = plugin.getPluginConfig().getSystemName();
        meta.setDisplayName("§a" + systemName);
        List<String> lore = new ArrayList<>();
        lore.add(en ? "§7" + systemName + " allows players" : "§7" + systemName + "允许玩家");
        lore.add(en ? "§7to watch their recent games" : "§7观看近期游玩过的游戏");
        lore.add("");
        lore.add(en ? "§7Currently supported games:" : "§7回放系统目前支持下列游戏:");
        if (plugin.getGlobalGameConfig() != null && !plugin.getGlobalGameConfig().getGames().isEmpty()) {
            for (GameInfo info : plugin.getGlobalGameConfig().getGames().values()) {
                lore.add("§f  · " + (en ? info.getEnglishName() : info.getDisplayName()));
            }
        } else {
            lore.add("§f  · 起床战争");
            lore.add("§f  · 空岛战争");
            lore.add("§f  · 搭路练习");
            lore.add("§f  · 天坑乱斗");
            lore.add("§f  · 职业战争");
            lore.add("§f  · 团队死斗");
            lore.add("§f  · 竞技场");
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }
    private boolean isAdmin(Player player) {
        return player.isOp() || player.hasPermission("SheepReplay.admin");
    }
    private boolean isAdminMode(Player player) {
        return Boolean.TRUE.equals(adminModes.get(player.getUniqueId()));
    }
    private ItemStack createFilterItem(Player player) {
        boolean en = Lang.isEnglish(player);
        int filter = playerFilters.getOrDefault(player.getUniqueId(), FILTER_ALL);
        ItemStack item = new ItemStack(Material.HOPPER);
        ItemMeta meta = item.getItemMeta();
        String filterName;
        switch (filter) {
            case FILTER_BILLING:
                filterName = en ? "Custom" : "自定义录制";
                break;
            case FILTER_GAME:
                filterName = en ? "Game" : "对局录制";
                break;
            case FILTER_EDIT:
                filterName = en ? "Edited" : "编辑后回放";
                break;
            default:
                filterName = en ? "All" : "全部";
                break;
        }
        meta.setDisplayName(en ? "§eFilter: " + filterName : "§e筛选: " + filterName);
        List<String> lore = new ArrayList<>();
        lore.add(en ? "§7Click to switch filter" : "§7点击切换筛选");
        lore.add((filter == FILTER_ALL ? "§a▶ " : "§7 ") + (en ? "All replays" : "全部回放"));
        lore.add((filter == FILTER_BILLING ? "§a▶ " : "§7 ") + (en ? "Custom recordings" : "自定义录制"));
        lore.add((filter == FILTER_GAME ? "§a▶ " : "§7 ") + (en ? "Game replays" : "对局录制"));
        lore.add((filter == FILTER_EDIT ? "§a▶ " : "§7 ") + (en ? "Edited replays" : "编辑后回放"));
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }
    private boolean isEditedReplay(ReplayMetadata metadata) {
        if (metadata == null) {
            return false;
        }
        if (metadata.isEdited()) {
            return true;
        }
        String name = metadata.getName();
        return name != null && name.startsWith("Edit_");
    }
    private boolean isVisibleTo(ReplayMetadata metadata, Player player) {
        if (isAdminMode(player) && isAdmin(player)) {
            return true;
        }
        String name = metadata.getName();
        if (name == null) {
            return true;
        }
        if (name.startsWith("report_")) {
            return isAdmin(player);
        }
        if (name.startsWith("billing_")) {
            return metadata.getCreatorId() != null && metadata.getCreatorId().equals(player.getUniqueId());
        }
        // 跟随录制(经典决斗)：双方各录一份且互为参与者，只展示自己创建的那份，避免同一局出现双倍回放
        if (name.startsWith("follow_")) {
            return metadata.getCreatorId() != null && metadata.getCreatorId().equals(player.getUniqueId());
        }
        // 竞技场回放（有modeName或kitName）只有参与者才能看到
        boolean isArenaReplay = metadata.getModeName() != null || metadata.getKitName() != null;
        if (isArenaReplay) {
            if (metadata.getParticipantIds() == null || metadata.getParticipantIds().isEmpty()) {
                return false; // 没有参与者信息，仅管理员可见
            }
            return metadata.isParticipant(player.getUniqueId());
        }
        if (metadata.getParticipantIds() == null || metadata.getParticipantIds().isEmpty()) {
            return true;
        }
        return metadata.isParticipant(player.getUniqueId());
    }
    private Material resolveItemMaterial(ReplayMetadata metadata) {
        String name = metadata.getName();
        if (name != null && name.startsWith("billing_")) {
            return Material.EMERALD;
        }
        if (name != null && name.startsWith("report_")) {
            return Material.REDSTONE;
        }
        if (plugin.getGlobalGameConfig() != null) {
            GameInfo info = plugin.getGlobalGameConfig().getGameInfo(metadata);
            if (info != null && info.getItemName() != null) {
                Material material = Material.matchMaterial(info.getItemName());
                if (material != null) {
                    return material;
                }
            }
        }
        return Material.PAPER;
    }
    private ItemStack createReplayItem(ReplayMetadata metadata, Player player) {
        boolean en = Lang.isEnglish(player);
        boolean edited = isEditedReplay(metadata);
        ItemStack item;
        ItemMeta meta;
        if (edited) {
            item = new ItemStack(Material.REDSTONE);
            meta = item.getItemMeta();
            meta.setDisplayName(Lang.t(player, "§e编辑后回放", "§eEdited Replay"));
            List<String> lore = new ArrayList<>();
            lore.add("§7" + DATE_FORMAT.format(new Date(metadata.getStartTime())));
            lore.add("");
            String mapName = metadata.getMapName();
            if (mapName == null || mapName.isEmpty()) {
                mapName = metadata.getWorldName();
            }
            if (mapName == null || mapName.isEmpty()) {
                mapName = en ? "Unknown" : "未知";
            } else if (plugin.getGlobalGameConfig() != null) {
                mapName = plugin.getGlobalGameConfig().getMapDisplayName(metadata, mapName);
            }
            lore.add(en ? "§7Map: §a" + mapName : "§7地图: §a" + mapName);
            String vsLine = formatVersusLine(metadata.getVersusName());
            if (vsLine != null) {
                lore.add(en ? "§7Duel: " + vsLine : "§7对决: " + vsLine);
            }
            lore.add("");
            String mini = MiniCode.generateFromMetadata(metadata);
            lore.add(en ? "§7Server: §a" + mini : "§7服务器: §a" + mini);
            String remark = plugin.getRemarkManager().getRemark(metadata.getName());
            lore.add(en ? "§7Note: §f" + (remark == null ? "N/A" : remark)
                    : "§7备注: §f" + (remark == null ? "无" : remark));
            lore.add(en ? "§7Players: §a" + metadata.getParticipantCount()
                    : "§7人数: §a" + metadata.getParticipantCount());
            lore.add("");
            lore.add(en ? "§eClick to view replay!" : "§e点击查看回放!");
            meta.setLore(lore);
            item.setItemMeta(meta);
            return item;
        }
        item = new ItemStack(resolveItemMaterial(metadata));
        meta = item.getItemMeta();
        String baseName = null;
        if (plugin.getGlobalGameConfig() != null) {
            GameInfo info = plugin.getGlobalGameConfig().getGameInfo(metadata);
            if (info != null) {
                baseName = en ? info.getEnglishName() : info.getDisplayName();
            }
        }
        if (baseName == null || baseName.isEmpty()) {
            String displayName = metadata.getDisplayName();
            if (displayName != null && !displayName.isEmpty()
                    && !displayName.equalsIgnoreCase(metadata.getGameMode())) {
                baseName = displayName;
            } else {
                baseName = metadata.getName();
            }
        }
        String kitName = metadata.getKitName();
        String modeName = metadata.getModeName();
        String title;
        if (kitName != null && !kitName.isEmpty()) {
            if (modeName != null && !modeName.isEmpty()) {
                title = "§a" + baseName + " " + kitName + "[" + modeName + "]";
            } else {
                title = "§a" + baseName + " " + kitName;
            }
        } else if (modeName != null && !modeName.isEmpty()) {
            title = "§a" + baseName + " [" + modeName + "]";
        } else {
            title = "§a" + baseName;
        }
        meta.setDisplayName(title);
        List<String> lore = new ArrayList<>();
        lore.add("§7" + DATE_FORMAT.format(new Date(metadata.getStartTime())));
        lore.add("");
        String mapName = metadata.getMapName();
        if (mapName == null || mapName.isEmpty()) {
            mapName = metadata.getWorldName();
        }
        if (mapName == null || mapName.isEmpty()) {
            mapName = en ? "Unknown" : "未知";
        } else if (plugin.getGlobalGameConfig() != null) {
            mapName = plugin.getGlobalGameConfig().getMapDisplayName(metadata, mapName);
        }
        lore.add(en ? "§7Map: §a" + mapName : "§7地图: §a" + mapName);
        String vsLine = formatVersusLine(metadata.getVersusName());
        if (vsLine != null) {
            lore.add(en ? "§7Duel: " + vsLine : "§7对决: " + vsLine);
        }
        lore.add("");
        if (metadata.isNormalEnd()) {
            lore.add(en ? "§a(Normal game)" : "§a(正常游戏)");
        } else {
            lore.add(en ? "§eSuspected abnormal game" : "§e疑似异常游戏");
        }
        lore.add("");
        // 获胜者（多人玩法如你画我猜：lore 展示获胜玩家；玩家不足强制结束无胜者则不显示）
        String pWinner = metadata.getWinnerName();
        if (pWinner != null && !pWinner.isEmpty()) {
            lore.add(en ? "§7Winner: §a" + pWinner : "§7获胜者: §a" + pWinner);
            lore.add("");
        }
        String mini = MiniCode.generateFromMetadata(metadata);
        lore.add(en ? "§7Server: §a" + mini : "§7服务器: §a" + mini);
        lore.add(en ? "§7Players: §a" + metadata.getParticipantCount() : "§7人数: §a" + metadata.getParticipantCount());
        lore.add("");
        lore.add(en ? "§eClick to view replay!" : "§e点击查看回放!");
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }
    private String formatVersusLine(String displayName) {
        if (displayName == null || !displayName.contains(" vs ")) {
            return null;
        }
        String[] names = displayName.split(" vs ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            if (names[i] == null || names[i].trim().isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("§7 vs ");
            }
            sb.append(i % 2 == 0 ? "§a" : "§c").append(names[i].trim());
        }
        return sb.length() > 0 ? sb.toString() : null;
    }
    private ItemStack createNavigationItem(Material material, String name, String description) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        List<String> lore = new ArrayList<>();
        lore.add(description);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }
    private ItemStack createCloseItem(Player player) {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§c关闭", "§cClose"));
        List<String> lore = new ArrayList<>();
        lore.add(Lang.t(player, "§7点击关闭菜单", "§7Click to close"));
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (!GuiTracker.is(player, GuiTracker.REPLAY_LIST)) {
            return;
        }
        String title = event.getView().getTitle();
        if (!title.startsWith(Lang.t(player, GUI_TITLE, "§6Replay System"))) {
            return;
        }
        event.setCancelled(true);
        ItemStack clickedItem = event.getCurrentItem();
        int slot = event.getSlot();
        ClickType clickType = event.getClick();
        if (clickedItem == null || clickedItem.getType() == Material.AIR) {
            return;
        }
        String cleanTitle = ChatColor.stripColor(event.getView().getTitle());
        String pageStr = cleanTitle.substring(cleanTitle.indexOf("(") + 1, cleanTitle.indexOf("/"));
        pageStr = pageStr.replaceAll("[^0-9]", "");
        int currentPage = Integer.parseInt(pageStr);
        switch (slot) {
            case 45:
                openReplayList(player, currentPage - 1);
                break;
            case 53:
                openReplayList(player, currentPage + 1);
                break;
            case 49:
                player.closeInventory();
                break;
            case 48:
                break;
            case 50:
                Lang.toggleLanguage(player);
                openReplayList(player, currentPage);
                break;
            case 46:
                {
                    int filter = playerFilters.getOrDefault(player.getUniqueId(), FILTER_ALL);
                    filter = (filter % 4) + 1;
                    playerFilters.put(player.getUniqueId(), filter);
                    openReplayList(player, 1);
                }
                break;
            default:
                int replayIndex = -1;
                for (int i = 0; i < REPLAY_SLOTS.length; i++) {
                    if (REPLAY_SLOTS[i] == slot) {
                        replayIndex = i;
                        break;
                    }
                }
                if (replayIndex >= 0) {
                    List<ReplayMetadata> allReplays = plugin.getStorageManager().listReplays();
                    List<ReplayMetadata> filteredReplays = new ArrayList<>();
                    int filter = playerFilters.getOrDefault(player.getUniqueId(), FILTER_ALL);
                    for (ReplayMetadata metadata : allReplays) {
                        if (!isVisibleTo(metadata, player)) {
                            continue;
                        }
                        String name = metadata.getName();
                        if (filter == FILTER_BILLING && (name == null || !name.startsWith("billing_"))) {
                            continue;
                        }
                        if (filter == FILTER_GAME && name != null && name.startsWith("billing_")) {
                            continue;
                        }
                        if (filter == FILTER_EDIT && !isEditedReplay(metadata)) {
                            continue;
                        }
                        filteredReplays.add(metadata);
                    }
                    int startIndex = (currentPage - 1) * REPLAY_ITEMS_PER_PAGE;
                    if (startIndex + replayIndex < filteredReplays.size()) {
                        ReplayMetadata metadata = filteredReplays.get(startIndex + replayIndex);
                        if (clickType == ClickType.RIGHT || clickType == ClickType.SHIFT_RIGHT) {
                            openReplayActions(player, metadata.getName(), currentPage);
                        } else {
                            player.closeInventory();
                            plugin.getReplayManager().playReplay(player, metadata.getName());
                        }
                    }
                }
                break;
        }
    }
    private void openReplayActions(Player player, String replayName, int page) {
        rightClickNames.put(player.getUniqueId(), replayName);
        rightClickPages.put(player.getUniqueId(), page);
        boolean en = Lang.isEnglish(player);
        Inventory inventory = Bukkit.createInventory(null, 9, Lang.t(player, "§6回放操作", "§6Replay Actions"));
        ItemStack noteItem = new ItemStack(Material.NAME_TAG);
        ItemMeta noteMeta = noteItem.getItemMeta();
        noteMeta.setDisplayName(Lang.t(player, "§e修改备注", "§eModify Note"));
        noteMeta.setLore(Arrays.asList(
                Lang.t(player, "§7修改/设置该回放的备注", "§7Set/modify this replay's note")));
        noteItem.setItemMeta(noteMeta);
        inventory.setItem(0, noteItem);
        ItemStack shareItem = new ItemStack(Material.PAPER);
        ItemMeta shareMeta = shareItem.getItemMeta();
        shareMeta.setDisplayName(Lang.t(player, "§e分享回放", "§eShare Replay"));
        shareMeta.setLore(Arrays.asList(
                Lang.t(player, "§7复制播放命令分享给其他玩家", "§7Copy play command to share")));
        shareItem.setItemMeta(shareMeta);
        inventory.setItem(4, shareItem);
        ItemStack backItem = new ItemStack(Material.WOOD_DOOR);
        ItemMeta backMeta = backItem.getItemMeta();
        backMeta.setDisplayName(Lang.t(player, "§c返回", "§cBack"));
        backItem.setItemMeta(backMeta);
        inventory.setItem(8, backItem);
        GuiTracker.open(player, GuiTracker.EDIT_RIGHT_CLICK);
        player.openInventory(inventory);
    }
    @EventHandler
    public void onReplayActionsClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (!GuiTracker.is(player, GuiTracker.EDIT_RIGHT_CLICK)) {
            return;
        }
        String title = event.getView().getTitle();
        if (!Lang.t(player, "§6回放操作", "§6Replay Actions").equals(title)) {
            return;
        }
        event.setCancelled(true);
        UUID pid = player.getUniqueId();
        String replayName = rightClickNames.get(pid);
        int page = rightClickPages.getOrDefault(pid, 1);
        switch (event.getSlot()) {
            case 0: 
                if (replayName != null) {
                    player.closeInventory();
                    GuiTracker.clear(player);
                    plugin.getRemarkManager().openModifyRemarkGUI(player, replayName);
                }
                break;
            case 4: 
                if (replayName != null) {
                    plugin.getShareReplayGUI().openSharePlayerSelect(player, replayName, false);
                }
                break;
            case 8: 
                openReplayList(player, page);
                break;
            default:
                break;
        }
    }
    public void openRecordingSettings(Player player) {
        Inventory inventory = Bukkit.createInventory(null, 9, "录制设置");
        player.openInventory(inventory);
    }
    public void openReplayControls(Player player) {
        Inventory inventory = Bukkit.createInventory(null, 9, "回放控制");
        player.openInventory(inventory);
    }
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (GuiTracker.isAny(player, GuiTracker.REPLAY_LIST, GuiTracker.EDIT_RIGHT_CLICK)) {
            event.setCancelled(true);
        }
    }
}
