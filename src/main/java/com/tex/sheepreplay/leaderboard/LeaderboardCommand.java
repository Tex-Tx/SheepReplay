package com.tex.sheepreplay.leaderboard;

import com.tex.sheepreplay.SheepReplay;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class LeaderboardCommand implements CommandExecutor {
    private final SheepReplay plugin;
    private final LeaderboardManager leaderboardManager;
    
    public LeaderboardCommand(SheepReplay plugin, LeaderboardManager leaderboardManager) {
        this.plugin = plugin;
        this.leaderboardManager = leaderboardManager;
    }
    
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("sheepreplay.leaderboard.admin")) {
            sender.sendMessage("§c你没有权限使用此命令");
            return true;
        }
        
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        
        switch (args[0].toLowerCase()) {
            case "create":
                return handleCreate(sender, args);
            case "remove":
                return handleRemove(sender, args);
            case "list":
                return handleList(sender);
            case "reload":
                return handleReload(sender);
            default:
                sendHelp(sender);
                return true;
        }
    }
    
    private boolean handleCreate(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家执行");
            return true;
        }
        
        if (args.length < 4) {
            sender.sendMessage("§c用法: /leaderboard create <id> <类型> <大小> [标题]");
            sender.sendMessage("§e类型: DAILY_WINS, DAILY_KILLS, WEEKLY_WINS, WEEKLY_KILLS, TOTAL_WINS, TOTAL_KILLS");
            return true;
        }
        
        Player player = (Player) sender;
        String id = args[1];
        String typeStr = args[2].toUpperCase();
        int size;
        
        try {
            size = Integer.parseInt(args[3]);
            if (size < 1 || size > 20) {
                sender.sendMessage("§c大小必须在 1-20 之间");
                return true;
            }
        } catch (NumberFormatException e) {
            sender.sendMessage("§c无效的大小数字");
            return true;
        }
        
        LeaderboardManager.LeaderboardType type;
        try {
            type = LeaderboardManager.LeaderboardType.valueOf(typeStr);
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c无效的排行榜类型");
            sender.sendMessage("§e可用类型: DAILY_WINS, DAILY_KILLS, WEEKLY_WINS, WEEKLY_KILLS, TOTAL_WINS, TOTAL_KILLS");
            return true;
        }
        
        String title = args.length > 4 ? String.join(" ", java.util.Arrays.copyOfRange(args, 4, args.length)) : getDefaultTitle(type);
        
        Location location = player.getLocation();
        leaderboardManager.createLeaderboard(id, location, type, size, title);
        
        sender.sendMessage("§a成功创建排行榜: " + id);
        sender.sendMessage("§7位置: " + formatLocation(location));
        sender.sendMessage("§7类型: " + type.name());
        sender.sendMessage("§7大小: " + size);
        sender.sendMessage("§7标题: " + title);
        
        return true;
    }
    
    private boolean handleRemove(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("§c用法: /leaderboard remove <id>");
            return true;
        }
        
        String id = args[1];
        if (!leaderboardManager.getLeaderboards().containsKey(id)) {
            sender.sendMessage("§c排行榜不存在: " + id);
            return true;
        }
        
        leaderboardManager.removeLeaderboard(id);
        sender.sendMessage("§a成功删除排行榜: " + id);
        
        return true;
    }
    
    private boolean handleList(CommandSender sender) {
        var leaderboards = leaderboardManager.getLeaderboards();
        
        if (leaderboards.isEmpty()) {
            sender.sendMessage("§e当前没有排行榜");
            return true;
        }
        
        sender.sendMessage("§e§l排行榜列表:");
        for (var entry : leaderboards.entrySet()) {
            LeaderboardManager.Leaderboard lb = entry.getValue();
            sender.sendMessage("§7- §a" + entry.getKey() + " §7(类型: " + lb.getType().name() + ", 大小: " + lb.getSize() + ")");
        }
        
        return true;
    }
    
    private boolean handleReload(CommandSender sender) {
        leaderboardManager.updateAllLeaderboards();
        sender.sendMessage("§a已重新加载所有排行榜");
        return true;
    }
    
    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§e§l排行榜命令帮助:");
        sender.sendMessage("§7/leaderboard create <id> <类型> <大小> [标题] §f- 在当前位置创建排行榜");
        sender.sendMessage("§7/leaderboard remove <id> §f- 删除排行榜");
        sender.sendMessage("§7/leaderboard list §f- 列出所有排行榜");
        sender.sendMessage("§7/leaderboard reload §f- 重新加载排行榜数据");
        sender.sendMessage("§e可用类型:");
        sender.sendMessage("§7- DAILY_WINS §f日榜胜场");
        sender.sendMessage("§7- DAILY_KILLS §f日榜击杀");
        sender.sendMessage("§7- WEEKLY_WINS §f周榜胜场");
        sender.sendMessage("§7- WEEKLY_KILLS §f周榜击杀");
        sender.sendMessage("§7- TOTAL_WINS §f总胜场");
        sender.sendMessage("§7- TOTAL_KILLS §f总击杀");
    }
    
    private String getDefaultTitle(LeaderboardManager.LeaderboardType type) {
        switch (type) {
            case DAILY_WINS: return "今日胜场榜";
            case DAILY_KILLS: return "今日击杀榜";
            case WEEKLY_WINS: return "本周胜场榜";
            case WEEKLY_KILLS: return "本周击杀榜";
            case TOTAL_WINS: return "总胜场榜";
            case TOTAL_KILLS: return "总击杀榜";
            default: return "排行榜";
        }
    }
    
    private String formatLocation(Location loc) {
        return String.format("%s (%.1f, %.1f, %.1f)", 
            loc.getWorld().getName(), 
            loc.getX(), 
            loc.getY(), 
            loc.getZ());
    }
}
