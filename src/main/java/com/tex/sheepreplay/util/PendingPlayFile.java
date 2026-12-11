package com.tex.sheepreplay.util;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
/** 管理待播放回放的临时记录文件 */
public class PendingPlayFile {
    private static final long TIMEOUT_MS = 180_000;
    /** 私有构造方法防止实例化 */
    private PendingPlayFile() {
    }
    /** 获取待播放记录的目录 */
    private static File dir() {
        return new File(SharedPaths.PENDING_DIR);
    }
    /** 获取玩家对应的记录文件 */
    private static File file(String playerUuid) {
        return new File(dir(), playerUuid + ".txt");
    }
    /** 写入玩家的待播放回放记录 */
    public static boolean write(String playerUuid, String replayName) {
        try {
            File d = dir();
            if (!d.exists()) {
                d.mkdirs();
            }
            Files.write(file(playerUuid).toPath(), replayName.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            return false;
        }
    }
    /** 读取并删除玩家的播放记录 */
    public static String readAndRemove(String playerUuid) {
        File f = file(playerUuid);
        if (!f.exists()) {
            return null;
        }
        try {
            String name = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
            f.delete();
            return name.isEmpty() ? null : name;
        } catch (IOException e) {
            return null;
        }
    }
    /** 清理过期的待播放记录文件 */
    public static void cleanupExpired() {
        File d = dir();
        if (!d.exists()) {
            return;
        }
        File[] files = d.listFiles((dir, name) -> name.endsWith(".txt"));
        if (files == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (File f : files) {
            if (now - f.lastModified() > TIMEOUT_MS) {
                f.delete();
            }
        }
    }
}
