package com.tex.sheepreplay.util;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import java.io.File;
import java.io.IOException;
import java.util.UUID;
/** 管理玩家语言设置与本地化文本 */
public class Lang {
    public static final String ZH = "zh";
    public static final String EN = "en";
    private static SheepReplay plugin;
    private static File langFile;
    private static FileConfiguration langData;
    private static long langFileLastModified = 0L;
    /** 初始化语言数据文件 */
    public static void init(SheepReplay p) {
        plugin = p;
        String path = p.getPluginConfig().getLangDataPath();
        if (path != null && !path.trim().isEmpty()) {
            langFile = new File(path.trim());
        } else {
            String globalConfigPath = p.getPluginConfig().getGlobalConfigPath();
            if (globalConfigPath != null && !globalConfigPath.trim().isEmpty()) {
                File sharedDir = new File(globalConfigPath.trim()).getParentFile();
                langFile = new File(sharedDir, "lang-data.yml");
            } else {
                langFile = new File(p.getDataFolder(), "lang-data.yml");
            }
        }
        if (langFile.getParentFile() != null && !langFile.getParentFile().exists()) {
            langFile.getParentFile().mkdirs();
        }
        langData = YamlConfiguration.loadConfiguration(langFile);
        langFileLastModified = langFile.lastModified();
    }
    /** 语言文件变更时重新加载 */
    public static void reloadIfChanged() {
        if (langFile == null || !langFile.exists()) {
            return;
        }
        long modified = langFile.lastModified();
        if (modified != langFileLastModified) {
            langData = YamlConfiguration.loadConfiguration(langFile);
            langFileLastModified = modified;
        }
    }
    /** 保存语言数据到文件 */
    public static void save() {
        if (langData == null) {
            return;
        }
        try {
            if (langFile.getParentFile() != null && !langFile.getParentFile().exists()) {
                langFile.getParentFile().mkdirs();
            }
            langData.save(langFile);
        } catch (IOException e) {
            plugin.getLogger().severe("无法保存语言数据文件: " + e.getMessage());
        }
    }
    /** 获取默认语言设置 */
    public static String getDefaultLanguage() {
        return plugin.getPluginConfig().getDefaultLanguage();
    }
    /** 获取玩家的语言设置 */
    public static String getLanguage(Player player) {
        if (player == null) {
            return getDefaultLanguage();
        }
        return getLanguage(player.getUniqueId());
    }
    /** 按玩家 UUID 获取语言设置 */
    public static String getLanguage(UUID uuid) {
        if (langData == null) {
            return getDefaultLanguage();
        }
        reloadIfChanged();
        String lang = langData.getString(uuid.toString(), getDefaultLanguage());
        return EN.equalsIgnoreCase(lang) ? EN : ZH;
    }
    /** 判断玩家是否使用英文 */
    public static boolean isEnglish(Player player) {
        return EN.equals(getLanguage(player));
    }
    /** 设置并保存玩家语言 */
    public static void setLanguage(Player player, String lang) {
        if (langData == null) {
            return;
        }
        langData.set(player.getUniqueId().toString(), EN.equalsIgnoreCase(lang) ? EN : ZH);
        save();
        langFileLastModified = langFile.lastModified();
    }
    /** 切换玩家的中英语言 */
    public static void toggleLanguage(Player player) {
        setLanguage(player, isEnglish(player) ? ZH : EN);
    }
    /** 按玩家语言选择中文或英文 */
    public static String t(Player player, String zh, String en) {
        return isEnglish(player) ? en : zh;
    }
    /** 按发送者语言选择中英文本 */
    public static String t(CommandSender sender, String zh, String en) {
        if (sender instanceof Player) {
            return t((Player) sender, zh, en);
        }
        return zh;
    }
    /** 按语言代码选择中英文本 */
    public static String t(String lang, String zh, String en) {
        return EN.equalsIgnoreCase(lang) ? en : zh;
    }
    /** 获取玩家语言的显示名称 */
    public static String langName(Player player) {
        return isEnglish(player) ? "English (英文)" : "中文";
    }
}
