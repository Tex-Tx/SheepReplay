package com.tex.sheepreplay.report;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.util.Lang;
/** 举报命令监听器 */
public class ReportCommandListener implements Listener {
    private final SheepReplay plugin;
    /** 构造方法，初始化监听器 */
    public ReportCommandListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 拦截并处理举报命令 */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        ReportRecordManager manager = plugin.getReportRecordManager();
        if (manager == null || !manager.isReportCommandEnabled()) {
            return;
        }
        String message = event.getMessage().trim();
        String lower = message.toLowerCase();
        if (!lower.startsWith("/report")) {
            return;
        }
        if (lower.length() > 7) {
            char next = lower.charAt(7);
            if (next != ' ' && next != ':') {
                return;
            }
        }
        Player reporter = event.getPlayer();
        event.setCancelled(true);
        String rest = message.substring(7).trim();
        if (rest.startsWith(":")) {
            rest = rest.substring(1).trim();
        }
        if (rest.isEmpty()) {
            reporter.sendMessage(Lang.t(reporter, "§c用法: /report <玩家名或UUID>", "§cUsage: /report <player name or UUID>"));
            return;
        }
        manager.submitReport(reporter, rest);
    }
}
