package com.tex.sheepreplay.world;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.scheduler.BukkitRunnable;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.BlockData;
import com.tex.sheepreplay.model.WorldSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
/** 将世界快照还原到目标世界 */
public class WorldRestorer {
    private final SheepReplay plugin;
    /** 构造方法并保存插件实例 */
    public WorldRestorer(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 还原世界快照到目标世界 */
    public void restoreWorld(WorldSnapshot snapshot, World targetWorld) {
        restoreWorld(snapshot, targetWorld, null);
    }
    /** 带回调地异步还原世界快照 */
    public void restoreWorld(WorldSnapshot snapshot, World targetWorld, RestoreCallback callback) {
        CompletableFuture.runAsync(() -> {
            try {
                loadChunksAsync(snapshot, targetWorld).thenRun(() -> {
                    new BukkitRunnable() {
                        /** 在主线程应用方块数据 */
                        @Override
                        public void run() {
                            try {
                                applyBlocks(snapshot, targetWorld, callback);
                            } catch (Exception e) {
                                if (callback != null) {
                                    callback.onComplete(false, e);
                                }
                            }
                        }
                    }.runTask(plugin);
                }).exceptionally(e -> {
                    if (callback != null) {
                        callback.onComplete(false, e instanceof Exception ? (Exception) e : new RuntimeException(e));
                    }
                    return null;
                });
            } catch (Exception e) {
                if (callback != null) {
                    callback.onComplete(false, e);
                }
            }
        });
    }
    /** 异步加载快照区域的区块 */
    private CompletableFuture<Void> loadChunksAsync(WorldSnapshot snapshot, World targetWorld) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        int minChunkX = snapshot.getMinX() >> 4;
        int maxChunkX = snapshot.getMaxX() >> 4;
        int minChunkZ = snapshot.getMinZ() >> 4;
        int maxChunkZ = snapshot.getMaxZ() >> 4;
        List<CompletableFuture<Void>> chunkFutures = new ArrayList<>();
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                final int chunkX = cx;
                final int chunkZ = cz;
                CompletableFuture<Void> chunkFuture = new CompletableFuture<>();
                chunkFutures.add(chunkFuture);
                new BukkitRunnable() {
                    /** 在主线程加载指定区块 */
                    @Override
                    public void run() {
                        try {
                            Chunk chunk = targetWorld.getChunkAt(chunkX, chunkZ);
                            if (!chunk.isLoaded()) {
                                chunk.load();
                            }
                            chunkFuture.complete(null);
                        } catch (Exception e) {
                            chunkFuture.completeExceptionally(e);
                        }
                    }
                }.runTask(plugin);
            }
        }
        CompletableFuture.allOf(chunkFutures.toArray(new CompletableFuture[0]))
                .thenRun(() -> future.complete(null))
                .exceptionally(e -> {
                    future.completeExceptionally(e);
                    return null;
                });
        return future;
    }
    private static final int BLOCKS_PER_TICK = 500;
    private RestoreCallback currentCallback;
    /** 收集并分批放置方块数据 */
    private void applyBlocks(WorldSnapshot snapshot, World targetWorld, RestoreCallback callback) {
        this.currentCallback = callback;
        Map<Long, List<BlockData>> chunkData = snapshot.getChunkData();
        List<BlockPlacement> allPlacements = new ArrayList<>();
        for (Map.Entry<Long, List<BlockData>> entry : chunkData.entrySet()) {
            int chunkX = (int) (entry.getKey() >> 32);
            int chunkZ = (int) (entry.getKey() & 0xFFFFFFFFL);
            Chunk chunk = targetWorld.getChunkAt(chunkX, chunkZ);
            if (!chunk.isLoaded()) {
                chunk.load();
            }
            for (BlockData blockData : entry.getValue()) {
                Block block = chunk.getBlock(
                    blockData.getX() & 0xF,
                    blockData.getY(),
                    blockData.getZ() & 0xF
                );
                Material material = Material.getMaterial(blockData.getBlockId());
                if (material != null) {
                    allPlacements.add(new BlockPlacement(block, material, blockData.getMetadata()));
                }
            }
        }
        applyBlocksAsync(allPlacements, targetWorld);
    }
    /** 每 tick 分批设置方块类型 */
    private void applyBlocksAsync(List<BlockPlacement> placements, World targetWorld) {
        if (placements.isEmpty()) {
            if (currentCallback != null) {
                currentCallback.onComplete(true, null);
            }
            return;
        }
        new BukkitRunnable() {
            int currentIndex = 0;
            /** 分批写入方块并完成任务 */
            @Override
            public void run() {
                int endIndex = Math.min(currentIndex + BLOCKS_PER_TICK, placements.size());
                for (; currentIndex < endIndex; currentIndex++) {
                    BlockPlacement placement = placements.get(currentIndex);
                    placement.block.setType(placement.material);
                    placement.block.setData((byte) placement.metadata);
                }
                if (currentIndex >= placements.size()) {
                    this.cancel();
                    if (currentCallback != null) {
                        currentCallback.onComplete(true, null);
                    }
                }
            }
        }.runTaskTimer(plugin, 0, 1);
    }
    /** 表示待放置的方块条目 */
    private static class BlockPlacement {
        final Block block;
        final Material material;
        final int metadata;
        /** 构造方法并保存方块数据 */
        BlockPlacement(Block block, Material material, int metadata) {
            this.block = block;
            this.material = material;
            this.metadata = metadata;
        }
    }
    /** 将指定区域清空为空气 */
    public void clearArea(World world, int minX, int minZ, int maxX, int maxZ) {
        int minChunkX = minX >> 4;
        int maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4;
        int maxChunkZ = maxZ >> 4;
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
                                block.setType(Material.AIR);
                            }
                        }
                    }
                }
            }
        }
    }
    /** 世界还原完成的回调接口 */
    public interface RestoreCallback {
        /** 还原完成时回调通知结果 */
        void onComplete(boolean success, Exception error);
    }
}