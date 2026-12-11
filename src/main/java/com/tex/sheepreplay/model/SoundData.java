package com.tex.sheepreplay.model;
/** 声音数据 */
public class SoundData {
    private String soundName;
    private double x;
    private double y;
    private double z;
    private float volume;
    private float pitch;
    /** 空构造方法 */
    public SoundData() {
    }
    /** 构造声音数据 */
    public SoundData(String soundName, double x, double y, double z, float volume, float pitch) {
        this.soundName = soundName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.volume = volume;
        this.pitch = pitch;
    }
    /** 获取声音名称 */
    public String getSoundName() {
        return soundName;
    }
    /** 设置声音名称 */
    public void setSoundName(String soundName) {
        this.soundName = soundName;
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
    /** 获取音量 */
    public float getVolume() {
        return volume;
    }
    /** 设置音量 */
    public void setVolume(float volume) {
        this.volume = volume;
    }
    /** 获取音调 */
    public float getPitch() {
        return pitch;
    }
    /** 设置音调 */
    public void setPitch(float pitch) {
        this.pitch = pitch;
    }
}