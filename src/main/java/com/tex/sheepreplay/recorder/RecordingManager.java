package com.tex.sheepreplay.recorder;
import com.tex.sheepreplay.model.GameEvent;
import org.bukkit.World;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.ReplayMetadata;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.model.WorldSnapshot;
import com.tex.sheepreplay.storage.FileStorageManager;
import com.tex.sheepreplay.world.WorldSnapshotter;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
/** 录制管理器，管理会话与任务 */
public class RecordingManager {
    private final SheepReplay plugin;
    private final Map<UUID, ReplaySession> activeRecordings;
    private final Map<UUID, RecordingTask> recordingTasks;
    private final Map<String, ReplaySession> worldRecordings;
    private final Map<String, RecordingTask> worldRecordingTasks;
    private final Map<String, Long> worldStopTimes; 
    private final Map<UUID, Long> playerStopTimes; 
    private final Set<String> pendingSaves = ConcurrentHashMap.newKeySet();
    private static final long STOP_COOLDOWN_MILLIS = 10_000L;
    /** 构造方法，初始化各容器 */
    public RecordingManager(SheepReplay plugin) {
        this.plugin = plugin;
        this.activeRecordings = new HashMap<>();
        this.recordingTasks = new HashMap<>();
        this.worldRecordings = new HashMap<>();
        this.worldRecordingTasks = new HashMap<>();
        this.worldStopTimes = new HashMap<>();
        this.playerStopTimes = new HashMap<>();
    }
    /** 判断是否有活跃录制 */
    public boolean isRecording() {
        return !worldRecordings.isEmpty() || !activeRecordings.isEmpty();
    }
    /** 判断世界是否录制中 */
    public boolean isRecording(World world) {
        return world != null && worldRecordings.containsKey(world.getName());
    }
    /** 获取指定世界的录制会话 */
    public ReplaySession getWorldSession(String worldName) {
        return worldName != null ? worldRecordings.get(worldName) : null;
    }
    /** 判断玩家是否录制中 */
    public boolean isRecording(UUID playerId) {
        return activeRecordings.containsKey(playerId);
    }
    /** 获取任一活跃录制会话 */
    public ReplaySession getActiveSession() {
        if (!worldRecordings.isEmpty()) {
            return worldRecordings.values().iterator().next();
        }
        if (!activeRecordings.isEmpty()) {
            return activeRecordings.values().iterator().next();
        }
        return null;
    }
    /** 获取玩家活跃录制会话 */
    public ReplaySession getActiveSession(UUID playerId) {
        if (playerId != null && activeRecordings.containsKey(playerId)) {
            return activeRecordings.get(playerId);
        }
        if (!worldRecordings.isEmpty()) {
            return worldRecordings.values().iterator().next();
        }
        if (!activeRecordings.isEmpty()) {
            return activeRecordings.values().iterator().next();
        }
        return null;
    }
    /** 获取世界活跃录制会话 */
    public ReplaySession getActiveSession(String worldName) {
        return worldRecordings.get(worldName);
    }
    /** 判断世界名是否在录制 */
    public boolean isWorldRecording(String worldName) {
        return worldRecordings.containsKey(worldName);
    }
    /** 判断世界停止冷却中 */
    public boolean isWorldStopCooldown(String worldName) {
        if (worldName == null) return false;
        Long stopAt = worldStopTimes.get(worldName);
        return stopAt != null && (System.currentTimeMillis() - stopAt) < STOP_COOLDOWN_MILLIS;
    }
    /** 判断玩家停止冷却中 */
    public boolean isPlayerStopCooldown(UUID playerId) {
        if (playerId == null) return false;
        Long stopAt = playerStopTimes.get(playerId);
        return stopAt != null && (System.currentTimeMillis() - stopAt) < STOP_COOLDOWN_MILLIS;
    }
    /** 判断世界是否保存中 */
    public boolean isWorldSaving(String worldName) {
        return worldName != null && pendingSaves.contains("world:" + worldName);
    }
    /** 判断玩家是否保存中 */
    public boolean isPlayerSaving(UUID playerId) {
        return playerId != null && pendingSaves.contains("player:" + playerId);
    }
    /** 开启世界录制 */
    public boolean startRecording(World world) {
        return startRecording(world, true);
    }
    /** 开启世界录制并可选快照 */
    public boolean startRecording(World world, boolean saveSnapshot) {
        return startRecording(world, saveSnapshot, null);
    }
    /** 开启世界录制带显示名 */
    public synchronized boolean startRecording(World world, boolean saveSnapshot, String displayName) {
        return startRecording(world, saveSnapshot, displayName, "replay", null);
    }
    /** 开启世界录制带模式 */
    public synchronized boolean startRecording(World world, boolean saveSnapshot, String displayName, String mode) {
        return startRecording(world, saveSnapshot, displayName, mode, null);
    }
    /** 开启世界录制完整参数 */
    public synchronized boolean startRecording(World world, boolean saveSnapshot, String displayName, String mode, String modeName) {
        String worldName = world.getName();
        if (isRecording(world) || isWorldStopCooldown(worldName)) {
            return false;
        }
        if (isWorldSaving(worldName)) {
            plugin.getLogger().warning("世界 " + worldName + " 上一场录制的保存仍在进行中，暂无法开启新录制");
            return false;
        }
        String replayName = generateUnifiedReplayName(mode, worldName);
        ReplaySession session = new ReplaySession(replayName, UUID.randomUUID());
        session.startRecording();
        if (saveSnapshot) {
            WorldSnapshot snapshot = plugin.getWorldManager().takeWorldSnapshot(world);
            session.setWorldSnapshot(snapshot);
        }
        ReplayMetadata metadata = session.getMetadata();
        if (metadata != null) {
            metadata.setWorldName(resolveWorldLabel(worldName));
            metadata.setMapName(resolveWorldLabel(worldName));
            metadata.setServerVersion(plugin.getServer().getVersion());
            metadata.setDisplayName(displayName);
            metadata.setGameMode(plugin.getPluginConfig().getServerName());
            metadata.setModeName(modeName);
            metadata.setNormalEnd(true);
        }
        worldRecordings.put(worldName, session);
        RecordingTask task = new RecordingTask(plugin, session, world);
        worldRecordingTasks.put(worldName, task);
        task.runTaskTimer(plugin, 0, 1);
        plugin.getLogger().info("开始录制: " + replayName + " 世界: " + worldName + ", 显示名称: " + (displayName != null ? displayName : "无"));
        return true;
    }
    /** 按名称开启世界录制 */
    public boolean startRecording(String replayName, World world, boolean saveSnapshot) {
        String worldName = world.getName();
        if (isRecording(world) || isWorldStopCooldown(worldName)) {
            return false;
        }
        ReplaySession session = new ReplaySession(replayName, UUID.randomUUID());
        session.startRecording();
        if (saveSnapshot) {
            WorldSnapshot snapshot = plugin.getWorldManager().takeWorldSnapshot(world);
            session.setWorldSnapshot(snapshot);
        }
        ReplayMetadata metadata = session.getMetadata();
        if (metadata != null) {
            metadata.setWorldName(resolveWorldLabel(worldName));
            metadata.setMapName(resolveWorldLabel(worldName));
            metadata.setServerVersion(plugin.getServer().getVersion());
        }
        worldRecordings.put(worldName, session);
        RecordingTask task = new RecordingTask(plugin, session, world);
        worldRecordingTasks.put(worldName, task);
        task.runTaskTimer(plugin, 0, 1);
        plugin.getLogger().info("开始录制: " + replayName + " 世界: " + worldName);
        return true;
    }
    /** 停止所有世界录制 */
    public boolean stopRecording() {
        if (!isRecording()) {
            return false;
        }
        for (String worldName : new HashMap<>(worldRecordings).keySet()) {
            stopRecording(worldName);
        }
        return true;
    }
    /** 停止世界录制并保存 */
    public synchronized boolean stopRecording(String worldName) {
        ReplaySession session = worldRecordings.remove(worldName);
        if (session == null) {
            return false;
        }
        RecordingTask task = worldRecordingTasks.remove(worldName);
        if (task != null) {
            task.cancel();
        }
        session.stopRecording();
        if (session.getMetadata() != null) {
            session.getMetadata().setNormalEnd(true);
        }
        worldStopTimes.put(worldName, System.currentTimeMillis());
        String saveKey = "world:" + worldName;
        pendingSaves.add(saveKey);
        final RecordingTask saveTask = task;
        Runnable saveAction = () -> {
            try {
                if (saveTask != null && saveTask.getBlockCount() > 0) {
                    // 快速路径：拼接录制期已压缩的分块，避免全量重复序列化（内部失败自动回退全量）
                    plugin.getStorageManager().saveReplay(session, saveTask.getBlockDir(), saveTask.getBlockCount());
                } else {
                    plugin.getStorageManager().saveReplay(session);
                }
                plugin.getLogger().info("已停止录制: " + session.getName() + " 世界: " + worldName);
            } catch (OutOfMemoryError e) {
                plugin.getLogger().warning("录制已停止（部分保存）: " + session.getName());
            } catch (Throwable e) {
                plugin.getLogger().warning("录制已停止但保存失败: " + session.getName() + ": " + e.getMessage());
            } finally {
                pendingSaves.remove(saveKey);
            }
        };
        if (task != null) {
            task.finalizeRecording(session, saveAction);
        } else {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, saveAction);
        }
        return true;
    }
    /** 开启玩家自定义录制 */
    public boolean startRecording(UUID playerId, String replayName) {
        if (isRecording(playerId) || isPlayerStopCooldown(playerId)) {
            return false;
        }
        if (isPlayerSaving(playerId)) {
            plugin.getLogger().warning("玩家 " + playerId + " 上一场录制的保存仍在进行中，暂无法开启新录制");
            return false;
        }
        Player player = plugin.getServer().getPlayer(playerId);
        if (player == null) {
            return false;
        }
        World world = player.getWorld();
        WorldSnapshot snapshot = plugin.getWorldManager().takeWorldSnapshot(world);
        return activatePlayerRecording(playerId, replayName, world, snapshot);
    }
    /** 异步开启玩家自定义录制：世界快照复制移至异步线程，避免阻塞主线程造成点击后卡顿 */
    public boolean startRecordingAsync(UUID playerId, String replayName, Consumer<Boolean> callback) {
        if (isRecording(playerId) || isPlayerStopCooldown(playerId)) {
            return false;
        }
        if (isPlayerSaving(playerId)) {
            plugin.getLogger().warning("玩家 " + playerId + " 上一场录制的保存仍在进行中，暂无法开启新录制");
            return false;
        }
        Player player = plugin.getServer().getPlayer(playerId);
        if (player == null) {
            return false;
        }
        World world = player.getWorld();
        plugin.getWorldManager().takeWorldSnapshotAsync(world, snapshot ->
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    boolean started = activatePlayerRecording(playerId, replayName, world, snapshot);
                    if (callback != null) {
                        callback.accept(started);
                    }
                }));
        return true;
    }
    /** 创建录制会话并注册录制任务(仅主线程调用，注册前二次校验防止异步期间状态变化) */
    private boolean activatePlayerRecording(UUID playerId, String replayName, World world, WorldSnapshot snapshot) {
        if (isRecording(playerId) || isPlayerStopCooldown(playerId) || isPlayerSaving(playerId)) {
            return false;
        }
        Player player = plugin.getServer().getPlayer(playerId);
        if (player == null) {
            return false;
        }
        ReplaySession session = new ReplaySession(replayName, playerId);
        session.setWorldSnapshot(snapshot);
        if (session.getMetadata() != null) {
            session.getMetadata().setWorldName(resolveWorldLabel(world.getName()));
            session.getMetadata().setCreatorName(player.getName());
            session.getMetadata().setGameMode(plugin.getPluginConfig().getServerName());
            session.getMetadata().setNormalEnd(true);
            if (replayName.startsWith("billing_")) {
                session.getMetadata().setDisplayName("计费录制");
            } else if (replayName.startsWith("report_")) {
                session.getMetadata().setDisplayName("举报录制");
            }
        }
        session.startRecording();
        activeRecordings.put(playerId, session);
        RecordingTask task = new RecordingTask(plugin, session, world);
        recordingTasks.put(playerId, task);
        task.runTaskTimer(plugin, 0, 1);
        plugin.getLogger().info("开始录制玩家 " + playerId + ": " + replayName);
        return true;
    }
    /** 开启玩家边界内录制 */
    public boolean startRecording(UUID playerId, String replayName, WorldSnapshotter.Boundary boundary) {
        if (isRecording(playerId) || isPlayerStopCooldown(playerId)) {
            return false;
        }
        if (isPlayerSaving(playerId)) {
            plugin.getLogger().warning("玩家 " + playerId + " 上一场录制的保存仍在进行中，暂无法开启新录制");
            return false;
        }
        Player player = plugin.getServer().getPlayer(playerId);
        if (player == null) {
            return false;
        }
        ReplaySession session = new ReplaySession(replayName, playerId);
        World world = player.getWorld();
        WorldSnapshot snapshot = plugin.getWorldManager().takeWorldSnapshot(world, boundary);
        session.setWorldSnapshot(snapshot);
        if (session.getMetadata() != null) {
            session.getMetadata().setWorldName(resolveWorldLabel(world.getName()));
            session.getMetadata().setCreatorName(player.getName());
        }
        session.startRecording();
        activeRecordings.put(playerId, session);
        RecordingTask task = new RecordingTask(plugin, session, world);
        recordingTasks.put(playerId, task);
        task.runTaskTimer(plugin, 0, 1);
        plugin.getLogger().info("开始录制玩家 " + playerId + ": " + replayName + " (边界: " + boundary + ")");
        return true;
    }
    /** 停止玩家录制并保存 */
    public boolean stopRecording(UUID playerId) {
        return stopPlayerRecording(playerId, true);
    }
    /** 停止玩家录制并保存；cooldown 为 true 时设置停止冷却(阻止短时间内重开) */
    private boolean stopPlayerRecording(UUID playerId, boolean cooldown) {
        ReplaySession session = activeRecordings.remove(playerId);
        if (session == null) {
            return false;
        }
        if (cooldown) {
            playerStopTimes.put(playerId, System.currentTimeMillis());
        }
        RecordingTask task = recordingTasks.remove(playerId);
        if (task != null) {
            task.cancel();
        }
        session.stopRecording();
        if (session.getMetadata() != null) {
            session.getMetadata().setNormalEnd(true);
        }
        String saveKey = "player:" + playerId;
        pendingSaves.add(saveKey);
        final RecordingTask saveTask = task;
        if (task != null) {
            task.finalizeRecording(session, () -> {
                try {
                    if (saveTask.getBlockCount() > 0) {
                        // 快速路径：拼接录制期已压缩的分块，避免全量重复序列化（内部失败自动回退全量）
                        plugin.getStorageManager().saveReplay(session, saveTask.getBlockDir(), saveTask.getBlockCount());
                    } else {
                        plugin.getStorageManager().saveReplay(session);
                    }
                    plugin.getLogger().info("已停止录制玩家 " + playerId + ": " + session.getName());
                } catch (OutOfMemoryError e) {
                    plugin.getLogger().warning("录制已停止（部分保存）: " + session.getName());
                } catch (Throwable e) {
                    plugin.getLogger().warning("录制已停止但保存失败: " + session.getName() + ": " + e.getMessage());
                } finally {
                    pendingSaves.remove(saveKey);
                }
            });
        } else {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    plugin.getStorageManager().saveReplay(session);
                } catch (OutOfMemoryError e) {
                    plugin.getLogger().warning("录制已停止（部分保存）: " + session.getName());
                } catch (Throwable e) {
                    plugin.getLogger().warning("录制已停止但保存失败: " + session.getName() + ": " + e.getMessage());
                } finally {
                    pendingSaves.remove(saveKey);
                }
            });
        }
        return true;
    }
    /** 获取玩家录制会话 */
    public ReplaySession getRecordingSession(UUID playerId) {
        return activeRecordings.get(playerId);
    }
    /** 获取任一录制任务 */
    public RecordingTask getRecordingTask() {
        return worldRecordingTasks.isEmpty() ? null : worldRecordingTasks.values().iterator().next();
    }
    /** 获取玩家任务映射 */
    public Map<UUID, RecordingTask> getRecordingTasks() {
        return new HashMap<>(recordingTasks);
    }
    /** 获取世界录制任务 */
    public RecordingTask getWorldRecordingTask(String worldName) {
        return worldRecordingTasks.get(worldName);
    }
    /** 获取活跃录制映射 */
    public Map<UUID, ReplaySession> getActiveRecordings() {
        return new HashMap<>(activeRecordings);
    }
    /** 获取活跃录制总数 */
    public int getActiveRecordingCount() {
        return worldRecordings.size() + activeRecordings.size();
    }
    /** 取消所有录制 */
    public void cancelAllRecordings() {
        Map<String, ReplaySession> beforeStop = new HashMap<>(worldRecordings);
        stopRecording();
        for (ReplaySession session : beforeStop.values()) {
            if (session.getMetadata() != null) {
                session.getMetadata().setNormalEnd(false);
            }
        }
        for (Map.Entry<UUID, RecordingTask> entry : recordingTasks.entrySet()) {
            entry.getValue().cleanupBlocks();
            entry.getValue().cancel();
        }
        recordingTasks.clear();
        for (Map.Entry<UUID, ReplaySession> entry : activeRecordings.entrySet()) {
            entry.getValue().stopRecording();
            if (entry.getValue().getMetadata() != null) {
                entry.getValue().getMetadata().setNormalEnd(false);
            }
            plugin.getLogger().info("已取消录制玩家 " + entry.getKey());
        }
        activeRecordings.clear();
    }
    /** 生成统一回放文件名称 */
    public String generateUnifiedReplayName(String mode, String worldName) {
        return generateUnifiedReplayName(mode, worldName, System.currentTimeMillis());
    }
    /** 按时间戳生成回放名称 */
    public String generateUnifiedReplayName(String mode, String worldName, long timestamp) {
        String base = FileStorageManager.generateUnifiedReplayName(mode, worldName, timestamp,
                plugin.getPluginConfig().getServerName());
        return makeReplayNameUnique(base);
    }
    /** 确保回放名称不重复 */
    private String makeReplayNameUnique(String baseName) {
        if (plugin.getStorageManager() == null) {
            return baseName;
        }
        try {
            String candidate = baseName;
            int seq = 2;
            while (plugin.getStorageManager().getReplayFile(candidate).exists()) {
                candidate = baseName + "_" + seq;
                seq++;
                if (seq > 999) {
                    break;
                }
            }
            return candidate;
        } catch (Exception e) {
            return baseName;
        }
    }
    /** 拼接服务器名与世界名标签 */
    private String resolveWorldLabel(String worldName) {
        String serverName = plugin.getPluginConfig().getServerName();
        if (serverName != null && !serverName.isEmpty()) {
            return serverName + "_" + worldName;
        }
        return worldName;
    }
    /** 按世界名获取录制任务 */
    public RecordingTask getRecordingTask(String worldName) {
        return worldRecordingTasks.get(worldName);
    }
    /** 按玩家标识获取录制任务 */
    public RecordingTask getRecordingTask(UUID playerId) {
        return recordingTasks.get(playerId);
    }
    /** 记录床被破坏事件 */
    public void recordBedDestroy(int x, int y, int z, int blockId, int metadata, UUID playerId, String playerName) {
        for (Map.Entry<String, RecordingTask> entry : worldRecordingTasks.entrySet()) {
            RecordingTask task = entry.getValue();
            if (task != null && task.getSession() != null) {
                int currentTick = task.getCurrentTick();
                GameEvent gameEvent = GameEvent.bedDestroy(x, y, z, blockId, metadata, playerId, playerName, System.currentTimeMillis());
                task.getSession().getTickDataList().get(currentTick).addEvent(gameEvent);
            }
        }
    }
}
