package com.tex.sheepreplay.model;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
/** 世界快照数据 */
public class WorldSnapshot {
    private String worldPath;
    private String worldName;
    private int minX;
    private int minZ;
    private int maxX;
    private int maxZ;
    private int height;
    private Map<Long, List<BlockData>> chunkData;
    /** 构造世界快照 */
    public WorldSnapshot() {
        this.chunkData = new HashMap<>();
        this.minX = Integer.MAX_VALUE;
        this.minZ = Integer.MAX_VALUE;
        this.maxX = Integer.MIN_VALUE;
        this.maxZ = Integer.MIN_VALUE;
        this.height = 256;
    }
    /** 添加方块数据 */
    public void addBlock(int x, int y, int z, int blockId, int metadata) {
        long chunkKey = getChunkKey(x >> 4, z >> 4);
        chunkData.computeIfAbsent(chunkKey, k -> new ArrayList<>()).add(new BlockData(x, y, z, blockId, metadata));
        minX = Math.min(minX, x);
        maxX = Math.max(maxX, x);
        minZ = Math.min(minZ, z);
        maxZ = Math.max(maxZ, z);
    }
    /** 获取区块内方块列表 */
    public List<BlockData> getBlocksInChunk(int chunkX, int chunkZ) {
        return chunkData.getOrDefault(getChunkKey(chunkX, chunkZ), new ArrayList<>());
    }
    /** 获取所有方块列表 */
    public List<BlockData> getAllBlocks() {
        List<BlockData> allBlocks = new ArrayList<>();
        for (List<BlockData> blocks : chunkData.values()) {
            allBlocks.addAll(blocks);
        }
        return allBlocks;
    }
    /** 计算区块键值 */
    private long getChunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }
    /** 获取最小X坐标 */
    public int getMinX() {
        return minX;
    }
    /** 设置最小X坐标 */
    public void setMinX(int minX) {
        this.minX = minX;
    }
    /** 获取最小Z坐标 */
    public int getMinZ() {
        return minZ;
    }
    /** 设置最小Z坐标 */
    public void setMinZ(int minZ) {
        this.minZ = minZ;
    }
    /** 获取最大X坐标 */
    public int getMaxX() {
        return maxX;
    }
    /** 设置最大X坐标 */
    public void setMaxX(int maxX) {
        this.maxX = maxX;
    }
    /** 获取最大Z坐标 */
    public int getMaxZ() {
        return maxZ;
    }
    /** 设置最大Z坐标 */
    public void setMaxZ(int maxZ) {
        this.maxZ = maxZ;
    }
    /** 获取世界高度 */
    public int getHeight() {
        return height;
    }
    /** 设置世界高度 */
    public void setHeight(int height) {
        this.height = height;
    }
    /** 获取世界路径 */
    public String getWorldPath() {
        return worldPath;
    }
    /** 设置世界路径 */
    public void setWorldPath(String worldPath) {
        this.worldPath = worldPath;
    }
    /** 获取世界名称 */
    public String getWorldName() {
        return worldName;
    }
    /** 设置世界名称 */
    public void setWorldName(String worldName) {
        this.worldName = worldName;
    }
    /** 获取区块数据映射 */
    public Map<Long, List<BlockData>> getChunkData() {
        return chunkData;
    }
    /** 设置区块数据映射 */
    public void setChunkData(Map<Long, List<BlockData>> chunkData) {
        this.chunkData = chunkData;
    }
    /** 获取区块数量 */
    public int getChunkCount() {
        return chunkData.size();
    }
    /** 获取方块总数 */
    public int getBlockCount() {
        int count = 0;
        for (List<BlockData> blocks : chunkData.values()) {
            count += blocks.size();
        }
        return count;
    }
}