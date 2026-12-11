package com.tex.sheepreplay.model;
import java.util.UUID;
/** 实体数据 */
public class EntityData {
    private UUID entityId;
    private int entityIntId;
    private String entityType;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private boolean isOnGround;
    private double velocityX;
    private double velocityY;
    private double velocityZ;
    private int fuseTicks;
    private int[] equipmentIds;
    private int[] equipmentMetadata;
    private String customName;
    private int frameItemId;
    private int frameItemData;
    private int paintingArt;
    /** 空构造方法 */
    public EntityData() {
    }
    /** 构造实体数据 */
    public EntityData(UUID entityId, String entityType, double x, double y, double z,
                      float yaw, float pitch, boolean isOnGround) {
        this.entityId = entityId;
        this.entityType = entityType;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.isOnGround = isOnGround;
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
    /** 获取实体类型 */
    public String getEntityType() {
        return entityType;
    }
    /** 设置实体类型 */
    public void setEntityType(String entityType) {
        this.entityType = entityType;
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
    /** 获取偏航角 */
    public float getYaw() {
        return yaw;
    }
    /** 设置偏航角 */
    public void setYaw(float yaw) {
        this.yaw = yaw;
    }
    /** 获取俯仰角 */
    public float getPitch() {
        return pitch;
    }
    /** 设置俯仰角 */
    public void setPitch(float pitch) {
        this.pitch = pitch;
    }
    /** 是否在地面 */
    public boolean isOnGround() {
        return isOnGround;
    }
    /** 设置在地面状态 */
    public void setOnGround(boolean onGround) {
        isOnGround = onGround;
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
    /** 获取引信tick数 */
    public int getFuseTicks() {
        return fuseTicks;
    }
    /** 设置引信tick数 */
    public void setFuseTicks(int fuseTicks) {
        this.fuseTicks = fuseTicks;
    }
    /** 获取装备ID数组 */
    public int[] getEquipmentIds() {
        return equipmentIds;
    }
    /** 设置装备ID数组 */
    public void setEquipmentIds(int[] equipmentIds) {
        this.equipmentIds = equipmentIds;
    }
    /** 获取装备元数据数组 */
    public int[] getEquipmentMetadata() {
        return equipmentMetadata;
    }
    /** 设置装备元数据数组 */
    public void setEquipmentMetadata(int[] equipmentMetadata) {
        this.equipmentMetadata = equipmentMetadata;
    }
    /** 获取自定义名称 */
    public String getCustomName() {
        return customName;
    }
    /** 设置自定义名称 */
    public void setCustomName(String customName) {
        this.customName = customName;
    }
    /** 获取展示框物品ID */
    public int getFrameItemId() {
        return frameItemId;
    }
    /** 设置展示框物品ID */
    public void setFrameItemId(int frameItemId) {
        this.frameItemId = frameItemId;
    }
    /** 获取展示框物品数据 */
    public int getFrameItemData() {
        return frameItemData;
    }
    /** 设置展示框物品数据 */
    public void setFrameItemData(int frameItemData) {
        this.frameItemData = frameItemData;
    }
    /** 获取画作编号 */
    public int getPaintingArt() {
        return paintingArt;
    }
    /** 设置画作编号 */
    public void setPaintingArt(int paintingArt) {
        this.paintingArt = paintingArt;
    }
}