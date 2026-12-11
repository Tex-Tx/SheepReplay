package com.tex.sheepreplay.report;
import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.util.Lang;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
/** 举报录制管理器 */
public class ReportRecordManager {
    private final SheepReplay plugin;
    private TcpClient tcpClient;
    private final Map<UUID, Long> lastReportTimes = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> stopCheckTaskIds = new ConcurrentHashMap<>();
    private final Map<UUID, Long> plannedStopTimes = new ConcurrentHashMap<>();
    private final Map<String, Long> reporterCooldowns = new ConcurrentHashMap<>();
    private volatile boolean reportCommandEnabled = false;
    /** 构造方法，初始化管理器 */
    public ReportRecordManager(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 初始化并连接TCP客户端 */
    public void init() {
        if (!plugin.getPluginConfig().isTcpEnabled()) {
            plugin.getLogger().info("[举报录制] TCP通信未启用，跳过");
            return;
        }
        tcpClient = new TcpClient(plugin, this::handleTcpMessage);
        tcpClient.connect();
    }
    /** 关闭任务并断开TCP连接 */
    public void shutdown() {
        for (Integer taskId : stopCheckTaskIds.values()) {
            plugin.getServer().getScheduler().cancelTask(taskId);
        }
        stopCheckTaskIds.clear();
        plannedStopTimes.clear();
        lastReportTimes.clear();
        reporterCooldowns.clear();
        reportCommandEnabled = false;
        if (tcpClient != null) {
            tcpClient.disconnect();
            tcpClient = null;
        }
    }
    /** 处理收到的TCP举报消息 */
    private void handleTcpMessage(JsonObject message) {
        try {
            if (!message.has("type")) {
                return;
            }
            String type = message.get("type").getAsString();
            if (!"submit_cross_server_report".equals(type)
                    && !"report".equals(type)
                    && !"player_report".equals(type)) {
                return;
            }
            String targetName = null;
            UUID targetUuid = null;
            if (message.has("report") && message.get("report").isJsonObject()) {
                JsonObject report = message.getAsJsonObject("report");
                if (report.has("targetName")) {
                    targetName = report.get("targetName").getAsString();
                }
                if (report.has("targetUUID")) {
                    try {
                        targetUuid = UUID.fromString(report.get("targetUUID").getAsString());
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
            if (targetName == null && message.has("targetName")) {
                targetName = message.get("targetName").getAsString();
            }
            if (targetUuid == null && message.has("targetUUID")) {
                try {
                    targetUuid = UUID.fromString(message.get("targetUUID").getAsString());
                } catch (IllegalArgumentException ignored) {
                }
            }
            if (targetName == null && message.has("playerName")) {
                targetName = message.get("playerName").getAsString();
            }
            if (targetUuid == null && message.has("playerId")) {
                try {
                    targetUuid = UUID.fromString(message.get("playerId").getAsString());
                } catch (IllegalArgumentException ignored) {
                }
            }
            if (targetName == null && targetUuid == null) {
                plugin.getLogger().warning("[举报录制] 举报消息缺少被举报玩家信息: " + message.toString());
                return;
            }
            handleReport(targetName, targetUuid);
        } catch (Exception e) {
            plugin.getLogger().warning("[举报录制] 处理举报消息失败: " + e.getMessage());
        }
    }
    /** 处理举报并开始录制 */
    public String handleReport(String targetName, UUID targetUuid) {
        Player player = null;
        if (targetUuid != null) {
            player = Bukkit.getPlayer(targetUuid);
        }
        if (player == null && targetName != null) {
            player = Bukkit.getPlayerExact(targetName);
            if (player == null) {
                player = Bukkit.getPlayer(targetName);
            }
        }
        if (player == null || !player.isOnline()) {
            plugin.getLogger().info("[举报录制] 被举报玩家不在本服务器，忽略: " + (targetName != null ? targetName : targetUuid));
            return "FAIL_OFFLINE";
        }
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (stopCheckTaskIds.containsKey(uuid)) {
            int extendSeconds = plugin.getPluginConfig().getReportExtendSeconds();
            Long currentStop = plannedStopTimes.get(uuid);
            long newStop = (currentStop != null ? currentStop : now) + extendSeconds * 1000L;
            plannedStopTimes.put(uuid, newStop);
            plugin.getLogger().info("[举报录制] " + player.getName() + " 继续录制，停止时刻从 "
                    + formatStopTime(currentStop != null ? currentStop : now)
                    + " 顺延 " + extendSeconds + " 秒至 " + formatStopTime(newStop));
            return "OK_APPEND";
        }
        Long last = lastReportTimes.get(uuid);
        long cooldownMs = plugin.getPluginConfig().getReportCooldownMinutes() * 60 * 1000L;
        if (last != null && (now - last) < cooldownMs) {
            long remainMs = cooldownMs - (now - last);
            plugin.getLogger().info("[举报录制] " + player.getName() + " 处于保护期，剩余 " + (remainMs / 1000) + " 秒，忽略");
            return "COOLDOWN";
        }
        String replayName = plugin.getRecordingManager().generateUnifiedReplayName("report", player.getWorld().getName());
        if (!plugin.getRecordingManager().startRecording(uuid, replayName)) {
            plugin.getLogger().warning("[举报录制] " + player.getName() + " 录制启动失败（可能已有其他录制正在进行）");
            return "FAIL_START";
        }
        lastReportTimes.put(uuid, now);
        int durationSeconds = plugin.getPluginConfig().getReportDurationSeconds();
        long stopTime = now + durationSeconds * 1000L;
        plannedStopTimes.put(uuid, stopTime);
        startStopCheckTask(uuid);
        plugin.getLogger().info("[举报录制] 已开始举报录制 " + player.getName() + ": " + replayName + " (" + durationSeconds + " 秒，停止时刻 " + formatStopTime(stopTime) + ")");
        return "OK_START";
    }
    /** 玩家提交举报入口 */
    public void submitReport(Player reporter, String targetInput) {
        UUID reporterId = reporter.getUniqueId();
        UUID targetUuid = null;
        String targetName = null;
        try {
            targetUuid = UUID.fromString(targetInput);
        } catch (IllegalArgumentException ignored) {
            targetName = targetInput;
        }
        Player target = targetUuid != null ? Bukkit.getPlayer(targetUuid) : null;
        if (target == null && targetName != null) {
            target = Bukkit.getPlayerExact(targetName);
            if (target == null) {
                target = Bukkit.getPlayer(targetName);
            }
        }
        if (target == null || !target.isOnline()) {
            reporter.sendMessage(Lang.t(reporter, "§c举报失败，玩家不在服务器!", "§cReport failed, player is not on the server!"));
            return;
        }
        if (targetUuid == null) {
            targetUuid = target.getUniqueId();
        }
        if (targetName == null) {
            targetName = target.getName();
        }
        long now = System.currentTimeMillis();
        String pairKey = reporterId.toString() + "_" + targetUuid.toString();
        int pairCooldownMinutes = plugin.getPluginConfig().getReportReporterCooldownMinutes();
        Long lastPair = reporterCooldowns.get(pairKey);
        if (lastPair != null && (now - lastPair) < pairCooldownMinutes * 60 * 1000L) {
            long remainSec = (pairCooldownMinutes * 60 * 1000L - (now - lastPair)) / 1000 + 1;
            reporter.sendMessage(Lang.t(reporter, "§c举报失败，请 " + remainSec + " 秒后再试!", "§cReport failed, please try again in " + remainSec + " seconds!"));
            return;
        }
        String result = handleReport(targetName, targetUuid);
        if ("OK_START".equals(result) || "OK_APPEND".equals(result)) {
            reporterCooldowns.put(pairKey, now);
            reporter.sendMessage(Lang.t(reporter, "§a举报成功!", "§aReport submitted successfully!"));
        } else if ("COOLDOWN".equals(result)) {
            reporter.sendMessage(Lang.t(reporter, "§c举报失败，该玩家已被举报!", "§cReport failed, this player has already been reported!"));
        } else {
            reporter.sendMessage(Lang.t(reporter, "§c举报失败!", "§cReport failed!"));
        }
    }
    /** 举报命令是否启用 */
    public boolean isReportCommandEnabled() {
        return reportCommandEnabled;
    }
    /** 设置举报命令开关 */
    public void setReportCommandEnabled(boolean enabled) {
        this.reportCommandEnabled = enabled;
    }
    /** 启动停止时刻检查任务 */
    private void startStopCheckTask(UUID uuid) {
        org.bukkit.scheduler.BukkitRunnable task = new org.bukkit.scheduler.BukkitRunnable() {
            /** 到时停止举报录制 */
            @Override
            public void run() {
                Long stop = plannedStopTimes.get(uuid);
                if (stop == null || System.currentTimeMillis() >= stop) {
                    stopCheckTaskIds.remove(uuid);
                    plannedStopTimes.remove(uuid);
                    if (plugin.getRecordingManager().stopRecording(uuid)) {
                        plugin.getLogger().info("[举报录制] 举报录制结束并保存: " + uuid);
                    }
                    cancel();
                }
            }
        };
        stopCheckTaskIds.put(uuid, task.runTaskTimer(plugin, 20L, 20L).getTaskId());
    }
    /** 格式化剩余停止时间 */
    private String formatStopTime(long timeMs) {
        long seconds = Math.max(0, (timeMs - System.currentTimeMillis()) / 1000);
        return seconds + "秒后";
    }
    /** 判断玩家是否举报录制中 */
    public boolean isRecording(UUID uuid) {
        return stopCheckTaskIds.containsKey(uuid);
    }
}
