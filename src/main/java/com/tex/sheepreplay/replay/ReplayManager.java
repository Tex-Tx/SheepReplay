package com.tex.sheepreplay.replay;
import com.tex.sheepreplay.model.PlayerSnapshot;
import com.tex.sheepreplay.model.TickData;
import com.tex.sheepreplay.model.WorldSnapshot;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.util.AnvilGUI;
import com.tex.sheepreplay.util.Lang;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
/** 回放实例管理器 */
public class ReplayManager {
    private final SheepReplay plugin;
    private final Map<String, ReplayInstance> instances;
    private final Map<UUID, String> playerInstanceMap;
    private final Set<UUID> pendingReplay;
    private final Map<UUID, Long> lastSeekTime = new HashMap<>();
    private final Set<UUID> seekLoading = new HashSet<>();
    private static final long SEEK_COOLDOWN = 1000;
    private static final int SEEK_LOADING_TITLE_THRESHOLD = 600;
    /** 自定义跳转冷却（毫秒）：每次间隔10秒 */
    private static final long CUSTOM_SEEK_COOLDOWN = 10000;
    private final Map<UUID, Long> lastCustomSeekTime = new HashMap<>();
    /** 构造回放管理器 */
    public ReplayManager(SheepReplay plugin) {
        this.plugin = plugin;
        this.instances = new HashMap<>();
        this.playerInstanceMap = new HashMap<>();
        this.pendingReplay = new HashSet<>();
    }
    /** 为玩家加载并播放回放 */
    public boolean playReplay(Player player, String replayName) {
        if (isReplaying(player)) {
            player.sendMessage(Lang.t(player, "§c你已经在回放中!", "§cYou are already watching a replay!"));
            return false;
        }
        if (pendingReplay.contains(player.getUniqueId())) {
            return false;
        }
        final UUID playerId = player.getUniqueId();
        pendingReplay.add(playerId);
        plugin.getLogger().info("正在加载回放: " + replayName);
        ScoreboardManager.showLoadingScoreboard(player,
                plugin.getPluginConfig() != null ? plugin.getPluginConfig().getScoreboardFooter() : "");
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (pendingReplay.remove(playerId)) {
                Player p = plugin.getServer().getPlayer(playerId);
                if (p != null && p.isOnline() && !isReplaying(p)) {
                    ScoreboardManager.removeLoadingScoreboard(p);
                    p.sendMessage(Lang.t(p, "§c回放加载超时，已取消操作", "§cReplay load timed out, operation cancelled"));
                }
            }
        }, 300L);
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            ReplaySession session = null;
            try {
                session = plugin.getStorageManager().loadReplay(replayName);
            } catch (OutOfMemoryError e) {
                pendingReplay.remove(playerId);
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    Player p = plugin.getServer().getPlayer(playerId);
                    if (p != null && p.isOnline()) {
                        ScoreboardManager.removeLoadingScoreboard(p);
                        p.sendMessage(Lang.t(p, "§c回放文件过大，内存不足！", "§cReplay file is too large, out of memory!"));
                        p.sendMessage(Lang.t(p, "§c请减少录制时长或联系管理员增加服务器内存",
                                "§cPlease shorten the recording or contact an admin to add memory"));
                    }
                });
                plugin.getLogger().severe("加载回放 " + replayName + " 时内存不足: " + e.getMessage());
                return;
            } catch (Throwable t) {
                pendingReplay.remove(playerId);
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    Player p = plugin.getServer().getPlayer(playerId);
                    if (p != null && p.isOnline()) {
                        ScoreboardManager.removeLoadingScoreboard(p);
                        p.sendMessage(Lang.t(p, "§c回放加载失败，文件可能已损坏！", "§cReplay failed to load, file may be corrupted!"));
                    }
                });
                plugin.getLogger().severe("加载回放 " + replayName + " 失败: " + t.getMessage());
                return;
            }
            if (session == null || session.getTickDataList() == null || session.getTickDataList().isEmpty() || session.getTotalTicks() <= 0) {
                pendingReplay.remove(playerId);
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    Player p = plugin.getServer().getPlayer(playerId);
                    if (p != null && p.isOnline()) {
                        ScoreboardManager.removeLoadingScoreboard(p);
                        p.sendMessage(Lang.t(p, "§c回放加载失败，回放文件已损坏或无有效数据！", "§cReplay failed to load, file is corrupted or empty!"));
                    }
                });
                return;
            }
            if (session.getParticipantNames() != null) {
                plugin.getSkinCache().preload(session.getParticipantNames().keySet());
            }
            String worldSnapshotPath = session.getWorldSnapshot() != null ? session.getWorldSnapshot().getWorldPath() : null;
            String mapName = session.getMetadata() != null ? session.getMetadata().getMapName() : null;
            String originalWorldName = session.getWorldSnapshot() != null ? session.getWorldSnapshot().getWorldName() : null;
            if (originalWorldName == null && mapName != null) originalWorldName = mapName;
            String worldName = generateWorldName(originalWorldName);
            plugin.getLogger().info("正在创建回放世界: " + worldName);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                Player p = plugin.getServer().getPlayer(playerId);
                if (p != null && p.isOnline()) {
                    p.sendMessage(Lang.t(p, "§e正在准备回放世界...", "§ePreparing replay world..."));
                }
            });
            final ReplaySession loadedSession = session;
            plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                    createReplayWorldAsync(worldName, worldSnapshotPath, mapName, loadedSession, player), 20L);
        });
        return true;
    }
    /** 异步创建世界并开始回放 */
    private void createReplayWorldAsync(String worldName, String sourceWorldPath, String mapName, ReplaySession session, Player player) {
        if (plugin.getServer().getWorld(worldName) != null) {
            cleanupReplayWorld(plugin.getServer().getWorld(worldName));
        }
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            final UUID playerId = player.getUniqueId();
            pendingReplay.remove(playerId);
            if (!player.isOnline()) {
                return;
            }
            ReplayInstance instance = null;
            try {
                World world = createReplayWorld(worldName, sourceWorldPath, mapName);
                
                if (world == null) {
                    ScoreboardManager.removeLoadingScoreboard(player);
                    player.sendMessage(Lang.t(player, "§c创建回放世界失败", "§cFailed to create replay world"));
                    return;
                }
                instance = new ReplayInstance(plugin, worldName);
                instance.setReplayWorld(world);
                instances.put(worldName, instance);

                boolean started = instance.startReplay(session);
                
                if (!started) {
                    ScoreboardManager.removeLoadingScoreboard(player);
                    player.sendMessage(Lang.t(player, "§c开始回放失败，回放数据损坏", "§cFailed to start replay, data corrupted"));
                    cleanupInstance(instance);
                    return;
                }
                Location spawnLoc;
                String replayName = session.getMetadata() != null ? session.getMetadata().getName() : "";
                if (replayName.startsWith("report_")) {
                    UUID reportedId = session.getMetadata() != null ? session.getMetadata().getCreatorId() : null;
                    spawnLoc = reportedId != null ? getPlayerStartLocation(session, reportedId, world) : null;
                } else {
                    spawnLoc = getPlayerStartLocation(session, player.getUniqueId(), world);
                }
                if (spawnLoc == null) {
                    spawnLoc = getFirstPlayerLocation(session, world);
                    if (spawnLoc == null) {
                        spawnLoc = new Location(world, 0, 100, 0);
                    }
                }
                
                player.teleport(spawnLoc);
                player.setAllowFlight(true);
                player.setFlying(true);
                instance.addViewer(player);
                playerInstanceMap.put(player.getUniqueId(), worldName);
                instance.giveControlItems(player);
                instance.applyInitialFrame();
                plugin.getLogger().info("回放已开始: " + worldName);
                player.sendMessage(Lang.t(player, "§a回放已开始!", "§aReplay started!"));
            } catch (Throwable t) {
                ScoreboardManager.removeLoadingScoreboard(player);
                player.sendMessage(Lang.t(player, "§c回放初始化异常，回放文件可能已损坏！", "§cReplay initialization error, file may be corrupted!"));
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "回放初始化异常: " + worldName, t);
                if (instance != null) {
                    cleanupInstance(instance);
                } else {
                    World w = plugin.getServer().getWorld(worldName);
                    if (w != null) {
                        cleanupReplayWorld(w);
                    }
                }
            }
        }, 30);
    }
    /** 获取玩家起始位置 */
    private Location getPlayerStartLocation(ReplaySession session, UUID playerId, World replayWorld) {
        for (int i = 0; i < session.getTotalTicks(); i++) {
            TickData tickData = session.getTickData(i);
            if (tickData != null) {
                for (PlayerSnapshot snapshot : tickData.getPlayerSnapshots()) {
                    if (snapshot.getPlayerId().equals(playerId)) {
                        return new Location(
                                replayWorld,
                                snapshot.getX(),
                                snapshot.getY(),
                                snapshot.getZ(),
                                snapshot.getYaw(),
                                snapshot.getPitch()
                        );
                    }
                }
            }
        }
        return null;
    }
    /** 获取首个玩家位置 */
    private Location getFirstPlayerLocation(ReplaySession session, World replayWorld) {
        for (int i = 0; i < session.getTotalTicks(); i++) {
            TickData tickData = session.getTickData(i);
            if (tickData != null && !tickData.getPlayerSnapshots().isEmpty()) {
                PlayerSnapshot snapshot = tickData.getPlayerSnapshots().get(0);
                return new Location(
                        replayWorld,
                        snapshot.getX(),
                        snapshot.getY(),
                        snapshot.getZ(),
                        snapshot.getYaw(),
                        snapshot.getPitch()
                );
            }
        }
        return null;
    }
    /** 生成不重复的世界名 */
    private String generateWorldName(String originalName) {
        if (originalName == null || originalName.isEmpty()) {
            originalName = "replay_world";
        }
        originalName = originalName.replaceAll("[^a-zA-Z0-9_-]", "_");
        String worldName = "replay_" + originalName;
        if (plugin.getServer().getWorld(worldName) == null && !instances.containsKey(worldName)) {
            return worldName;
        }
        int counter = 2;
        while (plugin.getServer().getWorld(worldName) != null || instances.containsKey(worldName)) {
            worldName = "replay_" + originalName + "_" + counter;
            counter++;
        }
        return worldName;
    }
    /** 创建回放世界 */
    private World createReplayWorld(String name, String sourceWorldPath) {
        return createReplayWorld(name, sourceWorldPath, null);
    }
    /** 创建回放世界（含地图名） */
    private World createReplayWorld(String name, String sourceWorldPath, String mapName) {
        return plugin.getWorldManager().createReplayWorld(name, sourceWorldPath, mapName);
    }
    /** 获取玩家的回放实例 */
    public ReplayInstance getInstanceForPlayer(Player player) {
        String worldName = playerInstanceMap.get(player.getUniqueId());
        if (worldName != null) {
            return instances.get(worldName);
        }
        return null;
    }
    /** 判断是否正在加载回放 */
    public boolean isPendingReplay(java.util.UUID playerId) {
        return pendingReplay.contains(playerId);
    }
    /** 判断是否为回放世界 */
    public boolean isReplayWorld(World world) {
        return world != null && world.getName() != null && world.getName().startsWith("replay_");
    }
    /** 注册编辑实例 */
    public void registerEditInstance(ReplayInstance instance) {
        instances.put(instance.getWorldName(), instance);
    }
    /** 注销编辑实例 */
    public void unregisterEditInstance(ReplayInstance instance) {
        if (instance == null) {
            return;
        }
        instances.remove(instance.getWorldName());
    }
    /** 获取回放玩家ID集合 */
    public Set<UUID> getReplayPlayerIds() {
        return new HashSet<>(playerInstanceMap.keySet());
    }
    /** 绑定玩家到编辑实例 */
    public void setPlayerToEditInstance(UUID playerId, String editWorldName) {
        playerInstanceMap.put(playerId, editWorldName);
    }
    /** 恢复玩家的实例绑定 */
    public void restorePlayerInstance(UUID playerId, String originalWorldName) {
        if (originalWorldName != null) {
            playerInstanceMap.put(playerId, originalWorldName);
        } else {
            playerInstanceMap.remove(playerId);
        }
    }
    /** 加入房主的回放 */
    public boolean joinReplay(Player player, Player host) {
        if (isReplaying(player)) {
            player.sendMessage(Lang.t(player, "§c你已经在回放中!", "§cYou are already watching a replay!"));
            return false;
        }
        if (!isReplaying(host)) {
            player.sendMessage(Lang.t(player, "§c该玩家不在回放中", "§cThat player is not watching a replay"));
            return false;
        }
        if (pendingReplay.contains(player.getUniqueId())) {
            return false;
        }
        ReplayInstance instance = getInstanceForPlayer(host);
        if (instance == null) {
            player.sendMessage(Lang.t(player, "§c回放实例不存在", "§cReplay instance not found"));
            return false;
        }
        World replayWorld = instance.getReplayWorld();
        if (replayWorld == null) {
            player.sendMessage(Lang.t(player, "§c回放世界不存在", "§cReplay world not found"));
            return false;
        }
        pendingReplay.add(player.getUniqueId());
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            pendingReplay.remove(player.getUniqueId());
            Location spawnLoc = host.getLocation().clone();
            spawnLoc.setWorld(replayWorld);
            player.teleport(spawnLoc);
            player.setAllowFlight(true);
            player.setFlying(true);
            instance.addViewer(player, true);
            playerInstanceMap.put(player.getUniqueId(), instance.getWorldName());
            instance.giveControlItems(player);
            plugin.getLogger().info("玩家 " + player.getName() + " 被邀请加入回放 " + instance.getWorldName());
            player.sendMessage(Lang.t(player, "§a已加入回放! 你无法控制回放，只能观看。", "§aJoined replay! You can only watch, not control."));
        }, 20L);
        return true;
    }
    /** 停止玩家的回放 */
    public void stopReplay(Player player) {
        pendingReplay.remove(player.getUniqueId());
        ReplayInstance instance = getInstanceForPlayer(player);
        if (instance != null) {
            instance.removeViewer(player);
            playerInstanceMap.remove(player.getUniqueId());
            if (!instance.hasViewers()) {
                final ReplayInstance ins = instance;
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    if (!ins.hasViewers()) {
                        cleanupInstance(ins);
                    }
                }, 3L);
            }
        }
    }
    /** 重新开始回放 */
    public void restartReplay(Player player) {
        ReplayInstance instance = getInstanceForPlayer(player);
        if (instance != null) {
            instance.restartReplay();
        }
    }
    /** 暂停回放 */
    public void pauseReplay(Player player) {
        ReplayInstance instance = getInstanceForPlayer(player);
        if (instance != null) {
            instance.pauseReplay();
        }
    }
    /** 恢复回放 */
    public void resumeReplay(Player player) {
        ReplayInstance instance = getInstanceForPlayer(player);
        if (instance != null) {
            instance.resumeReplay();
        }
    }
    /** 设置回放速度 */
    public void setSpeed(Player player, double speed) {
        ReplayInstance instance = getInstanceForPlayer(player);
        if (instance != null) {
            instance.setSpeed(speed);
        }
    }
    /** 按相对tick数跳转 */
    public void seek(Player player, int ticks) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (seekLoading.contains(uuid)) {
            return;
        }
        Long lastTime = lastSeekTime.get(uuid);
        if (lastTime != null && now - lastTime < SEEK_COOLDOWN) {
            return;
        }
        ReplayInstance instance = getInstanceForPlayer(player);
        if (instance == null) {
            return;
        }
        if (Math.abs(ticks) >= SEEK_LOADING_TITLE_THRESHOLD) {
            seekLoading.add(uuid);
            sendSeekLoadingTitle(player, true);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                try {
                    if (player.isOnline()) {
                        ReplayInstance current = getInstanceForPlayer(player);
                        if (current != null) {
                            int targetTick = current.getCurrentTick() + ticks;
                            current.seekToTick(targetTick);
                        }
                    }
                } finally {
                    seekLoading.remove(uuid);
                    lastSeekTime.put(uuid, System.currentTimeMillis());
                    sendSeekLoadingTitle(player, false);
                }
            }, 2L);
        } else {
            lastSeekTime.put(uuid, now);
            int targetTick = instance.getCurrentTick() + ticks;
            instance.seekToTick(targetTick);
        }
    }
    /** 判断是否正在加载跳转（自定义跳转/大跨度跳转期间，禁止其他回放控制操作） */
    public boolean isSeekLoading(UUID playerId) {
        return playerId != null && seekLoading.contains(playerId);
    }
    /** 按时间节点(分:秒)自定义跳转，冷却10秒，跳转加载期间锁定其他控制操作 */
    public void jumpToTime(Player player, int minutes, int seconds) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (seekLoading.contains(uuid)) {
            return;
        }
        Long lastTime = lastCustomSeekTime.get(uuid);
        if (lastTime != null && now - lastTime < CUSTOM_SEEK_COOLDOWN) {
            long remainSec = (CUSTOM_SEEK_COOLDOWN - (now - lastTime)) / 1000 + 1;
            player.sendMessage(Lang.t(player,
                    "§c自定义跳转冷却中，请等待 §e" + remainSec + "§c 秒",
                    "§cCustom jump on cooldown, wait §e" + remainSec + "§c sec"));
            return;
        }
        ReplayInstance instance = getInstanceForPlayer(player);
        if (instance == null) {
            return;
        }
        // 以50ms/格换算：MM:SS → tick（(分*60+秒)*20）
        int totalSeconds = minutes * 60 + seconds;
        int targetTick = totalSeconds * 20;
        seekLoading.add(uuid);
        sendSeekLoadingTitle(player, true);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            try {
                if (player.isOnline()) {
                    ReplayInstance current = getInstanceForPlayer(player);
                    if (current != null) {
                        current.seekToTick(targetTick);
                    }
                }
            } finally {
                seekLoading.remove(uuid);
                lastCustomSeekTime.put(uuid, System.currentTimeMillis());
                sendSeekLoadingTitle(player, false);
            }
        }, 2L);
    }
    /** 打开自定义跳转输入界面（铁砧），校验 MM:SS 格式，合法后关闭GUI并开始加载跳转 */
    public void openCustomJumpGUI(Player player) {
        if (player == null || !player.isOnline() || !isReplaying(player)) {
            return;
        }
        String prompt = Lang.t(player, "§e输入时间 (格式 MM:SS)", "§eEnter time (format MM:SS)");
        AnvilGUI.open(plugin, player, prompt, input -> {
            if (input == null || input.trim().isEmpty()) {
                return; // 取消输入，不执行跳转
            }
            String time = input.trim();
            if (!time.matches("\\d{1,2}:\\d{1,2}")) {
                player.sendMessage(Lang.t(player,
                        "§c时间格式错误，请输入 §eMM:SS§c（如 01:30）",
                        "§cInvalid format, enter §eMM:SS§c (e.g. 01:30)"));
                openCustomJumpGUI(player); // 重新打开以便重试
                return;
            }
            String[] parts = time.split(":");
            int minutes;
            int seconds;
            try {
                minutes = Integer.parseInt(parts[0]);
                seconds = Integer.parseInt(parts[1]);
            } catch (NumberFormatException ex) {
                player.sendMessage(Lang.t(player, "§c时间格式错误", "§cInvalid time format"));
                openCustomJumpGUI(player);
                return;
            }
            if (seconds >= 60) {
                player.sendMessage(Lang.t(player,
                        "§c秒数不能大于等于60，请输入 §eMM:SS§c（如 01:30）",
                        "§cSeconds must be less than 60, enter §eMM:SS§c (e.g. 01:30)"));
                openCustomJumpGUI(player);
                return;
            }
            // AnvilGUI 的 finish() 已先关闭GUI，这里直接开始加载跳转
            jumpToTime(player, minutes, seconds);
        });
    }
    /** 显示跳转加载提示 */
    private void sendSeekLoadingTitle(Player player, boolean show) {
        try {
            if (show) {
                player.sendTitle(Lang.t(player, "§c正在加载回放...", "§cLoading replay..."), "", 0, 600, 5);
            } else {
                player.sendTitle("", "", 0, 1, 10);
            }
        } catch (Throwable ignored) {
        }
    }
    /** 判断玩家是否在回放 */
    public boolean isReplaying(Player player) {
        return getInstanceForPlayer(player) != null;
    }
    /** 销毁编辑实例 */
    public void destroyEditInstance(ReplayInstance instance) {
        if (instance == null) {
            return;
        }
        cleanupInstance(instance);
    }
    /** 清除加载中状态 */
    public void clearPendingReplay(UUID playerId) {
        pendingReplay.remove(playerId);
    }
    /** 在回放中隐藏指定玩家 */
    public void hidePlayerFromAllReplayViewers(Player playerToHide) {
        for (ReplayInstance instance : instances.values()) {
            TabListManager tabListManager = instance.getTabListManager();
            if (tabListManager == null) {
                continue;
            }
            for (Player viewer : instance.getViewers().values()) {
                if (viewer.equals(playerToHide)) {
                    continue;
                }
                tabListManager.hidePlayerFromViewer(viewer, playerToHide);
            }
        }
    }
    /** 清理回放实例 */
    private void cleanupInstance(ReplayInstance instance) {
        instance.stopReplay();
        World world = instance.getReplayWorld();
        if (world != null) {
            cleanupReplayWorld(world);
        }
        instances.remove(instance.getWorldName());
        plugin.getLogger().info("回放实例已清理: " + instance.getWorldName());
    }
    /** 清理回放世界 */
    private void cleanupReplayWorld(World world) {
        if (world == null) {
            return;
        }
        String worldName = world.getName();
        World returnWorld = plugin.getServer().getWorld(plugin.getPluginConfig().getReturnWorld());
        if (returnWorld == null) {
            returnWorld = plugin.getServer().getWorlds().get(0);
        }
        for (Player player : world.getPlayers()) {
            player.getInventory().clear();
            player.setAllowFlight(false);
            player.setFlying(false);
            player.teleport(returnWorld.getSpawnLocation());
            playerInstanceMap.remove(player.getUniqueId());
        }
        plugin.getServer().unloadWorld(world, false);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            java.io.File worldFolder = new java.io.File(plugin.getServer().getWorldContainer(), worldName);
            deleteFolderWithRetry(worldFolder, 3);
            plugin.getLogger().info("回放世界已清理: " + worldName);
        }, 20);
    }
    /** 递归复制文件夹 */
    private void copyFolder(java.io.File source, java.io.File dest) throws java.io.IOException {
        if (!dest.exists()) {
            dest.mkdirs();
        }
        java.io.File[] files = source.listFiles();
        if (files != null) {
            for (java.io.File file : files) {
                java.io.File destFile = new java.io.File(dest, file.getName());
                if (file.isDirectory()) {
                    copyFolder(file, destFile);
                } else {
                    java.nio.file.Files.copy(file.toPath(), destFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
    /** 重试删除文件夹 */
    private void deleteFolderWithRetry(java.io.File folder, int retries) {
        for (int i = 0; i < retries; i++) {
            if (deleteFolder(folder)) {
                return;
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        plugin.getLogger().warning("删除文件夹失败，重试 " + retries + " 次后放弃: " + folder.getAbsolutePath());
    }
    /** 递归删除文件夹 */
    private boolean deleteFolder(java.io.File folder) {
        if (!folder.exists()) {
            return true;
        }
        java.io.File[] files = folder.listFiles();
        if (files != null) {
            for (java.io.File file : files) {
                if (file.isDirectory()) {
                    deleteFolder(file);
                } else {
                    file.delete();
                }
            }
        }
        return folder.delete();
    }
    /** 获取全部回放实例 */
    public Map<String, ReplayInstance> getInstances() {
        return instances;
    }
    /** 清理全部实例 */
    public void cleanupAll() {
        for (ReplayInstance instance : instances.values()) {
            cleanupInstance(instance);
        }
        instances.clear();
        playerInstanceMap.clear();
    }
}