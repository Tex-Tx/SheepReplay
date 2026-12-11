package com.tex.sheepreplay.network;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import com.tex.sheepreplay.SheepReplay;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
/** 跨服插件消息监听器 */
public class ChannelListener implements PluginMessageListener {
    private final SheepReplay plugin;
    /** 构造方法，传入插件实例 */
    public ChannelListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 处理收到的插件消息 */
    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        plugin.getLogger().info("[跨服] 回放服收到原始插件消息: channel=" + channel + " 长度=" + message.length + " 玩家=" + player.getName());
        if (!Channel.NAME.equals(channel)) {
            plugin.getLogger().warning("[跨服] 通道名不匹配! 收到=" + channel + " 期望=" + Channel.NAME);
            return;
        }
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(message));
        try {
            String sub = in.readUTF();
            plugin.getLogger().info("[跨服] 回放服收到插件消息: 子通道=" + sub + " 来自=" + player.getName());
            switch (sub) {
                case "play": {
                    String replayName = in.readUTF();
                    if ("none".equals(replayName) || replayName.isEmpty()) {
                        plugin.getLogger().info("[跨服] 回放服收到 none，无待播放回放");
                        break;
                    }
                    plugin.getLogger().info("[跨服] 回放服开始加载回放: " + replayName);
                    plugin.getReplayManager().playReplay(player, replayName);
                    break;
                }
                default:
                    break;
            }
        } catch (IOException e) {
            plugin.getLogger().warning("接收 SheepReplay 插件消息失败: " + e.getMessage());
        }
    }
}
