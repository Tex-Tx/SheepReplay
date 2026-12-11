package com.tex.sheepreplay.update;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.scheduler.BukkitRunnable;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.replay.ReplayInstance;
import com.tex.sheepreplay.util.Lang;
import java.io.File;
import java.io.FileFilter;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.logging.Logger;
/** 插件自动更新管理器 */
public class AutoUpdateManager {
    private final SheepReplay plugin;
    private final Logger logger;
    private final File pluginsDir;
    private final File currentJar;
    private boolean enabled;
    private String checkPath;
    private int checkIntervalMinutes;
    private int taskId = -1;
    private long lastCheckTime;
    private boolean pendingUpdate;
    private File pendingJar;
    private BukkitRunnable viewerCheckTask;
    /** 构造方法，初始化更新管理器 */
    public AutoUpdateManager(SheepReplay plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.pluginsDir = plugin.getDataFolder().getParentFile();
        this.currentJar = resolveCurrentJar();
    }
    /** 启用并启动定时检查 */
    public void onEnable() {
        this.enabled = plugin.getPluginConfig().isAutoUpdateEnabled();
        this.checkPath = plugin.getPluginConfig().getAutoUpdateCheckPath();
        this.checkIntervalMinutes = plugin.getPluginConfig().getAutoUpdateCheckIntervalMinutes();
        if (!enabled) {
            logger.info("[自动更新] 已禁用");
            return;
        }
        File updateDir = new File(checkPath);
        if (!updateDir.exists() || !updateDir.isDirectory()) {
            logger.warning("[自动更新] 检查路径不存在: " + checkPath + "，自动更新已禁用");
            enabled = false;
            return;
        }
        logger.info("[自动更新] 已启用 - 检查路径: " + checkPath + " - 间隔: " + checkIntervalMinutes + " 分钟");
        Bukkit.getScheduler().runTaskLater(plugin, new Runnable() {
            /** 延迟首次检查更新 */
            @Override
            public void run() {
                checkAndUpdate();
            }
        }, 200L); 
        startPeriodicCheck();
    }
    /** 禁用时取消所有任务 */
    public void onDisable() {
        cancelTasks();
        if (pendingUpdate) {
            logger.info("[自动更新] 插件卸载，清除待更新状态");
        }
    }
    /** 手动检查更新命令 */
    public void checkCommand(CommandSender sender) {
        if (!enabled) {
            sender.sendMessage(Lang.t(sender, "§e自动更新已禁用，手动检查中...", "§eAuto-update disabled, checking manually..."));
        }
        sender.sendMessage(Lang.t(sender, "§7正在检查更新: " + checkPath, "§7Checking for updates: " + checkPath));
        boolean found = checkAndUpdate();
        if (!found) {
            sender.sendMessage(Lang.t(sender, "§a未发现新版本。", "§aNo new version found."));
        }
    }
    /** 启用自动更新命令 */
    public void enableCommand(CommandSender sender) {
        if (enabled) {
            sender.sendMessage(Lang.t(sender, "§e自动更新已在运行中。", "§eAuto-update is already running."));
            return;
        }
        File updateDir = new File(checkPath);
        if (!updateDir.exists() || !updateDir.isDirectory()) {
            sender.sendMessage(Lang.t(sender, "§c检查路径不存在: " + checkPath, "§cCheck path does not exist: " + checkPath));
            return;
        }
        enabled = true;
        plugin.getPluginConfig().setAutoUpdateEnabled(true);
        logger.info("[自动更新] 已手动启用");
        sender.sendMessage(Lang.t(sender, "§a自动更新已启用。", "§aAuto-update enabled."));
        checkAndUpdate();
        startPeriodicCheck();
    }
    /** 禁用自动更新命令 */
    public void disableCommand(CommandSender sender) {
        if (!enabled) {
            sender.sendMessage(Lang.t(sender, "§e自动更新已禁用。", "§eAuto-update is already disabled."));
            return;
        }
        enabled = false;
        plugin.getPluginConfig().setAutoUpdateEnabled(false);
        cancelTasks();
        logger.info("[自动更新] 已手动禁用");
        sender.sendMessage(Lang.t(sender, "§a自动更新已禁用。", "§aAuto-update disabled."));
    }
    /** 查看更新状态命令 */
    public void statusCommand(CommandSender sender) {
        sender.sendMessage("§e===== AutoUpdate Status =====");
        sender.sendMessage("§7状态: " + (enabled ? "§a启用" : "§c禁用"));
        sender.sendMessage("§7检查路径: §f" + checkPath);
        sender.sendMessage("§7检查间隔: §f" + checkIntervalMinutes + " 分钟");
        sender.sendMessage("§7上次检查: §f" + formatTime(lastCheckTime));
        if (pendingUpdate) {
            sender.sendMessage("§7待更新: §e" + (pendingJar != null ? pendingJar.getName() : "未知"));
            sender.sendMessage("§7  (等待所有观看者退出回放)");
        } else {
            sender.sendMessage("§7待更新: §a无");
        }
        if (currentJar != null) {
            sender.sendMessage("§7当前: §f" + currentJar.getName() + " (" + formatTime(currentJar.lastModified()) + ")");
        }
        sender.sendMessage("§e==============================");
    }
    /** 自动更新是否启用 */
    public boolean isEnabled() {
        return enabled;
    }
    /** 检查并应用新版本 */
    public boolean checkAndUpdate() {
        lastCheckTime = System.currentTimeMillis();
        if (currentJar == null) {
            logger.warning("[自动更新] 无法定位当前jar，跳过检查");
            return false;
        }
        File updateDir = new File(checkPath);
        if (!updateDir.exists() || !updateDir.isDirectory()) {
            return false;
        }
        File[] jars = updateDir.listFiles(new FileFilter() {
            /** 过滤出插件jar文件 */
            @Override
            public boolean accept(File file) {
                String name = file.getName();
                return name.startsWith("SheepReplay") && name.endsWith(".jar");
            }
        });
        if (jars == null || jars.length == 0) {
            return false;
        }
        File newest = null;
        for (File jar : jars) {
            if (newest == null || jar.lastModified() > newest.lastModified()) {
                newest = jar;
            }
        }
        if (newest == null) {
            return false;
        }
        long currentTime = currentJar.lastModified();
        long updateTime = newest.lastModified();
        logger.info("[自动更新] 当前: " + currentJar.getName() + " (" + formatTime(currentTime) + "), "
                + "最新: " + newest.getName() + " (" + formatTime(updateTime) + ")");
        if (updateTime <= currentTime) {
            return false;
        }
        pendingUpdate = true;
        pendingJar = newest;
        logger.info("[自动更新] 发现新版本: " + newest.getName());
        tryUpdateNow();
        return true;
    }
    /** 尝试立即执行更新 */
    private void tryUpdateNow() {
        if (!pendingUpdate || pendingJar == null) {
            return;
        }
        if (hasActiveViewers()) {
            logger.info("[自动更新] 有玩家正在观看回放，延迟更新");
            startViewerCheckTask();
            return;
        }
        performUpdate(pendingJar);
    }
    /** 复制新jar并重载插件 */
    private void performUpdate(File sourceJar) {
        File targetFile = new File(pluginsDir, sourceJar.getName());
        logger.info("[自动更新] 开始更新: " + sourceJar.getName());
        try {
            Files.copy(sourceJar.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            targetFile.setLastModified(sourceJar.lastModified());
            logger.info("[自动更新] 已复制新jar到 " + targetFile.getAbsolutePath());
        } catch (IOException e) {
            logger.severe("[自动更新] 复制jar失败: " + e.getMessage());
            pendingUpdate = false;
            pendingJar = null;
            return;
        }
        pendingUpdate = false;
        pendingJar = null;
        if (Bukkit.getPluginManager().getPlugin("PlugMan") != null) {
            logger.info("[自动更新] 使用PlugMan重载插件...");
            Bukkit.getScheduler().runTaskLater(plugin, new Runnable() {
                /** 延迟执行重载命令 */
                @Override
                public void run() {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "plugman reload SheepReplay");
                }
            }, 20L);
        } else {
            logger.warning("[自动更新] PlugMan未安装！新jar已放置到plugins目录，请手动重载或重启。");
            Bukkit.broadcast("§e[自动更新] §6SheepReplay §7新版本已就绪，请管理员执行 §a/plugman reload SheepReplay §7或重启服务器",
                    "SheepReplay.admin");
        }
    }
    /** 定位当前运行的jar文件 */
    private File resolveCurrentJar() {
        try {
            return new File(SheepReplay.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException e) {
            logger.warning("[自动更新] 无法获取当前jar路径: " + e.getMessage());
            return null;
        }
    }
    /** 判断是否有回放观看者 */
    private boolean hasActiveViewers() {
        if (plugin.getReplayManager() == null) {
            return false;
        }
        for (ReplayInstance instance : plugin.getReplayManager().getInstances().values()) {
            if (instance.hasViewers()) {
                return true;
            }
        }
        return false;
    }
    /** 启动周期检查任务 */
    private void startPeriodicCheck() {
        cancelTasks();
        long intervalTicks = checkIntervalMinutes * 60L * 20L;
        taskId = new BukkitRunnable() {
            /** 周期检查更新逻辑 */
            @Override
            public void run() {
                if (!enabled) {
                    cancel();
                    return;
                }
                checkAndUpdate();
            }
        }.runTaskTimerAsynchronously(plugin, intervalTicks, intervalTicks).getTaskId();
    }
    /** 启动观看者退出检查任务 */
    private void startViewerCheckTask() {
        if (viewerCheckTask != null) {
            return; 
        }
        viewerCheckTask = new BukkitRunnable() {
            /** 等待观看者退出后更新 */
            @Override
            public void run() {
                if (!pendingUpdate || pendingJar == null) {
                    cancel();
                    viewerCheckTask = null;
                    return;
                }
                if (!hasActiveViewers()) {
                    logger.info("[自动更新] 所有观看者已退出，开始执行更新");
                    performUpdate(pendingJar);
                    cancel();
                    viewerCheckTask = null;
                }
            }
        };
        viewerCheckTask.runTaskTimer(plugin, 100L, 100L); 
    }
    /** 取消所有更新任务 */
    private void cancelTasks() {
        if (taskId != -1) {
            Bukkit.getScheduler().cancelTask(taskId);
            taskId = -1;
        }
        if (viewerCheckTask != null) {
            viewerCheckTask.cancel();
            viewerCheckTask = null;
        }
    }
    /** 格式化时间戳显示 */
    private String formatTime(long millis) {
        if (millis == 0) {
            return "从未";
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(millis));
    }
}