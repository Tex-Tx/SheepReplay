package com.tex.sheepreplay.model;
import java.util.UUID;
/** 游戏事件数据 */
public class GameEvent {
    /** 事件类型枚举 */
    public enum EventType {
        BLOCK_PLACE(0),
        BLOCK_BREAK(1),
        CHAT_MESSAGE(2),
        PLAYER_DEATH(3),
        DAMAGE(4),
        PLAYER_JOIN(5),
        PLAYER_LEAVE(6),
        ENTITY_SPAWN(7),
        ENTITY_DESTROY(8),
        ITEM_DROP(9),
        ITEM_PICKUP(10),
        EXPLOSION(11),
        PLAYER_ANIMATION(12),
        BLOCK_BREAK_ANIMATION(13),
        BED_DESTROY(14),
        CHEST_ACTION(15),
        ITEM_CONSUME(16),
        BLOCK_STATE_CHANGE(17),
        GAME_END(18);
        private final int id;
        /** 构造事件类型 */
        EventType(int id) {
            this.id = id;
        }
        /** 获取类型ID */
        public int getId() {
            return id;
        }
        /** 根据ID获取事件类型 */
        public static EventType fromId(int id) {
            for (EventType type : values()) {
                if (type.id == id) {
                    return type;
                }
            }
            return null;
        }
    }
    private EventType type;
    private long timestamp;
    private UUID playerId;
    private String playerName;
    private int blockX;
    private int blockY;
    private int blockZ;
    private int blockId;
    private int blockMetadata;
    private int oldBlockId;
    private int oldBlockMetadata;
    private String message;
    private String senderName;
    private String teamName;
    private String teamPrefix;
    private String teamColor;
    private UUID targetId;
    private String targetName;
    private double damage;
    private double x;
    private double y;
    private double z;
    private int entityType;
    private UUID entityId;
    private int entityIntId;
    private UUID destroyEntityId;
    private int itemId;
    private int itemAmount;
    private int itemData;
    private double velocityX;
    private double velocityY;
    private double velocityZ;
    private int[] explosionBlocks;
    private int[] explosionBlockIds;
    private int[] explosionBlockMetadata;
    private float explosionRadius;
    private int breakProgress;
    private String deathMessage;
    private String winnerResult;
    private String loserResult;
    /** 空构造方法 */
    public GameEvent() {
    }
    /** 创建方块放置事件 */
    public static GameEvent blockPlace(int x, int y, int z, int blockId, int metadata, int oldBlockId, int oldBlockMetadata, UUID playerId, String playerName, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.BLOCK_PLACE;
        event.blockX = x;
        event.blockY = y;
        event.blockZ = z;
        event.blockId = blockId;
        event.blockMetadata = metadata;
        event.oldBlockId = oldBlockId;
        event.oldBlockMetadata = oldBlockMetadata;
        event.playerId = playerId;
        event.playerName = playerName;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建方块破坏事件 */
    public static GameEvent blockBreak(int x, int y, int z, int blockId, int metadata, UUID playerId, String playerName, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.BLOCK_BREAK;
        event.blockX = x;
        event.blockY = y;
        event.blockZ = z;
        event.blockId = blockId;
        event.blockMetadata = metadata;
        event.oldBlockId = blockId;
        event.oldBlockMetadata = metadata;
        event.playerId = playerId;
        event.playerName = playerName;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建方块破坏动画事件 */
    public static GameEvent blockBreakAnimation(int x, int y, int z, int blockId, int metadata, int progress, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.BLOCK_BREAK_ANIMATION;
        event.blockX = x;
        event.blockY = y;
        event.blockZ = z;
        event.blockId = blockId;
        event.blockMetadata = metadata;
        event.breakProgress = progress;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建床被破坏事件 */
    public static GameEvent bedDestroy(int x, int y, int z, int blockId, int metadata, UUID playerId, String playerName, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.BED_DESTROY;
        event.blockX = x;
        event.blockY = y;
        event.blockZ = z;
        event.blockId = blockId;
        event.blockMetadata = metadata;
        event.playerId = playerId;
        event.playerName = playerName;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建箱子动作事件 */
    public static GameEvent chestAction(int x, int y, int z, int blockId, int openParam, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.CHEST_ACTION;
        event.blockX = x;
        event.blockY = y;
        event.blockZ = z;
        event.blockId = blockId;
        event.blockMetadata = openParam; 
        event.timestamp = timestamp;
        return event;
    }
    /** 创建方块状态变化事件 */
    public static GameEvent blockStateChange(int x, int y, int z, int newId, int newMeta, int oldId, int oldMeta, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.BLOCK_STATE_CHANGE;
        event.blockX = x;
        event.blockY = y;
        event.blockZ = z;
        event.blockId = newId;
        event.blockMetadata = newMeta;
        event.oldBlockId = oldId;
        event.oldBlockMetadata = oldMeta;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建物品消耗事件 */
    public static GameEvent itemConsume(UUID playerId, String playerName, double x, double y, double z, int itemId, int itemAmount, int itemData, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.ITEM_CONSUME;
        event.playerId = playerId;
        event.playerName = playerName;
        event.x = x;
        event.y = y;
        event.z = z;
        event.itemId = itemId;
        event.itemAmount = itemAmount;
        event.itemData = itemData;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建聊天消息事件 */
    public static GameEvent chatMessage(String message, UUID playerId, String playerName,
                                        String teamName, String teamPrefix, String teamColor, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.CHAT_MESSAGE;
        event.message = message;
        event.playerId = playerId;
        event.playerName = playerName;
        event.senderName = playerName;
        event.teamName = teamName;
        event.teamPrefix = teamPrefix;
        event.teamColor = teamColor;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建玩家死亡事件 */
    public static GameEvent playerDeath(UUID playerId, String playerName, UUID killerId, String killerName, String deathMessage, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.PLAYER_DEATH;
        event.playerId = playerId;
        event.playerName = playerName;
        event.targetId = killerId;
        event.targetName = killerName;
        event.deathMessage = deathMessage;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建伤害事件 */
    public static GameEvent damage(UUID targetId, String targetName, UUID attackerId, String attackerName, double damage, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.DAMAGE;
        event.targetId = targetId;
        event.targetName = targetName;
        event.playerId = attackerId;
        event.playerName = attackerName;
        event.damage = damage;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建玩家加入事件 */
    public static GameEvent playerJoin(UUID playerId, String playerName, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.PLAYER_JOIN;
        event.playerId = playerId;
        event.playerName = playerName;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建玩家离开事件 */
    public static GameEvent playerLeave(UUID playerId, String playerName, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.PLAYER_LEAVE;
        event.playerId = playerId;
        event.playerName = playerName;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建玩家动画事件 */
    public static GameEvent playerAnimation(UUID playerId, String playerName, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.PLAYER_ANIMATION;
        event.playerId = playerId;
        event.playerName = playerName;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建实体销毁事件 */
    public static GameEvent entityDestroy(UUID entityUuid, int entityIntId, int entityType, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.ENTITY_DESTROY;
        event.entityId = entityUuid;
        event.entityIntId = entityIntId;
        event.entityType = entityType;
        event.timestamp = timestamp;
        event.destroyEntityId = entityUuid;
        return event;
    }
    /** 创建物品掉落事件 */
    public static GameEvent itemDrop(double x, double y, double z, int itemId, int itemAmount, int itemData, double velocityX, double velocityY, double velocityZ, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.ITEM_DROP;
        event.x = x;
        event.y = y;
        event.z = z;
        event.itemId = itemId;
        event.itemAmount = itemAmount;
        event.itemData = itemData;
        event.velocityX = velocityX;
        event.velocityY = velocityY;
        event.velocityZ = velocityZ;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建物品拾取事件 */
    public static GameEvent itemPickup(double x, double y, double z, int itemId, int itemAmount, int itemData, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.ITEM_PICKUP;
        event.x = x;
        event.y = y;
        event.z = z;
        event.itemId = itemId;
        event.itemAmount = itemAmount;
        event.itemData = itemData;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建对局结束事件（用于回放展示胜负与败方闪电） */
    public static GameEvent gameEnd(UUID winnerId, String winnerName, UUID loserId, String loserName,
                                    double x, double y, double z, String summary, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.GAME_END;
        event.playerId = winnerId;
        event.playerName = winnerName;
        event.targetId = loserId;
        event.targetName = loserName;
        event.x = x;
        event.y = y;
        event.z = z;
        event.message = summary;
        event.timestamp = timestamp;
        return event;
    }
    /** 创建爆炸事件 */
    public static GameEvent explosion(double x, double y, double z, float radius, int[] blocks, int[] blockIds, int[] blockMetadata, long timestamp) {
        GameEvent event = new GameEvent();
        event.type = EventType.EXPLOSION;
        event.x = x;
        event.y = y;
        event.z = z;
        event.explosionRadius = radius;
        event.explosionBlocks = blocks;
        event.explosionBlockIds = blockIds;
        event.explosionBlockMetadata = blockMetadata;
        event.timestamp = timestamp;
        return event;
    }
    /** 获取事件类型 */
    public EventType getType() {
        return type;
    }
    /** 设置事件类型 */
    public void setType(EventType type) {
        this.type = type;
    }
    /** 获取时间戳 */
    public long getTimestamp() {
        return timestamp;
    }
    /** 设置时间戳 */
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
    /** 获取玩家ID */
    public UUID getPlayerId() {
        return playerId;
    }
    /** 设置玩家ID */
    public void setPlayerId(UUID playerId) {
        this.playerId = playerId;
    }
    /** 获取玩家名称 */
    public String getPlayerName() {
        return playerName;
    }
    /** 设置玩家名称 */
    public void setPlayerName(String playerName) {
        this.playerName = playerName;
    }
    /** 获取方块X坐标 */
    public int getBlockX() {
        return blockX;
    }
    /** 设置方块X坐标 */
    public void setBlockX(int blockX) {
        this.blockX = blockX;
    }
    /** 获取方块Y坐标 */
    public int getBlockY() {
        return blockY;
    }
    /** 设置方块Y坐标 */
    public void setBlockY(int blockY) {
        this.blockY = blockY;
    }
    /** 获取方块Z坐标 */
    public int getBlockZ() {
        return blockZ;
    }
    /** 设置方块Z坐标 */
    public void setBlockZ(int blockZ) {
        this.blockZ = blockZ;
    }
    /** 获取方块ID */
    public int getBlockId() {
        return blockId;
    }
    /** 设置方块ID */
    public void setBlockId(int blockId) {
        this.blockId = blockId;
    }
    /** 获取方块元数据 */
    public int getBlockMetadata() {
        return blockMetadata;
    }
    /** 设置方块元数据 */
    public void setBlockMetadata(int blockMetadata) {
        this.blockMetadata = blockMetadata;
    }
    /** 获取旧方块ID */
    public int getOldBlockId() {
        return oldBlockId;
    }
    /** 设置旧方块ID */
    public void setOldBlockId(int oldBlockId) {
        this.oldBlockId = oldBlockId;
    }
    /** 获取旧方块元数据 */
    public int getOldBlockMetadata() {
        return oldBlockMetadata;
    }
    /** 设置旧方块元数据 */
    public void setOldBlockMetadata(int oldBlockMetadata) {
        this.oldBlockMetadata = oldBlockMetadata;
    }
    /** 获取消息内容 */
    public String getMessage() {
        return message;
    }
    /** 设置消息内容 */
    public void setMessage(String message) {
        this.message = message;
    }
    /** 获取发送者名称 */
    public String getSenderName() {
        return senderName;
    }
    /** 设置发送者名称 */
    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }
    /** 获取队伍名称 */
    public String getTeamName() {
        return teamName;
    }
    /** 设置队伍名称 */
    public void setTeamName(String teamName) {
        this.teamName = teamName;
    }
    /** 获取队伍前缀 */
    public String getTeamPrefix() {
        return teamPrefix;
    }
    /** 设置队伍前缀 */
    public void setTeamPrefix(String teamPrefix) {
        this.teamPrefix = teamPrefix;
    }
    /** 获取队伍颜色 */
    public String getTeamColor() {
        return teamColor;
    }
    /** 设置队伍颜色 */
    public void setTeamColor(String teamColor) {
        this.teamColor = teamColor;
    }
    /** 获取目标ID */
    public UUID getTargetId() {
        return targetId;
    }
    /** 设置目标ID */
    public void setTargetId(UUID targetId) {
        this.targetId = targetId;
    }
    /** 获取目标名称 */
    public String getTargetName() {
        return targetName;
    }
    /** 设置目标名称 */
    public void setTargetName(String targetName) {
        this.targetName = targetName;
    }
    /** 获取伤害值 */
    public double getDamage() {
        return damage;
    }
    /** 设置伤害值 */
    public void setDamage(double damage) {
        this.damage = damage;
    }
    /** 获取X坐标 */
    public double getX() {
        return x;
    }
    /** 设置X坐标 */
    public void setX(double x) {
        this.x = x;
    }
    /** 获取Y坐标 */
    public double getY() {
        return y;
    }
    /** 设置Y坐标 */
    public void setY(double y) {
        this.y = y;
    }
    /** 获取Z坐标 */
    public double getZ() {
        return z;
    }
    /** 设置Z坐标 */
    public void setZ(double z) {
        this.z = z;
    }
    /** 获取实体类型 */
    public int getEntityType() {
        return entityType;
    }
    /** 设置实体类型 */
    public void setEntityType(int entityType) {
        this.entityType = entityType;
    }
    /** 获取实体ID */
    public UUID getEntityId() {
        return entityId;
    }
    /** 设置实体ID */
    public void setEntityId(UUID entityId) {
        this.entityId = entityId;
    }
    /** 获取实体整数ID */
    public int getEntityIntId() {
        return entityIntId;
    }
    /** 设置实体整数ID */
    public void setEntityIntId(int entityIntId) {
        this.entityIntId = entityIntId;
    }
    /** 获取被销毁实体ID */
    public UUID getDestroyEntityId() {
        return destroyEntityId;
    }
    /** 设置被销毁实体ID */
    public void setDestroyEntityId(UUID destroyEntityId) {
        this.destroyEntityId = destroyEntityId;
    }
    /** 获取物品ID */
    public int getItemId() {
        return itemId;
    }
    /** 设置物品ID */
    public void setItemId(int itemId) {
        this.itemId = itemId;
    }
    /** 获取物品数量 */
    public int getItemAmount() {
        return itemAmount;
    }
    /** 设置物品数量 */
    public void setItemAmount(int itemAmount) {
        this.itemAmount = itemAmount;
    }
    /** 获取物品数据 */
    public int getItemData() {
        return itemData;
    }
    /** 设置物品数据 */
    public void setItemData(int itemData) {
        this.itemData = itemData;
    }
    /** 获取爆炸方块数组 */
    public int[] getExplosionBlocks() {
        return explosionBlocks;
    }
    /** 设置爆炸方块数组 */
    public void setExplosionBlocks(int[] explosionBlocks) {
        this.explosionBlocks = explosionBlocks;
    }
    /** 获取爆炸方块ID数组 */
    public int[] getExplosionBlockIds() {
        return explosionBlockIds;
    }
    /** 设置爆炸方块ID数组 */
    public void setExplosionBlockIds(int[] explosionBlockIds) {
        this.explosionBlockIds = explosionBlockIds;
    }
    /** 获取爆炸方块元数据数组 */
    public int[] getExplosionBlockMetadata() {
        return explosionBlockMetadata;
    }
    /** 设置爆炸方块元数据数组 */
    public void setExplosionBlockMetadata(int[] explosionBlockMetadata) {
        this.explosionBlockMetadata = explosionBlockMetadata;
    }
    /** 获取爆炸半径 */
    public float getExplosionRadius() {
        return explosionRadius;
    }
    /** 设置爆炸半径 */
    public void setExplosionRadius(float explosionRadius) {
        this.explosionRadius = explosionRadius;
    }
    /** 获取破坏进度 */
    public int getBreakProgress() {
        return breakProgress;
    }
    /** 设置破坏进度 */
    public void setBreakProgress(int breakProgress) {
        this.breakProgress = breakProgress;
    }
    /** 获取死亡消息 */
    public String getDeathMessage() {
        return deathMessage;
    }
    /** 设置死亡消息 */
    public void setDeathMessage(String deathMessage) {
        this.deathMessage = deathMessage;
    }
    /** 获取胜者统计文案（如 "18 瓶药水"） */
    public String getWinnerResult() {
        return winnerResult;
    }
    /** 设置胜者统计文案 */
    public void setWinnerResult(String winnerResult) {
        this.winnerResult = winnerResult;
    }
    /** 获取败者统计文案（如 "0❤"） */
    public String getLoserResult() {
        return loserResult;
    }
    /** 设置败者统计文案 */
    public void setLoserResult(String loserResult) {
        this.loserResult = loserResult;
    }
    /** 获取X轴速度 */
    public double getVelocityX() {
        return velocityX;
    }
    /** 设置X轴速度 */
    public void setVelocityX(double velocityX) {
        this.velocityX = velocityX;
    }
    /** 获取Y轴速度 */
    public double getVelocityY() {
        return velocityY;
    }
    /** 设置Y轴速度 */
    public void setVelocityY(double velocityY) {
        this.velocityY = velocityY;
    }
    /** 获取Z轴速度 */
    public double getVelocityZ() {
        return velocityZ;
    }
    /** 设置Z轴速度 */
    public void setVelocityZ(double velocityZ) {
        this.velocityZ = velocityZ;
    }
}