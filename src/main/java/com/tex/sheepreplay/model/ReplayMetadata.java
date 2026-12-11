package com.tex.sheepreplay.model;
import java.io.Serializable;
import java.util.UUID;
/** 回放元数据 */
public class ReplayMetadata implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final int CURRENT_VERSION = 4;
    private String name;
    private UUID creatorId;
    private String creatorName;
    private long startTime;
    private long endTime;
    private String worldName;
    private int version;
    private int participantCount;
    private String gameMode;
    private String serverVersion;
    private String mapName;
    private int tickCount;
    private float averageTPS;
    private java.util.Set<UUID> participantIds;
    private String displayName;
    private String modeName;
    private String kitName;
    private String botName;
    private String botDifficulty;
    private String winnerName;
    private String versusName;
    private boolean normalEnd;
    private boolean edited;
    private String sourceReplayName;
    private java.util.List<EditSegment> editSegments;
    /** 空构造方法 */
    public ReplayMetadata() {
        this.version = CURRENT_VERSION;
        this.participantIds = new java.util.HashSet<>();
    }
    /** 构造回放元数据 */
    public ReplayMetadata(String name, UUID creatorId, String creatorName) {
        this.name = name;
        this.creatorId = creatorId;
        this.creatorName = creatorName;
        this.version = CURRENT_VERSION;
        this.participantIds = new java.util.HashSet<>();
    }
    /** 获取回放时长 */
    public long getDuration() {
        return endTime - startTime;
    }
    /** 获取回放名称 */
    public String getName() {
        return name;
    }
    /** 设置回放名称 */
    public void setName(String name) {
        this.name = name;
    }
    /** 获取创建者ID */
    public UUID getCreatorId() {
        return creatorId;
    }
    /** 设置创建者ID */
    public void setCreatorId(UUID creatorId) {
        this.creatorId = creatorId;
    }
    /** 获取创建者名称 */
    public String getCreatorName() {
        return creatorName;
    }
    /** 设置创建者名称 */
    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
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
    /** 获取世界名称 */
    public String getWorldName() {
        return worldName;
    }
    /** 设置世界名称 */
    public void setWorldName(String worldName) {
        this.worldName = worldName;
    }
    /** 获取版本号 */
    public int getVersion() {
        return version;
    }
    /** 设置版本号 */
    public void setVersion(int version) {
        this.version = version;
    }
    /** 获取参与人数 */
    public int getParticipantCount() {
        return participantCount;
    }
    /** 设置参与人数 */
    public void setParticipantCount(int participantCount) {
        this.participantCount = participantCount;
    }
    /** 获取游戏模式 */
    public String getGameMode() {
        return gameMode;
    }
    /** 设置游戏模式 */
    public void setGameMode(String gameMode) {
        this.gameMode = gameMode;
    }
    /** 获取服务器版本 */
    public String getServerVersion() {
        return serverVersion;
    }
    /** 设置服务器版本 */
    public void setServerVersion(String serverVersion) {
        this.serverVersion = serverVersion;
    }
    /** 获取地图名称 */
    public String getMapName() {
        return mapName;
    }
    /** 设置地图名称 */
    public void setMapName(String mapName) {
        this.mapName = mapName;
    }
    /** 获取tick总数 */
    public int getTickCount() {
        return tickCount;
    }
    /** 设置tick总数 */
    public void setTickCount(int tickCount) {
        this.tickCount = tickCount;
    }
    /** 获取平均TPS */
    public float getAverageTPS() {
        return averageTPS;
    }
    /** 设置平均TPS */
    public void setAverageTPS(float averageTPS) {
        this.averageTPS = averageTPS;
    }
    /** 获取参与者ID集合 */
    public java.util.Set<UUID> getParticipantIds() {
        return participantIds;
    }
    /** 设置参与者ID集合 */
    public void setParticipantIds(java.util.Set<UUID> participantIds) {
        this.participantIds = participantIds;
    }
    /** 判断是否为参与者 */
    public boolean isParticipant(UUID playerId) {
        if (creatorId != null && creatorId.equals(playerId)) {
            return true;
        }
        if (participantIds != null && !participantIds.isEmpty()) {
            return participantIds.contains(playerId);
        }
        return false;
    }
    /** 获取显示名称 */
    public String getDisplayName() {
        return displayName;
    }
    /** 设置显示名称 */
    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }
    /** 获取模式名称 */
    public String getModeName() {
        return modeName;
    }
    /** 设置模式名称 */
    public void setModeName(String modeName) {
        this.modeName = modeName;
    }
    /** 获取Kit名称 */
    public String getKitName() {
        return kitName;
    }
    /** 设置Kit名称 */
    public void setKitName(String kitName) {
        this.kitName = kitName;
    }
    /** 获取Bot名称 */
    public String getBotName() {
        return botName;
    }
    /** 设置Bot名称 */
    public void setBotName(String botName) {
        this.botName = botName;
    }
    /** 获取Bot难度 */
    public String getBotDifficulty() {
        return botDifficulty;
    }
    /** 设置Bot难度 */
    public void setBotDifficulty(String botDifficulty) {
        this.botDifficulty = botDifficulty;
    }
    /** 获取获胜者（多人玩法如你画我猜在 lore 中展示；竞技场复用 displayName 无需此字段） */
    public String getWinnerName() {
        return winnerName;
    }
    /** 设置获胜者 */
    public void setWinnerName(String winnerName) {
        this.winnerName = winnerName;
    }
    /** 获取对阵信息（"胜者 vs 败者"，仅用于回放列表 lore 展示谁打谁） */
    public String getVersusName() {
        return versusName;
    }
    /** 设置对阵信息 */
    public void setVersusName(String versusName) {
        this.versusName = versusName;
    }
    /** 是否正常结束 */
    public boolean isNormalEnd() {
        return normalEnd;
    }
    /** 设置正常结束标记 */
    public void setNormalEnd(boolean normalEnd) {
        this.normalEnd = normalEnd;
    }
    /** 是否已编辑 */
    public boolean isEdited() {
        return edited;
    }
    /** 设置已编辑标记 */
    public void setEdited(boolean edited) {
        this.edited = edited;
    }
    /** 获取源回放名称 */
    public String getSourceReplayName() {
        return sourceReplayName;
    }
    /** 设置源回放名称 */
    public void setSourceReplayName(String sourceReplayName) {
        this.sourceReplayName = sourceReplayName;
    }
    /** 获取编辑片段列表 */
    public java.util.List<EditSegment> getEditSegments() {
        return editSegments;
    }
    /** 设置编辑片段列表 */
    public void setEditSegments(java.util.List<EditSegment> editSegments) {
        this.editSegments = editSegments;
    }
    /** 获取当前版本号 */
    public static int getCurrentVersion() {
        return CURRENT_VERSION;
    }
}