package com.tex.sheepreplay.replay;
import com.tex.sheepreplay.network.Channel;
import com.tex.sheepreplay.util.NMSUtil;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.gui.GuiTracker;
import com.tex.sheepreplay.util.Lang;

import java.util.*;
/** 回放控制道具与事件监听 */
public class ReplayControls implements Listener {
    private final SheepReplay plugin;
    private final Map<UUID, ItemStack[]> originalInventories;
    private final Map<UUID, Long> lastSeekTime = new HashMap<>();
    private static final long SEEK_COOLDOWN = 500;
    private static final int SLOT_TELEPORT = 0;
    private static final int SLOT_SPEED_DOWN = 2;
    private static final int SLOT_REWIND = 3;
    private static final int SLOT_PLAY_PAUSE = 4;
    private static final int SLOT_FAST_FORWARD = 5;
    private static final int SLOT_SPEED_UP = 6;
    private static final int SLOT_MORE = 8;
    private static final int SLOT_SEGMENTS = 1;
    private static final int SLOT_CUT = 7;
    private static final double[] SPEEDS = {0.25, 0.5, 1, 2, 4};
    private static final String TEXTURE_CUT = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNWM5OWRmYjI3MDRlMWJkNmU3ZmFjZmI0M2IzZTZmYmFiYWYxNmViYzdlMWZhYjA3NDE3YTZjNDY0ZTFkIn19fQ==";
    private static final String TEXTURE_SEGMENTS = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOTliMmJkMjliOWYzNmUyNjU0MTdkOGQxODc0NTE0OTI1OWFhZDRjOGZiNTU1NmJkNTNkYzIzZDYzYTczNWEyIn19fQ==";
    private static final String TEXTURE_FAST_FORWARD = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOThmMjkzZjI5NDk4MGQ3MzJmNTIzMzIxYzM0YTRjZGNjM2U2ZjllMzZjOTMyMGUxNTBmMWNjZTMxYWE1In19fQ==";
    private static final String TEXTURE_REWIND = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYzRlNDkwZTE2NThiZmRlNGQ0ZWYxZWE3Y2Q2NDZjNTM1MzM3NzkwNWExMzY5Yjg2ZWU5NjY3NDZhZTI1Y2E3In19fQ==";
    private static final String TEXTURE_SPEED_UP = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNjBiNTVmNzQ2ODFjNjgyODNhMWMxY2U1MWYxYzgzYjUyZTI5NzFjOTFlZTM0ZWZjYjU5OGRmMzk5MGE3ZTcifX19";
    private static final String TEXTURE_SPEED_DOWN = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYzNlNGI1MzNlNGJhMmRmZjdjMGZhOTBmNjdlOGJlZjM2NDI4YjZjYjA2YzQ1MjYyNjMxYjBiMjVkYjg1YiJ9fX0=";
    /** 构造回放控制器 */
    public ReplayControls(SheepReplay plugin) {
        this.plugin = plugin;
        this.originalInventories = new HashMap<>();
    }
    /** 发放房主控制道具 */
    public void giveControlItems(Player player) {
        PlayerInventory inventory = player.getInventory();
        if (!originalInventories.containsKey(player.getUniqueId())) {
            originalInventories.put(player.getUniqueId(), inventory.getContents());
        }
        inventory.clear();
        inventory.setItem(SLOT_TELEPORT, createTeleportItem(player));
        inventory.setItem(SLOT_SPEED_DOWN, createSpeedDownItem(player, 1));
        inventory.setItem(SLOT_REWIND, createRewindItem(player, seekIntervalFor(player)));
        inventory.setItem(SLOT_PLAY_PAUSE, createPlayPauseItem(player, false));
        inventory.setItem(SLOT_FAST_FORWARD, createForwardItem(player, seekIntervalFor(player)));
        inventory.setItem(SLOT_SPEED_UP, createSpeedUpItem(player, 1));
        inventory.setItem(SLOT_MORE, createMoreItem(player));
        player.updateInventory();
    }
    /** 发放访客控制道具 */
    public void giveGuestControlItems(Player player) {
        PlayerInventory inventory = player.getInventory();
        if (!originalInventories.containsKey(player.getUniqueId())) {
            originalInventories.put(player.getUniqueId(), inventory.getContents());
        }
        inventory.clear();
        inventory.setItem(SLOT_TELEPORT, createTeleportItem(player));
        inventory.setItem(SLOT_MORE, createMoreItem(player));
        player.updateInventory();
    }
    /** 发放编辑模式道具 */
    public void giveEditingControlItems(Player player) {
        PlayerInventory inventory = player.getInventory();
        if (!originalInventories.containsKey(player.getUniqueId())) {
            originalInventories.put(player.getUniqueId(), inventory.getContents());
        }
        inventory.clear();
        inventory.setItem(SLOT_TELEPORT, createTeleportItem(player));
        inventory.setItem(SLOT_SEGMENTS, createSegmentsItem(player));
        inventory.setItem(SLOT_SPEED_DOWN, createSpeedDownItem(player, 1));
        inventory.setItem(SLOT_REWIND, createRewindItem(player, seekIntervalFor(player)));
        inventory.setItem(SLOT_PLAY_PAUSE, createPlayPauseItem(player, false));
        inventory.setItem(SLOT_FAST_FORWARD, createForwardItem(player, seekIntervalFor(player)));
        inventory.setItem(SLOT_SPEED_UP, createSpeedUpItem(player, 1));
        inventory.setItem(SLOT_CUT, createCutItem(player));
        inventory.setItem(SLOT_MORE, createMoreItem(player));
        player.updateInventory();
    }
    /** 还原玩家原始背包 */
    public void restoreOriginalInventory(Player player) {
        ItemStack[] original = originalInventories.remove(player.getUniqueId());
        if (original != null) {
            PlayerInventory inventory = player.getInventory();
            inventory.setContents(original);
            player.updateInventory();
        }
    }
    /** 更新播放暂停按钮 */
    public void updatePlayPauseItem(Player player, boolean isPlaying) {
        player.getInventory().setItem(SLOT_PLAY_PAUSE, createPlayPauseItem(player, isPlaying));
        player.updateInventory();
    }
    /** 更新速度按钮 */
    public void updateSpeedItems(Player player, double currentSpeed) {
        player.getInventory().setItem(SLOT_SPEED_DOWN, createSpeedDownItem(player, currentSpeed));
        player.getInventory().setItem(SLOT_SPEED_UP, createSpeedUpItem(player, currentSpeed));
        player.updateInventory();
    }
    /** 更新快进快退按钮 */
    public void updateSeekItems(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        int ticks = instance != null ? instance.getSeekIntervalTicks(player.getUniqueId()) : 200;
        player.getInventory().setItem(SLOT_REWIND, createRewindItem(player, ticks));
        player.getInventory().setItem(SLOT_FAST_FORWARD, createForwardItem(player, ticks));
        player.updateInventory();
    }
    /** 格式化跳转时长文本 */
    public static String formatSeekName(Player viewer, int ticks) {
        if (ticks == 1) {
            return Lang.t(viewer, "1Tick", "1Tick");
        }
        return ticks / 20 + Lang.t(viewer, "秒", "s");
    }
    /** 获取玩家跳转间隔 */
    private int seekIntervalFor(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        return instance != null ? instance.getSeekIntervalTicks(player.getUniqueId()) : 200;
    }
    /** 更新为结束状态按钮 */
    public void updateToFinishedState(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        boolean host = instance != null && instance.isHost(player);
        PlayerInventory inventory = player.getInventory();
        inventory.setItem(SLOT_SPEED_DOWN, null);
        inventory.setItem(SLOT_REWIND, null);
        inventory.setItem(SLOT_FAST_FORWARD, null);
        inventory.setItem(SLOT_SPEED_UP, null);
        if (host) {
            inventory.setItem(SLOT_PLAY_PAUSE, createRestartItem(player));
        } else {
            inventory.setItem(SLOT_PLAY_PAUSE, null);
        }
        player.updateInventory();
    }
    /** 批量更新结束状态 */
    public void updateToFinishedState(Collection<Player> viewers) {
        for (Player viewer : viewers) {
            updateToFinishedState(viewer);
        }
    }
    /** 更新为播放状态按钮 */
    public void updateToPlayingState(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        boolean host = instance != null && instance.isHost(player);
        PlayerInventory inventory = player.getInventory();
        if (host) {
            double playingSpeed = instance != null ? instance.getSpeed() : 1;
            inventory.setItem(SLOT_SPEED_DOWN, createSpeedDownItem(player, playingSpeed));
            inventory.setItem(SLOT_REWIND, createRewindItem(player, seekIntervalFor(player)));
            inventory.setItem(SLOT_PLAY_PAUSE, createPlayPauseItem(player, true));
            inventory.setItem(SLOT_FAST_FORWARD, createForwardItem(player, seekIntervalFor(player)));
            inventory.setItem(SLOT_SPEED_UP, createSpeedUpItem(player, playingSpeed));
        }
        player.updateInventory();
    }
    /** 刷新道具语言显示 */
    public void refreshLanguage(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null) {
            return;
        }
        boolean host = instance.isHost(player);
        PlayerInventory inventory = player.getInventory();
        if (!host) {
            inventory.setItem(SLOT_TELEPORT, createTeleportItem(player));
            inventory.setItem(SLOT_MORE, createMoreItem(player));
            inventory.setItem(SLOT_SPEED_DOWN, null);
            inventory.setItem(SLOT_REWIND, null);
            inventory.setItem(SLOT_FAST_FORWARD, null);
            inventory.setItem(SLOT_SPEED_UP, null);
            inventory.setItem(SLOT_PLAY_PAUSE, null);
            player.updateInventory();
            return;
        }
        if (instance.getState() == ReplayInstance.ReplayState.FINISHED) {
            inventory.setItem(SLOT_TELEPORT, createTeleportItem(player));
            inventory.setItem(SLOT_PLAY_PAUSE, createRestartItem(player));
            inventory.setItem(SLOT_MORE, createMoreItem(player));
        } else {
            inventory.setItem(SLOT_TELEPORT, createTeleportItem(player));
            inventory.setItem(SLOT_SPEED_DOWN, createSpeedDownItem(player, instance.getSpeed()));
            inventory.setItem(SLOT_REWIND, createRewindItem(player, instance.getSeekIntervalTicks(player.getUniqueId())));
            inventory.setItem(SLOT_PLAY_PAUSE, createPlayPauseItem(player, instance.getState() == ReplayInstance.ReplayState.PLAYING));
            inventory.setItem(SLOT_FAST_FORWARD, createForwardItem(player, instance.getSeekIntervalTicks(player.getUniqueId())));
            inventory.setItem(SLOT_SPEED_UP, createSpeedUpItem(player, instance.getSpeed()));
            inventory.setItem(SLOT_MORE, createMoreItem(player));
        }
        player.updateInventory();
    }
    /** 创建传送道具 */
    private ItemStack createTeleportItem(Player viewer) {
        ItemStack item = new ItemStack(Material.COMPASS, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§6传送到玩家", "§6Teleport to player"));
        meta.setLore(Arrays.asList(
                Lang.t(viewer, "§7右键打开玩家列表", "§7Right-click to open player list"),
                Lang.t(viewer, "§7点击玩家传送", "§7Click to teleport")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建减速道具 */
    private ItemStack createSpeedDownItem(Player viewer, double speed) {
        ItemStack item = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§a减速播放", "§aSlow down"));
        meta.setLore(Arrays.asList(
                Lang.t(viewer, "§7点击减慢播放速度", "§7Click to slow down"),
                "§6" + Lang.t(viewer, "当前: ", "Current: ") + formatSpeed(speed) + "x",
                Lang.t(viewer, "§7可选: 0.25x 0.5x 1x 2x 4x", "§7Options: 0.25x 0.5x 1x 2x 4x")));
        item.setItemMeta(meta);
        applySkullTexture(item, TEXTURE_SPEED_DOWN);
        return item;
    }
    /** 创建加速道具 */
    private ItemStack createSpeedUpItem(Player viewer, double speed) {
        ItemStack item = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§a加速播放", "§aSpeed up"));
        meta.setLore(Arrays.asList(
                Lang.t(viewer, "§7点击加快播放速度", "§7Click to speed up"),
                "§6" + Lang.t(viewer, "当前: ", "Current: ") + formatSpeed(speed) + "x",
                Lang.t(viewer, "§7可选: 0.25x 0.5x 1x 2x 4x", "§7Options: 0.25x 0.5x 1x 2x 4x")));
        item.setItemMeta(meta);
        applySkullTexture(item, TEXTURE_SPEED_UP);
        return item;
    }
    /** 创建快退道具 */
    private ItemStack createRewindItem(Player viewer, int ticks) {
        ItemStack item = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        ItemMeta meta = item.getItemMeta();
        String name = formatSeekName(viewer, ticks);
        meta.setDisplayName(Lang.t(viewer, "§a快退 " + name, "§aRewind " + name));
        meta.setLore(Arrays.asList(Lang.t(viewer, "§7点击回退" + name, "§7Click to rewind " + name),
                Lang.t(viewer, "§7可在回放设置中调整时长", "§7Adjust interval in replay settings")));
        item.setItemMeta(meta);
        applySkullTexture(item, TEXTURE_REWIND);
        return item;
    }
    /** 创建快进道具 */
    private ItemStack createForwardItem(Player viewer, int ticks) {
        ItemStack item = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        ItemMeta meta = item.getItemMeta();
        String name = formatSeekName(viewer, ticks);
        meta.setDisplayName(Lang.t(viewer, "§a快进 " + name, "§aFast forward " + name));
        meta.setLore(Arrays.asList(Lang.t(viewer, "§7点击前进" + name, "§7Click to forward " + name),
                Lang.t(viewer, "§7可在回放设置中调整时长", "§7Adjust interval in replay settings")));
        item.setItemMeta(meta);
        applySkullTexture(item, TEXTURE_FAST_FORWARD);
        return item;
    }
    /** 应用头颅皮肤材质 */
    private static void applySkullTexture(ItemStack item, String base64Texture) {
        try {
            if (!(item.getItemMeta() instanceof SkullMeta)) {
                return;
            }
            if (NMSUtil.applyCustomSkullTexture(item, base64Texture)) {
                return;
            }
            NMSUtil.applySnapshotSkin(
                    item, java.util.UUID.randomUUID(), "head", base64Texture, "");
        } catch (Exception e) {
        }
    }
    /** 创建播放暂停道具 */
    private ItemStack createPlayPauseItem(Player viewer, boolean isPlaying) {
        short data = isPlaying ? (short) 9 : (short) 8;
        ItemStack item = new ItemStack(Material.INK_SACK, 1, data);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(isPlaying
                ? Lang.t(viewer, "§c点击以暂停", "§cClick to pause")
                : Lang.t(viewer, "§a点击以播放", "§aClick to play"));
        meta.setLore(Arrays.asList(Lang.t(viewer,
                "§7点击" + (isPlaying ? "暂停" : "继续") + "回放",
                "§7Click to " + (isPlaying ? "pause" : "resume") + " the replay")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建重播道具 */
    private ItemStack createRestartItem(Player viewer) {
        ItemStack item = new ItemStack(Material.INK_SACK, 1, (short) 10); 
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§a重播此回放", "§aReplay again"));
        meta.setLore(Arrays.asList(Lang.t(viewer, "§7点击重新播放此回放", "§7Click to restart this replay")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建更多菜单道具 */
    private ItemStack createMoreItem(Player viewer) {
        ItemStack item = new ItemStack(Material.NETHER_STAR, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§e更多", "§eMore"));
        meta.setLore(Arrays.asList(Lang.t(viewer, "§7右键打开更多菜单", "§7Right-click to open more menu")));
        item.setItemMeta(meta);
        return item;
    }
    /** 创建裁剪道具 */
    private ItemStack createCutItem(Player viewer) {
        ItemStack item = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§b裁剪", "§bCut"));
        meta.setLore(Arrays.asList(
                Lang.t(viewer, "§7在当前播放时间裁剪片段", "§7Cut segment at current time"),
                Lang.t(viewer, "§7支持多次裁剪", "§7Supports multiple cuts")));
        item.setItemMeta(meta);
        applySkullTexture(item, TEXTURE_CUT);
        return item;
    }
    /** 创建片段管理道具 */
    private ItemStack createSegmentsItem(Player viewer) {
        ItemStack item = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Lang.t(viewer, "§d编辑片段", "§dEdit Segments"));
        meta.setLore(Arrays.asList(Lang.t(viewer, "§7打开片段管理界面", "§7Open segment management GUI")));
        item.setItemMeta(meta);
        applySkullTexture(item, TEXTURE_SEGMENTS);
        return item;
    }
    /** 格式化速度文本 */
    private String formatSpeed(double speed) {
        if (speed == (long) speed) {
            return String.valueOf((long) speed);
        }
        return String.valueOf(speed);
    }
    /** 处理玩家交互事件 */
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getReplayManager().isReplaying(player)) {
            return;
        }
        // 禁止扑灭火（左键点击火焰）
        if (event.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_BLOCK
                && event.getClickedBlock() != null
                && event.getClickedBlock().getType() == Material.FIRE) {
            event.setCancelled(true);
            return;
        }
        if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                && isReplayInteractableBlock(event.getClickedBlock())) {
            event.setCancelled(true);
            player.sendMessage(Lang.t(player,
                    "§c回放模式下无法操作此方块",
                    "§cYou cannot interact with blocks during a replay"));
            return;
        }
        ItemStack item = event.getItem();
        if (item == null || item.getType() == Material.AIR) {
            return;
        }
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR &&
            event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        event.setCancelled(true);
        int slot = player.getInventory().getHeldItemSlot();
        Material type = item.getType();
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null) return;
        if (!instance.isHost(player)) {
            if (slot == SLOT_TELEPORT && type == Material.COMPASS) {
                handlePlayerList(player);
                playButtonSound(player);
            } else if (slot == SLOT_MORE && type == Material.NETHER_STAR) {
                handleMore(player);
                playButtonSound(player);
            }
            return;
        }
        // 跳转加载期间锁定快进/快退/暂停/加速等操作
        if (plugin.getReplayManager().isSeekLoading(player.getUniqueId())
                && (slot == SLOT_SPEED_DOWN || slot == SLOT_REWIND
                || slot == SLOT_PLAY_PAUSE || slot == SLOT_FAST_FORWARD
                || slot == SLOT_SPEED_UP)) {
            player.sendMessage(Lang.t(player, "§c正在加载跳转，请稍候...", "§cLoading jump, please wait..."));
            return;
        }
        boolean handled = false;
        switch (slot) {
            case SLOT_TELEPORT:
                if (type == Material.COMPASS) {
                    handlePlayerList(player);
                    handled = true;
                }
                break;
            case SLOT_SPEED_DOWN:
                if (type == Material.SKULL_ITEM) {
                    handleSpeedDown(player);
                    handled = true;
                }
                break;
            case SLOT_REWIND:
                if (type == Material.SKULL_ITEM && checkSeekCooldown(player)) {
                    handleRewind(player);
                    handled = true;
                }
                break;
            case SLOT_PLAY_PAUSE:
                if (type == Material.INK_SACK) {
                    if (item.getDurability() == 10) {
                        handleRestart(player);
                    } else {
                        handlePlayPause(player);
                    }
                    handled = true;
                }
                break;
            case SLOT_FAST_FORWARD:
                if (type == Material.SKULL_ITEM && checkSeekCooldown(player)) {
                    handleForward(player);
                    handled = true;
                }
                break;
            case SLOT_SEGMENTS:
                if (type == Material.SKULL_ITEM && plugin.getEditManager() != null && plugin.getEditManager().isEditing(player)) {
                    plugin.getEditSegmentsGUI().openSegments(player);
                    handled = true;
                }
                break;
            case SLOT_CUT:
                if (type == Material.SKULL_ITEM && plugin.getEditManager() != null && plugin.getEditManager().isEditing(player)) {
                    handleCut(player, instance);
                    handled = true;
                }
                break;
            case SLOT_SPEED_UP:
                if (type == Material.SKULL_ITEM) {
                    handleSpeedUp(player);
                    handled = true;
                }
                break;
            case SLOT_MORE:
                if (type == Material.NETHER_STAR) {
                    handleMore(player);
                    handled = true;
                }
                break;
            default:
                break;
        }
        if (handled) {
            playButtonSound(player);
        }
    }
    /** 播放按钮点击音效(1.8客户端为 random.click 即 Sound.CLICK，高版本为 UI_BUTTON_CLICK) */
    private void playButtonSound(Player player) {
        try {
            org.bukkit.Sound sound;
            try {
                sound = org.bukkit.Sound.valueOf("CLICK");
            } catch (IllegalArgumentException e) {
                sound = org.bukkit.Sound.valueOf("UI_BUTTON_CLICK");
            }
            player.playSound(player.getLocation(), sound, 0.5F, 1.0F);
        } catch (Throwable ignored) {
        }
    }
    /** 判断是否可交互方块 */
    private boolean isReplayInteractableBlock(org.bukkit.block.Block block) {
        if (block == null) {
            return false;
        }
        switch (block.getType()) {
            case WOODEN_DOOR:
            case IRON_DOOR_BLOCK:
            case SPRUCE_DOOR:
            case BIRCH_DOOR:
            case JUNGLE_DOOR:
            case ACACIA_DOOR:
            case DARK_OAK_DOOR:
            case TRAP_DOOR:
            case IRON_TRAPDOOR:
            case FENCE_GATE:
            case SPRUCE_FENCE_GATE:
            case BIRCH_FENCE_GATE:
            case JUNGLE_FENCE_GATE:
            case ACACIA_FENCE_GATE:
            case DARK_OAK_FENCE_GATE:
            case LEVER:
            case STONE_BUTTON:
            case WOOD_BUTTON:
            case CHEST:
            case TRAPPED_CHEST:
            case ENDER_CHEST:
            case FURNACE:
            case BURNING_FURNACE:
            case DISPENSER:
            case DROPPER:
            case BREWING_STAND:
            case ENCHANTMENT_TABLE:
            case ANVIL:
            case WORKBENCH:
            case BEACON:
                return true;
            default:
                return false;
        }
    }
    /** 检查跳转冷却 */
    private boolean checkSeekCooldown(Player player) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        Long lastTime = lastSeekTime.get(uuid);
        if (lastTime != null && now - lastTime < SEEK_COOLDOWN) {
            return false;
        }
        lastSeekTime.put(uuid, now);
        return true;
    }
    /** 处理丢弃道具事件 */
    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getReplayManager().isReplaying(player)) {
            return;
        }
        event.setCancelled(true);
        player.sendMessage(Lang.t(player, "§c控制道具不能丢弃!", "§cControl items cannot be dropped!"));
    }
    /** 处理实体交互事件 */
    @EventHandler
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getReplayManager().isReplaying(player)) {
            return;
        }
        org.bukkit.entity.Entity entity = event.getRightClicked();
        if (entity instanceof org.bukkit.entity.Villager) {
            event.setCancelled(true);
            player.sendMessage(Lang.t(player, "§c回放模式下无法与村民交互", "§cCannot interact with villagers during replay"));
        }
    }
    /** 处理背包点击事件 */
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        if (!plugin.getReplayManager().isReplaying(player)) {
            return;
        }
        if (GuiTracker.isAny(player, GuiTracker.REPLAY_LIST, GuiTracker.SHARE,
                GuiTracker.PLAYER_LIST, GuiTracker.MORE_MAIN, GuiTracker.MORE_SETTINGS,
                GuiTracker.INVENTORY_VIEW)) {
            return;
        }
        event.setCancelled(true);
    }
    /** 处理背包拖拽事件 */
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        Player player = (Player) event.getWhoClicked();
        if (!plugin.getReplayManager().isReplaying(player)) {
            return;
        }
        if (GuiTracker.isAny(player, GuiTracker.REPLAY_LIST, GuiTracker.SHARE,
                GuiTracker.PLAYER_LIST, GuiTracker.MORE_MAIN, GuiTracker.MORE_SETTINGS,
                GuiTracker.INVENTORY_VIEW)) {
            return;
        }
        event.setCancelled(true);
    }
    /** 处理实体受伤事件 */
    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        if (plugin.getReplayManager().isReplaying(player)) {
            event.setCancelled(true);
        }
    }
    /** 判断是否控制槽位 */
    private boolean isControlSlot(int slot) {
        return slot == SLOT_TELEPORT ||
               slot == SLOT_SPEED_DOWN ||
               slot == SLOT_REWIND ||
               slot == SLOT_PLAY_PAUSE ||
               slot == SLOT_FAST_FORWARD ||
               slot == SLOT_SPEED_UP ||
               slot == SLOT_MORE;
    }
    /** 处理播放暂停操作 */
    private void handlePlayPause(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null) return;
        ReplayInstance.ReplayState state = instance.getState();
        if (state == ReplayInstance.ReplayState.PLAYING) {
            plugin.getReplayManager().pauseReplay(player);
            player.sendMessage(Lang.t(player, "§c回放已暂停", "§cReplay paused"));
            updatePlayPauseItem(player, false);
        } else if (state == ReplayInstance.ReplayState.PAUSED) {
            plugin.getReplayManager().resumeReplay(player);
            player.sendMessage(Lang.t(player, "§a回放已继续", "§aReplay resumed"));
            updatePlayPauseItem(player, true);
        }
    }
    /** 处理重新开始操作 */
    private void handleRestart(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null) return;
        plugin.getReplayManager().restartReplay(player);
        updateToPlayingState(player);
        player.sendMessage(Lang.t(player, "§a已重新开始回放", "§aReplay restarted"));
    }
    /** 处理加速播放操作 */
    private void handleSpeedUp(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null) return;
        double currentSpeed = instance.getSpeed();
        double nextSpeed = SPEEDS[SPEEDS.length - 1];
        for (double s : SPEEDS) {
            if (s > currentSpeed + 0.01) {
                nextSpeed = s;
                break;
            }
        }
        plugin.getReplayManager().setSpeed(player, nextSpeed);
        updateSpeedItems(player, nextSpeed);
        player.sendMessage(Lang.t(player, "§e当前速度: ", "§eCurrent speed: ") + formatSpeed(nextSpeed) + "x");
    }
    /** 处理减速播放操作 */
    private void handleSpeedDown(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance == null) return;
        double currentSpeed = instance.getSpeed();
        double prevSpeed = SPEEDS[0];
        for (int i = SPEEDS.length - 1; i >= 0; i--) {
            if (SPEEDS[i] < currentSpeed - 0.01) {
                prevSpeed = SPEEDS[i];
                break;
            }
        }
        plugin.getReplayManager().setSpeed(player, prevSpeed);
        updateSpeedItems(player, prevSpeed);
        player.sendMessage(Lang.t(player, "§e当前速度: ", "§eCurrent speed: ") + formatSpeed(prevSpeed) + "x");
    }
    /** 处理快退操作 */
    private void handleRewind(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        int ticks = instance != null ? instance.getSeekIntervalTicks(player.getUniqueId()) : 200;
        plugin.getReplayManager().seek(player, -ticks);
        player.sendMessage(Lang.t(player, "§c已回退" + formatSeekName(player, ticks), "§cRewound " + formatSeekName(player, ticks)));
    }
    /** 处理快进操作 */
    private void handleForward(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        int ticks = instance != null ? instance.getSeekIntervalTicks(player.getUniqueId()) : 200;
        plugin.getReplayManager().seek(player, ticks);
        player.sendMessage(Lang.t(player, "§a已快进" + formatSeekName(player, ticks), "§aForwarded " + formatSeekName(player, ticks)));
    }
    /** 处理打开玩家列表 */
    private void handlePlayerList(Player player) {
        if (plugin.getPlayerSelectGUI() != null) {
            plugin.getPlayerSelectGUI().open(player);
        }
    }
    /** 处理打开更多菜单 */
    private void handleMore(Player player) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(player);
        if (instance != null) {
            plugin.getReplayMoreGUI().open(player, instance);
        }
    }
    /** 处理裁剪操作 */
    private void handleCut(Player player, ReplayInstance instance) {
        if (plugin.getEditManager() != null) {
            plugin.getEditManager().cut(player, instance);
        }
    }
    /** 退出回放 */
    public void exitReplay(Player player) {
        ItemStack[] savedOriginal = originalInventories.remove(player.getUniqueId());
        plugin.getReplayManager().stopReplay(player);
        org.bukkit.inventory.ItemStack[] finalOriginal = savedOriginal;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            player.getInventory().clear();
            if (finalOriginal != null) {
                player.getInventory().setContents(finalOriginal);
            }
            player.updateInventory();
            player.setAllowFlight(false);
            player.setFlying(false);
            String lobby = plugin.getPluginConfig().getLobbyServer();
            Channel.sendLeave(plugin, player, lobby);
            player.sendMessage(Lang.t(player, "§a已退出回放", "§aReplay exited"));
        }, 1L);
    }
    /** 清空背包缓存 */
    public void clearInventoryCache() {
        originalInventories.clear();
    }
    /** 玩家退出时清理 */
    public void cleanupOnQuit(Player player) {
        ItemStack[] savedOriginal = originalInventories.remove(player.getUniqueId());
        plugin.getReplayManager().stopReplay(player);
        player.getInventory().clear();
        if (savedOriginal != null) {
            player.getInventory().setContents(savedOriginal);
        }
        player.updateInventory();
        player.setAllowFlight(false);
        player.setFlying(false);
    }
    /** 清理孤立回放玩家 */
    private boolean cleanupOrphan(Player player) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        World w = player.getWorld();
        if (!plugin.getReplayManager().isReplayWorld(w)) {
            return false;
        }
        if (plugin.getReplayManager().getInstanceForPlayer(player) != null) {
            return false;
        }
        if (plugin.getReplayManager().isPendingReplay(player.getUniqueId())) {
            return false;
        }
        ItemStack[] original = originalInventories.remove(player.getUniqueId());
        player.getInventory().clear();
        if (original != null) {
            player.getInventory().setContents(original);
        }
        player.updateInventory();
        player.setAllowFlight(false);
        player.setFlying(false);
        teleportToSafety(player);
        return true;
    }
    /** 扫描清理孤立玩家 */
    public void safetyScan() {
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            cleanupOrphan(p);
        }
    }
    /** 加入时安全清理 */
    public void safetyCleanupOnJoin(Player player) {
        cleanupOrphan(player);
    }
    /** 传送到安全位置 */
    private void teleportToSafety(Player player) {
        String lobby = plugin.getPluginConfig().getLobbyServer();
        if (lobby != null && !lobby.isEmpty()) {
            Channel.sendLeave(plugin, player, lobby);
            return;
        }
        World main = player.getServer().getWorlds().get(0);
        if (main != null) {
            player.teleport(main.getSpawnLocation());
        }
    }
}
