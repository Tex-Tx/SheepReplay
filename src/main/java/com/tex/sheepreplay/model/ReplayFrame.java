package com.tex.sheepreplay.model;
import java.util.UUID;
/** 回放帧数据 */
public class ReplayFrame {
    private long timestamp;
    private UUID entityId;
    private String entityType;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private String action;
    /** 空构造方法 */
    public ReplayFrame() {
    }
    /** 构造回放帧 */
    public ReplayFrame(long timestamp, UUID entityId, String entityType) {
        this.timestamp = timestamp;
        this.entityId = entityId;
        this.entityType = entityType;
    }
    /** 获取时间戳 */
    public long getTimestamp() {
        return timestamp;
    }
    /** 设置时间戳 */
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
    /** 获取实体ID */
    public UUID getEntityId() {
        return entityId;
    }
    /** 设置实体ID */
    public void setEntityId(UUID entityId) {
        this.entityId = entityId;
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
    /** 获取动作 */
    public String getAction() {
        return action;
    }
    /** 设置动作 */
    public void setAction(String action) {
        this.action = action;
    }
}