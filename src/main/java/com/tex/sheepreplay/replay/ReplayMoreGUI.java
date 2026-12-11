package com.tex.sheepreplay.replay;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.PacketContainer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.WeatherType;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.gui.GuiTracker;
import com.tex.sheepreplay.model.ReplayMetadata;
import com.tex.sheepreplay.util.Lang;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
/** 回放更多菜单界面 */
public class ReplayMoreGUI implements Listener {
    private static final String MAIN_TITLE = "§6回放系统";
    private static final String SETTINGS_TITLE = "§6回放设置";
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    private final SheepReplay plugin;
    /** 构造更多菜单并注册事件 */
    public ReplayMoreGUI(SheepReplay plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    /** 打开更多主菜单 */
    public void open(Player player, ReplayInstance instance) {
        boolean isHost = instance != null && instance.isHost(player);
        boolean editing = plugin.getEditManager() != null && plugin.getEditManager().isEditing(player);
        Inventory inventory = Bukkit.createInventory(null, 27, Lang.t(player, MAIN_TITLE, "§6Replay System"));
        inventory.setItem(9, createSignItem(player));
        inventory.setItem(11, createInviteBookItem(player, isHost));
        if (isHost) {
            inventory.setItem(13, createShareItem(player));
        }
        inventory.setItem(15, createMapItem(player));
        inventory.setItem(17, createExitItem(player, editing));
        if (isHost) {
            inventory.setItem(19, createEditItem(player, editing));
            inventory.setItem(21, createModifyRemarkItem(player));
        }
        GuiTracker.open(player, GuiTracker.MORE_MAIN);
        player.openInventory(inventory);
    }
    /** 创建邀请玩家道具 */
    private static ItemStack createInviteBookItem(Player viewer, boolean isHost) {
        ItemStack item = new ItemStack(Material.WRITTEN_BOOK);
        ItemMeta meta = item.getItemMeta();
        if (isHost) {
            meta.setDisplayName(Lang.t(viewer, "§e邀请玩家", "§eInvite Player"));
            meta.setLore(Arrays.asList(Lang.t(viewer, "§7点击邀请其他玩家加入回放", "§7Click to invite players to this replay")));
        } else {
            meta.setDisplayName(Lang.t(viewer, "§7邀请玩家", "§7Invite Player"));
            meta.setLore(Arrays.asList(Lang.t(viewer, "§7仅回放归属者可邀请", "§7Only the replay owner can invite")));
        }
        item.setItemMeta(meta);
        return item;
    }
    /** 创建设置入口道具 */
    private static ItemStack createSignItem(Player viewer) {
        ItemStack item = new ItemStack(Material.SIGN);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§e设置", "§eSettings"));
        meta.setLore(Arrays.asList(Lang.t(viewer, "§7点击打开回放设置", "§7Click to open replay settings")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建回放信息道具 */
    private static ItemStack createInfoBookItem(Player viewer, ReplayInstance instance) {
        boolean en = Lang.isEnglish(viewer);
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§e回放信息", "§eReplay Info"));
        List<String> lore = new ArrayList<>();
        if (instance != null && instance.getCurrentSession() != null && instance.getCurrentSession().getMetadata() != null) {
            ReplayMetadata metadata = instance.getCurrentSession().getMetadata();
            lore.add("");
            lore.add(en
                    ? "§7Recorded at: §f" + DATE_FORMAT.format(new Date(metadata.getStartTime()))
                    : "§7录制时间: §f" + DATE_FORMAT.format(new Date(metadata.getStartTime())));
            lore.add(en ? "§7Duration: §f" + formatDuration(metadata.getDuration(), true)
                    : "§7时长: §f" + formatDuration(metadata.getDuration(), false));
            lore.add(en ? "§7World: §f" + (metadata.getWorldName() != null ? metadata.getWorldName() : "Unknown")
                    : "§7世界: §f" + (metadata.getWorldName() != null ? metadata.getWorldName() : "未知"));
            lore.add(en ? "§7Players: §f" + metadata.getParticipantCount() : "§7参与玩家: §f" + metadata.getParticipantCount());
            if (metadata.getName() != null && metadata.getName().startsWith("report_")) {
                lore.add(en ? "§cReported player: §f" + (metadata.getCreatorName() != null ? metadata.getCreatorName() : "Unknown")
                        : "§c被举报玩家: §f" + (metadata.getCreatorName() != null ? metadata.getCreatorName() : "未知"));
            }
        } else {
            lore.add(Lang.t(viewer, "§7暂无回放信息", "§7No replay info"));
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }
    /** 创建分享回放道具 */
    private static ItemStack createShareItem(Player viewer) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§e分享回放", "§eShare Replay"));
        meta.setLore(Arrays.asList(Lang.t(viewer, "§7点击分享回放给其他玩家", "§7Click to share replay to other players")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建语言切换道具 */
    private static ItemStack createMapItem(Player viewer) {
        ItemStack item = new ItemStack(Material.MAP);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§e切换语言", "§eToggle Language"));
        meta.setLore(Arrays.asList(Lang.t(viewer, "§7点击切换中/英文显示", "§7Click to toggle language")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建编辑回放道具 */
    private static ItemStack createEditItem(Player viewer, boolean editing) {
        ItemStack item;
        ItemMeta meta;
        if (editing) {
            item = new ItemStack(Material.EMERALD);
            meta = item.getItemMeta();
            meta.setDisplayName(Lang.t(viewer, "§a编辑模式", "§aEditing Mode"));
            meta.setLore(Arrays.asList(
                    Lang.t(viewer, "§7当前处于编辑模式", "§7You are editing this replay"),
                    Lang.t(viewer, "§7请使用底部门按钮保存并退出编辑", "§7Use the door button to save & exit")));
        } else {
            item = new ItemStack(Material.ANVIL);
            meta = item.getItemMeta();
            meta.setDisplayName(Lang.t(viewer, "§e编辑回放", "§eEdit Replay"));
            meta.setLore(Arrays.asList(
                    Lang.t(viewer, "§7点击进入回放编辑模式", "§7Click to enter replay edit mode"),
                    Lang.t(viewer, "§7将复制到临时目录编辑，不影响原文件", "§7Edits are done in a temp dir, original untouched")));
        }
        item.setItemMeta(meta);
        return item;
    }
    /** 创建修改备注道具 */
    private static ItemStack createModifyRemarkItem(Player viewer) {
        ItemStack item = new ItemStack(Material.NAME_TAG);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§e修改备注", "§eModify Note"));
        meta.setLore(Arrays.asList(
                Lang.t(viewer, "§7点击修改当前回放的备注", "§7Click to modify this replay's note")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建退出道具 */
    private static ItemStack createExitItem(Player viewer, boolean editing) {
        ItemStack item = new ItemStack(Material.WOOD_DOOR);
        ItemMeta meta = item.getItemMeta();
        if (editing) {
            meta.setDisplayName(Lang.t(viewer, "§c保存并退出", "§cSave & Exit"));
            meta.setLore(Arrays.asList(
                    Lang.t(viewer, "§7可选择保存或放弃修改后退出", "§7Choose to save or discard changes then exit")));
        } else {
            meta.setDisplayName(Lang.t(viewer, "§c离开回放", "§cLeave Replay"));
            meta.setLore(Arrays.asList(Lang.t(viewer, "§7点击退出回放", "§7Click to leave replay")));
        }
        item.setItemMeta(meta);
        return item;
    }
    /** 格式化时长文本 */
    private static String formatDuration(long milliseconds, boolean en) {
        if (milliseconds <= 0) {
            return en ? "Unknown" : "未知";
        }
        long seconds = milliseconds / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;
        seconds = seconds % 60;
        minutes = minutes % 60;
        StringBuilder sb = new StringBuilder();
        if (hours > 0) {
            sb.append(hours).append(en ? "h " : "小时");
        }
        if (minutes > 0) {
            sb.append(minutes).append(en ? "min " : "分钟");
        }
        sb.append(seconds).append(en ? "s" : "秒");
        return sb.toString();
    }
    /** 打开设置菜单 */
    private void openSettings(Player player, ReplayInstance instance) {
        boolean isHost = instance != null && instance.isHost(player);
        Inventory inventory = Bukkit.createInventory(null, 9, Lang.t(player, SETTINGS_TITLE, "§6Replay Settings"));
        inventory.setItem(0, createParticleToggleItem(player, instance));
        if (isHost) {
            inventory.setItem(1, createDebugToggleItem(player, instance));
            inventory.setItem(2, createWeatherItem(player, instance));
        }
        inventory.setItem(4, createNightVisionItem(player, instance));
        inventory.setItem(5, createFlightSpeedItem(player, instance));
        inventory.setItem(6, createSeekIntervalItem(player, instance));
        inventory.setItem(7, createCustomJumpItem(player));
        GuiTracker.open(player, GuiTracker.MORE_SETTINGS);
        player.openInventory(inventory);
    }
    /** 创建粒子开关道具 */
    private ItemStack createParticleToggleItem(Player player, ReplayInstance instance) {
        boolean enabled = instance == null || instance.isViewerParticlesEnabled(player.getUniqueId());
        ItemStack item = new ItemStack(Material.LEVER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e粒子开关", "§eParticles"));
        meta.setLore(Arrays.asList(
                enabled ? Lang.t(player, "§a当前: 已开启", "§aStatus: ON") : Lang.t(player, "§c当前: 已关闭", "§cStatus: OFF"),
                Lang.t(player, "§7点击" + (enabled ? "关闭" : "开启") + "回放粒子",
                        "§7Click to " + (enabled ? "disable" : "enable") + " replay particles")
        ));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建调试开关道具 */
    private ItemStack createDebugToggleItem(Player player, ReplayInstance instance) {
        boolean enabled = instance != null && instance.isDebugMode();
        ItemStack item = new ItemStack(Material.BOOK_AND_QUILL);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§6调试开关", "§6Debug Mode"));
        meta.setLore(Arrays.asList(
                Lang.t(player, "§7仅管理员可用", "§7Admin only"),
                enabled ? Lang.t(player, "§a当前: 已开启", "§aStatus: ON") : Lang.t(player, "§c当前: 已关闭", "§cStatus: OFF"),
                Lang.t(player, "§7开启后显示玩家攻击信息", "§7Shows player attack info when on")
        ));
        item.setItemMeta(meta);
        return item;
    }
    /** 天气状态枚举 */
    private enum WeatherState { CLEAR, RAIN, STORM }
    /** 创建天气设置道具 */
    private ItemStack createWeatherItem(Player player, ReplayInstance instance) {
        WeatherState state = getCurrentWeather(instance);
        ItemStack item = new ItemStack(Material.WATER_BUCKET);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e天气设置", "§eWeather"));
        String status;
        String hint;
        switch (state) {
            case RAIN:
                status = Lang.t(player, "§b当前: 下雨", "§bStatus: Rain");
                hint = Lang.t(player, "§7点击切换为雷暴", "§7Click to switch to thunderstorm");
                break;
            case STORM:
                status = Lang.t(player, "§e当前: 雷暴", "§eStatus: Thunderstorm");
                hint = Lang.t(player, "§7点击切换为晴朗", "§7Click to switch to clear");
                break;
            default:
                status = Lang.t(player, "§a当前: 晴朗", "§aStatus: Clear");
                hint = Lang.t(player, "§7点击切换为下雨", "§7Click to switch to rain");
                break;
        }
        meta.setLore(Arrays.asList(status, hint));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建夜视模式道具 */
    private ItemStack createNightVisionItem(Player player, ReplayInstance instance) {
        boolean on = instance != null && instance.isNightVisionEnabled(player.getUniqueId());
        ItemStack item = new ItemStack(Material.GLOWSTONE_DUST);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e夜视模式", "§eNight Vision"));
        meta.setLore(Arrays.asList(
                on ? Lang.t(player, "§a当前: 已开启", "§aStatus: ON") : Lang.t(player, "§c当前: 已关闭", "§cStatus: OFF"),
                Lang.t(player, "§7点击开启/关闭夜视", "§7Click to toggle night vision"),
                Lang.t(player, "§7再点一下关闭", "§7Click again to turn off")));
        item.setItemMeta(meta);
        return item;
    }
    private static final String[] FLY_SPEED_NAMES = {"0.1x", "0.2x", "0.3x", "0.5x"};
    private static final String[] SEEK_INTERVAL_OPTIONS = {"1Tick", "5秒", "10秒", "30秒", "60秒"};
    /** 获取跳转时长名称 */
    private String seekIntervalName(Player player, ReplayInstance instance) {
        int idx = instance != null ? instance.getSeekIntervalIndex(player.getUniqueId()) : 2;
        return SEEK_INTERVAL_OPTIONS[idx];
    }
    /** 创建跳转时长道具 */
    private ItemStack createSeekIntervalItem(Player player, ReplayInstance instance) {
        ItemStack item = new ItemStack(Material.WATCH);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e快进/快退时长", "§eSeek Interval"));
        meta.setLore(Arrays.asList(
                Lang.t(player, "§7当前: §e" + seekIntervalName(player, instance),
                        "§7Current: §e" + seekIntervalName(player, instance)),
                Lang.t(player, "§7点击调整快进/快退的时长", "§7Click to adjust seek interval"),
                Lang.t(player, "§7可选: 1Tick/5秒/10秒/30秒/60秒", "§7Options: 1Tick/5s/10s/30s/60s")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建自定义跳转道具 */
    private ItemStack createCustomJumpItem(Player player) {
        ItemStack item = new ItemStack(Material.WATCH);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§e自定义跳转", "§eCustom Jump"));
        meta.setLore(Arrays.asList(
                Lang.t(player, "§7点击输入时间并跳转到该节点", "§7Click to input a time and jump to it"),
                Lang.t(player, "§7格式: §fMM:SS", "§7Format: §fMM:SS"),
                Lang.t(player, "§7每次使用间隔10秒", "§7Cooldown: 10s between uses")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建飞行速度道具 */
    private ItemStack createFlightSpeedItem(Player player, ReplayInstance instance) {
        int idx = instance != null ? instance.getFlightSpeedIndex(player.getUniqueId()) : 0;
        ItemStack item = new ItemStack(Material.FEATHER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(player, "§b回放飞行速度", "§bFlight Speed"));
        meta.setLore(Arrays.asList(
                Lang.t(player, "§7当前: §e" + FLY_SPEED_NAMES[idx], "§7Current: §e" + FLY_SPEED_NAMES[idx]),
                Lang.t(player, "§7点击调整回放飞行速度", "§7Click to adjust replay flight speed")));
        item.setItemMeta(meta);
        return item;
    }
    /** 获取当前天气状态 */
    private WeatherState getCurrentWeather(ReplayInstance instance) {
        World world = instance != null ? instance.getReplayWorld() : null;
        if (world == null) {
            return WeatherState.CLEAR;
        }
        if (world.isThundering()) {
            return WeatherState.STORM;
        }
        if (world.hasStorm()) {
            return WeatherState.RAIN;
        }
        return WeatherState.CLEAR;
    }
    /** 应用天气设置到世界 */
    private void applyWeather(ReplayInstance instance, WeatherState state) {
        World world = instance != null ? instance.getReplayWorld() : null;
        if (world == null) {
            return;
        }
        int longDuration = 1000000; 
        switch (state) {
            case RAIN:
                world.setStorm(true);
                world.setThundering(false);
                world.setWeatherDuration(longDuration);
                world.setThunderDuration(longDuration);
                pushWeatherToViewers(instance, WeatherState.RAIN);
                break;
            case STORM:
                world.setStorm(true);
                world.setThundering(true);
                world.setWeatherDuration(longDuration);
                world.setThunderDuration(longDuration);
                pushWeatherToViewers(instance, WeatherState.STORM);
                break;
            default: 
                world.setStorm(false);
                world.setThundering(false);
                world.setWeatherDuration(longDuration);
                world.setThunderDuration(longDuration);
                pushWeatherToViewers(instance, WeatherState.CLEAR);
                break;
        }
    }
    /** 推送天气状态到观看者 */
    private void pushWeatherToViewers(ReplayInstance instance, WeatherState state) {
        if (instance == null) {
            return;
        }
        boolean rain = state == WeatherState.RAIN || state == WeatherState.STORM;
        boolean thunder = state == WeatherState.STORM;
        for (Player viewer : instance.getViewers().values()) {
            sendGameState(viewer, 1, rain ? 1.0F : 0.0F);
            sendGameState(viewer, 2, thunder ? 1.0F : 0.0F);
            if (rain) {
                viewer.setPlayerWeather(WeatherType.DOWNFALL);
            } else {
                viewer.resetPlayerWeather();
            }
        }
    }
    /** 发送游戏状态包 */
    private void sendGameState(Player player, int reason, float value) {
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.GAME_STATE_CHANGE);
            packet.getIntegers().write(0, reason);
            packet.getFloat().write(0, value);
            ProtocolLibrary.getProtocolManager().sendServerPacket(player, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("发送天气状态包失败(" + reason + "): " + e.getMessage());
        }
    }
    /** 处理菜单点击事件 */
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        String title = event.getView().getTitle();
        if (GuiTracker.is(player, GuiTracker.MORE_MAIN) && isOwnGui(title, MAIN_TITLE, "§6Replay System")) {
            handleMainClick(event, player);
        } else if (GuiTracker.is(player, GuiTracker.MORE_SETTINGS) && isOwnGui(title, SETTINGS_TITLE, "§6Replay Settings")) {
            handleSettingsClick(event, player);
        }
    }
    private boolean isOwnGui(String title, String zhTitle, String enTitle) {
        return zhTitle.equals(title) || enTitle.equals(title);
    }
    /** 处理主菜单点击 */
    private void handleMainClick(InventoryClickEvent event, Player player) {
        event.setCancelled(true);
        ItemStack clickedItem = event.getCurrentItem();
        if (clickedItem == null || clickedItem.getType() == Material.AIR) {
            return;
        }
        int slot = event.getSlot();
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null) {
            player.closeInventory();
            return;
        }
        boolean editing = plugin.getEditManager() != null && plugin.getEditManager().isEditing(player);
        switch (slot) {
            case 9: 
                openSettings(player, instance);
                break;
            case 19: 
                if (!instance.isHost(player)) {
                    player.sendMessage(Lang.t(player, "§c只有回放归属者才能编辑回放!", "§cOnly the replay owner can edit!"));
                    return;
                }
                if (editing) {
                    player.sendMessage(Lang.t(player,
                            "§7请使用底部门按钮保存并退出编辑", "§7Use the door button to save & exit editing"));
                } else {
                    player.closeInventory();
                    GuiTracker.clear(player);
                    plugin.getEditManager().enterEdit(player, instance);
                }
                break;
            case 21: 
                if (!instance.isHost(player)) {
                    player.sendMessage(Lang.t(player, "§c只有回放归属者才能修改备注!", "§cOnly the replay owner can modify the note!"));
                    return;
                }
                player.closeInventory();
                String currentName = instance.getCurrentSession() != null ? instance.getCurrentSession().getName() : null;
                if (currentName == null) {
                    player.sendMessage(Lang.t(player, "§c无法修改该回放的备注", "§cCannot modify the note of this replay"));
                } else {
                    plugin.getRemarkManager().openModifyRemarkGUI(player, currentName);
                }
                break;
            case 11: 
                if (!instance.isHost(player)) {
                    player.sendMessage(Lang.t(player, "§c只有回放归属者才能邀请玩家!", "§cOnly the replay owner can invite players!"));
                    return;
                }
                plugin.getShareReplayGUI().openInvitePlayerSelect(player, instance);
                break;
            case 13: 
                if (!instance.isHost(player)) {
                    player.sendMessage(Lang.t(player, "§c只有回放归属者才能分享回放!", "§cOnly the replay owner can share!"));
                    return;
                }
                ReplayMetadata metadata = instance.getCurrentSession() != null ? instance.getCurrentSession().getMetadata() : null;
                if (metadata != null) {
                    plugin.getShareReplayGUI().openSharePlayerSelect(player, metadata.getName(), true);
                } else {
                    player.sendMessage(Lang.t(player, "§c无法分享此回放", "§cCannot share this replay"));
                }
                break;
            case 15: 
                Lang.toggleLanguage(player);
                boolean toggledEn = Lang.isEnglish(player);
                player.sendMessage(toggledEn
                        ? "§aLanguage switched: §e" + Lang.langName(player)
                        : "§a已切换语言: §e" + Lang.langName(player));
                instance.refreshLanguageForViewer(player);
                open(player, instance);
                break;
            case 17: 
                player.closeInventory();
                if (editing) {
                    plugin.getEditManager().openSaveChoice(player);
                } else {
                    player.closeInventory();
                    plugin.getReplayControls().exitReplay(player);
                }
                break;
            default:
                break;
        }
    }
    /** 处理设置菜单点击 */
    private void handleSettingsClick(InventoryClickEvent event, Player player) {
        event.setCancelled(true);
        ItemStack clickedItem = event.getCurrentItem();
        if (clickedItem == null || clickedItem.getType() == Material.AIR) {
            return;
        }
        int slot = event.getSlot();
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null) {
            player.closeInventory();
            return;
        }
        if (slot == 0) { 
            boolean enabled = instance.isViewerParticlesEnabled(player.getUniqueId());
            instance.setViewerParticles(player.getUniqueId(), !enabled);
            player.sendMessage(enabled
                    ? Lang.t(player, "§c已关闭回放粒子", "§cReplay particles disabled")
                    : Lang.t(player, "§a已开启回放粒子", "§aReplay particles enabled"));
            event.getInventory().setItem(0, createParticleToggleItem(player, instance));
        } else if (slot == 1) { 
            if (!player.isOp() && !player.hasPermission("SheepReplay.admin") && !player.hasPermission("SheepReplay.debug")) {
                player.sendMessage(Lang.t(player, "§c你没有使用调试功能的权限!", "§cYou do not have permission to use debug mode!"));
                return;
            }
            boolean enabled = instance.isDebugMode();
            instance.setDebugMode(!enabled);
            player.sendMessage(enabled
                    ? Lang.t(player, "§c已关闭调试模式", "§cDebug mode disabled")
                    : Lang.t(player, "§a已开启调试模式", "§aDebug mode enabled"));
            event.getInventory().setItem(1, createDebugToggleItem(player, instance));
        } else if (slot == 2) { 
            WeatherState current = getCurrentWeather(instance);
            WeatherState next;
            switch (current) {
                case RAIN:
                    next = WeatherState.STORM;
                    break;
                case STORM:
                    next = WeatherState.CLEAR;
                    break;
                default:
                    next = WeatherState.RAIN;
                    break;
            }
            applyWeather(instance, next);
            String message;
            switch (next) {
                case RAIN:
                    message = Lang.t(player, "§b已切换天气: 下雨", "§bWeather switched to rain");
                    break;
                case STORM:
                    message = Lang.t(player, "§e已切换天气: 雷暴", "§eWeather switched to thunderstorm");
                    break;
                default:
                    message = Lang.t(player, "§a已切换天气: 晴朗", "§aWeather switched to clear");
                    break;
            }
            player.sendMessage(message);
            event.getInventory().setItem(2, createWeatherItem(player, instance));
        } else if (slot == 4) { 
            boolean on = instance.isNightVisionEnabled(player.getUniqueId());
            instance.setNightVision(player, !on);
            player.sendMessage(on
                    ? Lang.t(player, "§c已关闭夜视模式", "§cNight vision disabled")
                    : Lang.t(player, "§a已开启夜视模式", "§aNight vision enabled"));
            event.getInventory().setItem(4, createNightVisionItem(player, instance));
        } else if (slot == 5) {
            int idx = instance.cycleFlightSpeed(player);
            player.sendMessage(Lang.t(player, "§a回放飞行速度已切换为 §e" + FLY_SPEED_NAMES[idx],
                    "§aFlight speed switched to §e" + FLY_SPEED_NAMES[idx]));
            event.getInventory().setItem(5, createFlightSpeedItem(player, instance));
        } else if (slot == 6) {
            instance.cycleSeekInterval(player);
            String name = seekIntervalName(player, instance);
            player.sendMessage(Lang.t(player, "§a快进/快退时长已切换为 §e" + name,
                    "§aSeek interval switched to §e" + name));
            event.getInventory().setItem(6, createSeekIntervalItem(player, instance));
            if (plugin.getReplayControls() != null) {
                plugin.getReplayControls().updateSeekItems(player);
            }
        } else if (slot == 7) {
            player.closeInventory();
            GuiTracker.clear(player);
            plugin.getReplayManager().openCustomJumpGUI(player);
        }
    }
    /** 处理菜单拖拽事件 */
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (GuiTracker.isAny(player, GuiTracker.MORE_MAIN, GuiTracker.MORE_SETTINGS)) {
            event.setCancelled(true);
        }
    }
}
