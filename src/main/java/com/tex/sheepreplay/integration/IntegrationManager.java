package com.tex.sheepreplay.integration;
import org.bukkit.plugin.Plugin;
import com.tex.sheepreplay.SheepReplay;
public class IntegrationManager {
    private final SheepReplay plugin;
    private GameProvider currentProvider;
    private boolean bedwarsRelAvailable;
    public IntegrationManager(SheepReplay plugin) {
        this.plugin = plugin;
    }
    public void loadIntegrations() {
        plugin.getLogger().info("正在加载集成...");
        detectBedwarsRel();
        initializeProvider();
    }
    private void detectBedwarsRel() {
        Plugin bedwarsRelPlugin = plugin.getServer().getPluginManager().getPlugin("BedwarsRel");
        if (bedwarsRelPlugin == null) {
            bedwarsRelPlugin = plugin.getServer().getPluginManager().getPlugin("BedWars");
        }
        if (bedwarsRelPlugin == null) {
            bedwarsRelPlugin = plugin.getServer().getPluginManager().getPlugin("BedWars1058");
        }
        if (bedwarsRelPlugin == null) {
            bedwarsRelPlugin = plugin.getServer().getPluginManager().getPlugin("BedwarsPRO");
        }
        this.bedwarsRelAvailable = bedwarsRelPlugin != null && bedwarsRelPlugin.isEnabled();
        if (bedwarsRelAvailable) {
            plugin.getLogger().info("检测到Bedwars插件: " + bedwarsRelPlugin.getName() + " v" + bedwarsRelPlugin.getDescription().getVersion());
        } else {
            plugin.getLogger().info("未找到Bedwars插件");
        }
    }
    private void initializeProvider() {
        if (bedwarsRelAvailable) {
            try {
                Plugin bedwarsPlugin = plugin.getServer().getPluginManager().getPlugin("BedwarsRel");
                if (bedwarsPlugin == null) {
                    bedwarsPlugin = plugin.getServer().getPluginManager().getPlugin("BedWars");
                }
                if (bedwarsPlugin == null) {
                    bedwarsPlugin = plugin.getServer().getPluginManager().getPlugin("BedWars1058");
                }
                if (bedwarsPlugin == null) {
                    bedwarsPlugin = plugin.getServer().getPluginManager().getPlugin("BedwarsPRO");
                }
                this.currentProvider = new BedwarsRelProvider(bedwarsPlugin);
                plugin.getLogger().info("使用BedwarsRelProvider - 附属模式 (" + bedwarsPlugin.getName() + ")");
            } catch (Exception e) {
                plugin.getLogger().severe("初始化BedwarsRelProvider失败: " + e.getMessage());
                this.currentProvider = new StandaloneProvider();
                plugin.getLogger().info("回退到StandaloneProvider - 独立模式");
            }
        } else {
            this.currentProvider = new StandaloneProvider();
            plugin.getLogger().info("使用StandaloneProvider - 独立模式");
        }
    }
    public boolean isBedwarsRelAvailable() {
        return bedwarsRelAvailable;
    }
    public GameProvider getCurrentProvider() {
        return currentProvider;
    }
    public void setupBedwarsRelIntegration() {
    }
    public void setupEventListeners() {
        if (bedwarsRelAvailable) {
            try {
                BedwarsRelEventListener listener = new BedwarsRelEventListener(plugin);
                listener.registerEventListeners();
            } catch (Exception e) {
                plugin.getLogger().warning("注册BedwarsRel事件监听失败: " + e.getMessage());
            }
        }
    }
}
