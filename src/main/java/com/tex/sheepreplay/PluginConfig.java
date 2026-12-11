package com.tex.sheepreplay;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import com.tex.sheepreplay.util.SharedPaths;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
/** 插件配置管理 */
public class PluginConfig {
    private final SheepReplay plugin;
    private FileConfiguration config;
    private File configFile;
    /** 构造方法，保存默认配置 */
    public PluginConfig(SheepReplay plugin) {
        this.plugin = plugin;
        saveDefaultConfig();
    }
    /** 重载配置文件 */
    public void reloadConfig() {
        if (configFile == null) {
            configFile = new File(plugin.getDataFolder(), "config.yml");
        }
        config = YamlConfiguration.loadConfiguration(configFile);
        InputStream defaultStream = plugin.getResource("config.yml");
        if (defaultStream != null) {
            YamlConfiguration defaultConfig = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(defaultStream, StandardCharsets.UTF_8));
            config.setDefaults(defaultConfig);
        }
    }
    /** 获取配置对象 */
    public FileConfiguration getConfig() {
        if (config == null) {
            reloadConfig();
        }
        return config;
    }
    /** 保存默认配置文件 */
    public void saveDefaultConfig() {
        if (configFile == null) {
            configFile = new File(plugin.getDataFolder(), "config.yml");
        }
        if (!configFile.exists()) {
            plugin.saveResource("config.yml", false);
        }
    }
    /** 保存配置到文件 */
    public void saveConfig() {
        if (config == null || configFile == null) {
            return;
        }
        try {
            getConfig().save(configFile);
        } catch (IOException e) {
            plugin.getLogger().severe("无法保存配置文件到 " + configFile);
        }
    }
    /** 获取服务器名 */
    public String getServerName() {
        return getConfig().getString("server-name", "");
    }
    /** 获取全局配置路径 */
    public String getGlobalConfigPath() {
        String path = getConfig().getString("global-config-path", "");
        if (path == null || path.trim().isEmpty()) {
            return SharedPaths.GLOBAL_CONFIG;
        }
        return SharedPaths.normalizeCase(path);
    }
    /** 获取默认语言 */
    public String getDefaultLanguage() {
        return getConfig().getString("language.default", "zh");
    }
    /** 获取语言数据路径 */
    public String getLangDataPath() {
        String path = getConfig().getString("language.data-path", "");
        if (path == null || path.trim().isEmpty()) {
            return SharedPaths.LANG_DATA;
        }
        return SharedPaths.normalizeCase(path);
    }
    /** 获取大厅服务器名 */
    public String getLobbyServer() {
        return getConfig().getString("replay.lobby-server", "lobby");
    }
    /** 获取回放存储路径 */
    public String getStoragePath() {
        String path = getConfig().getString("storage.path", "");
        if (path == null || path.trim().isEmpty()) {
            path = SharedPaths.REPLAY_DIR;
        }
        path = SharedPaths.normalizeCase(path);
        File pathFile = new File(path);
        if (pathFile.isAbsolute()) {
            return path;
        }
        return new File(plugin.getDataFolder(), path).getAbsolutePath();
    }
    /** 获取插件运行模式 */
    public PluginMode getMode() {
        String mode = getConfig().getString("mode", "RECORD").toUpperCase();
        try {
            return PluginMode.valueOf(mode);
        } catch (IllegalArgumentException e) {
            return PluginMode.RECORD;
        }
    }
    /** 插件运行模式枚举 */
    public enum PluginMode {
        RECORD,
        WATCH
    }
    /** 获取回放保留天数 */
    public int getReplayRetentionDays() {
        return getConfig().getInt("storage.retention-days", 30);
    }
    /** 自动清理是否启用 */
    public boolean isAutoCleanupEnabled() {
        return getConfig().getBoolean("storage.auto-cleanup", true);
    }
    /** 获取最大录制时长 */
    public int getMaxRecordingTime() {
        return getConfig().getInt("recording.max-time", 3600);
    }
    /** 自动保存是否启用 */
    public boolean isAutoSaveEnabled() {
        return getConfig().getBoolean("recording.auto-save", true);
    }
    /** 获取自动保存间隔 */
    public int getAutoSaveInterval() {
        return getConfig().getInt("recording.auto-save-interval", 60);
    }
    /** 回放世界是否启用 */
    public boolean isReplayWorldEnabled() {
        return getConfig().getBoolean("replay.world-enabled", true);
    }
    /** 获取回放世界名 */
    public String getReplayWorldName() {
        return getConfig().getString("replay.world-name", "replay_world");
    }
    /** 获取默认回放倍速 */
    public int getReplaySpeed() {
        return getConfig().getInt("replay.default-speed", 1);
    }
    /** 调试模式是否启用 */
    public boolean isDebugEnabled() {
        return getConfig().getBoolean("debug.enabled", false);
    }
    /** 获取日志级别 */
    public String getLogLevel() {
        return getConfig().getString("debug.log-level", "INFO");
    }
    /** 获取默认录制世界 */
    public String getDefaultRecordingWorld() {
        return getConfig().getString("recording.default-world", "world");
    }
    /** 是否保存快照 */
    public boolean isSaveSnapshotEnabled() {
        return getConfig().getBoolean("recording.save-snapshot", false);
    }
    /** 获取最大观看人数 */
    public int getMaxViewers() {
        return getConfig().getInt("replay.max-viewers", 10);
    }
    /** 获取返回世界名 */
    public String getReturnWorld() {
        return getConfig().getString("replay.return-world", "world");
    }
    /** 获取回放系统名称（显示在GUI信息书中，可自定义） */
    public String getSystemName() {
        String name = getConfig().getString("replay.system-name", "SheepReplay回放系统");
        if (name == null || name.trim().isEmpty()) {
            return "SheepReplay回放系统";
        }
        return name;
    }
    /** 获取回放计分板最后一行文本（为空则不显示该行） */
    public String getScoreboardFooter() {
        String footer = getConfig().getString("replay.scoreboard-footer", "");
        return footer == null ? "" : footer;
    }
    /** 数据库是否启用 */
    public boolean isDatabaseEnabled() {
        return getConfig().getBoolean("database.enabled", true);
    }
    /** 获取数据库主机 */
    public String getDatabaseHost() {
        return getConfig().getString("database.host", "localhost");
    }
    /** 获取数据库端口 */
    public int getDatabasePort() {
        return getConfig().getInt("database.port", 3306);
    }
    /** 获取数据库名 */
    public String getDatabaseName() {
        return getConfig().getString("database.database", "minecraft");
    }
    /** 获取数据库用户名 */
    public String getDatabaseUsername() {
        return getConfig().getString("database.username", "root");
    }
    /** 获取数据库密码 */
    public String getDatabasePassword() {
        return getConfig().getString("database.password", "password");
    }
    /** 获取连接池最大数 */
    public int getDatabaseMaxPoolSize() {
        return getConfig().getInt("database.max-pool-size", 5);
    }
    /** 获取连接池最小空闲 */
    public int getDatabaseMinIdle() {
        return getConfig().getInt("database.min-idle", 2);
    }
    /** 计费录制是否启用 */
    public boolean isBillingRecordingEnabled() {
        return getConfig().getBoolean("billing.recording-enabled", true);
    }
    /** TCP通信是否启用 */
    public boolean isTcpEnabled() {
        return getConfig().getBoolean("tcp.enabled", false);
    }
    /** 获取TCP服务器ID */
    public String getTcpServerId() {
        return getConfig().getString("tcp.server-id", "");
    }
    /** 获取TCP主机地址 */
    public String getTcpHost() {
        return getConfig().getString("tcp.bc-host", "127.0.0.1");
    }
    /** 获取TCP端口号 */
    public int getTcpPort() {
        return Math.max(1, getConfig().getInt("tcp.bc-port", 9527));
    }
    /** 获取举报录制时长秒数 */
    public int getReportDurationSeconds() {
        return Math.max(1, getConfig().getInt("report.duration-seconds", 60));
    }
    /** 获取举报顺延秒数 */
    public int getReportExtendSeconds() {
        return Math.max(1, getConfig().getInt("report.extend-seconds", 10));
    }
    /** 获取举报冷却分钟数 */
    public int getReportCooldownMinutes() {
        return Math.max(0, getConfig().getInt("report.cooldown-minutes", 5));
    }
    /** 获取举报人冷却分钟数 */
    public int getReportReporterCooldownMinutes() {
        return Math.max(0, getConfig().getInt("report.reporter-cooldown-minutes", 10));
    }
    /** 自动更新是否启用 */
    public boolean isAutoUpdateEnabled() {
        return getConfig().getBoolean("auto-update.enabled", true);
    }
    /** 设置自动更新开关 */
    public void setAutoUpdateEnabled(boolean enabled) {
        getConfig().set("auto-update.enabled", enabled);
        saveConfig();
    }
    /** 获取更新检查路径 */
    public String getAutoUpdateCheckPath() {
        return getConfig().getString("auto-update.check-path", "/opt/SheepReplay/update/");
    }
    /** 获取更新检查间隔分钟 */
    public int getAutoUpdateCheckIntervalMinutes() {
        return Math.max(0, getConfig().getInt("auto-update.check-interval-minutes", 60));
    }
    }