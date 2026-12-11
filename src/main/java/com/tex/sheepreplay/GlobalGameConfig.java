package com.tex.sheepreplay;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import com.tex.sheepreplay.model.GameInfo;
import com.tex.sheepreplay.model.ReplayMetadata;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
/** 全局玩法配置 */
public class GlobalGameConfig {
    private final SheepReplay plugin;
    private File configFile;
    private final Map<String, GameInfo> games = new HashMap<>();
    private final Map<String, Map<String, String>> mapNames = new HashMap<>();
    /** 构造方法，加载配置 */
    public GlobalGameConfig(SheepReplay plugin) {
        this.plugin = plugin;
        reload();
    }
    /** 重新加载玩法配置 */
    public void reload() {
        games.clear();
        mapNames.clear();
        String path = plugin.getPluginConfig().getGlobalConfigPath();
        if (path != null && !path.trim().isEmpty()) {
            configFile = new File(path.trim());
        } else {
            configFile = new File(plugin.getDataFolder(), "global-config.yml");
        }
        if (!configFile.exists()) {
            plugin.getLogger().warning("全局玩法配置文件不存在，自动生成: " + configFile.getAbsolutePath());
            writeDefaultFile();
        }
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(configFile);
        ConfigurationSection section = cfg.getConfigurationSection("games");
        if (section != null) {
            for (String code : section.getKeys(false)) {
                String display = section.getString(code + ".display-name", code);
                String english = section.getString(code + ".english-name", display);
                String item = section.getString(code + ".item", "PAPER");
                games.put(code.toLowerCase(), new GameInfo(code, display, english, item));
            }
        }
        ConfigurationSection mapSection = cfg.getConfigurationSection("map-names");
        if (mapSection != null) {
            for (String server : mapSection.getKeys(false)) {
                ConfigurationSection serverMap = mapSection.getConfigurationSection(server);
                if (serverMap != null) {
                    Map<String, String> entries = new HashMap<>();
                    for (String raw : serverMap.getKeys(false)) {
                        String name = serverMap.getString(raw);
                        if (name != null && !name.isEmpty()) {
                            entries.put(raw, name);
                        }
                    }
                    mapNames.put(server.toLowerCase(), entries);
                }
            }
        }
        plugin.getLogger().info("已加载全局玩法配置: " + games.size() + " 个玩法, 文件: " + configFile.getAbsolutePath());
    }
    /** 生成默认配置文件 */
    private void writeDefaultFile() {
        try {
            InputStream defaultStream = plugin.getResource("global-config.yml");
            if (defaultStream != null) {
                FileConfiguration defaultConfig = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(defaultStream, StandardCharsets.UTF_8));
                if (!configFile.getParentFile().exists()) {
                    configFile.getParentFile().mkdirs();
                }
                defaultConfig.save(configFile);
            }
        } catch (IOException e) {
            plugin.getLogger().severe("无法生成默认全局玩法配置文件: " + e.getMessage());
        }
    }
    /** 按代码查询玩法信息 */
    public GameInfo getGameInfo(String code) {
        if (code == null || code.isEmpty()) {
            return null;
        }
        return games.get(code.toLowerCase());
    }
    /** 查询或回退创建信息 */
    public GameInfo getOrCreateFallback(String code) {
        GameInfo info = getGameInfo(code);
        if (info != null) {
            return info;
        }
        return new GameInfo(code, code, code, "PAPER");
    }
    /** 从元数据解析玩法代码 */
    public static String resolveGameCode(ReplayMetadata metadata) {
        if (metadata != null) {
            String gm = metadata.getGameMode();
            if (gm != null && !gm.isEmpty()) {
                return gm;
            }
            String name = metadata.getName();
            if (name != null) {
                String[] parts = name.split("_");
                if (parts.length >= 5) {
                    return parts[3];
                }
            }
        }
        return "";
    }
    /** 按元数据查询玩法信息 */
    public GameInfo getGameInfo(ReplayMetadata metadata) {
        return getGameInfo(resolveGameCode(metadata));
    }
    /** 获取全部玩法信息 */
    public Map<String, GameInfo> getGames() {
        return new HashMap<>(games);
    }
    /** 按服务器名与原始地图名获取中文显示名，未配置则返回原名 */
    public String getMapDisplayName(String serverCode, String mapName) {
        if (mapName == null || mapName.isEmpty()) {
            return mapName;
        }
        if (serverCode != null && !serverCode.isEmpty()) {
            Map<String, String> entries = mapNames.get(serverCode.toLowerCase());
            if (entries != null) {
                String name = entries.get(mapName);
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        }
        return mapName;
    }
    /** 按回放元数据解析其所在服务器，并返回该地图的中文显示名 */
    public String getMapDisplayName(ReplayMetadata metadata, String mapName) {
        return getMapDisplayName(resolveGameCode(metadata), mapName);
    }
}
