package com.tex.sheepreplay.world;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.WorldSnapshot;
/** 采集世界的方块快照数据 */
public class WorldSnapshotter {
    private final SheepReplay plugin;
    /** 构造方法并保存插件实例 */
    public WorldSnapshotter(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 采集整个世界的方块快照 */
    public WorldSnapshot takeSnapshot(World world) {
        return takeSnapshot(world, null);
    }
    /** 按边界范围采集方块快照 */
    public WorldSnapshot takeSnapshot(World world, Boundary boundary) {
        WorldSnapshot snapshot = new WorldSnapshot();
        int minChunkX, maxChunkX, minChunkZ, maxChunkZ;
        if (boundary != null) {
            minChunkX = boundary.getMinX() >> 4;
            maxChunkX = boundary.getMaxX() >> 4;
            minChunkZ = boundary.getMinZ() >> 4;
            maxChunkZ = boundary.getMaxZ() >> 4;
        } else {
            minChunkX = Integer.MAX_VALUE;
            maxChunkX = Integer.MIN_VALUE;
            minChunkZ = Integer.MAX_VALUE;
            maxChunkZ = Integer.MIN_VALUE;
            for (Chunk chunk : world.getLoadedChunks()) {
                minChunkX = Math.min(minChunkX, chunk.getX());
                maxChunkX = Math.max(maxChunkX, chunk.getX());
                minChunkZ = Math.min(minChunkZ, chunk.getZ());
                maxChunkZ = Math.max(maxChunkZ, chunk.getZ());
            }
            if (minChunkX > maxChunkX) {
                return snapshot;
            }
        }
        int worldHeight = world.getMaxHeight();
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                Chunk chunk = world.getChunkAt(cx, cz);
                if (!chunk.isLoaded()) {
                    chunk.load();
                }
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = 0; y < worldHeight; y++) {
                            Block block = chunk.getBlock(x, y, z);
                            if (block.getType() != Material.AIR) {
                                int globalX = cx * 16 + x;
                                int globalZ = cz * 16 + z;
                                snapshot.addBlock(
                                    globalX,
                                    y,
                                    globalZ,
                                    block.getTypeId(),
                                    block.getData()
                                );
                            }
                        }
                    }
                }
            }
        }
        snapshot.setHeight(worldHeight);
        if (boundary != null) {
            snapshot.setMinX(boundary.getMinX());
            snapshot.setMaxX(boundary.getMaxX());
            snapshot.setMinZ(boundary.getMinZ());
            snapshot.setMaxZ(boundary.getMaxZ());
        }
        return snapshot;
    }
    /** 表示方块采集的边界范围 */
    public static class Boundary {
        private final int minX;
        private final int minZ;
        private final int maxX;
        private final int maxZ;
        /** 构造方法并保存边界坐标 */
        public Boundary(int minX, int minZ, int maxX, int maxZ) {
            this.minX = minX;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxZ = maxZ;
        }
        /** 获取最小 X 坐标 */
        public int getMinX() {
            return minX;
        }
        /** 获取最小 Z 坐标 */
        public int getMinZ() {
            return minZ;
        }
        /** 获取最大 X 坐标 */
        public int getMaxX() {
            return maxX;
        }
        /** 获取最大 Z 坐标 */
        public int getMaxZ() {
            return maxZ;
        }
        /** 获取边界的宽度尺寸 */
        public int getWidth() {
            return maxX - minX + 1;
        }
        public int getLength() {
            return maxZ - minZ + 1;
        }
    }
}