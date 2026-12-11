package com.tex.sheepreplay.world;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.WorldSnapshot;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.function.Consumer;

/** 管理回放世界的创建与清理 */
public class WorldManager {
    private final SheepReplay plugin;
    private final WorldSnapshotter snapshotter;
    private final WorldRestorer restorer;
    /** 构造方法并初始化快照与还原器 */
    public WorldManager(SheepReplay plugin) {
        this.plugin = plugin;
        this.snapshotter = new WorldSnapshotter(plugin);
        this.restorer = new WorldRestorer(plugin);
    }
    /** 按名称创建回放世界 */
    public World createReplayWorld(String name) {
        return createReplayWorld(name, null);
    }
    /** 按名称与源路径创建回放世界 */
    public World createReplayWorld(String name, String sourceWorldPath) {
        return createReplayWorld(name, sourceWorldPath, null);
    }
    /** 按地图复制源并创建回放世界 */
    public World createReplayWorld(String name, String sourceWorldPath, String mapName) {
        if (plugin.getServer().getWorld(name) != null) {
            cleanupReplayWorld(plugin.getServer().getWorld(name));
        }
        String actualSourcePath = sourceWorldPath;
        if (mapName != null && sourceWorldPath != null) {
            try {
                actualSourcePath = createWorldCopy(sourceWorldPath, mapName);
            } catch (IOException e) {
                plugin.getLogger().severe("Failed to create world copy: " + e.getMessage());
            }
        }
        File worldContainer = plugin.getServer().getWorldContainer();
        File targetWorldFolder = new File(worldContainer, name);
        if (actualSourcePath != null && new File(actualSourcePath).exists()) {
            try {
                if (targetWorldFolder.exists()) {
                    deleteFolder(targetWorldFolder);
                }
                copyFolder(new File(actualSourcePath), targetWorldFolder);
            } catch (IOException e) {
                plugin.getLogger().severe("复制世界失败: " + e.getMessage());
                return null;
            }
        }
        File uidFile = new File(targetWorldFolder, "uid.dat");
        if (uidFile.exists()) {
            uidFile.delete();
        }
        WorldCreator creator = new WorldCreator(name);
        creator.generateStructures(false);
        if (actualSourcePath == null) {
            creator.type(WorldType.FLAT);
        }
        World world = creator.createWorld();
        if (world != null) {
            setupReplayWorldDay(world);
        }
        return world;
    }
    /** 设置回放世界为固定白天 */
    public void setupReplayWorldDay(World world) {
        if (world == null) {
            return;
        }
        world.setFullTime(6000);
        world.setStorm(false);
        world.setThundering(false);
        world.setGameRuleValue("doDaylightCycle", "false");
        world.setGameRuleValue("doWeatherCycle", "false");
    }
    /** 按配置名创建默认回放世界 */
    public World createReplayWorld() {
        String worldName = plugin.getPluginConfig().getReplayWorldName();
        return createReplayWorld(worldName);
    }
    /** 获取配置的回放世界实例 */
    public World getReplayWorld() {
        String worldName = plugin.getPluginConfig().getReplayWorldName();
        return plugin.getServer().getWorld(worldName);
    }
    /** 还原世界快照数据 */
    public void restoreWorld(WorldSnapshot snapshot, World world) {
        restorer.restoreWorld(snapshot, world);
    }
    /** 带回调地还原世界快照数据 */
    public void restoreWorld(WorldSnapshot snapshot, World world, WorldRestorer.RestoreCallback callback) {
        restorer.restoreWorld(snapshot, world, callback);
    }
    /** 卸载并删除回放世界 */
    public void cleanupReplayWorld(World world) {
        if (world == null) {
            return;
        }
        String worldName = world.getName();
        for (Player player : world.getPlayers()) {
            player.teleport(plugin.getServer().getWorlds().get(0).getSpawnLocation());
        }
        plugin.getServer().unloadWorld(world, false);
        File worldFolder = new File(plugin.getServer().getWorldContainer(), worldName);
        deleteFolder(worldFolder);
    }
    /** 计算已加载区块的世界边界 */
    public WorldSnapshotter.Boundary getWorldBoundary(World world) {
        if (world == null || world.getLoadedChunks().length == 0) {
            return null;
        }
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (org.bukkit.Chunk chunk : world.getLoadedChunks()) {
            int chunkX = chunk.getX() << 4;
            int chunkZ = chunk.getZ() << 4;
            minX = Math.min(minX, chunkX);
            minZ = Math.min(minZ, chunkZ);
            maxX = Math.max(maxX, chunkX + 15);
            maxZ = Math.max(maxZ, chunkZ + 15);
        }
        return new WorldSnapshotter.Boundary(minX, minZ, maxX, maxZ);
    }
    /** 采集当前世界的完整快照 */
    public WorldSnapshot takeWorldSnapshot(World world) {
        String gameName = getGameName(world);
        return takeWorldSnapshot(world, gameName);
    }
    /** 按游戏名采集并存储世界快照 */
    public WorldSnapshot takeWorldSnapshot(World world, String gameName) {
        WorldSnapshot snapshot = new WorldSnapshot();
        File worldFolder = world.getWorldFolder();
        String worldName = world.getName();
        String serverName = plugin.getPluginConfig().getServerName();
        String namePart = gameName != null && !gameName.isEmpty() ? gameName : worldName;
        String snapshotName = "world_" + (serverName != null && !serverName.isEmpty() ? serverName + "_" : "") + namePart;
        File storageDir = new File(plugin.getPluginConfig().getStoragePath());
        if (!storageDir.exists()) {
            storageDir.mkdirs();
        }
        cleanupOldTimestampedSnapshots(storageDir, snapshotName);
        File snapshotFolder = new File(storageDir, snapshotName);
        if (snapshotFolder.exists()) {
            deleteFolder(snapshotFolder);
        }
        try {
            copyFolder(worldFolder, snapshotFolder);
            snapshot.setWorldPath(snapshotFolder.getAbsolutePath());
            snapshot.setWorldName(snapshotName);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to copy world folder: " + e.getMessage());
            e.printStackTrace();
        }
        return snapshot;
    }
    /** 异步采集当前世界的完整快照(世界文件夹复制为重IO操作，移出主线程避免卡顿；游戏名仍在调用线程解析) */
    public void takeWorldSnapshotAsync(World world, Consumer<WorldSnapshot> callback) {
        String gameName = getGameName(world);
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            WorldSnapshot snapshot = takeWorldSnapshot(world, gameName);
            if (callback != null) {
                callback.accept(snapshot);
            }
        });
    }
    /** 从集成提供者获取游戏名 */
    private String getGameName(World world) {
        if (plugin.getIntegrationManager() != null && plugin.getIntegrationManager().getCurrentProvider() != null) {
            try {
                String gameName = plugin.getIntegrationManager().getCurrentProvider().getGameName();
                if (gameName != null && !gameName.isEmpty()) {
                    return gameName;
                }
            } catch (Exception ignored) {}
        }
        return null;
    }
    /** 清理旧的时间戳快照目录 */
    private void cleanupOldTimestampedSnapshots(File storageDir, String worldName) {
        File[] folders = storageDir.listFiles(File::isDirectory);
        if (folders == null) return;
        String prefix = "world_" + worldName + "_";
        for (File folder : folders) {
            if (folder.getName().startsWith(prefix)) {
                deleteFolder(folder);
            }
        }
    }
    /** 按边界采集当前世界的快照 */
    public WorldSnapshot takeWorldSnapshot(World world, WorldSnapshotter.Boundary boundary) {
        return takeWorldSnapshot(world);
    }
    /** 复制地图源为时间戳副本 */
    private String createWorldCopy(String sourcePath, String mapName) throws IOException {
        File storageDir = new File(plugin.getPluginConfig().getStoragePath());
        if (!storageDir.exists()) {
            storageDir.mkdirs();
        }
        File[] folders = storageDir.listFiles(File::isDirectory);
        if (folders != null) {
            String prefix = "map_" + mapName + "_";
            for (File folder : folders) {
                if (folder.getName().startsWith(prefix)) {
                    deleteFolder(folder);
                }
            }
        }
        String copyName = "map_" + mapName + "_" + System.currentTimeMillis();
        File targetFolder = new File(storageDir, copyName);
        copyFolder(new File(sourcePath), targetFolder);
        return targetFolder.getAbsolutePath();
    }
    private void copyFolder(File source, File dest) throws IOException {
        if (!dest.exists()) {
            dest.mkdirs();
        }
        File[] files = source.listFiles();
        if (files != null) {
            for (File file : files) {
                File destFile = new File(dest, file.getName());
                if (file.isDirectory()) {
                    copyFolder(file, destFile);
                } else {
                    Files.copy(file.toPath(), destFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
    public WorldSnapshotter getSnapshotter() {
        return snapshotter;
    }
    public WorldRestorer getRestorer() {
        return restorer;
    }
    private boolean deleteFolder(File folder) {
        if (!folder.exists()) {
            return true;
        }
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) {
                    deleteFolder(file);
                } else {
                    file.delete();
                }
            }
        }
        return folder.delete();
    }
    private long getFolderSize(File folder) {
        long size = 0;
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) {
                    size += getFolderSize(file);
                } else {
                    size += file.length();
                }
            }
        }
        return size;
    }
    public boolean deleteReplayWorld() {
        String worldName = plugin.getPluginConfig().getReplayWorldName();
        World world = plugin.getServer().getWorld(worldName);
        if (world == null) {
            return false;
        }
        cleanupReplayWorld(world);
        return true;
    }
    public void resetReplayWorld() {
        deleteReplayWorld();
        createReplayWorld();
    }
    private String detectMultiWorldPlugin() {
        String[] possiblePlugins = {"MultiWorld", "Multiverse-Core", "Multiverse", "Multiworld", "multiverse", "mw"};
        for (String pluginName : possiblePlugins) {
            if (plugin.getServer().getPluginManager().isPluginEnabled(pluginName)) {
                return pluginName;
            }
        }
        return null;
    }
}