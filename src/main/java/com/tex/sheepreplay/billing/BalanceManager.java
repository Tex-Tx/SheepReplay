package com.tex.sheepreplay.billing;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.database.DatabaseManager;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
/** 余额管理器，负责玩家余额操作 */
public class BalanceManager {
    private final SheepReplay plugin;
    private final DatabaseManager databaseManager;
    private final ConcurrentHashMap<UUID, Integer> balanceCache;
    /** 构造方法，初始化余额管理器 */
    public BalanceManager(SheepReplay plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        this.balanceCache = new ConcurrentHashMap<>();
    }
    /** 查询玩家余额 */
    public int getBalance(UUID uuid) {
        if (!databaseManager.isConnected()) {
            return 0;
        }
        int balance = databaseManager.getBalance(uuid);
        balanceCache.put(uuid, balance);
        return balance;
    }
    /** 扣除玩家余额 */
    public boolean deductBalance(UUID uuid, int minutes) {
        if (!databaseManager.isConnected()) {
            return false;
        }
        boolean success = databaseManager.deductBalance(uuid, minutes);
        if (success) {
            balanceCache.put(uuid, getBalance(uuid));
        }
        return success;
    }
    /** 增加玩家余额 */
    public boolean addBalance(UUID uuid, int minutes) {
        if (!databaseManager.isConnected()) {
            return false;
        }
        boolean success = databaseManager.addBalance(uuid, minutes);
        if (success) {
            balanceCache.put(uuid, getBalance(uuid));
        }
        return success;
    }
    /** 判断余额是否充足 */
    public boolean hasEnoughBalance(UUID uuid, int minutes) {
        return getBalance(uuid) >= minutes;
    }
    /** 更新玩家余额缓存 */
    public void updateCache(UUID uuid) {
        if (databaseManager.isConnected()) {
            balanceCache.put(uuid, databaseManager.getBalance(uuid));
        }
    }
    /** 清空余额缓存 */
    public void clearCache() {
        balanceCache.clear();
    }
    /** 获取今日已录制分钟数 */
    public int getTodayRecordingMinutes(UUID uuid) {
        if (!databaseManager.isConnected()) {
            return 0;
        }
        return databaseManager.getTodayRecordingMinutes(uuid);
    }
    /** 累加今日录制分钟数 */
    public boolean addTodayRecordingMinutes(UUID uuid, int minutes) {
        if (!databaseManager.isConnected()) {
            return false;
        }
        return databaseManager.addTodayRecordingMinutes(uuid, minutes);
    }
    /** 获取今日剩余录制分钟数 */
    public int getTodayRemainingMinutes(UUID uuid) {
        if (!databaseManager.isConnected()) {
            return 720;
        }
        return databaseManager.getTodayRemainingMinutes(uuid);
    }
    /** 判断今日是否还有剩余时长 */
    public boolean hasTodayRemainingMinutes(UUID uuid) {
        if (!databaseManager.isConnected()) {
            return true;
        }
        return databaseManager.hasTodayRemainingMinutes(uuid);
    }
}