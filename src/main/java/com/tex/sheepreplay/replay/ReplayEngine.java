package com.tex.sheepreplay.replay;
import com.tex.sheepreplay.model.GameEvent;
import com.tex.sheepreplay.model.PlayerSnapshot;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.model.TickData;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.*;
import com.tex.sheepreplay.util.Lang;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 回放引擎核心类 */
public class ReplayEngine {
    private final SheepReplay plugin;
    private final TabListManager tabListManager;
    private final NPCManager npcManager;
    private final ScoreboardManager scoreboardManager;
    private final ActionBarManager actionBarManager;
    private ReplaySession currentSession;
    private ReplayState state;
    private int currentTick;
    private int speed;
    private int targetSpeed;
    private long lastTickTime;
    private final Map<UUID, Player> viewers;
    private final Map<UUID, Location> originalLocations;
    private final Map<UUID, Boolean> originalFlightStates;
    private ReplayTickTask tickTask;
    private World replayWorld;
    /** 回放状态枚举 */
    public enum ReplayState {
        IDLE,
        PLAYING,
        PAUSED,
        FINISHED,
        STOPPED
    }
    /** 构造回放引擎 */
    public ReplayEngine(SheepReplay plugin) {
        this.plugin = plugin;
        this.tabListManager = new TabListManager(plugin);
        this.npcManager = new NPCManager(plugin, tabListManager);
        this.scoreboardManager = new ScoreboardManager(plugin);
        this.actionBarManager = new ActionBarManager(plugin);
        this.viewers = new ConcurrentHashMap<>();
        this.originalLocations = new ConcurrentHashMap<>();
        this.originalFlightStates = new ConcurrentHashMap<>();
        this.state = ReplayState.IDLE;
        this.speed = 1;
        this.targetSpeed = 1;
        this.currentTick = 0;
    }
    /** 加载并开始回放 */
    public void startReplay(String replayName, Player... initialViewers) {
        if (state != ReplayState.IDLE) {
            stopReplay();
            state = ReplayState.IDLE;
        }
        plugin.getLogger().info("正在加载回放: " + replayName);
        ReplaySession session = plugin.getStorageManager().loadReplay(replayName);
        if (session == null) {
            plugin.getLogger().severe("回放不存在: " + replayName);
            return;
        }
        currentSession = session;
        if (session.getTotalTicks() == 0) {
            plugin.getLogger().warning("回放没有tick数据!");
        }
        String worldName = plugin.getPluginConfig().getReplayWorldName();
        String sourceWorldPath = null;
        if (session.getWorldSnapshot() != null && session.getWorldSnapshot().getWorldPath() != null) {
            sourceWorldPath = session.getWorldSnapshot().getWorldPath();
        }
        replayWorld = plugin.getWorldManager().createReplayWorld(worldName, sourceWorldPath);
        if (replayWorld == null) {
            plugin.getLogger().info("正在等待世界加载...");
            plugin.getServer().getScheduler().runTaskTimer(plugin, new BukkitRunnable() {
                int attempts = 0;
                /** 检查世界是否加载完成 */
                @Override
                public void run() {
                    attempts++;
                    replayWorld = plugin.getServer().getWorld(worldName);
                    if (replayWorld != null) {
                        plugin.getWorldManager().setupReplayWorldDay(replayWorld);
                        safeCancel(this);
                        finishStartReplay(replayName, session, initialViewers);
                    } else if (attempts >= 60) {
                        plugin.getLogger().severe("世界加载失败");
                        safeCancel(this);
                        currentSession = null;
                    }
                }
            }, 0, 2);
            return;
        }
        finishStartReplay(replayName, session, initialViewers);
    }
    /** 世界就绪后启动回放 */
    private void finishStartReplay(String replayName, ReplaySession session, Player[] initialViewers) {
        currentSession.startReplay();
        currentTick = 0;
        state = ReplayState.PLAYING;
        speed = 1;
        targetSpeed = 1;
        lastTickTime = System.currentTimeMillis();
        npcManager.cleanup();
        for (Player viewer : initialViewers) {
            addViewer(viewer);
            scoreboardManager.createScoreboard(viewer, session);
        }
        startTickTask();
        actionBarManager.startUpdateTask();
        plugin.getLogger().info("回放已开始: " + replayName + ", 初始观看者: " + initialViewers.length);
    }
    /** 重新开始回放 */
    public void restartReplay() {
        if (currentSession == null) {
            return;
        }
        speed = 1;
        targetSpeed = 1;
        lastTickTime = System.currentTimeMillis();
        for (Player viewer : viewers.values()) {
            scoreboardManager.resetScoreboard(viewer);
        }
        seekToTick(0);
        state = ReplayState.PLAYING;
        startTickTask();
        actionBarManager.startUpdateTask();
        plugin.getLogger().info("回放已重新开始");
    }
    /** 暂停回放 */
    public void pauseReplay() {
        if (state == ReplayState.PLAYING) {
            state = ReplayState.PAUSED;
            if (tickTask != null) {
                tickTask.cancel();
                tickTask = null;
            }
            plugin.getLogger().info("回放已暂停");
        }
    }
    /** 恢复回放 */
    public void resumeReplay() {
        if (state == ReplayState.PAUSED) {
            state = ReplayState.PLAYING;
            startTickTask();
            plugin.getLogger().info("回放已继续");
        }
    }
    /** 停止回放并清理 */
    public void stopReplay() {
        state = ReplayState.STOPPED;
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        cleanup();
        plugin.getLogger().info("回放已停止");
    }
    /** 清理所有回放资源 */
    private void cleanup() {
        for (UUID viewerId : new ArrayList<>(viewers.keySet())) {
            removeViewer(viewers.get(viewerId));
        }
        npcManager.fullCleanup();
        scoreboardManager.cleanup();
        actionBarManager.stopUpdateTask();
        actionBarManager.clearActionBarFromAll();
        if (replayWorld != null) {
            plugin.getWorldManager().cleanupReplayWorld(replayWorld);
            replayWorld = null;
        }
        currentSession = null;
        currentTick = 0;
        state = ReplayState.IDLE;
    }
    /** 添加观看者并传送 */
    public void addViewer(Player player) {
        if (viewers.containsKey(player.getUniqueId())) {
            return;
        }
        originalLocations.put(player.getUniqueId(), player.getLocation());
        originalFlightStates.put(player.getUniqueId(), player.getAllowFlight());
        viewers.put(player.getUniqueId(), player);
        if (tabListManager != null) {
            tabListManager.hideOtherPlayers(player);
            for (Player existingViewer : viewers.values()) {
                if (!existingViewer.equals(player)) {
                    tabListManager.hidePlayerFromViewer(existingViewer, player);
                }
            }
        }
        npcManager.addViewer(player);
        if (replayWorld != null && currentSession != null) {
            Location replayLocation = getReplayStartLocation();
            if (replayLocation != null) {
                player.teleport(replayLocation);
            } else {
                player.teleport(replayWorld.getSpawnLocation());
            }
        }
        player.setAllowFlight(true);
        player.setFlying(true);
        npcManager.syncViewers();
        if (currentSession != null) {
            scoreboardManager.createScoreboard(player, currentSession);
        }
        plugin.getLogger().info("玩家 " + player.getName() + " 加入回放观看");
    }
    /** 获取回放起始位置 */
    private Location getReplayStartLocation() {
        if (currentSession == null || currentSession.getWorldSnapshot() == null) {
            return null;
        }
        for (TickData tickData : currentSession.getTickDataList()) {
            for (PlayerSnapshot snapshot : tickData.getPlayerSnapshots()) {
                return new Location(replayWorld, snapshot.getX(), snapshot.getY(), snapshot.getZ(),
                    snapshot.getYaw(), snapshot.getPitch());
            }
        }
        return null;
    }
    /** 移除观看者并还原 */
    public void removeViewer(Player player) {
        viewers.remove(player.getUniqueId());
        player.resetPlayerWeather();
        if (tabListManager != null) {
            tabListManager.showAllPlayers(player);
        }
        npcManager.removeViewer(player);
        scoreboardManager.removeScoreboard(player);
        actionBarManager.clearActionBar(player);
        Location originalLoc = originalLocations.remove(player.getUniqueId());
        if (originalLoc != null) {
            player.teleport(originalLoc);
        }
        Boolean originalFlight = originalFlightStates.remove(player.getUniqueId());
        if (originalFlight != null) {
            player.setAllowFlight(originalFlight);
            player.setFlying(originalFlight);
        } else {
            player.setAllowFlight(false);
            player.setFlying(false);
        }
        if (viewers.isEmpty() && state != ReplayState.IDLE) {
            stopReplay();
        }
        plugin.getLogger().info("玩家 " + player.getName() + " 离开回放观看");
    }
    /** 设置回放速度 */
    public void setSpeed(int newSpeed) {
        if (newSpeed == 1 || newSpeed == 2 || newSpeed == 4 || newSpeed == 8) {
            this.targetSpeed = newSpeed;
        }
    }
    private final Object seekLock = new Object();
    /** 跳转到指定tick */
    public void seekToTick(int targetTick) {
        synchronized (seekLock) {
            if (currentSession == null) {
                return;
            }
            if (targetTick < 0) {
                targetTick = 0;
            }
            if (targetTick >= currentSession.getTotalTicks()) {
                targetTick = currentSession.getTotalTicks() - 1;
            }
            npcManager.cleanup();
            if (targetTick < currentTick) {
                for (int i = currentTick; i > targetTick; i--) {
                    TickData tickData = currentSession.getTickData(i);
                    if (tickData != null) {
                        for (GameEvent event : tickData.getEvents()) {
                            if (event.getType() == GameEvent.EventType.BLOCK_PLACE) {
                                reverseBlockPlace(event);
                            } else if (event.getType() == GameEvent.EventType.BLOCK_BREAK) {
                                reverseBlockBreak(event);
                            }
                        }
                    }
                }
            } else {
                for (int i = currentTick; i <= targetTick; i++) {
                    TickData tickData = currentSession.getTickData(i);
                    if (tickData != null) {
                        for (GameEvent event : tickData.getEvents()) {
                            if (event.getType() == GameEvent.EventType.BLOCK_PLACE) {
                                applyBlockPlace(event);
                            } else if (event.getType() == GameEvent.EventType.BLOCK_BREAK) {
                                applyBlockBreak(event);
                            }
                        }
                    }
                }
            }
            java.util.Map<UUID, PlayerSnapshot> lastSnapshots = new java.util.HashMap<>();
            for (int i = 0; i <= targetTick; i++) {
                TickData tickData = currentSession.getTickData(i);
                if (tickData != null) {
                    for (PlayerSnapshot snapshot : tickData.getPlayerSnapshots()) {
                        lastSnapshots.put(snapshot.getPlayerId(), snapshot);
                    }
                }
            }
            for (int i = targetTick + 1; i < currentSession.getTotalTicks(); i++) {
                TickData tickData = currentSession.getTickData(i);
                if (tickData != null) {
                    for (PlayerSnapshot snapshot : tickData.getPlayerSnapshots()) {
                        UUID playerId = snapshot.getPlayerId();
                        if (!lastSnapshots.containsKey(playerId)) {
                            lastSnapshots.put(playerId, snapshot);
                        }
                    }
                }
            }
            for (PlayerSnapshot snapshot : lastSnapshots.values()) {
                npcManager.spawnNPCWithEquipment(snapshot);
            }
            currentTick = targetTick;
            if (currentTick >= currentSession.getTotalTicks()) {
                state = ReplayState.FINISHED;
            } else {
                state = ReplayState.PAUSED;
            }
            updateDisplay();
            plugin.getLogger().info("已跳转到tick: " + currentTick + ", 状态: " + state);
        }
    }
    /** 启动tick任务 */
    private void startTickTask() {
        if (tickTask != null) {
            tickTask.cancel();
        }
        tickTask = new ReplayTickTask(this);
        tickTask.runTaskTimer(plugin, 0, 1);
    }
    /** 推进回放tick */
    public void advanceTick() {
        if (state != ReplayState.PLAYING || currentSession == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long baseTickInterval = 50;
        long tickInterval = baseTickInterval / speed;
        if (tickInterval < 1) {
            tickInterval = 1;
        }
        if (now - lastTickTime < tickInterval) {
            return;
        }
        lastTickTime = now;
        int ticksToAdvance = speed;
        for (int i = 0; i < ticksToAdvance; i++) {
            if (currentTick >= currentSession.getTotalTicks()) {
                state = ReplayState.FINISHED;
                if (tickTask != null) {
                    tickTask.cancel();
                    tickTask = null;
                }
                plugin.getLogger().info("回放已结束 - 等待玩家退出");
                return;
            }
            TickData tickData = currentSession.getTickData(currentTick);
            if (tickData != null) {
                applyTickData(tickData);
            }
            currentTick++;
        }
        updateDisplay();
        if (speed != targetSpeed) {
            speed = targetSpeed;
            lastTickTime = System.currentTimeMillis();
        }
    }
    /** 更新进度显示 */
    private void updateDisplay() {
        actionBarManager.showProgressToAll(currentTick, currentSession.getTotalTicks());
        for (Player viewer : viewers.values()) {
            scoreboardManager.updateScoreboard(viewer);
        }
    }
    /** 应用tick数据 */
    private void applyTickData(TickData tickData) {
        for (PlayerSnapshot snapshot : tickData.getPlayerSnapshots()) {
            npcManager.updateNPC(snapshot);
            for (Player viewer : viewers.values()) {
                scoreboardManager.updatePlayerStats(viewer, snapshot.getPlayerId(), snapshot.getKills(), snapshot.getDeaths());
            }
        }
        for (GameEvent event : tickData.getEvents()) {
            applyGameEvent(event);
        }
    }
    /** 分发应用游戏事件 */
    private void applyGameEvent(GameEvent event) {
        switch (event.getType()) {
            case BLOCK_PLACE:
                applyBlockPlace(event);
                break;
            case BLOCK_BREAK:
                applyBlockBreak(event);
                break;
            case BED_DESTROY:
                applyBedDestroy(event);
                break;
            case CHAT_MESSAGE:
                applyChatMessage(event);
                break;
            case PLAYER_DEATH:
                applyPlayerDeath(event);
                break;
            case PLAYER_JOIN:
                npcManager.spawnNPC(createSnapshotFromEvent(event));
                break;
            case PLAYER_LEAVE:
                npcManager.despawnNPC(event.getPlayerId());
                break;
            default:
                break;
        }
    }
    /** 应用方块放置事件 */
    private void applyBlockPlace(GameEvent event) {
        if (replayWorld == null) return;
        Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        try {
            int blockId = event.getBlockId();
            int metadata = event.getBlockMetadata();
            org.bukkit.Material material;
            if (org.bukkit.Material.values().length > blockId) {
                material = org.bukkit.Material.values()[blockId];
            } else {
                material = org.bukkit.Material.getMaterial(blockId);
            }
            if (material != null && material.isBlock()) {
                block.setType(material);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("放置方块失败: " + e.getMessage());
        }
    }
    /** 应用方块破坏事件 */
    private void applyBlockBreak(GameEvent event) {
        if (replayWorld == null) return;
        Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        block.setType(org.bukkit.Material.AIR);
    }
    /** 应用床破坏事件 */
    private void applyBedDestroy(GameEvent event) {
        if (replayWorld == null) return;
        Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        block.setType(org.bukkit.Material.AIR);
    }
    /** 回退方块放置事件 */
    private void reverseBlockPlace(GameEvent event) {
        if (replayWorld == null) return;
        Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        try {
            int oldBlockId = event.getOldBlockId();
            int oldMetadata = event.getOldBlockMetadata();
            org.bukkit.Material material;
            if (org.bukkit.Material.values().length > oldBlockId) {
                material = org.bukkit.Material.values()[oldBlockId];
            } else {
                material = org.bukkit.Material.getMaterial(oldBlockId);
            }
            if (material != null && material.isBlock()) {
                block.setType(material);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("还原方块放置失败: " + e.getMessage());
        }
    }
    /** 回退方块破坏事件 */
    private void reverseBlockBreak(GameEvent event) {
        if (replayWorld == null) return;
        Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        try {
            int blockId = event.getBlockId();
            int metadata = event.getBlockMetadata();
            org.bukkit.Material material;
            if (org.bukkit.Material.values().length > blockId) {
                material = org.bukkit.Material.values()[blockId];
            } else {
                material = org.bukkit.Material.getMaterial(blockId);
            }
            if (material != null && material.isBlock()) {
                block.setType(material);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("还原方块破坏失败: " + e.getMessage());
        }
    }
    /** 应用聊天消息事件 */
    private void applyChatMessage(GameEvent event) {
        String message = event.getMessage();
        String senderName = event.getSenderName() != null ? event.getSenderName() : "Unknown";
        String display = senderName;
        String teamPrefix = event.getTeamPrefix();
        if (teamPrefix != null && !teamPrefix.isEmpty()) {
            display = teamPrefix + "§f" + senderName;
        }
        String finalDisplay = display;
        for (Player viewer : viewers.values()) {
            viewer.sendMessage(Lang.t(viewer, "§7[回放] §f" + finalDisplay + ": §e" + message,
                    "§7[Replay] §f" + finalDisplay + ": §e" + message));
        }
    }
    /** 应用玩家死亡事件 */
    private void applyPlayerDeath(GameEvent event) {
        String playerName = event.getPlayerName() != null ? event.getPlayerName() : "Unknown";
        String killerName = event.getTargetName() != null ? event.getTargetName() : "Unknown";
        for (Player viewer : viewers.values()) {
            viewer.sendMessage(Lang.t(viewer, "§7[回放] §c" + playerName + " 被 " + killerName + " 击杀",
                    "§7[Replay] §c" + playerName + " was killed by " + killerName));
        }
    }
    /** 从事件创建玩家快照 */
    private PlayerSnapshot createSnapshotFromEvent(GameEvent event) {
        PlayerSnapshot snapshot = new PlayerSnapshot();
        snapshot.setPlayerId(event.getPlayerId());
        snapshot.setPlayerName(event.getPlayerName());
        snapshot.setX(event.getX());
        snapshot.setY(event.getY());
        snapshot.setZ(event.getZ());
        return snapshot;
    }
    /** 获取当前状态 */
    public ReplayState getState() {
        return state;
    }
    /** 获取当前tick */
    public int getCurrentTick() {
        return currentTick;
    }
    /** 获取总tick数 */
    public int getTotalTicks() {
        return currentSession != null ? currentSession.getTotalTicks() : 0;
    }
    /** 获取当前速度 */
    public int getSpeed() {
        return speed;
    }
    /** 获取观看者数量 */
    public int getViewerCount() {
        return viewers.size();
    }
    /** 获取观看者集合 */
    public Set<Player> getViewers() {
        return Collections.unmodifiableSet(new HashSet<>(viewers.values()));
    }
    /** 获取当前会话 */
    public ReplaySession getCurrentSession() {
        return currentSession;
    }
    /** 获取回放世界 */
    public World getReplayWorld() {
        return replayWorld;
    }
    /** 获取NPC管理器 */
    public NPCManager getNpcManager() {
        return npcManager;
    }
    /** 获取计分板管理器 */
    public ScoreboardManager getScoreboardManager() {
        return scoreboardManager;
    }
    /** 获取动作栏管理器 */
    public ActionBarManager getActionBarManager() {
        return actionBarManager;
    }
    /** 安全取消任务 */
    private void safeCancel(BukkitRunnable runnable) {
        try {
            runnable.cancel();
        } catch (IllegalStateException e) {
            plugin.getLogger().fine("尝试取消未调度的任务");
        }
    }
}