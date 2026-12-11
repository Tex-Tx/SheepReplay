package com.tex.sheepreplay.model;
/** 方块数据 */
public class BlockData {
    private int x;
    private int y;
    private int z;
    private int blockId;
    private int metadata;
    /** 空构造方法 */
    public BlockData() {
    }
    /** 构造方块数据 */
    public BlockData(int x, int y, int z, int blockId, int metadata) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.blockId = blockId;
        this.metadata = metadata;
    }
    /** 获取X坐标 */
    public int getX() {
        return x;
    }
    /** 设置X坐标 */
    public void setX(int x) {
        this.x = x;
    }
    /** 获取Y坐标 */
    public int getY() {
        return y;
    }
    /** 设置Y坐标 */
    public void setY(int y) {
        this.y = y;
    }
    /** 获取Z坐标 */
    public int getZ() {
        return z;
    }
    /** 设置Z坐标 */
    public void setZ(int z) {
        this.z = z;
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
    public int getMetadata() {
        return metadata;
    }
    /** 设置方块元数据 */
    public void setMetadata(int metadata) {
        this.metadata = metadata;
    }
    /** 比较方块是否相同 */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        BlockData blockData = (BlockData) o;
        return x == blockData.x && y == blockData.y && z == blockData.z && blockId == blockData.blockId && metadata == blockData.metadata;
    }
    /** 计算哈希值 */
    @Override
    public int hashCode() {
        int result = x;
        result = 31 * result + y;
        result = 31 * result + z;
        result = 31 * result + blockId;
        result = 31 * result + metadata;
        return result;
    }
}