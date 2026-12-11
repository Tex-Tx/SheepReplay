package com.tex.sheepreplay.model;
import org.bukkit.potion.PotionEffectType;
import java.io.Serializable;
/** 药水效果数据 */
public class PotionEffectData implements Serializable {
    private static final long serialVersionUID = 1L;
    private int effectId;
    private int amplifier;
    private int duration;
    private boolean ambient;
    private boolean particles;
    /** 空构造方法 */
    public PotionEffectData() {
    }
    /** 构造药水效果数据 */
    public PotionEffectData(int effectId, int amplifier, int duration, boolean ambient, boolean particles) {
        this.effectId = effectId;
        this.amplifier = amplifier;
        this.duration = duration;
        this.ambient = ambient;
        this.particles = particles;
    }
    /** 从Bukkit效果转换 */
    public static PotionEffectData fromBukkitEffect(org.bukkit.potion.PotionEffect effect) {
        return new PotionEffectData(
                effect.getType().getId(),
                effect.getAmplifier(),
                effect.getDuration(),
                effect.isAmbient(),
                effect.hasParticles()
        );
    }
    /** 转为Bukkit效果 */
    public org.bukkit.potion.PotionEffect toBukkitEffect() {
        PotionEffectType type = PotionEffectType.getById(effectId);
        if (type == null) {
            return null;
        }
        return new org.bukkit.potion.PotionEffect(type, duration, amplifier, ambient, particles);
    }
    /** 获取效果ID */
    public int getEffectId() {
        return effectId;
    }
    /** 设置效果ID */
    public void setEffectId(int effectId) {
        this.effectId = effectId;
    }
    /** 获取效果等级 */
    public int getAmplifier() {
        return amplifier;
    }
    /** 设置效果等级 */
    public void setAmplifier(int amplifier) {
        this.amplifier = amplifier;
    }
    /** 获取持续时长 */
    public int getDuration() {
        return duration;
    }
    /** 设置持续时长 */
    public void setDuration(int duration) {
        this.duration = duration;
    }
    /** 是否为环境效果 */
    public boolean isAmbient() {
        return ambient;
    }
    /** 设置环境效果标记 */
    public void setAmbient(boolean ambient) {
        this.ambient = ambient;
    }
    /** 是否显示粒子 */
    public boolean hasParticles() {
        return particles;
    }
    /** 设置粒子显示标记 */
    public void setParticles(boolean particles) {
        this.particles = particles;
    }
    /** 比较效果是否相同 */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PotionEffectData that = (PotionEffectData) o;
        return effectId == that.effectId &&
                amplifier == that.amplifier &&
                duration == that.duration &&
                ambient == that.ambient &&
                particles == that.particles;
    }
    /** 计算哈希值 */
    @Override
    public int hashCode() {
        return java.util.Objects.hash(effectId, amplifier, duration, ambient, particles);
    }
}