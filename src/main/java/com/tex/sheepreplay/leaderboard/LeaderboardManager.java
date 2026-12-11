package com.tex.sheepreplay.leaderboard;

import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.database.DatabaseManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.EntityType;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class LeaderboardManager {
    private final SheepReplay plugin;
    private final DatabaseManager databaseManager;
    private final Map<String, Leaderboard> leaderboards = new ConcurrentHashMap<>();
    private File configFile;
    private FileConfiguration config;
    
    public LeaderboardManager(SheepReplay plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        loadConfig();
        createTables();
        loadLeaderboards();
        startUpdateTask();
    }
    
    private void loadConfig() {
        configFile = new File(plugin.getDataFolder(), "leaderboards.yml");
        if (!configFile.exists()) {
            plugin.saveResource("leaderboards.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(configFile);
    }
    
    private void createTables() {
        try (Connection conn = databaseManager.getConnection()) {
            conn.createStatement().executeUpdate(
                "CREATE TABLE IF NOT EXISTS player_stats (" +
                "player_uuid VARCHAR(36) PRIMARY KEY," +
                "player_name VARCHAR(16) NOT NULL," +
                "total_wins INT DEFAULT 0," +
                "total_kills INT DEFAULT 0," +
                "last_updated TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP)"
            );
            
            conn.createStatement().executeUpdate(
                "CREATE TABLE IF NOT EXISTS daily_stats (" +
                "id INT AUTO_INCREMENT PRIMARY KEY," +
                "player_uuid VARCHAR(36) NOT NULL," +
                "player_name VARCHAR(16) NOT NULL," +
                "wins INT DEFAULT 0," +
                "kills INT DEFAULT 0," +
                "stat_date DATE NOT NULL," +
                "UNIQUE KEY unique_player_date (player_uuid, stat_date))"
            );
            
            conn.createStatement().executeUpdate(
                "CREATE TABLE IF NOT EXISTS weekly_stats (" +
                "id INT AUTO_INCREMENT PRIMARY KEY," +
                "player_uuid VARCHAR(36) NOT NULL," +
                "player_name VARCHAR(16) NOT NULL," +
                "wins INT DEFAULT 0," +
                "kills INT DEFAULT 0," +
                "week_start DATE NOT NULL," +
                "UNIQUE KEY unique_player_week (player_uuid, week_start))"
            );
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to create leaderboard tables: " + e.getMessage());
        }
    }
    
    private void loadLeaderboards() {
        ConfigurationSection section = config.getConfigurationSection("leaderboards");
        if (section == null) return;
        
        for (String key : section.getKeys(false)) {
            ConfigurationSection lbConfig = section.getConfigurationSection(key);
            if (lbConfig == null) continue;
            
            String world = lbConfig.getString("location.world");
            double x = lbConfig.getDouble("location.x");
            double y = lbConfig.getDouble("location.y");
            double z = lbConfig.getDouble("location.z");
            
            Location loc = new Location(Bukkit.getWorld(world), x, y, z);
            LeaderboardType type = LeaderboardType.valueOf(lbConfig.getString("type", "DAILY_WINS"));
            int size = lbConfig.getInt("size", 10);
            String title = lbConfig.getString("title", "排行榜");
            
            Leaderboard leaderboard = new Leaderboard(key, loc, type, size, title);
            leaderboards.put(key, leaderboard);
        }
    }
    
    private void startUpdateTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                updateAllLeaderboards();
            }
        }.runTaskTimerAsynchronously(plugin, 20L * 60, 20L * 60 * 5);
    }
    
    public void updateAllLeaderboards() {
        for (Leaderboard leaderboard : leaderboards.values()) {
            List<LeaderboardEntry> entries = fetchTopPlayers(leaderboard.getType(), leaderboard.getSize());
            leaderboard.setEntries(entries);
            
            Bukkit.getScheduler().runTask(plugin, () -> leaderboard.update());
        }
    }
    
    private List<LeaderboardEntry> fetchTopPlayers(LeaderboardType type, int limit) {
        List<LeaderboardEntry> entries = new ArrayList<>();
        String query = buildQuery(type, limit);
        
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            
            if (type == LeaderboardType.DAILY_WINS || type == LeaderboardType.DAILY_KILLS) {
                stmt.setDate(1, java.sql.Date.valueOf(LocalDateTime.now().toLocalDate()));
            } else if (type == LeaderboardType.WEEKLY_WINS || type == LeaderboardType.WEEKLY_KILLS) {
                LocalDateTime weekStart = LocalDateTime.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                stmt.setDate(1, java.sql.Date.valueOf(weekStart.toLocalDate()));
            }
            
            ResultSet rs = stmt.executeQuery();
            int rank = 1;
            while (rs.next()) {
                String playerName = rs.getString("player_name");
                int value = rs.getInt("value");
                entries.add(new LeaderboardEntry(rank++, playerName, value));
            }
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to fetch leaderboard data: " + e.getMessage());
        }
        
        return entries;
    }
    
    private String buildQuery(LeaderboardType type, int limit) {
        switch (type) {
            case DAILY_WINS:
                return "SELECT player_name, wins as value FROM daily_stats WHERE stat_date = ? ORDER BY wins DESC LIMIT " + limit;
            case DAILY_KILLS:
                return "SELECT player_name, kills as value FROM daily_stats WHERE stat_date = ? ORDER BY kills DESC LIMIT " + limit;
            case WEEKLY_WINS:
                return "SELECT player_name, wins as value FROM weekly_stats WHERE week_start = ? ORDER BY wins DESC LIMIT " + limit;
            case WEEKLY_KILLS:
                return "SELECT player_name, kills as value FROM weekly_stats WHERE week_start = ? ORDER BY kills DESC LIMIT " + limit;
            case TOTAL_WINS:
                return "SELECT player_name, total_wins as value FROM player_stats ORDER BY total_wins DESC LIMIT " + limit;
            case TOTAL_KILLS:
                return "SELECT player_name, total_kills as value FROM player_stats ORDER BY total_kills DESC LIMIT " + limit;
            default:
                return "";
        }
    }
    
    public void addWin(UUID playerUuid, String playerName) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = databaseManager.getConnection()) {
                updateTotalStats(conn, playerUuid, playerName, 1, 0);
                updateDailyStats(conn, playerUuid, playerName, 1, 0);
                updateWeeklyStats(conn, playerUuid, playerName, 1, 0);
            } catch (Exception e) {
                plugin.getLogger().severe("Failed to add win: " + e.getMessage());
            }
        });
    }
    
    public void addKill(UUID playerUuid, String playerName) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = databaseManager.getConnection()) {
                updateTotalStats(conn, playerUuid, playerName, 0, 1);
                updateDailyStats(conn, playerUuid, playerName, 0, 1);
                updateWeeklyStats(conn, playerUuid, playerName, 0, 1);
            } catch (Exception e) {
                plugin.getLogger().severe("Failed to add kill: " + e.getMessage());
            }
        });
    }
    
    private void updateTotalStats(Connection conn, UUID playerUuid, String playerName, int wins, int kills) throws Exception {
        String sql = "INSERT INTO player_stats (player_uuid, player_name, total_wins, total_kills) " +
                    "VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE " +
                    "player_name = ?, total_wins = total_wins + ?, total_kills = total_kills + ?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, playerUuid.toString());
            stmt.setString(2, playerName);
            stmt.setInt(3, wins);
            stmt.setInt(4, kills);
            stmt.setString(5, playerName);
            stmt.setInt(6, wins);
            stmt.setInt(7, kills);
            stmt.executeUpdate();
        }
    }
    
    private void updateDailyStats(Connection conn, UUID playerUuid, String playerName, int wins, int kills) throws Exception {
        String sql = "INSERT INTO daily_stats (player_uuid, player_name, wins, kills, stat_date) " +
                    "VALUES (?, ?, ?, ?, CURDATE()) ON DUPLICATE KEY UPDATE " +
                    "player_name = ?, wins = wins + ?, kills = kills + ?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, playerUuid.toString());
            stmt.setString(2, playerName);
            stmt.setInt(3, wins);
            stmt.setInt(4, kills);
            stmt.setString(5, playerName);
            stmt.setInt(6, wins);
            stmt.setInt(7, kills);
            stmt.executeUpdate();
        }
    }
    
    private void updateWeeklyStats(Connection conn, UUID playerUuid, String playerName, int wins, int kills) throws Exception {
        LocalDateTime weekStart = LocalDateTime.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        String sql = "INSERT INTO weekly_stats (player_uuid, player_name, wins, kills, week_start) " +
                    "VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE " +
                    "player_name = ?, wins = wins + ?, kills = kills + ?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, playerUuid.toString());
            stmt.setString(2, playerName);
            stmt.setInt(3, wins);
            stmt.setInt(4, kills);
            stmt.setDate(5, java.sql.Date.valueOf(weekStart.toLocalDate()));
            stmt.setString(6, playerName);
            stmt.setInt(7, wins);
            stmt.setInt(8, kills);
            stmt.executeUpdate();
        }
    }
    
    public void createLeaderboard(String id, Location location, LeaderboardType type, int size, String title) {
        Leaderboard leaderboard = new Leaderboard(id, location, type, size, title);
        leaderboards.put(id, leaderboard);
        
        config.set("leaderboards." + id + ".location.world", location.getWorld().getName());
        config.set("leaderboards." + id + ".location.x", location.getX());
        config.set("leaderboards." + id + ".location.y", location.getY());
        config.set("leaderboards." + id + ".location.z", location.getZ());
        config.set("leaderboards." + id + ".type", type.name());
        config.set("leaderboards." + id + ".size", size);
        config.set("leaderboards." + id + ".title", title);
        saveConfig();
        
        updateAllLeaderboards();
    }
    
    public void removeLeaderboard(String id) {
        Leaderboard leaderboard = leaderboards.remove(id);
        if (leaderboard != null) {
            leaderboard.remove();
        }
        config.set("leaderboards." + id, null);
        saveConfig();
    }
    
    private void saveConfig() {
        try {
            config.save(configFile);
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to save leaderboards config: " + e.getMessage());
        }
    }
    
    public void shutdown() {
        for (Leaderboard leaderboard : leaderboards.values()) {
            leaderboard.remove();
        }
        leaderboards.clear();
    }
    
    public Map<String, Leaderboard> getLeaderboards() {
        return leaderboards;
    }
    
    public enum LeaderboardType {
        DAILY_WINS,
        DAILY_KILLS,
        WEEKLY_WINS,
        WEEKLY_KILLS,
        TOTAL_WINS,
        TOTAL_KILLS
    }
    
    public static class LeaderboardEntry {
        private final int rank;
        private final String playerName;
        private final int value;
        
        public LeaderboardEntry(int rank, String playerName, int value) {
            this.rank = rank;
            this.playerName = playerName;
            this.value = value;
        }
        
        public int getRank() {
            return rank;
        }
        
        public String getPlayerName() {
            return playerName;
        }
        
        public int getValue() {
            return value;
        }
    }
    
    public class Leaderboard {
        private final String id;
        private final Location location;
        private final LeaderboardType type;
        private final int size;
        private final String title;
        private List<LeaderboardEntry> entries = new ArrayList<>();
        private final List<ArmorStand> armorStands = new ArrayList<>();
        
        public Leaderboard(String id, Location location, LeaderboardType type, int size, String title) {
            this.id = id;
            this.location = location;
            this.type = type;
            this.size = size;
            this.title = title;
        }
        
        public void setEntries(List<LeaderboardEntry> entries) {
            this.entries = entries;
        }
        
        public void update() {
            remove();
            
            if (location.getWorld() == null) return;
            
            Location currentLoc = location.clone();
            ArmorStand titleStand = createArmorStand(currentLoc, "§e§l" + title);
            armorStands.add(titleStand);
            
            currentLoc.subtract(0, 0.25, 0);
            
            for (LeaderboardEntry entry : entries) {
                String text = formatEntry(entry);
                ArmorStand stand = createArmorStand(currentLoc, text);
                armorStands.add(stand);
                currentLoc.subtract(0, 0.25, 0);
            }
        }
        
        private ArmorStand createArmorStand(Location loc, String text) {
            ArmorStand stand = (ArmorStand) loc.getWorld().spawnEntity(loc, EntityType.ARMOR_STAND);
            stand.setVisible(false);
            stand.setGravity(false);
            stand.setCustomName(text);
            stand.setCustomNameVisible(true);
            stand.setMarker(true);
            stand.setInvulnerable(true);
            stand.setBasePlate(false);
            stand.setArms(false);
            return stand;
        }
        
        private String formatEntry(LeaderboardEntry entry) {
            String rankColor = getRankColor(entry.getRank());
            return rankColor + "#" + entry.getRank() + " §f" + entry.getPlayerName() + " §7- §a" + entry.getValue();
        }
        
        private String getRankColor(int rank) {
            switch (rank) {
                case 1: return "§6";
                case 2: return "§e";
                case 3: return "§c";
                default: return "§7";
            }
        }
        
        public void remove() {
            for (ArmorStand stand : armorStands) {
                if (stand != null && stand.isValid()) {
                    stand.remove();
                }
            }
            armorStands.clear();
        }
        
        public String getId() {
            return id;
        }
        
        public LeaderboardType getType() {
            return type;
        }
        
        public int getSize() {
            return size;
        }
    }
}
