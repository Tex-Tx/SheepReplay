package com.tex.sheepreplay.bungee;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.config.Configuration;
import net.md_5.bungee.config.ConfigurationProvider;
import net.md_5.bungee.config.YamlConfiguration;
import net.md_5.bungee.event.EventHandler;
import com.tex.sheepreplay.util.PendingPlayFile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
/** BungeeCord跨服模块主类 */
public class BungeeMain extends Plugin implements Listener {
    public static final String CHANNEL = "sheepreplay:main";
    private final Map<String, Pending> pendingPlays = new ConcurrentHashMap<>();
    private static final long PENDING_TIMEOUT_MS = 120_000;
    private String replayServerName;
    private Configuration config;
    /** 待播放回放的内部数据类 */
    private static class Pending {
        final String replayName;
        final long time;
        /** 构造方法，记录回放名与时间 */
        Pending(String replayName, long time) {
            this.replayName = replayName;
            this.time = time;
        }
    }
    /** 启用时注册通道与监听 */
    @Override
    public void onEnable() {
        getProxy().registerChannel(CHANNEL);
        getProxy().getPluginManager().registerListener(this, this);
        config = loadConfig();
        replayServerName = config.getString("replay-server", "replay");
        getLogger().info("SheepReplay 跨服模块已启用 (回放服: " + replayServerName + ")");
        getProxy().getScheduler().schedule(this, this::cleanupExpired, 5, 5, TimeUnit.SECONDS);
    }
    /** 加载或创建配置文件 */
    private Configuration loadConfig() {
        File file = new File(getDataFolder(), "config.yml");
        try {
            if (!file.exists()) {
                if (!getDataFolder().exists()) {
                    getDataFolder().mkdirs();
                }
                try (InputStream in = getResourceAsStream("config.yml")) {
                    if (in != null) {
                        Files.copy(in, file.toPath());
                    } else {
                        file.createNewFile();
                    }
                }
            }
            return ConfigurationProvider.getProvider(YamlConfiguration.class).load(file);
        } catch (IOException e) {
            getLogger().warning("加载 BungeeCord 配置失败: " + e.getMessage());
            return new Configuration();
        }
    }
    /** 禁用时注销通信通道 */
    @Override
    public void onDisable() {
        getProxy().unregisterChannel(CHANNEL);
    }
    /** 处理跨服插件消息 */
    @EventHandler
    public void onPluginMessage(PluginMessageEvent event) {
        if (!CHANNEL.equals(event.getTag())) {
            return;
        }
        if (!(event.getSender() instanceof Server)) {
            return;
        }
        if (!(event.getReceiver() instanceof ProxiedPlayer)) {
            return;
        }
        ProxiedPlayer player = (ProxiedPlayer) event.getReceiver();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(event.getData()));
        try {
            String sub = in.readUTF();
            switch (sub) {
                case "play": {
                    String replayName = in.readUTF();
                    ServerInfo target = ProxyServer.getInstance().getServerInfo(replayServerName);
                    if (target == null) {
                        getLogger().warning("[跨服] 收到 play 但找不到回放服务器: " + replayServerName);
                        player.sendMessage("§c无法找到回放服务器: " + replayServerName);
                        return;
                    }
                    boolean written = PendingPlayFile.write(player.getUniqueId().toString(), replayName);
                    pendingPlays.put(player.getName(), new Pending(replayName, System.currentTimeMillis()));
                    getLogger().info("[跨服] 收到 play: 玩家=" + player.getName() + " 回放=" + replayName
                            + " → 传送到 " + replayServerName + " (pending文件=" + (written ? "已写入" : "写入失败") + ")");
                    player.connect(target);
                    break;
                }
                case "getpending": {
                    Pending p = pendingPlays.remove(player.getName());
                    getLogger().info("[跨服] 收到 getpending: 玩家=" + player.getName() + " 待播放=" + (p != null ? p.replayName : "none"));
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    DataOutputStream out = new DataOutputStream(b);
                    out.writeUTF("play");
                    out.writeUTF(p != null ? p.replayName : "none");
                    Server cs = player.getServer();
                    if (cs != null) {
                        getLogger().info("[跨服] 回复 getpending: 目标服务器=" + cs.getInfo().getName());
                        cs.sendData(CHANNEL, b.toByteArray());
                    } else {
                        getLogger().warning("[跨服] 玩家 " + player.getName() + " 不在任何服务器，无法回复 getpending");
                    }
                    break;
                }
                case "leave": {
                    String lobby = in.readUTF();
                    ServerInfo target = ProxyServer.getInstance().getServerInfo(lobby);
                    if (target != null) {
                        player.connect(target);
                    } else {
                        player.sendMessage("§c无法找到大厅服务器: " + lobby);
                    }
                    break;
                }
                default:
                    break;
            }
        } catch (Exception e) {
            getLogger().warning("处理 SheepReplay 插件消息失败: " + e.getMessage());
        }
    }
    /** 清理超时的待播放记录 */
    private void cleanupExpired() {
        long now = System.currentTimeMillis();
        pendingPlays.entrySet().removeIf(e -> now - e.getValue().time > PENDING_TIMEOUT_MS);
    }
}
