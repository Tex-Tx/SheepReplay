package com.tex.sheepreplay.storage;
import com.tex.sheepreplay.PluginConfig;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.ReplayMetadata;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.serialization.SerializationUtil;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;

public class FileStorageManager implements StorageManager {
    private static final String FILE_EXTENSION = ".sheep";
    private static final String OLD_FILE_EXTENSION = ".hyt";
    private static final String INDEX_FILE_NAME = "index.dat";
    private SheepReplay plugin;
    private File storageDir;
    private File indexFile;
    private final ConcurrentHashMap<String, ReplayMetadata> metadataCache;
    private final ReentrantReadWriteLock cacheLock;
    private final java.util.concurrent.atomic.AtomicLong cacheVersion = new java.util.concurrent.atomic.AtomicLong();
    public static boolean isReplayFileName(String name) {
        return name != null && (name.endsWith(FILE_EXTENSION) || name.endsWith(OLD_FILE_EXTENSION));
    }
    public static String stripExtension(String name) {
        if (name == null) return "";
        if (name.endsWith(FILE_EXTENSION)) {
            return name.substring(0, name.length() - FILE_EXTENSION.length());
        }
        if (name.endsWith(OLD_FILE_EXTENSION)) {
            return name.substring(0, name.length() - OLD_FILE_EXTENSION.length());
        }
        return name;
    }
    public File getStorageDir() {
        return storageDir;
    }
    public FileStorageManager() {
        this.metadataCache = new ConcurrentHashMap<>();
        this.cacheLock = new ReentrantReadWriteLock();
    }
    private void markCacheChanged() {
        cacheVersion.incrementAndGet();
    }
    @Override
    public long getCacheVersion() {
        return cacheVersion.get();
    }
    @Override
    public void init(SheepReplay plugin) {
        this.plugin = plugin;
        String path = plugin.getPluginConfig().getStoragePath();
        File pathFile = new File(path);
        if (pathFile.isAbsolute()) {
            this.storageDir = pathFile;
        } else {
            this.storageDir = new File(plugin.getDataFolder(), path);
        }
        this.indexFile = new File(storageDir, INDEX_FILE_NAME);
        if (!storageDir.exists()) {
            storageDir.mkdirs();
        }
        loadIndex();
        if (plugin.getPluginConfig().getMode() == PluginConfig.PluginMode.RECORD) {
            return;
        }
        scheduleNewReplayScan();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, this::renameOldFormatReplays);
        if (plugin.getPluginConfig().isAutoCleanupEnabled()) {
            scheduleAutoCleanup();
        }
    }
    private void scheduleNewReplayScan() {
        plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            scanForNewReplays();
        }, 100L, 100L);
    }
    private void scanForNewReplays() {
        if (storageDir == null || !storageDir.exists()) {
            return;
        }
        File[] files = storageDir.listFiles((dir, name) -> isReplayFileName(name));
        if (files == null) {
            return;
        }
        int newCount = 0;
        for (File file : files) {
            String safeName = stripExtension(file.getName());
            ReplayMetadata cacheMatch = null;
            cacheLock.readLock().lock();
            try {
                for (ReplayMetadata m : metadataCache.values()) {
                    if (safeName.equals(getSafeName(m.getName()))) {
                        cacheMatch = m;
                        break;
                    }
                }
            } finally {
                cacheLock.readLock().unlock();
            }
            boolean cacheMiss = (cacheMatch == null);
            boolean needsRefresh = cacheMatch != null && (
                    cacheMatch.getDisplayName() == null ||
                    cacheMatch.getParticipantIds() == null ||
                    cacheMatch.getParticipantIds().isEmpty()
            );
            if (!cacheMiss && !needsRefresh) {
                continue;
            }
            try {
                ReplayMetadata metadata = SerializationUtil.deserializeMetadata(file.getAbsolutePath());
                if (metadata == null) {
                    continue;
                }
                cacheLock.writeLock().lock();
                try {
                    if (cacheMiss) {
                        metadataCache.put(metadata.getName(), metadata);
                        newCount++;
                    } else {
                        if (cacheMatch.getDisplayName() == null && metadata.getDisplayName() != null) {
                            cacheMatch.setDisplayName(metadata.getDisplayName());
                            markCacheChanged();
                        }
                        if ((cacheMatch.getParticipantIds() == null || cacheMatch.getParticipantIds().isEmpty())
                                && metadata.getParticipantIds() != null && !metadata.getParticipantIds().isEmpty()) {
                            cacheMatch.setParticipantIds(metadata.getParticipantIds());
                            markCacheChanged();
                        }
                    }
                } finally {
                    cacheLock.writeLock().unlock();
                }
            } catch (IOException e) {
                plugin.getLogger().warning("扫描时读取回放文件失败: " + file.getName());
            }
        }
        if (newCount > 0) {
            markCacheChanged();
            saveIndex();
        }
    }
    private String getSafeName(String name) {
        return name.replaceAll("[^a-zA-Z0-9_-]", "_");
    }
    private void loadIndex() {
        cacheLock.writeLock().lock();
        try {
            metadataCache.clear();
            if (indexFile.exists()) {
                try (ObjectInputStream ois = new ObjectInputStream(
                        new BufferedInputStream(new FileInputStream(indexFile)))) {
                    @SuppressWarnings("unchecked")
                    Map<String, ReplayMetadata> loaded = (Map<String, ReplayMetadata>) ois.readObject();
                    metadataCache.putAll(loaded);
                    boolean needsRebuild = false;
                    for (ReplayMetadata meta : metadataCache.values()) {
                        if (meta.getVersion() < ReplayMetadata.getCurrentVersion()) {
                            needsRebuild = true;
                            break;
                        }
                        if (meta.getParticipantIds() == null) {
                            meta.setParticipantIds(new java.util.HashSet<>());
                        }
                    }
                    if (needsRebuild) {
                        plugin.getLogger().info("索引版本过旧，正在重建...");
                        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, this::rebuildIndex);
                    } else {
                        plugin.getLogger().info("已加载索引，共 " + metadataCache.size() + " 条记录");
                    }
                } catch (IOException | ClassNotFoundException e) {
                    plugin.getLogger().warning("加载索引文件失败，正在重建...");
                    rebuildIndex();
                }
            } else {
                plugin.getServer().getScheduler().runTaskAsynchronously(plugin, this::rebuildIndex);
            }
        } finally {
            cacheLock.writeLock().unlock();
        }
    }
    private void saveIndex() {
        cacheLock.readLock().lock();
        try {
            try (ObjectOutputStream oos = new ObjectOutputStream(
                    new BufferedOutputStream(new FileOutputStream(indexFile)))) {
                oos.writeObject(new HashMap<>(metadataCache));
            } catch (IOException e) {
                plugin.getLogger().severe("保存索引文件失败");
                e.printStackTrace();
            }
        } finally {
            cacheLock.readLock().unlock();
        }
    }
    @Override
    public void saveReplay(ReplaySession session) {
        saveReplay(session, null, 0);
    }
    @Override
    public void saveReplay(ReplaySession session, File blockDir, int blockCount) {
        if (blockDir == null || blockCount <= 0) {
            saveReplayInternal(session);
            return;
        }
        File file = getReplayFile(session.getName());
        synchronized (this) {
            boolean assembled = false;
            try {
                SerializationUtil.serializeAssembled(session, blockDir, blockCount, file.getAbsolutePath());
                assembled = true;
            } catch (IOException e) {
                plugin.getLogger().warning("分块快速保存失败，回退全量序列化: " + session.getName() + ": " + e.getMessage());
            }
            if (assembled) {
                registerMetadataCache(session);
            } else {
                // 回退：删除可能残留的半成品临时文件后走全量路径
                File tmp = new File(file.getAbsolutePath() + ".tmp");
                if (tmp.exists()) {
                    tmp.delete();
                }
                saveReplayInternal(session);
            }
        }
    }
    /** 全量序列化保存（无分块时的原保存路径） */
    private void saveReplayInternal(ReplaySession session) {
        File file = getReplayFile(session.getName());
        synchronized (this) {
            try {
                SerializationUtil.serialize(session, file.getAbsolutePath());
                registerMetadataCache(session);
            } catch (IOException e) {
                plugin.getLogger().severe("保存回放失败: " + session.getName());
                e.printStackTrace();
                if (file.exists()) {
                    file.delete();
                }
            } catch (OutOfMemoryError e) {
                plugin.getLogger().warning("部分保存成功 (内存不足): " + session.getName());
                plugin.getLogger().warning("已保存的内容仍然可用，但可能不完整");
                plugin.getLogger().warning("建议增加服务器内存或缩短录制时长");
                if (session.getMetadata() != null) {
                    registerMetadataCache(session);
                }
            }
        }
    }
    /** 保存成功后登记回放元数据缓存并持久化索引 */
    private void registerMetadataCache(ReplaySession session) {
        if (session.getMetadata() == null) {
            return;
        }
        cacheLock.writeLock().lock();
        try {
            metadataCache.put(session.getName(), session.getMetadata());
            markCacheChanged();
        } finally {
            cacheLock.writeLock().unlock();
        }
        saveIndex();
    }
    @Override
    public ReplaySession loadReplay(String name) {
        File file = getReplayFile(name);
        if (!file.exists()) {
            file = findFileByMetadataName(name);
            if (file == null) {
                return null;
            }
        }
        try {
            ReplaySession session = SerializationUtil.deserialize(file.getAbsolutePath());
            if (session == null || session.getTickDataList() == null || session.getTickDataList().isEmpty() || session.getTotalTicks() <= 0) {
                plugin.getLogger().warning("回放文件数据损坏或为空: " + name);
                return null;
            }
            return session;
        } catch (Throwable t) {
            String message = t.getMessage();
            if (message != null && (message.contains("Outdated file version") || message.contains("Invalid string length"))) {
                plugin.getLogger().warning("加载回放 '" + name + "' 失败: " + message);
                plugin.getLogger().warning("请删除旧的 .hyt 文件并使用最新版本插件重新录制。");
            } else {
                plugin.getLogger().severe("加载回放失败 (文件可能已损坏): " + name + ", 原因: " + t.getMessage());
            }
            return null;
        }
    }
    @Override
    public List<ReplayMetadata> listReplays() {
        cacheLock.readLock().lock();
        try {
            List<ReplayMetadata> result = new ArrayList<>(metadataCache.values());
            result.sort((a, b) -> Long.compare(b.getStartTime(), a.getStartTime()));
            return result;
        } finally {
            cacheLock.readLock().unlock();
        }
    }
    @Override
    public List<ReplayMetadata> listReplays(int page, int pageSize) {
        List<ReplayMetadata> all = listReplays();
        if (all.isEmpty()) {
            return new java.util.ArrayList<>();
        }
        page = Math.max(1, page);
        int fromIndex = Math.max(0, (page - 1) * pageSize);
        int toIndex = Math.min(all.size(), fromIndex + pageSize);
        if (fromIndex >= toIndex) {
            return new java.util.ArrayList<>();
        }
        return all.subList(fromIndex, toIndex);
    }
    @Override
    public int getReplayCount() {
        cacheLock.readLock().lock();
        try {
            return metadataCache.size();
        } finally {
            cacheLock.readLock().unlock();
        }
    }
    @Override
    public boolean deleteReplay(String name) {
        File file = getReplayFile(name);
        synchronized (this) {
            boolean deleted = file.exists() && file.delete();
            if (deleted) {
                cacheLock.writeLock().lock();
                try {
                    metadataCache.remove(name);
                    markCacheChanged();
                } finally {
                    cacheLock.writeLock().unlock();
                }
                saveIndex();
                plugin.getLogger().info("已删除回放: " + name);
            }
            return deleted;
        }
    }
    @Override
    public boolean replayExists(String name) {
        return getReplayFile(name).exists();
    }
    @Override
    public File getReplayFile(String name) {
        String safeName = name.replaceAll("[\\\\/:*?\"<>|\\s]", "_");
        File sheepFile = new File(storageDir, safeName + FILE_EXTENSION);
        if (sheepFile.exists()) {
            return sheepFile;
        }
        File oldHytFile = new File(storageDir, safeName + OLD_FILE_EXTENSION);
        if (oldHytFile.exists()) {
            return oldHytFile;
        }
        return sheepFile;
    }
    private File findFileByMetadataName(String name) {
        File[] files = storageDir.listFiles((dir, n) -> isReplayFileName(n));
        if (files == null) {
            return null;
        }
        for (File f : files) {
            try {
                ReplayMetadata md = SerializationUtil.deserializeMetadata(f.getAbsolutePath());
                if (md != null && name.equals(md.getName())) {
                    return f;
                }
            } catch (IOException ignored) {
            }
        }
        return null;
    }
    @Override
    public void cleanupExpiredReplays(int retentionDays) {
        if (retentionDays <= 0) {
            return;
        }
        long cutoffTime = System.currentTimeMillis() - (retentionDays * 24L * 60 * 60 * 1000);
        int deletedCount = 0;
        cacheLock.writeLock().lock();
        try {
            List<String> expiredNames = metadataCache.entrySet().stream()
                    .filter(entry -> entry.getValue().getEndTime() > 0 && entry.getValue().getEndTime() < cutoffTime)
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toList());
            for (String name : expiredNames) {
                File file = getReplayFile(name);
                if (file.delete()) {
                    metadataCache.remove(name);
                    deletedCount++;
                }
            }
            if (deletedCount > 0) {
                saveIndex();
                markCacheChanged();
                plugin.getLogger().info("已清理 " + deletedCount + " 个过期回放");
            }
        } finally {
            cacheLock.writeLock().unlock();
        }
    }
    @Override
    public void rebuildIndex() {
        cacheLock.writeLock().lock();
        try {
            metadataCache.clear();
            File[] files = storageDir.listFiles((dir, name) ->
                    isReplayFileName(name));
            if (files == null) {
                saveIndex();
                return;
            }
            int count = 0;
            for (File file : files) {
                try {
                    ReplayMetadata metadata = SerializationUtil.deserializeMetadata(file.getAbsolutePath());
                    if (metadata != null && metadata.getName() != null) {
                        if (metadata.getParticipantIds() == null) {
                            metadata.setParticipantIds(new java.util.HashSet<>());
                        }
                        metadataCache.put(metadata.getName(), metadata);
                        count++;
                    }
                } catch (Throwable e) {
                    plugin.getLogger().warning("读取回放文件失败: " + file.getName());
                }
            }
            saveIndex();
            markCacheChanged();
            plugin.getLogger().info("已重建索引，共 " + count + " 条记录");
        } finally {
            cacheLock.writeLock().unlock();
        }
    }
    private void scheduleAutoCleanup() {
        int retentionDays = plugin.getPluginConfig().getReplayRetentionDays();
        plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            cleanupExpiredReplays(retentionDays);
        }, 0, 24 * 60 * 60 * 20);
    }
    public static String generateUnifiedReplayName(String mode, String worldName, long timestamp, String serverName) {
        String date = new java.text.SimpleDateFormat("yyyy.M.d").format(new java.util.Date(timestamp));
        String time = new java.text.SimpleDateFormat("HH.mm.ss").format(new java.util.Date(timestamp));
        StringBuilder sb = new StringBuilder();
        sb.append(mode).append("_").append(date).append("_").append(time);
        if (serverName != null && !serverName.trim().isEmpty()) {
            sb.append("_").append(sanitizeNamePart(serverName.trim()));
        }
        sb.append("_").append(sanitizeNamePart(worldName));
        return sb.toString();
    }
    private static String sanitizeNamePart(String part) {
        return part.replaceAll("[^\\w\\u4e00-\\u9fa5\\-]", "_");
    }
    private void renameOldFormatReplays() {
        if (storageDir == null || !storageDir.exists()) {
            return;
        }
        File[] files = storageDir.listFiles((dir, name) -> isReplayFileName(name));
        if (files == null) {
            return;
        }
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("^(replay|billing|report)_(\\d+)_(.+)$");
        int renamed = 0;
        for (File file : files) {
            String safeName = stripExtension(file.getName());
            java.util.regex.Matcher matcher = pattern.matcher(safeName);
            if (!matcher.matches()) {
                continue; 
            }
            String mode = matcher.group(1);
            long timestamp;
            try {
                timestamp = Long.parseLong(matcher.group(2));
            } catch (NumberFormatException e) {
                continue;
            }
            try {
                ReplayMetadata meta = SerializationUtil.deserializeMetadata(file.getAbsolutePath());
                if (meta == null) {
                    continue;
                }
                String worldName = meta.getWorldName();
                if (worldName == null || worldName.isEmpty()) {
                    worldName = matcher.group(3);
                }
                String serverName = plugin.getPluginConfig().getServerName();
                if (serverName != null && !serverName.isEmpty() && worldName.startsWith(serverName + "_")) {
                    worldName = worldName.substring(serverName.length() + 1);
                }
                String oldName = meta.getName();
                String newName = generateUnifiedReplayName(mode, worldName, timestamp, serverName);
                if (newName.equals(oldName)) {
                    continue;
                }
                File newFile = new File(storageDir, newName + FILE_EXTENSION);
                if (newFile.exists()) {
                    plugin.getLogger().warning("回放重命名目标已存在，跳过: " + newName);
                    continue;
                }
                ReplaySession session = SerializationUtil.deserialize(file.getAbsolutePath());
                if (session == null || session.getMetadata() == null) {
                    continue;
                }
                session.getMetadata().setName(newName);
                SerializationUtil.serialize(session, newFile.getAbsolutePath());
                if (!file.delete()) {
                    plugin.getLogger().warning("删除旧回放文件失败: " + file.getName());
                }
                cacheLock.writeLock().lock();
                try {
                    metadataCache.remove(oldName);
                    metadataCache.put(newName, session.getMetadata());
                } finally {
                    cacheLock.writeLock().unlock();
                }
                renamed++;
                plugin.getLogger().info("回放文件已重命名: " + oldName + " -> " + newName);
            } catch (Exception e) {
                plugin.getLogger().warning("回放文件重命名失败 " + safeName + ": " + e.getMessage());
            }
        }
        if (renamed > 0) {
            markCacheChanged();
            saveIndex();
        }
    }
    @Override
    public void scanReplays() {
        rebuildIndex();
        plugin.getLogger().info("回放总数: " + metadataCache.size());
    }
}