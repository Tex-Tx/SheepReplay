package com.tex.sheepreplay.model;
import java.io.Serializable;
/** 粒子数据 */
public class ParticleData implements Serializable {
    private static final long serialVersionUID = 1L;
    private String particleType;
    private double x;
    private double y;
    private double z;
    private float offsetX;
    private float offsetY;
    private float offsetZ;
    private float speed;
    private int count;
    private Object data;
    private String dataString;
    /** 空构造方法 */
    public ParticleData() {
    }
    /** 构造粒子数据 */
    public ParticleData(String particleType, double x, double y, double z,
                        float offsetX, float offsetY, float offsetZ,
                        float speed, int count, Object data) {
        this.particleType = particleType;
        this.x = x;
        this.y = y;
        this.z = z;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
        this.speed = speed;
        this.count = count;
        this.data = data;
        if (data != null) {
            this.dataString = data.toString();
        }
    }
    /** 获取粒子类型 */
    public String getParticleType() {
        return particleType;
    }
    /** 设置粒子类型 */
    public void setParticleType(String particleType) {
        this.particleType = particleType;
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
    /** 获取X轴偏移 */
    public float getOffsetX() {
        return offsetX;
    }
    /** 设置X轴偏移 */
    public void setOffsetX(float offsetX) {
        this.offsetX = offsetX;
    }
    /** 获取Y轴偏移 */
    public float getOffsetY() {
        return offsetY;
    }
    /** 设置Y轴偏移 */
    public void setOffsetY(float offsetY) {
        this.offsetY = offsetY;
    }
    /** 获取Z轴偏移 */
    public float getOffsetZ() {
        return offsetZ;
    }
    /** 设置Z轴偏移 */
    public void setOffsetZ(float offsetZ) {
        this.offsetZ = offsetZ;
    }
    /** 获取粒子速度 */
    public float getSpeed() {
        return speed;
    }
    /** 设置粒子速度 */
    public void setSpeed(float speed) {
        this.speed = speed;
    }
    /** 获取粒子数量 */
    public int getCount() {
        return count;
    }
    /** 设置粒子数量 */
    public void setCount(int count) {
        this.count = count;
    }
    /** 获取附加数据 */
    public Object getData() {
        return data;
    }
    /** 设置附加数据 */
    public void setData(Object data) {
        this.data = data;
    }
    /** 获取数据字符串 */
    public String getDataString() {
        return dataString;
    }
    /** 设置数据字符串 */
    public void setDataString(String dataString) {
        this.dataString = dataString;
    }
}