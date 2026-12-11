package com.tex.sheepreplay.model;
import java.util.UUID;
/** 抛射物数据 */
public class ProjectileData {
    private UUID entityId;
    private UUID shooterId;
    private String entityType;
    private double x;
    private double y;
    private double z;
    private double velocityX;
    private double velocityY;
    private double velocityZ;
    private boolean isOnGround;
    private float yaw;
    private float pitch;
    private String potionEffectType;
    private int potionEffectDuration;
    private int potionEffectAmplifier;
    private int potionColor = -1;
    private int potionItemDamage = -1;
    /** 空构造方法 */
    public ProjectileData() {
    }
    /** 获取药水颜色RGB */
    public int getPotionColor() {
        return potionColor;
    }
    /** 设置药水颜色RGB */
    public void setPotionColor(int potionColor) {
        this.potionColor = potionColor;
    }
    /** 获取药水item伤害值(1.8) */
    public int getPotionItemDamage() {
        return potionItemDamage;
    }
    /** 设置药水item伤害值(1.8) */
    public void setPotionItemDamage(int potionItemDamage) {
        this.potionItemDamage = potionItemDamage;
    }
    /** 构造抛射物数据 */
    public ProjectileData(UUID entityId, UUID shooterId, String entityType,
                          double x, double y, double z,
                          double velocityX, double velocityY, double velocityZ,
                          boolean isOnGround, float yaw, float pitch) {
        this.entityId = entityId;
        this.shooterId = shooterId;
        this.entityType = entityType;
        this.x = x;
        this.y = y;
        this.z = z;
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.velocityZ = velocityZ;
        this.isOnGround = isOnGround;
        this.yaw = yaw;
        this.pitch = pitch;
    }
    /** 获取实体ID */
    public UUID getEntityId() {
        return entityId;
    }
    /** 设置实体ID */
    public void setEntityId(UUID entityId) {
        this.entityId = entityId;
    }
    /** 获取射击者ID */
    public UUID getShooterId() {
        return shooterId;
    }
    /** 设置射击者ID */
    public void setShooterId(UUID shooterId) {
        this.shooterId = shooterId;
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
    /** 是否在地面 */
    public boolean isOnGround() {
        return isOnGround;
    }
    /** 设置在地面状态 */
    public void setOnGround(boolean onGround) {
        isOnGround = onGround;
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
}