package com.tex.sheepreplay.model;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
/** 回放会话 */
public class ReplaySession {
    private final UUID sessionId;
    private final String name;
    private final UUID creatorId;
    private ReplayMetadata metadata;
    private WorldSnapshot worldSnapshot;
    /** 多世界连续录制：按录制世界名索引的方块快照(经典决斗跨竞技场录制) */
    private Map<String, WorldSnapshot> worldSnapshots = new HashMap<>();
    private List<TickData> tickDataList;
    private Map<UUID, String> participantNames;
    private long startTime;
    private long endTime;
    private boolean isRecording;
    private boolean isReplaying;
    private boolean isPaused;
    private int speed;
    private int currentTick;
    private int totalTicks;
    /** 构造回放会话 */
    public ReplaySession(String name, UUID creatorId) {
        this.sessionId = UUID.randomUUID();
        this.name = name;
        this.creatorId = creatorId;
        this.metadata = new ReplayMetadata(name, creatorId, "");
        this.worldSnapshot = new WorldSnapshot();
        this.tickDataList = new ArrayList<>();
        this.participantNames = new HashMap<>();
        this.startTime = System.currentTimeMillis();
        this.isRecording = false;
        this.isReplaying = false;
        this.isPaused = false;
        this.speed = 1;
        this.currentTick = 0;
        this.totalTicks = 0;
    }
    /** 开始录制 */
    public void startRecording() {
        this.isRecording = true;
        this.startTime = System.currentTimeMillis();
        this.currentTick = 0;
        this.tickDataList.clear();
        this.participantNames.clear();
    }
    /** 停止录制 */
    public void stopRecording() {
        this.isRecording = false;
        this.endTime = System.currentTimeMillis();
        this.totalTicks = tickDataList.size();
        if (metadata != null) {
            metadata.setStartTime(startTime);
            metadata.setEndTime(endTime);
            metadata.setTickCount(totalTicks);
            metadata.setParticipantCount(participantNames.size());
            metadata.setParticipantIds(new java.util.HashSet<>(participantNames.keySet()));
        }
    }
    /** 开始回放 */
    public void startReplay() {
        this.isReplaying = true;
        this.isPaused = false;
        this.currentTick = 0;
    }
    /** 停止回放 */
    public void stopReplay() {
        this.isReplaying = false;
        this.isPaused = false;
    }
    /** 添加tick数据 */
    public void addTickData(TickData tickData) {
        tickDataList.add(tickData);
        this.totalTicks = tickDataList.size();
    }
    /** 获取指定tick数据 */
    public TickData getTickData(int tick) {
        if (tick >= 0 && tick < tickDataList.size()) {
            return tickDataList.get(tick);
        }
        return null;
    }
    /** 添加参与者 */
    public void addParticipant(UUID playerId, String playerName) {
        participantNames.put(playerId, playerName);
    }
    /** 移除参与者 */
    public void removeParticipant(UUID playerId) {
        participantNames.remove(playerId);
    }
    /** 获取参与者名称 */
    public String getParticipantName(UUID playerId) {
        return participantNames.get(playerId);
    }
    /** 获取会话时长 */
    public long getDuration() {
        return isRecording ? System.currentTimeMillis() - startTime : endTime - startTime;
    }
    /** 获取会话ID */
    public UUID getSessionId() {
        return sessionId;
    }
    /** 获取会话名称 */
    public String getName() {
        return name;
    }
    /** 获取创建者ID */
    public UUID getCreatorId() {
        return creatorId;
    }
    /** 获取回放元数据 */
    public ReplayMetadata getMetadata() {
        return metadata;
    }
    /** 设置回放元数据 */
    public void setMetadata(ReplayMetadata metadata) {
        this.metadata = metadata;
    }
    /** 获取世界快照 */
    public WorldSnapshot getWorldSnapshot() {
        return worldSnapshot;
    }
    /** 设置世界快照 */
    public void setWorldSnapshot(WorldSnapshot worldSnapshot) {
        this.worldSnapshot = worldSnapshot;
        if (worldSnapshot != null && worldSnapshot.getWorldName() != null) {
            worldSnapshots.put(worldSnapshot.getWorldName(), worldSnapshot);
        }
    }
    /** 获取多世界快照表(录制世界名->快照) */
    public Map<String, WorldSnapshot> getWorldSnapshots() {
        return worldSnapshots;
    }
    /** 设置多世界快照表 */
    public void setWorldSnapshots(Map<String, WorldSnapshot> worldSnapshots) {
        this.worldSnapshots = worldSnapshots != null ? worldSnapshots : new HashMap<>();
    }
    /** 按录制世界名获取快照，无多世界数据时回退主快照 */
    public WorldSnapshot getSnapshotForWorld(String worldName) {
        if (worldName == null) {
            return worldSnapshot;
        }
        WorldSnapshot snap = worldSnapshots.get(worldName);
        if (snap == null && worldSnapshot != null
                && worldName.equals(worldSnapshot.getWorldName())) {
            snap = worldSnapshot;
        }
        return snap;
    }
    /** 添加单世界的方块快照(连续录制进入新竞技场时调用) */
    public void addWorldSnapshot(String worldName, WorldSnapshot snapshot) {
        if (worldName != null && snapshot != null) {
            snapshot.setWorldName(worldName);
            worldSnapshots.put(worldName, snapshot);
            if (worldSnapshot == null) {
                worldSnapshot = snapshot;
            }
        }
    }
    /** 获取tick数据列表 */
    public List<TickData> getTickDataList() {
        return tickDataList;
    }
    /** 设置tick数据列表 */
    public void setTickDataList(List<TickData> tickDataList) {
        this.tickDataList = tickDataList;
        this.totalTicks = tickDataList.size();
    }
    /** 获取参与者名称表 */
    public Map<UUID, String> getParticipantNames() {
        return participantNames;
    }
    /** 设置参与者名称表 */
    public void setParticipantNames(Map<UUID, String> participantNames) {
        this.participantNames = participantNames;
    }
    /** 获取开始时间 */
    public long getStartTime() {
        return startTime;
    }
    /** 设置开始时间 */
    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }
    /** 获取结束时间 */
    public long getEndTime() {
        return endTime;
    }
    /** 设置结束时间 */
    public void setEndTime(long endTime) {
        this.endTime = endTime;
    }
    /** 是否录制中 */
    public boolean isRecording() {
        return isRecording;
    }
    /** 是否回放中 */
    public boolean isReplaying() {
        return isReplaying;
    }
    /** 是否已暂停 */
    public boolean isPaused() {
        return isPaused;
    }
    /** 设置暂停状态 */
    public void setPaused(boolean paused) {
        this.isPaused = paused;
    }
    /** 获取回放速度 */
    public int getSpeed() {
        return speed;
    }
    /** 设置回放速度 */
    public void setSpeed(int speed) {
        this.speed = Math.max(1, Math.min(10, speed));
    }
    /** 获取当前tick */
    public int getCurrentTick() {
        return currentTick;
    }
    /** 设置当前tick */
    public void setCurrentTick(int currentTick) {
        this.currentTick = currentTick;
    }
    /** 获取总tick数 */
    public int getTotalTicks() {
        return totalTicks;
    }
    /** 设置总tick数 */
    public void setTotalTicks(int totalTicks) {
        this.totalTicks = totalTicks;
    }
}