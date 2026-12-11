package com.tex.sheepreplay.billing;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.util.Lang;
import java.util.UUID;
/** 计费录制命令处理器 */
public class RecordCommand implements CommandExecutor {
    private final SheepReplay plugin;
    private final BalanceManager balanceManager;
    /** 构造方法，初始化命令处理器 */
    public RecordCommand(SheepReplay plugin, BalanceManager balanceManager) {
        this.plugin = plugin;
        this.balanceManager = balanceManager;
    }
    /** 处理record命令入口 */
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(Lang.t(sender, "§c只有玩家可以使用此命令！", "§cOnly players can use this command!"));
            return true;
        }
        Player player = (Player) sender;
        if (!plugin.getPluginConfig().isBillingRecordingEnabled()) {
            player.sendMessage(Lang.t(player, "§c计费录制功能已被禁用！", "§cBilling recording is disabled!"));
            return true;
        }
        if (args.length == 0) {
            plugin.getRecordGUI().open(player);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "start":
                handleStart(player, args);
                break;
            case "stop":
                plugin.getBillingRecordManager().stopRecording(player);
                break;
            case "take":
                handleTake(player, args);
                break;
            case "give":
                handleGive(player, args);
                break;
            case "card":
                handleCard(player, args);
                break;
            default:
                player.sendMessage(Lang.t(player, "§c未知命令！使用 /record 打开GUI", "§cUnknown command! Use /record to open the GUI"));
                player.sendMessage(Lang.t(player, "§e可用命令: start, stop, take, give, card", "§eAvailable commands: start, stop, take, give, card"));
                break;
        }
        return true;
    }
    /** 处理开始录制子命令 */
    private void handleStart(Player player, String[] args) {
        Integer duration = null;
        boolean singlePlayerMode = false;
        for (int i = 1; i < args.length; i++) {
            if (args[i].equalsIgnoreCase("-s") || args[i].equalsIgnoreCase("--single")) {
                singlePlayerMode = true;
            } else if (duration == null) {
                try {
                    duration = Integer.parseInt(args[i]);
                    if (duration <= 0) {
                        player.sendMessage(Lang.t(player, "§c录制时间必须大于0！", "§cRecording time must be greater than 0!"));
                        return;
                    }
                } catch (NumberFormatException e) {
                    player.sendMessage(Lang.t(player, "§c无效的时间格式！", "§cInvalid time format!"));
                    return;
                }
            }
        }
        plugin.getBillingRecordManager().startRecording(player, duration, singlePlayerMode);
    }
    /** 处理扣除余额子命令 */
    private void handleTake(Player player, String[] args) {
        if (!player.hasPermission("SheepReplay.admin")) {
            player.sendMessage(Lang.t(player, "§c你没有权限使用此命令！", "§cYou don't have permission to use this command!"));
            return;
        }
        if (args.length < 3) {
            player.sendMessage(Lang.t(player, "§c用法: /record take <玩家名/UUID> <数量>", "§cUsage: /record take <player/UUID> <amount>"));
            return;
        }
        String targetName = args[1];
        int amount;
        try {
            amount = Integer.parseInt(args[2]);
            if (amount <= 0) {
                player.sendMessage(Lang.t(player, "§c数量必须大于0！", "§cAmount must be greater than 0!"));
                return;
            }
        } catch (NumberFormatException e) {
            player.sendMessage(Lang.t(player, "§c无效的数量格式！", "§cInvalid amount format!"));
            return;
        }
        UUID targetUUID = resolveUUID(targetName);
        if (targetUUID == null) {
            player.sendMessage(Lang.t(player, "§c找不到玩家: " + targetName, "§cPlayer not found: " + targetName));
            return;
        }
        int balance = balanceManager.getBalance(targetUUID);
        if (balance < amount) {
            player.sendMessage(Lang.t(player, "§c扣除失败！玩家余额不足（当前: " + balance + "分钟）", "§cDeduct failed! Player balance insufficient (current: " + balance + " min)"));
            return;
        }
        boolean success = balanceManager.deductBalance(targetUUID, amount);
        if (success) {
            player.sendMessage(Lang.t(player, "§a成功扣除玩家 " + targetName + " 的 " + amount + " 分钟余额！", "§aDeducted " + amount + " minutes from player " + targetName + "!"));
        } else {
            player.sendMessage(Lang.t(player, "§c扣除失败！", "§cDeduct failed!"));
        }
    }
    /** 处理增加余额子命令 */
    private void handleGive(Player player, String[] args) {
        if (!player.hasPermission("SheepReplay.admin")) {
            player.sendMessage(Lang.t(player, "§c你没有权限使用此命令！", "§cYou don't have permission to use this command!"));
            return;
        }
        if (args.length < 3) {
            player.sendMessage(Lang.t(player, "§c用法: /record give <玩家名/UUID> <数量>", "§cUsage: /record give <player/UUID> <amount>"));
            return;
        }
        String targetName = args[1];
        int amount;
        try {
            amount = Integer.parseInt(args[2]);
            if (amount <= 0) {
                player.sendMessage(Lang.t(player, "§c数量必须大于0！", "§cAmount must be greater than 0!"));
                return;
            }
        } catch (NumberFormatException e) {
            player.sendMessage(Lang.t(player, "§c无效的数量格式！", "§cInvalid amount format!"));
            return;
        }
        UUID targetUUID = resolveUUID(targetName);
        if (targetUUID == null) {
            player.sendMessage(Lang.t(player, "§c找不到玩家: " + targetName, "§cPlayer not found: " + targetName));
            return;
        }
        boolean success = balanceManager.addBalance(targetUUID, amount);
        if (success) {
            player.sendMessage(Lang.t(player, "§a成功给玩家 " + targetName + " 添加 " + amount + " 分钟余额！", "§aAdded " + amount + " minutes to player " + targetName + "!"));
        } else {
            player.sendMessage(Lang.t(player, "§c添加失败！", "§cAdd failed!"));
        }
    }
    /** 处理天卡管理子命令 */
    private void handleCard(Player player, String[] args) {
        if (!player.hasPermission("SheepReplay.admin")) {
            player.sendMessage(Lang.t(player, "§c你没有权限使用此命令！", "§cYou don't have permission to use this command!"));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Lang.t(player, "§e天卡管理命令:", "§eDay card commands:"));
            player.sendMessage(Lang.t(player, "§e/record card add <玩家名/UUID> <天数> §7- 给玩家添加天卡", "§e/record card add <player/UUID> <days> §7- Add a day card to a player"));
            player.sendMessage(Lang.t(player, "§e/record card reduce <玩家名/UUID> <天数> §7- 减少玩家天卡天数", "§e/record card reduce <player/UUID> <days> §7- Reduce a player's day card days"));
            player.sendMessage(Lang.t(player, "§e/record card cancel <玩家名/UUID> §7- 取消玩家天卡", "§e/record card cancel <player/UUID> §7- Cancel a player's day card"));
            player.sendMessage(Lang.t(player, "§e/record card info <玩家名/UUID> §7- 查看玩家天卡信息", "§e/record card info <player/UUID> §7- View a player's day card info"));
            return;
        }
        String action = args[1].toLowerCase();
        switch (action) {
            case "add":
                handleCardAdd(player, args);
                break;
            case "reduce":
                handleCardReduce(player, args);
                break;
            case "cancel":
                handleCardCancel(player, args);
                break;
            case "info":
                handleCardInfo(player, args);
                break;
            default:
                player.sendMessage(Lang.t(player, "§c未知的天卡操作: " + action, "§cUnknown day card action: " + action));
                break;
        }
    }
    /** 处理添加天卡命令 */
    private void handleCardAdd(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage(Lang.t(player, "§c用法: /record card add <玩家名/UUID> <天数>", "§cUsage: /record card add <player/UUID> <days>"));
            return;
        }
        String targetName = args[2];
        int days;
        try {
            days = Integer.parseInt(args[3]);
            if (days <= 0) {
                player.sendMessage(Lang.t(player, "§c天数必须大于0！", "§cDays must be greater than 0!"));
                return;
            }
        } catch (NumberFormatException e) {
            player.sendMessage(Lang.t(player, "§c无效的天数格式！", "§cInvalid days format!"));
            return;
        }
        UUID targetUUID = resolveUUID(targetName);
        if (targetUUID == null) {
            player.sendMessage(Lang.t(player, "§c找不到玩家: " + targetName, "§cPlayer not found: " + targetName));
            return;
        }
        DayCardManager dayCardManager = plugin.getDayCardManager();
        if (dayCardManager == null) {
            player.sendMessage(Lang.t(player, "§c天卡管理器未初始化！", "§cDay card manager is not initialized!"));
            return;
        }
        boolean success = dayCardManager.addDayCard(targetUUID, days);
        if (success) {
            int remainingDays = dayCardManager.getRemainingDays(targetUUID);
            player.sendMessage(Lang.t(player, "§a成功给玩家 " + targetName + " 添加 " + days + " 天天卡！", "§aAdded a " + days + "-day card to player " + targetName + "!"));
            player.sendMessage(Lang.t(player, "§e该玩家天卡总剩余: " + remainingDays + " 天", "§ePlayer's total day card remaining: " + remainingDays + " days"));
        } else {
            player.sendMessage(Lang.t(player, "§c添加天卡失败！", "§cFailed to add day card!"));
        }
    }
    /** 处理减少天卡命令 */
    private void handleCardReduce(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage(Lang.t(player, "§c用法: /record card reduce <玩家名/UUID> <天数>", "§cUsage: /record card reduce <player/UUID> <days>"));
            return;
        }
        String targetName = args[2];
        int days;
        try {
            days = Integer.parseInt(args[3]);
            if (days <= 0) {
                player.sendMessage(Lang.t(player, "§c天数必须大于0！", "§cDays must be greater than 0!"));
                return;
            }
        } catch (NumberFormatException e) {
            player.sendMessage(Lang.t(player, "§c无效的天数格式！", "§cInvalid days format!"));
            return;
        }
        UUID targetUUID = resolveUUID(targetName);
        if (targetUUID == null) {
            player.sendMessage(Lang.t(player, "§c找不到玩家: " + targetName, "§cPlayer not found: " + targetName));
            return;
        }
        DayCardManager dayCardManager = plugin.getDayCardManager();
        if (dayCardManager == null) {
            player.sendMessage(Lang.t(player, "§c天卡管理器未初始化！", "§cDay card manager is not initialized!"));
            return;
        }
        boolean success = dayCardManager.reduceDayCard(targetUUID, days);
        if (success) {
            int remainingDays = dayCardManager.getRemainingDays(targetUUID);
            player.sendMessage(Lang.t(player, "§a成功减少玩家 " + targetName + " 的 " + days + " 天天卡！", "§aReduced player " + targetName + "'s day card by " + days + " days!"));
            player.sendMessage(Lang.t(player, "§e该玩家天卡剩余: " + remainingDays + " 天", "§ePlayer's day card remaining: " + remainingDays + " days"));
        } else {
            player.sendMessage(Lang.t(player, "§c减少天卡失败！可能玩家没有天卡或天数不足", "§cFailed to reduce day card! Player may not have a card or not enough days"));
        }
    }
    /** 处理取消天卡命令 */
    private void handleCardCancel(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(Lang.t(player, "§c用法: /record card cancel <玩家名/UUID>", "§cUsage: /record card cancel <player/UUID>"));
            return;
        }
        String targetName = args[2];
        UUID targetUUID = resolveUUID(targetName);
        if (targetUUID == null) {
            player.sendMessage(Lang.t(player, "§c找不到玩家: " + targetName, "§cPlayer not found: " + targetName));
            return;
        }
        DayCardManager dayCardManager = plugin.getDayCardManager();
        if (dayCardManager == null) {
            player.sendMessage(Lang.t(player, "§c天卡管理器未初始化！", "§cDay card manager is not initialized!"));
            return;
        }
        boolean success = dayCardManager.cancelDayCard(targetUUID);
        if (success) {
            player.sendMessage(Lang.t(player, "§a成功取消玩家 " + targetName + " 的天卡！", "§aCancelled player " + targetName + "'s day card!"));
        } else {
            player.sendMessage(Lang.t(player, "§c取消天卡失败！", "§cFailed to cancel day card!"));
        }
    }
    /** 处理查询天卡信息命令 */
    private void handleCardInfo(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(Lang.t(player, "§c用法: /record card info <玩家名/UUID>", "§cUsage: /record card info <player/UUID>"));
            return;
        }
        String targetName = args[2];
        UUID targetUUID = resolveUUID(targetName);
        if (targetUUID == null) {
            player.sendMessage(Lang.t(player, "§c找不到玩家: " + targetName, "§cPlayer not found: " + targetName));
            return;
        }
        DayCardManager dayCardManager = plugin.getDayCardManager();
        if (dayCardManager == null) {
            player.sendMessage(Lang.t(player, "§c天卡管理器未初始化！", "§cDay card manager is not initialized!"));
            return;
        }
        int remainingDays = dayCardManager.getRemainingDays(targetUUID);
        int balance = balanceManager.getBalance(targetUUID);
        boolean hasDayCard = dayCardManager.hasValidDayCard(targetUUID);
        player.sendMessage(Lang.t(player, "§e===== 玩家 " + targetName + " 的信息 =====", "§e===== Info of player " + targetName + " ====="));
        player.sendMessage(Lang.t(player, "§b天卡状态: " + (hasDayCard ? "§a有效" : "§c无"), "§bDay card status: " + (hasDayCard ? "§aActive" : "§cNone")));
        if (hasDayCard) {
            player.sendMessage(Lang.t(player, "§b天卡剩余: §e" + remainingDays + " §b天", "§bDay card remaining: §e" + remainingDays + " §bdays"));
        }
        player.sendMessage(Lang.t(player, "§e余额: §6" + balance + " §e分钟", "§eBalance: §6" + balance + " §emin"));
    }
    /** 解析玩家名或UUID */
    private UUID resolveUUID(String nameOrUUID) {
        try {
            return UUID.fromString(nameOrUUID);
        } catch (IllegalArgumentException e) {
            Player player = Bukkit.getPlayer(nameOrUUID);
            if (player != null) {
                return player.getUniqueId();
            }
        }
        return null;
    }
}