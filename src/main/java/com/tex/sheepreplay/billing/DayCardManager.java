package com.tex.sheepreplay.billing;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.database.DatabaseManager;
import java.util.UUID;
/** 天卡管理器 */
public class DayCardManager {
    private final SheepReplay plugin;
    private final DatabaseManager databaseManager;
    /** 构造方法，初始化天卡管理器 */
    public DayCardManager(SheepReplay plugin) {
        this.plugin = plugin;
        this.databaseManager = plugin.getDatabaseManager();
    }
    /** 判断是否有有效天卡 */
    public boolean hasValidDayCard(UUID uuid) {
        if (databaseManager == null || !databaseManager.isConnected()) {
            return false;
        }
        return databaseManager.hasValidDayCard(uuid);
    }
    /** 获取天卡过期时间 */
    public long getDayCardExpireTime(UUID uuid) {
        if (databaseManager == null || !databaseManager.isConnected()) {
            return 0;
        }
        return databaseManager.getDayCardExpireTime(uuid);
    }
    /** 给玩家添加天卡天数 */
    public boolean addDayCard(UUID uuid, int days) {
        if (databaseManager == null || !databaseManager.isConnected()) {
            return false;
        }
        if (days <= 0) {
            return false;
        }
        return databaseManager.addDayCard(uuid, days);
    }
    /** 取消玩家天卡 */
    public boolean cancelDayCard(UUID uuid) {
        if (databaseManager == null || !databaseManager.isConnected()) {
            return false;
        }
        return databaseManager.cancelDayCard(uuid);
    }
    /** 减少玩家天卡天数 */
    public boolean reduceDayCard(UUID uuid, int days) {
        if (databaseManager == null || !databaseManager.isConnected()) {
            return false;
        }
        return databaseManager.reduceDayCard(uuid, days);
    }
    /** 获取天卡剩余天数 */
    public int getRemainingDays(UUID uuid) {
        if (databaseManager == null || !databaseManager.isConnected()) {
            return 0;
        }
        return databaseManager.getDayCardRemainingDays(uuid);
    }
    /** 检查录制中天卡是否过期 */
    public long checkDayCardExpiredDuringRecording(UUID uuid, long recordingStartTime) {
        long expireTime = getDayCardExpireTime(uuid);
        if (expireTime <= 0) {
            return 0; 
        }
        if (expireTime > recordingStartTime && expireTime <= System.currentTimeMillis()) {
            return expireTime; 
        }
        return 0;
    }
}