package com.tex.sheepreplay.model;
import java.io.Serializable;
/** 回放编辑片段 */
public class EditSegment implements Serializable {
    private static final long serialVersionUID = 1L;
    private int startTick;
    private int endTick;
    private double speed;
    private int label;
    /** 空构造方法 */
    public EditSegment() {
        this.speed = 1.0;
    }
    /** 构造编辑片段 */
    public EditSegment(int startTick, int endTick, double speed) {
        this.startTick = startTick;
        this.endTick = endTick;
        this.speed = speed;
    }
    /** 构造带标签编辑片段 */
    public EditSegment(int startTick, int endTick, double speed, int label) {
        this.startTick = startTick;
        this.endTick = endTick;
        this.speed = speed;
        this.label = label;
    }
    /** 获取起始tick */
    public int getStartTick() {
        return startTick;
    }
    /** 设置起始tick */
    public void setStartTick(int startTick) {
        this.startTick = startTick;
    }
    /** 获取结束tick */
    public int getEndTick() {
        return endTick;
    }
    /** 设置结束tick */
    public void setEndTick(int endTick) {
        this.endTick = endTick;
    }
    /** 获取回放速度 */
    public double getSpeed() {
        return speed;
    }
    /** 设置回放速度 */
    public void setSpeed(double speed) {
        this.speed = Math.max(0.5, Math.min(2, speed));
    }
    /** 获取标签 */
    public int getLabel() {
        return label;
    }
    /** 设置标签 */
    public void setLabel(int label) {
        this.label = label;
    }
    /** 复制编辑片段 */
    public EditSegment copy() {
        return new EditSegment(startTick, endTick, speed, label);
    }
    /** 获取持续tick数 */
    public int durationTicks() {
        return endTick - startTick + 1;
    }
    /** 判断是否包含tick */
    public boolean contains(int tick) {
        return tick >= startTick && tick <= endTick;
    }
    /** 转为字符串表示 */
    @Override
    public String toString() {
        return "EditSegment{" + startTick + "-" + endTick + ", " + speed + "x}";
    }
}