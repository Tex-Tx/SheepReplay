package com.tex.sheepreplay.billing;
import org.bukkit.Bukkit;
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
import com.tex.sheepreplay.util.Lang;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
/** 计费录制GUI界面 */
public class RecordGUI implements Listener {
    private final SheepReplay plugin;
    private final BalanceManager balanceManager;
    private final Map<UUID, GUIState> playerStates;
    private static final int BALANCE_SLOT = 2;        
    private static final int DAYCARD_SLOT = 6;        
    private static final int DAILY_REMAINING_SLOT = 4; 
    private static final int DURATION_SLOT = 25;      
    private static final int ACTION_SLOT = 24;        
    private static final int BALANCE_ALERT_SLOT = 19; 
    private static final int AFK_STOP_SLOT = 20;      
    private static final int SINGLE_PLAYER_MODE_SLOT = 28; 
    private static final int PLUGIN_INFO_SLOT = 53;   
    private static final int HELP_SLOT = 45;          
    private static final int LANGUAGE_SLOT = 8;       
    private static final Integer[] DURATION_OPTIONS = {null, 5, 10, 15, 30}; 
    private static final String[] DURATION_NAMES = {"无限时长", "5分钟", "10分钟", "15分钟", "30分钟"};
    private static final String[] DURATION_NAMES_EN = {"Unlimited", "5 min", "10 min", "15 min", "30 min"};
    private static final String GUI_TITLE_ZH = "SheepReplay - 计费录制";
    private static final String GUI_TITLE_EN = "SheepReplay - Billing Recording";
    /** 构造方法，初始化并注册事件 */
    public RecordGUI(SheepReplay plugin, BalanceManager balanceManager) {
        this.plugin = plugin;
        this.balanceManager = balanceManager;
        this.playerStates = new HashMap<>();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    /** 打开录制GUI界面 */
    public void open(Player player) {
        Inventory gui = Bukkit.createInventory(null, 54, Lang.t(player, GUI_TITLE_ZH, GUI_TITLE_EN));
        GUIState state = playerStates.computeIfAbsent(player.getUniqueId(), k -> new GUIState());
        fillBackground(gui);
        updateBalanceDisplay(gui, player);
        updateDayCardDisplay(gui, player);
        updateDailyRemainingDisplay(gui, player);
        updateDurationButton(gui, player, state);
        updateActionButton(gui, player, state);
        updateSettings(gui, player, state);
        addPluginInfo(gui, player);
        addHelpInfo(gui, player);
        updateLanguageButton(gui, player);
        player.openInventory(gui);
    }
    /** 填充GUI背景玻璃 */
    private void fillBackground(Inventory gui) {
        int[] contentSlots = {
            BALANCE_SLOT, DAYCARD_SLOT, DAILY_REMAINING_SLOT, DURATION_SLOT, ACTION_SLOT,
            BALANCE_ALERT_SLOT, AFK_STOP_SLOT, SINGLE_PLAYER_MODE_SLOT, PLUGIN_INFO_SLOT, HELP_SLOT,
            LANGUAGE_SLOT
        };
        for (int i = 0; i < 54; i++) {
            boolean isContentSlot = false;
            for (int slot : contentSlots) {
                if (i == slot) {
                    isContentSlot = true;
                    break;
                }
            }
            if (!isContentSlot) {
                ItemStack glass = new ItemStack(Material.STAINED_GLASS_PANE, 1, (short) 7);
                ItemMeta meta = glass.getItemMeta();
                meta.setDisplayName(" ");
                glass.setItemMeta(meta);
                gui.setItem(i, glass);
            }
        }
    }
    /** 更新余额显示物品 */
    private void updateBalanceDisplay(Inventory gui, Player player) {
        int balance = balanceManager.getBalance(player.getUniqueId());
        ItemStack balanceItem = new ItemStack(Material.GOLD_INGOT);
        ItemMeta meta = balanceItem.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e当前余额", "§eCurrent Balance"));
        List<String> lore = new ArrayList<>();
        lore.add(Lang.t(player, "§7玩家: §f" + player.getName(), "§7Player: §f" + player.getName()));
        lore.add("");
        lore.add(Lang.t(player, "§6余额: §e" + balance + " §6分钟", "§6Balance: §e" + balance + " §6min"));
        meta.setLore(lore);
        balanceItem.setItemMeta(meta);
        gui.setItem(BALANCE_SLOT, balanceItem);
    }
    /** 更新天卡显示物品 */
    private void updateDayCardDisplay(Inventory gui, Player player) {
        DayCardManager dayCardManager = plugin.getDayCardManager();
        if (dayCardManager == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        boolean hasDayCard = dayCardManager.hasValidDayCard(uuid);
        ItemStack dayCardItem;
        if (hasDayCard) {
            int remainingDays = dayCardManager.getRemainingDays(uuid);
            dayCardItem = new ItemStack(Material.NETHER_STAR);
            ItemMeta meta = dayCardItem.getItemMeta();
            meta.setDisplayName(Lang.t(player, "§b§l天卡有效", "§b§lDay Card Active"));
            List<String> lore = new ArrayList<>();
            lore.add(Lang.t(player, "§7您拥有有效的天卡", "§7You have an active day card"));
            lore.add(Lang.t(player, "§b剩余: §e" + remainingDays + " §b天", "§bRemaining: §e" + remainingDays + " §bdays"));
            lore.add("");
            lore.add(Lang.t(player, "§a录制时如天卡有效将", "§aWhile recording, a valid day card"));
            lore.add(Lang.t(player, "§a不消耗余额", "§aconsumes no balance"));
            meta.setLore(lore);
            dayCardItem.setItemMeta(meta);
        } else {
            dayCardItem = new ItemStack(Material.GLASS_BOTTLE);
            ItemMeta meta = dayCardItem.getItemMeta();
            meta.setDisplayName(Lang.t(player, "§7天卡: §c无", "§7Day Card: §cNone"));
            List<String> lore = new ArrayList<>();
            lore.add(Lang.t(player, "§7您当前没有有效天卡", "§7You don't have a valid day card"));
            lore.add(Lang.t(player, "§7录制将消耗余额", "§7Recording will consume balance"));
            meta.setLore(lore);
            dayCardItem.setItemMeta(meta);
        }
        gui.setItem(DAYCARD_SLOT, dayCardItem);
    }
    /** 更新今日剩余时长显示 */
    private void updateDailyRemainingDisplay(Inventory gui, Player player) {
        int todayRemaining = balanceManager.getTodayRemainingMinutes(player.getUniqueId());
        int todayUsed = 720 - todayRemaining;
        String remainingStr;
        if (todayRemaining >= 60) {
            int hours = todayRemaining / 60;
            int mins = todayRemaining % 60;
            remainingStr = Lang.t(player, hours + "小时" + (mins > 0 ? mins + "分" : ""), hours + "h" + (mins > 0 ? mins + "min" : ""));
        } else {
            remainingStr = Lang.t(player, todayRemaining + "分钟", todayRemaining + " min");
        }
        String usedStr;
        if (todayUsed >= 60) {
            int hours = todayUsed / 60;
            int mins = todayUsed % 60;
            usedStr = Lang.t(player, hours + "小时" + (mins > 0 ? mins + "分" : ""), hours + "h" + (mins > 0 ? mins + "min" : ""));
        } else {
            usedStr = Lang.t(player, todayUsed + "分钟", todayUsed + " min");
        }
        ItemStack dailyItem;
        if (todayRemaining <= 0) {
            dailyItem = new ItemStack(Material.BARRIER);
            ItemMeta meta = dailyItem.getItemMeta();
            meta.setDisplayName(Lang.t(player, "§c§l今日时长已用完", "§c§lDaily Time Used Up"));
            List<String> lore = new ArrayList<>();
            lore.add(Lang.t(player, "§7每日最多录制12小时", "§7Max 12 hours of recording per day"));
            lore.add("");
            lore.add(Lang.t(player, "§c今日已使用: §e" + usedStr, "§cUsed today: §e" + usedStr));
            lore.add(Lang.t(player, "§c今日剩余: §c0分钟", "§cRemaining today: §c0 min"));
            lore.add("");
            lore.add(Lang.t(player, "§c请明天再试！", "§cPlease try again tomorrow!"));
            meta.setLore(lore);
            dailyItem.setItemMeta(meta);
        } else {
            dailyItem = new ItemStack(Material.WATCH);
            ItemMeta meta = dailyItem.getItemMeta();
            meta.setDisplayName(Lang.t(player, "§a§l今日剩余时长", "§a§lTime Remaining Today"));
            List<String> lore = new ArrayList<>();
            lore.add(Lang.t(player, "§7每日最多录制12小时", "§7Max 12 hours of recording per day"));
            lore.add("");
            lore.add(Lang.t(player, "§7今日已使用: §e" + usedStr, "§7Used today: §e" + usedStr));
            lore.add(Lang.t(player, "§7今日剩余: §a" + remainingStr, "§7Remaining today: §a" + remainingStr));
            meta.setLore(lore);
            dailyItem.setItemMeta(meta);
        }
        gui.setItem(DAILY_REMAINING_SLOT, dailyItem);
    }
    /** 更新时长选择按钮 */
    private void updateDurationButton(Inventory gui, Player player, GUIState state) {
        int currentIndex = 0;
        for (int i = 0; i < DURATION_OPTIONS.length; i++) {
            if ((DURATION_OPTIONS[i] == null && state.durationMinutes == null) ||
                (DURATION_OPTIONS[i] != null && DURATION_OPTIONS[i].equals(state.durationMinutes))) {
                currentIndex = i;
                break;
            }
        }
        int nextIndex = (currentIndex + 1) % DURATION_OPTIONS.length;
        ItemStack durationItem;
        if (state.durationMinutes == null) {
            durationItem = new ItemStack(Material.WOOL, 1, (short) 13);
            ItemMeta meta = durationItem.getItemMeta();
            meta.setDisplayName(Lang.t(player, "§a§l无限时长", "§a§lUnlimited"));
            List<String> lore = new ArrayList<>();
            lore.add(Lang.t(player, "§7录制直到手动停止", "§7Records until manually stopped"));
            lore.add(Lang.t(player, "§7或余额耗尽", "§7or balance runs out"));
            lore.add("");
            lore.add(Lang.t(player, "§e点击切换为: §b" + DURATION_NAMES[nextIndex], "§eClick to switch to: §b" + DURATION_NAMES_EN[nextIndex]));
            meta.setLore(lore);
            durationItem.setItemMeta(meta);
        } else {
            durationItem = new ItemStack(Material.WOOL, 1, (short) 5);
            ItemMeta meta = durationItem.getItemMeta();
            meta.setDisplayName(Lang.t(player, "§b§l" + state.durationMinutes + "分钟", "§b§l" + state.durationMinutes + " min"));
            List<String> lore = new ArrayList<>();
            lore.add(Lang.t(player, "§7录制" + state.durationMinutes + "分钟后自动停止", "§7Auto-stops after " + state.durationMinutes + " min"));
            lore.add("");
            lore.add(Lang.t(player, "§e点击切换为: §b" + DURATION_NAMES[nextIndex], "§eClick to switch to: §b" + DURATION_NAMES_EN[nextIndex]));
            meta.setLore(lore);
            durationItem.setItemMeta(meta);
        }
        gui.setItem(DURATION_SLOT, durationItem);
    }
    /** 更新录制操作按钮 */
    private void updateActionButton(Inventory gui, Player player, GUIState state) {
        boolean isRecording = plugin.getBillingRecordManager().isRecording(player.getUniqueId());
        DayCardManager dayCardManager = plugin.getDayCardManager();
        boolean hasDayCard = dayCardManager != null && dayCardManager.hasValidDayCard(player.getUniqueId());
        int balance = balanceManager.getBalance(player.getUniqueId());
        int todayRemaining = balanceManager.getTodayRemainingMinutes(player.getUniqueId());
        boolean hasDailyQuota = todayRemaining > 0;
        boolean canRecord = hasDailyQuota && (hasDayCard || balance > 0);
        if (!isRecording) {
            ItemStack startItem = new ItemStack(canRecord ? Material.EMERALD_BLOCK : Material.REDSTONE_BLOCK);
            ItemMeta meta = startItem.getItemMeta();
            if (canRecord) {
                meta.setDisplayName(Lang.t(player, "§a§l开始录制", "§a§lStart Recording"));
            } else {
                meta.setDisplayName(Lang.t(player, "§c§l无法录制", "§c§lCannot Record"));
            }
            List<String> lore = new ArrayList<>();
            lore.add(Lang.t(player, "§7录制时间: §e" + (state.durationMinutes != null ? state.durationMinutes + "分钟" : "无限制"), "§7Recording time: §e" + (state.durationMinutes != null ? state.durationMinutes + " min" : "Unlimited")));
            lore.add("");
            if (!hasDailyQuota) {
                lore.add(Lang.t(player, "§c今日录制时长已用完", "§cDaily recording time used up"));
                lore.add(Lang.t(player, "§c每日最多12小时", "§cMax 12 hours per day"));
            } else if (hasDayCard) {
                lore.add(Lang.t(player, "§b天卡有效，可以录制", "§bDay card active, can record"));
            } else if (balance > 0) {
                lore.add(Lang.t(player, "§a余额充足，可以录制", "§aEnough balance, can record"));
            } else {
                lore.add(Lang.t(player, "§c余额不足，无法录制", "§cInsufficient balance, cannot record"));
            }
            lore.add("");
            if (canRecord) {
                lore.add(Lang.t(player, "§e点击开始录制", "§eClick to start recording"));
            } else if (!hasDailyQuota) {
                lore.add(Lang.t(player, "§c请明天再试", "§cTry again tomorrow"));
            } else {
                lore.add(Lang.t(player, "§c请购买余额或天卡", "§cPlease buy balance or a day card"));
            }
            meta.setLore(lore);
            startItem.setItemMeta(meta);
            gui.setItem(ACTION_SLOT, startItem);
        } else {
            ItemStack stopItem = new ItemStack(Material.REDSTONE_BLOCK);
            ItemMeta meta = stopItem.getItemMeta();
            meta.setDisplayName(Lang.t(player, "§c§l停止录制", "§c§lStop Recording"));
            List<String> lore = new ArrayList<>();
            lore.add(Lang.t(player, "§7点击停止当前录制", "§7Click to stop current recording"));
            lore.add(Lang.t(player, "§7录制结束后将自动结算", "§7Balance will be settled when recording ends"));
            meta.setLore(lore);
            stopItem.setItemMeta(meta);
            gui.setItem(ACTION_SLOT, stopItem);
        }
    }
    /** 更新设置项按钮 */
    private void updateSettings(Inventory gui, Player player, GUIState state) {
        ItemStack alertItem = new ItemStack(Material.WOOL, 1, state.balanceAlertEnabled ? (short) 13 : (short) 14);
        ItemMeta alertMeta = alertItem.getItemMeta();
        alertMeta.setDisplayName(Lang.t(player, state.balanceAlertEnabled ? "§a余额提醒" : "§c余额提醒", state.balanceAlertEnabled ? "§aBalance Alert" : "§cBalance Alert"));
        alertMeta.setLore(Arrays.asList(
            Lang.t(player, state.balanceAlertEnabled ? "§7状态: §a开启" : "§7状态: §c关闭", state.balanceAlertEnabled ? "§7Status: §aON" : "§7Status: §cOFF"),
            "",
            Lang.t(player, "§7余额使用到50%、25%时提醒", "§7Alerts when balance drops to 50%, 25%")
        ));
        alertItem.setItemMeta(alertMeta);
        gui.setItem(BALANCE_ALERT_SLOT, alertItem);
        ItemStack afkItem = new ItemStack(Material.WOOL, 1, state.afkAutoStopEnabled ? (short) 13 : (short) 14);
        ItemMeta afkMeta = afkItem.getItemMeta();
        afkMeta.setDisplayName(Lang.t(player, state.afkAutoStopEnabled ? "§a挂机停止" : "§c挂机停止", state.afkAutoStopEnabled ? "§aAFK Stop" : "§cAFK Stop"));
        afkMeta.setLore(Arrays.asList(
            Lang.t(player, state.afkAutoStopEnabled ? "§7状态: §a开启" : "§7状态: §c关闭", state.afkAutoStopEnabled ? "§7Status: §aON" : "§7Status: §cOFF"),
            "",
            Lang.t(player, "§7停止移动超过20分钟自动停止录制", "§7Auto-stops recording after 20 min without moving")
        ));
        afkItem.setItemMeta(afkMeta);
        gui.setItem(AFK_STOP_SLOT, afkItem);
        ItemStack singlePlayerItem = new ItemStack(Material.WOOL, 1, state.singlePlayerMode ? (short) 13 : (short) 14);
        ItemMeta singlePlayerMeta = singlePlayerItem.getItemMeta();
        singlePlayerMeta.setDisplayName(Lang.t(player, state.singlePlayerMode ? "§a单人模式" : "§c单人模式", state.singlePlayerMode ? "§aSingle Mode" : "§cSingle Mode"));
        singlePlayerMeta.setLore(Arrays.asList(
            Lang.t(player, state.singlePlayerMode ? "§7状态: §a开启" : "§7状态: §c关闭", state.singlePlayerMode ? "§7Status: §aON" : "§7Status: §cOFF"),
            "",
            Lang.t(player, "§7开启后只录制你自己的行为", "§7When on, only your own actions are recorded")
        ));
        singlePlayerItem.setItemMeta(singlePlayerMeta);
        gui.setItem(SINGLE_PLAYER_MODE_SLOT, singlePlayerItem);
    }
    /** 添加插件信息物品 */
    private void addPluginInfo(Inventory gui, Player player) {
        ItemStack infoItem = new ItemStack(Material.PAPER);
        ItemMeta meta = infoItem.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§6SheepReplay回放系统", "§6SheepReplay Replay System"));
        meta.setLore(Arrays.asList(
            Lang.t(player, "§7版本: §e3.0", "§7Version: §e3.0"),
            "",
            Lang.t(player, "§c功能测试中", "§cFeature in testing"),
            Lang.t(player, "§c不代表最终品质", "§cNot final quality")
        ));
        infoItem.setItemMeta(meta);
        gui.setItem(PLUGIN_INFO_SLOT, infoItem);
    }
    /** 添加命令帮助物品 */
    private void addHelpInfo(Inventory gui, Player player) {
        ItemStack helpItem = new ItemStack(Material.BOOK);
        ItemMeta meta = helpItem.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e命令帮助", "§eCommand Help"));
        List<String> lore = new ArrayList<>();
        lore.add(Lang.t(player, "§7快捷命令：", "§7Quick commands:"));
        lore.add("");
        lore.add(Lang.t(player, "§a/record start §7开始录制", "§a/record start §7Start recording"));
        lore.add(Lang.t(player, "§a/record start <分钟> §7指定时长录制", "§a/record start <minutes> §7Record for a set time"));
        lore.add(Lang.t(player, "§c/record stop §7停止录制", "§c/record stop §7Stop recording"));
        lore.add("");
        lore.add(Lang.t(player, "§8例: /record start 10", "§8E.g.: /record start 10"));
        lore.add(Lang.t(player, "§8录制10分钟后自动停止", "§8Auto-stops after 10 minutes"));
        meta.setLore(lore);
        helpItem.setItemMeta(meta);
        gui.setItem(HELP_SLOT, helpItem);
    }
    /** 更新语言切换按钮 */
    private void updateLanguageButton(Inventory gui, Player player) {
        boolean english = Lang.isEnglish(player);
        ItemStack langItem = new ItemStack(Material.MAP);
        ItemMeta meta = langItem.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e切换语言", "§eToggle Language"));
        meta.setLore(Arrays.asList(
                english
                        ? Lang.t(player, "§7当前语言: §a英文", "§7Current language: §aEnglish")
                        : Lang.t(player, "§7当前语言: §a中文", "§7Current language: §aChinese"),
                "",
                english
                        ? Lang.t(player, "§7点击切换为: §b中文", "§7Click to switch to: §b中文")
                        : Lang.t(player, "§7点击切换为: §b英文", "§7Click to switch to: §bEnglish")
        ));
        langItem.setItemMeta(meta);
        gui.setItem(LANGUAGE_SLOT, langItem);
    }
    /** 更新所有在线玩家GUI */
    public void updateAllGUIs() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isGUIOpen(player)) {
                updateBalanceDisplay(player.getOpenInventory().getTopInventory(), player);
            }
        }
    }
    /** 判断玩家是否打开了GUI */
    private boolean isGUIOpen(Player player) {
        return player.getOpenInventory() != null &&
               Lang.t(player, GUI_TITLE_ZH, GUI_TITLE_EN).equals(player.getOpenInventory().getTitle());
    }
    /** 处理GUI点击事件 */
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!GUI_TITLE_ZH.equals(event.getView().getTitle()) && !GUI_TITLE_EN.equals(event.getView().getTitle())) {
            return;
        }
        event.setCancelled(true);
        Inventory inventory = event.getClickedInventory();
        if (inventory == null || inventory == event.getView().getBottomInventory()) {
            return;
        }
        ItemStack clickedItem = event.getCurrentItem();
        if (clickedItem == null || clickedItem.getType() == Material.STAINED_GLASS_PANE) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();
        GUIState state = playerStates.computeIfAbsent(player.getUniqueId(), k -> new GUIState());
        switch (slot) {
            case DURATION_SLOT:
                int currentIndex = 0;
                for (int i = 0; i < DURATION_OPTIONS.length; i++) {
                    if ((DURATION_OPTIONS[i] == null && state.durationMinutes == null) ||
                        (DURATION_OPTIONS[i] != null && DURATION_OPTIONS[i].equals(state.durationMinutes))) {
                        currentIndex = i;
                        break;
                    }
                }
                int nextIndex = (currentIndex + 1) % DURATION_OPTIONS.length;
                state.durationMinutes = DURATION_OPTIONS[nextIndex];
                open(player);
                break;
            case ACTION_SLOT:
                boolean isRecording = plugin.getBillingRecordManager().isRecording(player.getUniqueId());
                if (!isRecording) {
                    boolean started = plugin.getBillingRecordManager().startRecording(
                            player, state.durationMinutes, state.singlePlayerMode);
                    if (started) {
                        player.closeInventory();
                    }
                } else {
                    player.closeInventory();
                    plugin.getBillingRecordManager().stopRecording(player);
                }
                break;
            case BALANCE_ALERT_SLOT:
                state.balanceAlertEnabled = !state.balanceAlertEnabled;
                open(player);
                break;
            case AFK_STOP_SLOT:
                state.afkAutoStopEnabled = !state.afkAutoStopEnabled;
                open(player);
                break;
            case SINGLE_PLAYER_MODE_SLOT:
                state.singlePlayerMode = !state.singlePlayerMode;
                open(player);
                break;
            case PLUGIN_INFO_SLOT:
                break;
            case LANGUAGE_SLOT:
                Lang.toggleLanguage(player);
                player.sendMessage(Lang.isEnglish(player)
                        ? "§aLanguage switched to: §fEnglish (英文)"
                        : "§a已切换语言为: §f中文");
                open(player);
                break;
        }
    }
    /** 处理GUI拖拽事件 */
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (GUI_TITLE_ZH.equals(event.getView().getTitle()) || GUI_TITLE_EN.equals(event.getView().getTitle())) {
            event.setCancelled(true);
        }
    }
    /** 处理GUI关闭事件 */
    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (GUI_TITLE_ZH.equals(event.getView().getTitle()) || GUI_TITLE_EN.equals(event.getView().getTitle())) {
        }
    }
    /** GUI玩家状态数据类 */
    public static class GUIState {
        public Integer durationMinutes = null;
        public boolean balanceAlertEnabled = true;
        public boolean afkAutoStopEnabled = true;
        public boolean singlePlayerMode = false;
    }
}