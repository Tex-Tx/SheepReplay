package com.tex.sheepreplay.database;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.PluginConfig;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
/** 数据库管理器，负责MySQL操作 */
public class DatabaseManager {
    private final SheepReplay plugin;
    private HikariDataSource dataSource;
    private boolean connected = false;
    /** 构造方法，初始化数据库管理器 */
    public DatabaseManager(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 连接MySQL数据库 */
    public boolean connect() {
        if (!plugin.getPluginConfig().isDatabaseEnabled()) {
            plugin.getLogger().info("数据库功能已禁用");
            return false;
        }
        try {
            PluginConfig config = plugin.getPluginConfig();
            HikariConfig hikariConfig = new HikariConfig();
            String jdbcUrl = String.format("jdbc:mysql://%s:%d/%s?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&characterEncoding=UTF-8&characterSetResults=UTF-8&useUnicode=true",
                    config.getDatabaseHost(),
                    config.getDatabasePort(),
                    config.getDatabaseName());
            hikariConfig.setJdbcUrl(jdbcUrl);
            hikariConfig.setDriverClassName("com.mysql.cj.jdbc.Driver");
            hikariConfig.setUsername(config.getDatabaseUsername());
            hikariConfig.setPassword(config.getDatabasePassword());
            hikariConfig.setMaximumPoolSize(config.getDatabaseMaxPoolSize());
            hikariConfig.setMinimumIdle(config.getDatabaseMinIdle());
            hikariConfig.setConnectionTimeout(10000);
            hikariConfig.setIdleTimeout(300000);
            hikariConfig.setMaxLifetime(1800000);
            dataSource = new HikariDataSource(hikariConfig);
            initializeTables();
            connected = true;
            plugin.getLogger().info("MySQL连接成功: " + config.getDatabaseHost() + ":" + config.getDatabasePort() + "/" + config.getDatabaseName());
            return true;
        } catch (Exception e) {
            plugin.getLogger().severe("MySQL连接失败: " + e.getMessage());
            return false;
        }
    }
    /** 初始化数据库表结构 */
    private void initializeTables() throws SQLException {
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            String createTable = "CREATE TABLE IF NOT EXISTS player_replay (" +
                    "uuid VARCHAR(36) PRIMARY KEY, " +
                    "balance_minutes INT NOT NULL DEFAULT 0, " +
                    "last_update TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP)";
            stmt.executeUpdate(createTable);
            String createDayCardTable = "CREATE TABLE IF NOT EXISTS player_daycard (" +
                    "id INT AUTO_INCREMENT PRIMARY KEY, " +
                    "uuid VARCHAR(36) NOT NULL, " +
                    "days INT NOT NULL, " +
                    "expire_time TIMESTAMP NULL, " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "INDEX idx_uuid (uuid), " +
                    "INDEX idx_expire (expire_time))";
            stmt.executeUpdate(createDayCardTable);
            String createDailyRecordTable = "CREATE TABLE IF NOT EXISTS player_daily_record (" +
                    "id INT AUTO_INCREMENT PRIMARY KEY, " +
                    "uuid VARCHAR(36) NOT NULL, " +
                    "date DATE NOT NULL, " +
                    "minutes_used INT NOT NULL DEFAULT 0, " +
                    "UNIQUE KEY idx_uuid_date (uuid, date), " +
                    "INDEX idx_date (date))";
            stmt.executeUpdate(createDailyRecordTable);
        }
    }
    /** 从连接池获取数据库连接 */
    public Connection getConnection() throws SQLException {
        if (dataSource == null) {
            throw new SQLException("DataSource未初始化");
        }
        return dataSource.getConnection();
    }
    /** 查询玩家余额分钟数 */
    public int getBalance(UUID uuid) {
        String sql = "SELECT balance_minutes FROM player_replay WHERE uuid = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            try (java.sql.ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("balance_minutes");
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("查询余额失败: " + e.getMessage());
        }
        return 0;
    }
    /** 扣除玩家余额分钟数 */
    public boolean deductBalance(UUID uuid, int minutes) {
        String sql = "UPDATE player_replay SET balance_minutes = balance_minutes - ? WHERE uuid = ? AND balance_minutes >= ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, minutes);
            stmt.setString(2, uuid.toString());
            stmt.setInt(3, minutes);
            int rows = stmt.executeUpdate();
            if (rows == 0) {
                String checkSql = "SELECT balance_minutes FROM player_replay WHERE uuid = ?";
                try (PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
                    checkStmt.setString(1, uuid.toString());
                    try (java.sql.ResultSet rs = checkStmt.executeQuery()) {
                        if (rs.next()) {
                            int current = rs.getInt("balance_minutes");
                            if (current < minutes) {
                                return false;
                            }
                        } else {
                            return false;
                        }
                    }
                }
            }
            return true;
        } catch (SQLException e) {
            plugin.getLogger().warning("扣除余额失败: " + e.getMessage());
            return false;
        }
    }
    /** 增加玩家余额分钟数 */
    public boolean addBalance(UUID uuid, int minutes) {
        String sql = "INSERT INTO player_replay (uuid, balance_minutes) VALUES (?, ?) ON DUPLICATE KEY UPDATE balance_minutes = balance_minutes + ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            stmt.setInt(2, minutes);
            stmt.setInt(3, minutes);
            stmt.executeUpdate();
            return true;
        } catch (SQLException e) {
            plugin.getLogger().warning("添加余额失败: " + e.getMessage());
            return false;
        }
    }
    /** 关闭数据库连接池 */
    public void disconnect() {
        if (dataSource != null) {
            dataSource.close();
            connected = false;
            plugin.getLogger().info("MySQL连接已关闭");
        }
    }
    /** 是否已连接数据库 */
    public boolean isConnected() {
        return connected;
    }
    /** 判断是否有有效天卡 */
    public boolean hasValidDayCard(UUID uuid) {
        String sql = "SELECT COUNT(*) FROM player_daycard WHERE uuid = ? AND expire_time > NOW()";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            try (java.sql.ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1) > 0;
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("查询天卡失败: " + e.getMessage());
        }
        return false;
    }
    /** 获取天卡最晚过期时间 */
    public long getDayCardExpireTime(UUID uuid) {
        String sql = "SELECT expire_time FROM player_daycard WHERE uuid = ? AND expire_time > NOW() ORDER BY expire_time DESC LIMIT 1";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            try (java.sql.ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    java.sql.Timestamp timestamp = rs.getTimestamp("expire_time");
                    if (timestamp != null) {
                        return timestamp.getTime();
                    }
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("查询天卡过期时间失败: " + e.getMessage());
        }
        return 0;
    }
    /** 添加天卡记录 */
    public boolean addDayCard(UUID uuid, int days) {
        cleanExpiredDayCards(uuid);
        String sql = "INSERT INTO player_daycard (uuid, days, expire_time) VALUES (?, ?, DATE_ADD(NOW(), INTERVAL ? DAY))";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            stmt.setInt(2, days);
            stmt.setInt(3, days);
            stmt.executeUpdate();
            return true;
        } catch (SQLException e) {
            plugin.getLogger().warning("添加天卡失败: " + e.getMessage());
            return false;
        }
    }
    /** 取消玩家有效天卡 */
    public boolean cancelDayCard(UUID uuid) {
        String sql = "UPDATE player_daycard SET expire_time = NOW() WHERE uuid = ? AND expire_time > NOW()";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            stmt.executeUpdate();
            return true;
        } catch (SQLException e) {
            plugin.getLogger().warning("取消天卡失败: " + e.getMessage());
            return false;
        }
    }
    /** 减少天卡有效天数 */
    public boolean reduceDayCard(UUID uuid, int days) {
        String sql = "UPDATE player_daycard SET expire_time = DATE_SUB(expire_time, INTERVAL ? DAY) WHERE uuid = ? AND expire_time > NOW()";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, days);
            stmt.setString(2, uuid.toString());
            int rows = stmt.executeUpdate();
            return rows > 0;
        } catch (SQLException e) {
            plugin.getLogger().warning("减少天卡天数失败: " + e.getMessage());
            return false;
        }
    }
    /** 清理玩家过期天卡 */
    public void cleanExpiredDayCards(UUID uuid) {
        String sql = "DELETE FROM player_daycard WHERE uuid = ? AND expire_time <= NOW()";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            stmt.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("清理过期天卡失败: " + e.getMessage());
        }
    }
    /** 获取天卡剩余天数 */
    public int getDayCardRemainingDays(UUID uuid) {
        String sql = "SELECT DATEDIFF(expire_time, NOW()) as remaining_days FROM player_daycard WHERE uuid = ? AND expire_time > NOW() ORDER BY expire_time DESC LIMIT 1";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            try (java.sql.ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    int days = rs.getInt("remaining_days");
                    return Math.max(0, days);
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("查询天卡剩余天数失败: " + e.getMessage());
        }
        return 0;
    }
    /** 获取今日已录制分钟数 */
    public int getTodayRecordingMinutes(UUID uuid) {
        String sql = "SELECT minutes_used FROM player_daily_record WHERE uuid = ? AND date = CURDATE()";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            try (java.sql.ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("minutes_used");
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("查询今日录制时长失败: " + e.getMessage());
        }
        return 0;
    }
    /** 累加今日录制分钟数 */
    public boolean addTodayRecordingMinutes(UUID uuid, int minutes) {
        String sql = "INSERT INTO player_daily_record (uuid, date, minutes_used) VALUES (?, CURDATE(), ?) ON DUPLICATE KEY UPDATE minutes_used = minutes_used + ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            stmt.setInt(2, minutes);
            stmt.setInt(3, minutes);
            stmt.executeUpdate();
            return true;
        } catch (SQLException e) {
            plugin.getLogger().warning("增加今日录制时长失败: " + e.getMessage());
            return false;
        }
    }
    /** 获取今日剩余分钟数 */
    public int getTodayRemainingMinutes(UUID uuid) {
        int MAX_DAILY_MINUTES = 720;
        int used = getTodayRecordingMinutes(uuid);
        return Math.max(0, MAX_DAILY_MINUTES - used);
    }
    /** 判断今日是否有剩余时长 */
    public boolean hasTodayRemainingMinutes(UUID uuid) {
        return getTodayRemainingMinutes(uuid) > 0;
    }
}