package com.tex.sheepreplay.api;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.PluginConfig;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.billing.BalanceManager;
import com.tex.sheepreplay.billing.BillingRecordManager;
import com.tex.sheepreplay.billing.DayCardManager;
import com.tex.sheepreplay.model.ReplayMetadata;
import com.tex.sheepreplay.recorder.RecordingManager;
import com.tex.sheepreplay.report.ReportRecordManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SheepReplayAPI {

    public static final String REPORT_RESULT_OK_START = "OK_START";
    public static final String REPORT_RESULT_OK_APPEND = "OK_APPEND";
    public static final String REPORT_RESULT_COOLDOWN = "COOLDOWN";
    public static final String REPORT_RESULT_FAIL_START = "FAIL_START";
    public static final String REPORT_RESULT_FAIL_OFFLINE = "FAIL_OFFLINE";

    private static SheepReplayAPI instance;

    private final SheepReplay plugin;

    SheepReplayAPI(SheepReplay plugin) {
        this.plugin = plugin;
        instance = this;
    }

    public static SheepReplayAPI get() {
        return instance;
    }

    public static SheepReplayAPI create(SheepReplay plugin) {
        return new SheepReplayAPI(plugin);
    }

    public SheepReplay getPlugin() {
        return plugin;
    }

    public SheepReplayMode getMode() {
        return plugin.getPluginConfig().getMode() == PluginConfig.PluginMode.RECORD
                ? SheepReplayMode.RECORD : SheepReplayMode.WATCH;
    }

    public boolean isRecordMode() {
        return plugin.isRecordMode();
    }

    public boolean isWatchMode() {
        return plugin.isWatchMode();
    }

    public boolean startRecording(String worldName) {
        return startRecording(worldName, true, null);
    }

    public boolean startRecording(String worldName, boolean withSnapshot, String displayName) {
        RecordingManager manager = plugin.getRecordingManager();
        if (manager == null) {
            return false;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return false;
        }
        return manager.startRecording(world, withSnapshot, displayName, "custom");
    }

    public boolean startRecording(String replayName, String worldName, boolean withSnapshot) {
        RecordingManager manager = plugin.getRecordingManager();
        if (manager == null) {
            return false;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return false;
        }
        return manager.startRecording(replayName, world, withSnapshot);
    }

    public boolean stopRecording(String worldName) {
        RecordingManager manager = plugin.getRecordingManager();
        if (manager == null) {
            return false;
        }
        return manager.stopRecording(worldName);
    }

    public boolean stopAllRecordings() {
        RecordingManager manager = plugin.getRecordingManager();
        if (manager == null) {
            return false;
        }
        return manager.stopRecording();
    }

    public boolean isRecording(String worldName) {
        RecordingManager manager = plugin.getRecordingManager();
        if (manager == null) {
            return false;
        }
        World world = Bukkit.getWorld(worldName);
        return manager.isRecording(world);
    }

    public boolean isRecording() {
        RecordingManager manager = plugin.getRecordingManager();
        return manager != null && manager.isRecording();
    }

    public int getActiveRecordingCount() {
        RecordingManager manager = plugin.getRecordingManager();
        return manager != null ? manager.getActiveRecordingCount() : 0;
    }

    public List<String> getReplayNames() {
        List<String> names = new ArrayList<>();
        for (ReplayMetadata metadata : plugin.getStorageManager().listReplays()) {
            if (metadata.getName() != null) {
                names.add(metadata.getName());
            }
        }
        return names;
    }

    public List<String> getReportReplayNames() {
        List<String> names = new ArrayList<>();
        for (ReplayMetadata metadata : plugin.getStorageManager().listReplays()) {
            if (metadata.getName() != null && metadata.getName().startsWith("report_")) {
                names.add(metadata.getName());
            }
        }
        return names;
    }

    public boolean replayExists(String replayName) {
        for (ReplayMetadata metadata : plugin.getStorageManager().listReplays()) {
            if (metadata.getName() != null && metadata.getName().equals(replayName)) {
                return true;
            }
        }
        return false;
    }

    public boolean deleteReplay(String replayName) {
        return plugin.getStorageManager().deleteReplay(replayName);
    }

    public String handleReport(String targetName, UUID targetUuid) {
        ReportRecordManager manager = plugin.getReportRecordManager();
        if (manager == null) {
            return REPORT_RESULT_FAIL_START;
        }
        return manager.handleReport(targetName, targetUuid);
    }

    public boolean isReportCommandEnabled() {
        ReportRecordManager manager = plugin.getReportRecordManager();
        return manager != null && manager.isReportCommandEnabled();
    }

    public void setReportCommandEnabled(boolean enabled) {
        ReportRecordManager manager = plugin.getReportRecordManager();
        if (manager != null) {
            manager.setReportCommandEnabled(enabled);
        }
    }
    public boolean isReportRecording(UUID uuid) {
        ReportRecordManager manager = plugin.getReportRecordManager();
        return manager != null && manager.isRecording(uuid);
    }

    public int getBalance(UUID uuid) {
        BalanceManager manager = plugin.getBalanceManager();
        if (manager == null) {
            return -1;
        }
        return manager.getBalance(uuid);
    }

    public int getBalance(String playerNameOrUuid) {
        UUID uuid = resolveUuid(playerNameOrUuid);
        return uuid != null ? getBalance(uuid) : -1;
    }

    public boolean addBalance(UUID uuid, int minutes) {
        BalanceManager manager = plugin.getBalanceManager();
        return manager != null && manager.addBalance(uuid, minutes);
    }

    public boolean addBalance(String playerNameOrUuid, int minutes) {
        UUID uuid = resolveUuid(playerNameOrUuid);
        return uuid != null && addBalance(uuid, minutes);
    }

    public boolean deductBalance(UUID uuid, int minutes) {
        BalanceManager manager = plugin.getBalanceManager();
        return manager != null && manager.deductBalance(uuid, minutes);
    }


    public boolean deductBalance(String playerNameOrUuid, int minutes) {
        UUID uuid = resolveUuid(playerNameOrUuid);
        return uuid != null && deductBalance(uuid, minutes);
    }


    public boolean addDayCard(UUID uuid, int days) {
        DayCardManager manager = plugin.getDayCardManager();
        return manager != null && manager.addDayCard(uuid, days);
    }


    public boolean addDayCard(String playerNameOrUuid, int days) {
        UUID uuid = resolveUuid(playerNameOrUuid);
        return uuid != null && addDayCard(uuid, days);
    }

    public boolean reduceDayCard(UUID uuid, int days) {
        DayCardManager manager = plugin.getDayCardManager();
        return manager != null && manager.reduceDayCard(uuid, days);
    }

    public boolean reduceDayCard(String playerNameOrUuid, int days) {
        UUID uuid = resolveUuid(playerNameOrUuid);
        return uuid != null && reduceDayCard(uuid, days);
    }

    public boolean cancelDayCard(UUID uuid) {
        DayCardManager manager = plugin.getDayCardManager();
        return manager != null && manager.cancelDayCard(uuid);
    }


    public boolean cancelDayCard(String playerNameOrUuid) {
        UUID uuid = resolveUuid(playerNameOrUuid);
        return uuid != null && cancelDayCard(uuid);
    }


    public boolean hasValidDayCard(UUID uuid) {
        DayCardManager manager = plugin.getDayCardManager();
        return manager != null && manager.hasValidDayCard(uuid);
    }


    public int getDayCardRemainingDays(UUID uuid) {
        DayCardManager manager = plugin.getDayCardManager();
        return manager != null ? manager.getRemainingDays(uuid) : 0;
    }


    public long getDayCardExpireTime(UUID uuid) {
        DayCardManager manager = plugin.getDayCardManager();
        return manager != null ? manager.getDayCardExpireTime(uuid) : 0;
    }

    public boolean isBillingRecordingEnabled() {
        return plugin.getPluginConfig().isBillingRecordingEnabled();
    }


    public boolean isBillingRecording(UUID uuid) {
        BillingRecordManager manager = plugin.getBillingRecordManager();
        return manager != null && manager.isRecording(uuid);
    }


    public boolean reloadConfig() {
        try {
            plugin.getPluginConfig().reloadConfig();
            if (plugin.isWatchMode()) {
                plugin.getStorageManager().scanReplays();
            }
            return true;
        } catch (Exception e) {
            plugin.getLogger().warning("通过API重新加载配置失败: " + e.getMessage());
            return false;
        }
    }

    public UUID resolveUuid(String nameOrUuid) {
        try {
            return UUID.fromString(nameOrUuid);
        } catch (IllegalArgumentException ignored) {
        }
        Player player = Bukkit.getPlayer(nameOrUuid);
        return player != null ? player.getUniqueId() : null;
    }
}
