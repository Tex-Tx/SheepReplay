package com.tex.sheepreplay.model;
import java.util.ArrayList;
import java.util.List;
/** 单tick数据 */
public class TickData {
    private int tick;
    private long timestamp;
    private List<PlayerSnapshot> playerSnapshots;
    private List<GameEvent> events;
    private List<ParticleData> particles;
    private List<ProjectileData> projectiles;
    private List<EntityData> entities;
    private List<SoundData> sounds;
    private List<ScoreboardData> scoreboardDataList;
    private List<AttackDistanceData> attackDistances;
    private List<BlockPlaceData> blockPlaces;
    /** 本tick录制所在世界名(多世界连续录制，回放端按此归属实体与方块数据) */
    private String worldName;
    /** 空构造方法 */
    public TickData() {
        this.playerSnapshots = new ArrayList<>();
        this.events = new ArrayList<>();
        this.particles = new ArrayList<>();
        this.projectiles = new ArrayList<>();
        this.entities = new ArrayList<>();
        this.sounds = new ArrayList<>();
        this.scoreboardDataList = new ArrayList<>();
        this.attackDistances = new ArrayList<>();
        this.blockPlaces = new ArrayList<>();
    }
    /** 构造tick数据 */
    public TickData(int tick, long timestamp) {
        this.tick = tick;
        this.timestamp = timestamp;
        this.playerSnapshots = new ArrayList<>();
        this.events = new ArrayList<>();
        this.particles = new ArrayList<>();
        this.projectiles = new ArrayList<>();
        this.entities = new ArrayList<>();
        this.sounds = new ArrayList<>();
        this.scoreboardDataList = new ArrayList<>();
        this.attackDistances = new ArrayList<>();
        this.blockPlaces = new ArrayList<>();
    }
    /** 添加玩家快照 */
    public void addPlayerSnapshot(PlayerSnapshot snapshot) {
        playerSnapshots.add(snapshot);
    }
    /** 添加游戏事件 */
    public void addEvent(GameEvent event) {
        events.add(event);
    }
    /** 添加粒子数据 */
    public void addParticle(ParticleData particle) {
        particles.add(particle);
    }
    /** 添加抛射物数据 */
    public void addProjectile(ProjectileData projectile) {
        projectiles.add(projectile);
    }
    /** 添加实体数据 */
    public void addEntity(EntityData entity) {
        entities.add(entity);
    }
    /** 添加声音数据 */
    public void addSound(SoundData sound) {
        sounds.add(sound);
    }
    /** 添加记分板数据 */
    public void addScoreboardData(ScoreboardData data) {
        scoreboardDataList.add(data);
    }
    /** 添加攻击距离数据 */
    public void addAttackDistance(AttackDistanceData data) {
        attackDistances.add(data);
    }
    /** 获取tick值 */
    public int getTick() {
        return tick;
    }
    /** 设置tick值 */
    public void setTick(int tick) {
        this.tick = tick;
    }
    /** 获取时间戳 */
    public long getTimestamp() {
        return timestamp;
    }
    /** 设置时间戳 */
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
    /** 获取本tick录制世界名 */
    public String getWorldName() {
        return worldName;
    }
    /** 设置本tick录制世界名 */
    public void setWorldName(String worldName) {
        this.worldName = worldName;
    }
    /** 获取玩家快照列表 */
    public List<PlayerSnapshot> getPlayerSnapshots() {
        return playerSnapshots;
    }
    /** 设置玩家快照列表 */
    public void setPlayerSnapshots(List<PlayerSnapshot> playerSnapshots) {
        this.playerSnapshots = playerSnapshots;
    }
    /** 获取事件列表 */
    public List<GameEvent> getEvents() {
        return events;
    }
    /** 设置事件列表 */
    public void setEvents(List<GameEvent> events) {
        this.events = events;
    }
    /** 获取粒子列表 */
    public List<ParticleData> getParticles() {
        return particles;
    }
    /** 设置粒子列表 */
    public void setParticles(List<ParticleData> particles) {
        this.particles = particles;
    }
    /** 获取抛射物列表 */
    public List<ProjectileData> getProjectiles() {
        return projectiles;
    }
    /** 设置抛射物列表 */
    public void setProjectiles(List<ProjectileData> projectiles) {
        this.projectiles = projectiles;
    }
    /** 获取实体列表 */
    public List<EntityData> getEntities() {
        return entities;
    }
    /** 设置实体列表 */
    public void setEntities(List<EntityData> entities) {
        this.entities = entities;
    }
    /** 获取声音列表 */
    public List<SoundData> getSounds() {
        return sounds;
    }
    /** 设置声音列表 */
    public void setSounds(List<SoundData> sounds) {
        this.sounds = sounds;
    }
    /** 获取记分板列表 */
    public List<ScoreboardData> getScoreboardDataList() {
        return scoreboardDataList;
    }
    /** 设置记分板列表 */
    public void setScoreboardDataList(List<ScoreboardData> scoreboardDataList) {
        this.scoreboardDataList = scoreboardDataList;
    }
    /** 判断数据是否为空 */
    public boolean isEmpty() {
        return playerSnapshots.isEmpty() && events.isEmpty() && particles.isEmpty() && projectiles.isEmpty() && entities.isEmpty() && sounds.isEmpty() && scoreboardDataList.isEmpty() && attackDistances.isEmpty();
    }
    /** 获取快照数量 */
    public int getSnapshotCount() {
        return playerSnapshots.size();
    }
    /** 获取事件数量 */
    public int getEventCount() {
        return events.size();
    }
    /** 获取攻击距离列表 */
    public List<AttackDistanceData> getAttackDistances() {
        return attackDistances;
    }
    /** 设置攻击距离列表 */
    public void setAttackDistances(List<AttackDistanceData> attackDistances) {
        this.attackDistances = attackDistances;
    }
    /** 获取方块放置列表 */
    public List<BlockPlaceData> getBlockPlaces() {
        return blockPlaces;
    }
    /** 设置方块放置列表 */
    public void setBlockPlaces(List<BlockPlaceData> blockPlaces) {
        this.blockPlaces = blockPlaces;
    }
    /** 添加方块放置数据 */
    public void addBlockPlace(BlockPlaceData data) {
        blockPlaces.add(data);
    }
}