package com.tex.sheepreplay.network;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
/** 跨服插件消息发送工具类 */
public class Channel {
    public static final String NAME = "sheepreplay:main";
    /** 发送播放回放消息 */
    public static void sendPlay(SheepReplay plugin, Player player, String replayName) {
        send(plugin, player, "play", replayName);
    }
    /** 发送查询待播放回放消息 */
    public static void sendGetPending(SheepReplay plugin, Player player) {
        send(plugin, player, "getpending");
    }
    /** 发送离开回放服消息 */
    public static void sendLeave(SheepReplay plugin, Player player, String lobby) {
        send(plugin, player, "leave", lobby);
    }
    /** 发送插件消息到跨服通道 */
    private static void send(SheepReplay plugin, Player player, String sub, String... args) {
        if (player == null || !player.isOnline() || plugin == null) {
            return;
        }
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(b);
            out.writeUTF(sub);
            for (String a : args) {
                out.writeUTF(a);
            }
            player.sendPluginMessage(plugin, NAME, b.toByteArray());
        } catch (Exception e) {
            plugin.getLogger().warning("发送 SheepReplay 插件消息失败: " + e.getMessage());
        }
    }
}
