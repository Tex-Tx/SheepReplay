package com.tex.sheepreplay;
import com.tex.sheepreplay.gui.EditSegmentsGUI;
import com.tex.sheepreplay.gui.ShareReplayGUI;
import com.tex.sheepreplay.model.ReplayMetadata;
import com.tex.sheepreplay.packet.ProtocolLibPacketService;
import com.tex.sheepreplay.recorder.*;
import com.tex.sheepreplay.replay.*;
import com.tex.sheepreplay.report.ReportCommandListener;
import com.tex.sheepreplay.util.SkinCache;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import com.tex.sheepreplay.billing.BalanceManager;
import com.tex.sheepreplay.billing.BillingRecordManager;
import com.tex.sheepreplay.billing.DayCardManager;
import com.tex.sheepreplay.billing.RecordCommand;
import com.tex.sheepreplay.billing.RecordGUI;
import com.tex.sheepreplay.editing.EditManager;
import com.tex.sheepreplay.editing.RemarkManager;
import com.tex.sheepreplay.database.DatabaseManager;
import com.tex.sheepreplay.gui.ReplayGUI;
import com.tex.sheepreplay.integration.IntegrationManager;
import com.tex.sheepreplay.network.Channel;
import com.tex.sheepreplay.network.ChannelListener;
import com.tex.sheepreplay.packet.NMSPacketService;
import com.tex.sheepreplay.packet.PacketService;
import com.tex.sheepreplay.recorder.SoundPacketListener;
import com.tex.sheepreplay.report.ReportRecordManager;
import com.tex.sheepreplay.api.SheepReplayAPI;
import com.tex.sheepreplay.replay.ReplayManager;
import com.tex.sheepreplay.replay.WorldProtectionListener;
import com.tex.sheepreplay.storage.FileStorageManager;
import com.tex.sheepreplay.storage.StorageManager;
import com.tex.sheepreplay.update.AutoUpdateManager;
import com.tex.sheepreplay.util.Lang;
import com.tex.sheepreplay.util.PendingPlayFile;
import com.tex.sheepreplay.world.WorldManager;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import java.util.UUID;
// import org.bukkit.player.PlayerCommandPreprocessEvent; 676767
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
/** 插件主类 */
public final class SheepReplay extends JavaPlugin implements org.bukkit.event.Listener {
    private PluginConfig pluginConfig;
    private RecordingManager recordingManager;
    private ReplayManager replayManager;
    private StorageManager storageManager;
    private WorldManager worldManager;
    private ReplayGUI replayGUI;
    private ShareReplayGUI shareReplayGUI;
    private IntegrationManager integrationManager;
    private RecordingListener recordingListener;
    private PacketService packetService;
    private ReplayControls replayControls;
    private DatabaseManager databaseManager;
    private BalanceManager balanceManager;
    private DayCardManager dayCardManager;
    private BillingRecordManager billingRecordManager;
    private RecordGUI recordGUI;
    private RecordCommand recordCommand;
    private InvCommand invCommand;
    private ReportRecordManager reportRecordManager;
    private PlayerSelectGUI playerSelectGUI;
    private SheepReplayAPI api;
    private GlobalGameConfig globalGameConfig;
    private AutoUpdateManager autoUpdateManager;
    private final SkinCache skinCache = new SkinCache();
    private EditManager editManager;
    private RemarkManager remarkManager;
    private EditSegmentsGUI editSegmentsGUI;
    private ReplayMoreGUI replayMoreGUI;
    /** 启用插件并初始化组件 */
    @Override
    public void onEnable() {
        pluginConfig = new PluginConfig(this);
        pluginConfig.reloadConfig();
        Lang.init(this);
        globalGameConfig = new GlobalGameConfig(this);
        api = SheepReplayAPI.create(this);
        PluginConfig.PluginMode mode = pluginConfig.getMode();
        getLogger().warning("SheepReplay回放插件 By Tex_Tx");
        getLogger().info("SheepReplay v" + getDescription().getVersion() + " 已启用!");
        getLogger().info("插件模式: " + mode);
        storageManager = new FileStorageManager();
        storageManager.init(this);
        getLogger().info("存储路径: " + pluginConfig.getStoragePath());
        RecordingTask.cleanupAllBlockFiles(this);
        initPacketService();
        String packetMode = packetService.isProtocolLibAvailable() ? "ProtocolLib模式" : "NMS反射模式";
        getLogger().info("数据包服务: " + packetMode);
        getServer().getPluginManager().registerEvents(this, this);
        try {
            databaseManager = new DatabaseManager(this);
            databaseManager.connect();
            balanceManager = new BalanceManager(this, databaseManager);
            dayCardManager = new DayCardManager(this);
            billingRecordManager = new BillingRecordManager(this, balanceManager, dayCardManager);
            recordGUI = new RecordGUI(this, balanceManager);
            recordCommand = new RecordCommand(this, balanceManager);
            getCommand("record").setExecutor(recordCommand);
            startBalanceUpdateTask();
        } catch (NoClassDefFoundError e) {
            getLogger().warning("数据库依赖不可用(HikariCP)，数据库功能已禁用");
            databaseManager = null;
        }
        if (mode == PluginConfig.PluginMode.RECORD) {
            initRecordMode();
        } else {
            initWatchMode();
        }
        autoUpdateManager = new AutoUpdateManager(this);
        autoUpdateManager.onEnable();
    }
    /** 初始化录制模式组件 */
    private void initRecordMode() {
        recordingManager = new RecordingManager(this);
        worldManager = new WorldManager(this);
        integrationManager = new IntegrationManager(this);
        integrationManager.loadIntegrations();
        integrationManager.setupEventListeners();
        recordingListener = new RecordingListener(this);
        getServer().getPluginManager().registerEvents(recordingListener, this);
        AttackDistanceListener attackDistanceListener = new AttackDistanceListener(this);
        getServer().getPluginManager().registerEvents(attackDistanceListener, this);
        BlockPlaceListener blockPlaceListener = new BlockPlaceListener(this);
        getServer().getPluginManager().registerEvents(blockPlaceListener, this);
        if (packetService.isProtocolLibAvailable()) {
            ParticlePacketListener particleListener = new ParticlePacketListener(this);
            particleListener.register();
            SoundPacketListener soundListener = new SoundPacketListener(this);
            soundListener.register();
            BlockBreakPacketListener blockBreakListener = new BlockBreakPacketListener(this);
            blockBreakListener.register();
            BlockChangePacketListener blockChangeListener = new BlockChangePacketListener(this);
            blockChangeListener.register();
        }
        String integrationMode = integrationManager.isBedwarsRelAvailable() ? "附属模式 (BedwarsRel)" : "独立模式";
        getLogger().info("集成模式: " + integrationMode);
        getLogger().info("注意: 回放功能已禁用 (RECORD模式)");
        reportRecordManager = new ReportRecordManager(this);
        reportRecordManager.init();
        getServer().getPluginManager().registerEvents(new ReportCommandListener(this), this);
    }
    /** 初始化观看模式组件 */
    private void initWatchMode() {
        replayManager = new ReplayManager(this);
        worldManager = new WorldManager(this);
        remarkManager = new RemarkManager(this);
        editManager = new EditManager(this);
        editSegmentsGUI = new EditSegmentsGUI(this);
        replayGUI = new ReplayGUI(this);
        shareReplayGUI = new ShareReplayGUI(this);
        getServer().getPluginManager().registerEvents(shareReplayGUI, this);
        replayControls = new ReplayControls(this);
        invCommand = new InvCommand(this);
        playerSelectGUI = new PlayerSelectGUI(this);
        new PlayerListGUI(this);
        replayMoreGUI = new ReplayMoreGUI(this);
        getServer().getPluginManager().registerEvents(replayGUI, this);
        replayGUI.startAutoRefresh();
        getServer().getPluginManager().registerEvents(replayControls, this);
        WorldProtectionListener protectionListener = new WorldProtectionListener(this);
        getServer().getPluginManager().registerEvents(protectionListener, this);
        storageManager.scanReplays();
        getServer().getMessenger().registerOutgoingPluginChannel(this, Channel.NAME);
        getServer().getMessenger().registerIncomingPluginChannel(this, Channel.NAME, new ChannelListener(this));
        getServer().getScheduler().runTaskTimerAsynchronously(this, PendingPlayFile::cleanupExpired, 1200L, 1200L);
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (replayControls != null) {
                replayControls.safetyScan();
            }
        }, 60L, 40L);
        initRecordingInfrastructure();
        getLogger().info("注意: 世界录制功能已禁用 (WATCH模式)");
    }
    /** 观看模式下仍需录制管理器（计费录制/举报录制等功能会引用），但不做世界自动录制 */
    private void initRecordingInfrastructure() {
        recordingManager = new RecordingManager(this);
        recordingListener = new RecordingListener(this);
        getServer().getPluginManager().registerEvents(recordingListener, this);
    }
    /** 禁用插件并清理资源 */
    @Override
    public void onDisable() {
        if (recordingManager != null) {
            recordingManager.cancelAllRecordings();
        }
        if (reportRecordManager != null) {
            reportRecordManager.shutdown();
        }
        if (replayManager != null) {
            replayManager.cleanupAll();
        }
        if (autoUpdateManager != null) {
            autoUpdateManager.onDisable();
        }
        if (databaseManager != null) {
            databaseManager.disconnect();
        }
        try {
            getServer().getMessenger().unregisterOutgoingPluginChannel(this, Channel.NAME);
            getServer().getMessenger().unregisterIncomingPluginChannel(this, Channel.NAME);
        } catch (Exception ignored) {
        }
        Lang.save();
        pluginConfig.saveConfig();
        getLogger().info("SheepReplay v" + getDescription().getVersion() + " 已禁用!");
    }
    /** 是否为录制模式 */
    public boolean isRecordMode() {
        return pluginConfig.getMode() == PluginConfig.PluginMode.RECORD;
    }
    /** 玩家加入服务器事件 */
    @org.bukkit.event.EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        getServer().getScheduler().runTaskLater(this, () -> {
            if (player.isOnline() && replayControls != null) {
                replayControls.safetyCleanupOnJoin(player);
            }
        }, 40L);
        if (isRecordMode() && pluginConfig.isBillingRecordingEnabled()) {
            getServer().getScheduler().runTaskLater(this, () -> {
                boolean en = Lang.isEnglish(player);
                player.sendMessage("§e========================================");
                player.sendMessage(en
                        ? "§bThis server supports §6billing recording §bfeature!"
                        : "§b本服务器支持 §6计费录制 §b功能！");
                player.sendMessage(en
                        ? "§7Use §a/record §7to open the recording GUI"
                        : "§7使用 §a/record §7打开录制界面");
                player.sendMessage(en
                        ? "§7You can record and replay your games"
                        : "§7可以录制并回放你的游戏过程");
                player.sendMessage("§e========================================");
            }, 20L); 
        }
        if (!isWatchMode()) {
            return;
        }
        org.bukkit.Location spawnLoc = new org.bukkit.Location(
                player.getWorld(), -46, 64, 190);
        player.teleport(spawnLoc);
        if (replayManager != null) {
            getServer().getScheduler().runTask(this, () -> {
                if (player.isOnline() && replayManager != null) {
                    replayManager.hidePlayerFromAllReplayViewers(player);
                }
            });
        }
        getServer().getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline()) {
                getLogger().info("[跨服] 玩家 " + player.getName() + " 进入后已离线，跳过回放加载");
                return;
            }
            String pending = PendingPlayFile.readAndRemove(player.getUniqueId().toString());
            if (pending != null) {
                getLogger().info("[跨服] 玩家 " + player.getName() + " 有待播放回放(共享文件): " + pending + "，开始加载");
                if (replayManager != null) {
                    replayManager.playReplay(player, pending);
                }
                return;
            }
            getLogger().info("[跨服] 玩家 " + player.getName() + " 已进入回放服，发送 getpending 请求");
            Channel.sendGetPending(this, player);
        }, 40L);
    }
    /** 玩家退出服务器事件 */
    @org.bukkit.event.EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (billingRecordManager != null) {
            billingRecordManager.stopRecordingOnQuit(event.getPlayer().getUniqueId());
        }
        if (replayGUI != null) {
            replayGUI.clearPlayerState(event.getPlayer().getUniqueId());
        }
        if (replayManager != null) {
            if (replayManager.isReplaying(event.getPlayer())) {
                getReplayControls().cleanupOnQuit(event.getPlayer());
            }
            replayManager.clearPendingReplay(event.getPlayer().getUniqueId());
        }
    }
    /** 玩家移动事件 */
    @org.bukkit.event.EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        if (billingRecordManager != null) {
            billingRecordManager.onPlayerMove(event.getPlayer());
        }
    }
    /** 实体受伤事件 */
    @org.bukkit.event.EventHandler
    public void onEntityDamage(org.bukkit.event.entity.EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        if (replayManager != null && replayManager.isReplaying(player)) {
            event.setCancelled(true);
        }
    }
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        String message = event.getMessage();
        String lowerMessage = message.toLowerCase();
        if (lowerMessage.startsWith("/record ") || lowerMessage.equals("/record") || lowerMessage.startsWith("/record:")) {
            if (recordCommand == null) return;
            Player player = event.getPlayer();
            String[] parts = message.split(" ");
            String[] args = parts.length > 1 ? java.util.Arrays.copyOfRange(parts, 1, parts.length) : new String[0];
            org.bukkit.command.Command cmd = getCommand("record");
            if (cmd != null) {
                recordCommand.onCommand(player, cmd, "record", args);
                event.setCancelled(true);
            }
        }
    }
    /** 是否为观看模式 */
    public boolean isWatchMode() {
        return pluginConfig.getMode() == PluginConfig.PluginMode.WATCH;
    }
    /** 处理插件命令入口 */
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("inv")) {
            if (!(sender instanceof Player)) {
                sender.sendMessage("§c只有玩家可以使用此命令!");
                return true;
            }
            Player player = (Player) sender;
            if (args.length == 0) {
                player.sendMessage(Lang.t(player, "§c用法: /inv <玩家ID>", "§cUsage: /inv <player ID>"));
                return true;
            }
            if (invCommand == null) {
                player.sendMessage(Lang.t(player, "§c背包查看功能未启用!", "§cInventory view feature is not enabled!"));
                return true;
            }
            String targetName = args[0];
            invCommand.openInventoryGUI(player, targetName);
            return true;
        }
        if (command.getName().equalsIgnoreCase("replay")) {
            if (isRecordMode()) {
                sender.sendMessage(Lang.t(sender, "§c回放功能已禁用! 当前为录制模式(RECORD)",
                        "§cReplay is disabled! Current mode is RECORD"));
                return true;
            }
            if (!(sender instanceof Player)) {
                sender.sendMessage(Lang.t(sender, "§c只有玩家可以使用回放命令!", "§cOnly players can use replay commands!"));
                return true;
            }
            Player player = (Player) sender;
            if (args.length >= 3 && args[0].equalsIgnoreCase("share")) {
                String[] newArgs = new String[args.length];
                newArgs[0] = "share";
                System.arraycopy(args, 1, newArgs, 1, args.length - 1);
                handleShareCommand(sender, newArgs);
                return true;
            }
            if (args.length >= 1 && args[0].equalsIgnoreCase("play")) {
                handlePlayCommand(sender, args);
                return true;
            }
            if (args.length >= 2 && args[0].equalsIgnoreCase("accept")) {
                handleAcceptCommand(sender, args);
                return true;
            }
            if (args.length >= 2 && args[0].equalsIgnoreCase("decline")) {
                handleDeclineCommand(sender, args);
                return true;
            }
            replayGUI.openReplayList(player);
            return true;
        }
        if (command.getName().equalsIgnoreCase("replays")) {
            if (isRecordMode()) {
                sender.sendMessage(Lang.t(sender, "§c回放功能已禁用! 当前为录制模式(RECORD)",
                        "§cReplay is disabled! Current mode is RECORD"));
                return true;
            }
            if (!(sender instanceof Player)) {
                sender.sendMessage(Lang.t(sender, "§c只有玩家可以使用回放命令!", "§cOnly players can use replay commands!"));
                return true;
            }
            Player player = (Player) sender;
            if (!player.isOp() && !player.hasPermission("SheepReplay.admin")) {
                player.sendMessage(Lang.t(player, "§c你没有权限使用此命令!", "§cYou don't have permission!"));
                return true;
            }
            replayGUI.openAdminReplayList(player);
            return true;
        }
        if (command.getName().equalsIgnoreCase("hytr")) {
            if (!sender.isOp() && !(args.length > 0 && (args[0].equalsIgnoreCase("share") 
                    || args[0].equalsIgnoreCase("accept") || args[0].equalsIgnoreCase("decline")))) {
                sender.sendMessage("§aSheepReplay §7| §cBy Tex_Tx");
                return true;
            }
            if (args.length == 0) {
                sender.sendMessage("§eSheepReplay §7v" + getDescription().getVersion());
                sender.sendMessage(Lang.t(sender, "§7当前模式: §e" + pluginConfig.getMode(),
                        "§7Current mode: §e" + pluginConfig.getMode()));
                sender.sendMessage(Lang.t(sender, "§7命令列表:", "§7Command list:"));
                if (isRecordMode()) {
                    sender.sendMessage(Lang.t(sender, "§e/hytr start <地图名> [模式名] §7- 开始录制当前世界",
                            "§e/hytr start <map> [mode] §7- Start recording the current world"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr stop §7- 停止所有录制", "§e/hytr stop §7- Stop all recordings"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr stop <world> §7- 停止指定世界的录制",
                            "§e/hytr stop <world> §7- Stop recording the specified world"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr list §7- 列出回放", "§e/hytr list §7- List replays"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr delete <name> §7- 删除回放", "§e/hytr delete <name> §7- Delete a replay"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr reload §7- 重新加载配置", "§e/hytr reload §7- Reload config"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr lang §7- 切换中/英文显示", "§e/hytr lang §7- Toggle language"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr report <on|off|status> §7- 开启/关闭/report 举报命令监听",
                            "§e/hytr report <on|off|status> §7- Enable/disable /report command listener"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr update <check|enable|disable|status> §7- 自动更新管理",
                            "§e/hytr update <check|enable|disable|status> §7- Auto-update management"));
                } else {
                    sender.sendMessage(Lang.t(sender, "§e/hytr play <name> §7- 播放回放", "§e/hytr play <name> §7- Play a replay"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr pause §7- 暂停回放", "§e/hytr pause §7- Pause replay"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr resume §7- 继续回放", "§e/hytr resume §7- Resume replay"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr stopreplay §7- 停止回放", "§e/hytr stopreplay §7- Stop replay"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr speed <1-10> §7- 设置回放速度", "§e/hytr speed <1-10> §7- Set replay speed"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr list §7- 列出回放", "§e/hytr list §7- List replays"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr delete <name> §7- 删除回放", "§e/hytr delete <name> §7- Delete a replay"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr reload §7- 重新加载配置", "§e/hytr reload §7- Reload config"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr lang §7- 切换中/英文显示", "§e/hytr lang §7- Toggle language"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr share <name> <player> §7- 分享回放给玩家",
                            "§e/hytr share <name> <player> §7- Share a replay to a player"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr debug <on|off> §7- 开启/关闭攻击距离调试",
                            "§e/hytr debug <on|off> §7- Toggle attack distance debug"));
                    sender.sendMessage(Lang.t(sender, "§e/hytr update <check|enable|disable|status> §7- 自动更新管理",
                            "§e/hytr update <check|enable|disable|status> §7- Auto-update management"));
                    sender.sendMessage(Lang.t(sender, "§e/replay §7- 打开回放选择GUI", "§e/replay §7- Open replay selection GUI"));
                    sender.sendMessage(Lang.t(sender, "§e/replay share <name> <player> §7- 分享回放给玩家",
                        "§e/replay share <name> <player> §7- Share a replay to a player"));
                }
                return true;
            }
            switch (args[0].toLowerCase()) {
                case "start":
                    handleStartCommand(sender, args);
                    break;
                case "stop":
                    handleStopCommand(sender, args);
                    break;
                case "play":
                    handlePlayCommand(sender, args);
                    break;
                case "pause":
                    handlePauseCommand(sender);
                    break;
                case "resume":
                    handleResumeCommand(sender);
                    break;
                case "stopreplay":
                    handleStopReplayCommand(sender);
                    break;
                case "speed":
                    handleSpeedCommand(sender, args);
                    break;
                case "list":
                    handleListCommand(sender);
                    break;
                case "delete":
                    handleDeleteCommand(sender, args);
                    break;
                case "reload":
                    handleReloadCommand(sender);
                    break;
                case "share":
                    handleShareCommand(sender, args);
                    break;
                case "debug":
                    handleDebugCommand(sender, args);
                    break;
                case "report":
                    handleReportToggleCommand(sender, args);
                    break;
                case "lang":
                    handleLangCommand(sender);
                    break;
                case "update":
                    handleUpdateCommand(sender, args);
                    break;
                case "accept":
                    handleAcceptCommand(sender, args);
                    break;
                case "decline":
                    handleDeclineCommand(sender, args);
                    break;
                default:
                    sender.sendMessage(Lang.t(sender, "§c未知命令! 使用 /hytr 查看帮助。",
                            "§cUnknown command! Use /hytr for help."));
            }
            return true;
        }
        return false;
    }
    /** 处理开始录制命令 */
    private void handleStartCommand(CommandSender sender, String[] args) {
        if (isWatchMode()) {
            sender.sendMessage(Lang.t(sender, "§c录制功能已禁用! 当前为观看模式(WATCH)",
                    "§cRecording is disabled! Current mode is WATCH"));
            return;
        }
        if (!sender.hasPermission("SheepReplay.record")) {
            sender.sendMessage(Lang.t(sender, "§c你没有录制的权限!", "§cYou do not have permission to record!"));
            return;
        }
        World targetWorld;
        String displayName = null;
        String modeName = null;
        if (args.length == 1) {
            if (sender instanceof Player) {
                targetWorld = ((Player) sender).getWorld();
            } else {
                targetWorld = Bukkit.getWorld(pluginConfig.getDefaultRecordingWorld());
                if (targetWorld == null) {
                    sender.sendMessage(Lang.t(sender, "§c默认录制世界不存在: " + pluginConfig.getDefaultRecordingWorld(),
                            "§cDefault recording world not found: " + pluginConfig.getDefaultRecordingWorld()));
                    return;
                }
            }
        } else {
            displayName = args[1];
            if (sender instanceof Player) {
                targetWorld = ((Player) sender).getWorld();
            } else {
                targetWorld = Bukkit.getWorld(args[1]);
                if (targetWorld == null) {
                    targetWorld = Bukkit.getWorld(pluginConfig.getDefaultRecordingWorld());
                }
                if (targetWorld == null) {
                    sender.sendMessage(Lang.t(sender, "§c找不到世界: " + args[1],
                            "§cWorld not found: " + args[1]));
                    return;
                }
            }
            if (args.length >= 3) {
                modeName = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
            }
        }
        if (recordingManager.startRecording(targetWorld, true, displayName, "custom", modeName)) {
            boolean en = sender instanceof Player && Lang.isEnglish((Player) sender);
            String message;
            if (en) {
                message = "§aStarted recording world §e" + targetWorld.getName() + " §a(with world snapshot)!";
                if (displayName != null) {
                    message += " Map: §e" + displayName;
                }
                if (modeName != null) {
                    message += " §aMode: §e" + modeName;
                }
            } else {
                message = "§a已开始录制世界 §e" + targetWorld.getName() + " §a(包含地图快照)! ";
                if (displayName != null) {
                    message += "地图名: §e" + displayName;
                }
                if (modeName != null) {
                    message += " §a模式: §e" + modeName;
                }
            }
            sender.sendMessage(message);
        } else {
            sender.sendMessage(Lang.t(sender, "§c录制失败! 可能已有录制正在进行中。",
                    "§cRecording failed! A recording may already be in progress."));
        }
    }
    /** 处理语言切换命令 */
    private void handleLangCommand(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c只有玩家可以使用此命令!");
            return;
        }
        Player player = (Player) sender;
        Lang.toggleLanguage(player);
        boolean en = Lang.isEnglish(player);
        player.sendMessage(en
                ? "§aLanguage switched: §e" + Lang.langName(player)
                : "§a已切换语言: §e" + Lang.langName(player));
        if (getReplayManager().isReplaying(player)) {
            ReplayInstance instance = getReplayManager().getInstanceForPlayer(player);
            if (instance != null) {
                instance.refreshLanguageForViewer(player);
            }
        }
    }
    /** 处理自动更新命令 */
    private void handleUpdateCommand(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Lang.t(sender,
                    "§e/hytr update check §7- 手动检查更新",
                    "§e/hytr update check §7- Check for updates manually"));
            sender.sendMessage(Lang.t(sender,
                    "§e/hytr update enable §7- 启用自动更新",
                    "§e/hytr update enable §7- Enable auto-update"));
            sender.sendMessage(Lang.t(sender,
                    "§e/hytr update disable §7- 禁用自动更新",
                    "§e/hytr update disable §7- Disable auto-update"));
            sender.sendMessage(Lang.t(sender,
                    "§e/hytr update status §7- 查看更新状态",
                    "§e/hytr update status §7- View update status"));
            return;
        }
        if (autoUpdateManager == null) {
            sender.sendMessage(Lang.t(sender, "§c自动更新管理器未初始化!", "§cAutoUpdateManager not initialized!"));
            return;
        }
        switch (args[1].toLowerCase()) {
            case "check":
                autoUpdateManager.checkCommand(sender);
                break;
            case "enable":
                autoUpdateManager.enableCommand(sender);
                break;
            case "disable":
                autoUpdateManager.disableCommand(sender);
                break;
            case "status":
                autoUpdateManager.statusCommand(sender);
                break;
            default:
                sender.sendMessage(Lang.t(sender,
                        "§c未知参数! 使用 /hytr update 查看帮助。",
                        "§cUnknown argument! Use /hytr update for help."));
        }
    }
    /** 处理接受邀请命令 */
    private void handleAcceptCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c只有玩家可以使用此命令!");
            return;
        }
        Player player = (Player) sender;
        if (shareReplayGUI != null) {
            shareReplayGUI.acceptInvite(player);
        }
    }
    /** 处理拒绝邀请命令 */
    private void handleDeclineCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c只有玩家可以使用此命令!");
            return;
        }
        Player player = (Player) sender;
        if (shareReplayGUI != null) {
            shareReplayGUI.declineInvite(player);
        }
    }
    /** 处理停止录制命令 */
    private void handleStopCommand(CommandSender sender, String[] args) {
        if (isWatchMode()) {
            sender.sendMessage(Lang.t(sender, "§c录制功能已禁用! 当前为观看模式(WATCH)",
                    "§cRecording is disabled! Current mode is WATCH"));
            return;
        }
        if (!sender.hasPermission("SheepReplay.record")) {
            sender.sendMessage(Lang.t(sender, "§c你没有停止录制的权限!", "§cYou do not have permission to stop recordings!"));
            return;
        }
        if (args.length > 1) {
            String worldName = args[1];
            if (recordingManager.stopRecording(worldName)) {
                sender.sendMessage(Lang.t(sender, "§a世界 §e" + worldName + " §a的录制已停止并保存!",
                        "§aRecording of world §e" + worldName + " §astopped and saved!"));
            } else {
                sender.sendMessage(Lang.t(sender, "§c世界 §e" + worldName + " §c没有正在进行的录制!",
                        "§cNo active recording in world §e" + worldName + "§c!"));
            }
        } else {
            if (recordingManager.stopRecording()) {
                sender.sendMessage(Lang.t(sender, "§a所有录制已停止并保存!", "§aAll recordings stopped and saved!"));
            } else {
                sender.sendMessage(Lang.t(sender, "§c没有正在进行的录制!", "§cNo active recordings!"));
            }
        }
    }
    /** 处理播放回放命令 */
    private void handlePlayCommand(CommandSender sender, String[] args) {
        if (isRecordMode()) {
            sender.sendMessage(Lang.t(sender, "§c回放功能已禁用! 当前为录制模式(RECORD)",
                    "§cReplay is disabled! Current mode is RECORD"));
            return;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage(Lang.t(sender, "§c只有玩家可以播放回放!", "§cOnly players can play replays!"));
            return;
        }
        Player player = (Player) sender;
        if (args.length < 2) {
            replayGUI.openReplayList(player);
            return;
        }
        String name = args[1];
        if (name.startsWith("report_") && !player.isOp() && !player.hasPermission("SheepReplay.admin")) {
            sender.sendMessage(Lang.t(sender, "§c举报录制只有管理员可以查看!", "§cOnly admins can view report replays!"));
            return;
        }
        replayManager.playReplay(player, name);
    }
    /** 处理暂停回放命令 */
    private void handlePauseCommand(CommandSender sender) {
        if (isRecordMode()) {
            sender.sendMessage(Lang.t(sender, "§c回放功能已禁用! 当前为录制模式(RECORD)",
                    "§cReplay is disabled! Current mode is RECORD"));
            return;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage(Lang.t(sender, "§c只有玩家可以暂停回放!", "§cOnly players can pause replays!"));
            return;
        }
        Player player = (Player) sender;
        if (replayManager.isReplaying(player)) {
            replayManager.pauseReplay(player);
            sender.sendMessage(Lang.t(sender, "§a回放已暂停!", "§aReplay paused!"));
        } else {
            sender.sendMessage(Lang.t(sender, "§c你没有在观看回放!", "§cYou are not watching a replay!"));
        }
    }
    /** 处理继续回放命令 */
    private void handleResumeCommand(CommandSender sender) {
        if (isRecordMode()) {
            sender.sendMessage(Lang.t(sender, "§c回放功能已禁用! 当前为录制模式(RECORD)",
                    "§cReplay is disabled! Current mode is RECORD"));
            return;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage(Lang.t(sender, "§c只有玩家可以继续回放!", "§cOnly players can resume replays!"));
            return;
        }
        Player player = (Player) sender;
        if (replayManager.isReplaying(player)) {
            replayManager.resumeReplay(player);
            sender.sendMessage(Lang.t(sender, "§a回放已继续!", "§aReplay resumed!"));
        } else {
            sender.sendMessage(Lang.t(sender, "§c你没有在观看暂停的回放!", "§cYou are not watching a paused replay!"));
        }
    }
    /** 处理停止回放命令 */
    private void handleStopReplayCommand(CommandSender sender) {
        if (isRecordMode()) {
            sender.sendMessage(Lang.t(sender, "§c回放功能已禁用! 当前为录制模式(RECORD)",
                    "§cReplay is disabled! Current mode is RECORD"));
            return;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage(Lang.t(sender, "§c只有玩家可以停止回放!", "§cOnly players can stop replays!"));
            return;
        }
        Player player = (Player) sender;
        if (replayManager.isReplaying(player)) {
            replayManager.stopReplay(player);
            sender.sendMessage(Lang.t(sender, "§a回放已停止!", "§aReplay stopped!"));
        } else {
            sender.sendMessage(Lang.t(sender, "§c你没有在观看回放!", "§cYou are not watching a replay!"));
        }
    }
    /** 处理回放速度命令 */
    private void handleSpeedCommand(CommandSender sender, String[] args) {
        if (isRecordMode()) {
            sender.sendMessage(Lang.t(sender, "§c回放功能已禁用! 当前为录制模式(RECORD)",
                    "§cReplay is disabled! Current mode is RECORD"));
            return;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage(Lang.t(sender, "§c只有玩家可以更改回放速度!", "§cOnly players can change replay speed!"));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Lang.t(sender, "§c使用方法: /hytr speed <1-10>", "§cUsage: /hytr speed <1-10>"));
            return;
        }
        Player player = (Player) sender;
        try {
            int speed = Integer.parseInt(args[1]);
            if (speed < 1 || speed > 10) {
                sender.sendMessage(Lang.t(sender, "§c速度必须在1到10之间!", "§cSpeed must be between 1 and 10!"));
                return;
            }
            replayManager.setSpeed(player, speed);
            sender.sendMessage(Lang.t(sender, "§a回放速度已设置为 §e" + speed + "x§a!",
                    "§aReplay speed set to §e" + speed + "x§a!"));
        } catch (NumberFormatException e) {
            sender.sendMessage(Lang.t(sender, "§c无效的速度! 使用方法: /hytr speed <1-10>",
                    "§cInvalid speed! Usage: /hytr speed <1-10>"));
        }
    }
    /** 处理列出回放命令 */
    private void handleListCommand(CommandSender sender) {
        if (!sender.hasPermission("SheepReplay.list")) {
            sender.sendMessage(Lang.t(sender, "§c你没有列出回放的权限!", "§cYou do not have permission to list replays!"));
            return;
        }
        sender.sendMessage(Lang.t(sender, "§e--- 回放列表 ---", "§e--- Replay list ---"));
        boolean isAdmin = sender instanceof Player
                && (((Player) sender).isOp() || ((Player) sender).hasPermission("SheepReplay.admin"));
        for (ReplayMetadata metadata : storageManager.listReplays()) {
            if (metadata.getName() != null && metadata.getName().startsWith("report_") && !isAdmin) {
                continue;
            }
            sender.sendMessage("§7- §e" + metadata.getName());
        }
    }
    /** 处理删除回放命令 */
    private void handleDeleteCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("SheepReplay.delete")) {
            sender.sendMessage(Lang.t(sender, "§c你没有删除回放的权限!", "§cYou do not have permission to delete replays!"));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Lang.t(sender, "§c使用方法: /hytr delete <name>", "§cUsage: /hytr delete <name>"));
            return;
        }
        String name = args[1];
        if (storageManager.deleteReplay(name)) {
            sender.sendMessage(Lang.t(sender, "§a已删除回放: " + name, "§aReplay deleted: " + name));
        } else {
            sender.sendMessage(Lang.t(sender, "§c回放不存在!", "§cReplay not found!"));
        }
    }
    /** 处理重载配置命令 */
    private void handleReloadCommand(CommandSender sender) {
        if (!sender.hasPermission("SheepReplay.reload")) {
            sender.sendMessage(Lang.t(sender, "§c你没有重新加载配置的权限!", "§cYou do not have permission to reload the config!"));
            return;
        }
        pluginConfig.reloadConfig();
        if (globalGameConfig != null) {
            globalGameConfig.reload();
        }
        if (isWatchMode()) {
            storageManager.scanReplays();
            sender.sendMessage(Lang.t(sender, "§a配置已重新加载!", "§aConfig reloaded!"));
            sender.sendMessage(Lang.t(sender, "§a回放列表已更新!", "§aReplay list updated!"));
        } else {
            sender.sendMessage(Lang.t(sender, "§a配置已重新加载!", "§aConfig reloaded!"));
        }
    }
    /** 处理分享回放命令 */
    private void handleShareCommand(CommandSender sender, String[] args) {
        if (isRecordMode()) {
            sender.sendMessage(Lang.t(sender, "§c回放功能已禁用! 当前为录制模式(RECORD)",
                    "§cReplay is disabled! Current mode is RECORD"));
            return;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage(Lang.t(sender, "§c只有玩家可以分享回放!", "§cOnly players can share replays!"));
            return;
        }
        if (!sender.hasPermission("SheepReplay.share")) {
            sender.sendMessage(Lang.t(sender, "§c你没有分享回放的权限!", "§cYou do not have permission to share replays!"));
            return;
        }
        if (args.length < 3) {
            sender.sendMessage(Lang.t(sender, "§c使用方法: /replay share <回放名称> <玩家名称>",
                    "§cUsage: /replay share <replay name> <player name>"));
            return;
        }
        String replayName = args[1];
        String targetPlayerName = args[2];
        boolean replayExists = false;
        for (ReplayMetadata metadata : storageManager.listReplays()) {
            if (metadata.getName().equals(replayName)) {
                replayExists = true;
                break;
            }
        }
        if (!replayExists) {
            sender.sendMessage(Lang.t(sender, "§c回放不存在: " + replayName, "§cReplay not found: " + replayName));
            return;
        }
        Player targetPlayer = Bukkit.getPlayer(targetPlayerName);
        if (targetPlayer == null) {
            sender.sendMessage(Lang.t(sender, "§c玩家不在线或不存在: " + targetPlayerName,
                    "§cPlayer not online or not found: " + targetPlayerName));
            return;
        }
        Player senderPlayer = (Player) sender;
        String displayName = replayName;
        for (ReplayMetadata metadata : storageManager.listReplays()) {
            if (metadata.getName().equals(replayName) && metadata.getDisplayName() != null) {
                displayName = metadata.getDisplayName();
                break;
            }
        }
        boolean targetEn = Lang.isEnglish(targetPlayer);
        targetPlayer.sendMessage("");
        targetPlayer.sendMessage("§6[SheepReplay]");
        targetPlayer.sendMessage(targetEn
                ? "§e" + senderPlayer.getName() + " §7shared a replay with you:"
                : "§e" + senderPlayer.getName() + " §7向你分享了回放:");
        targetPlayer.sendMessage("§a" + displayName);
        targetPlayer.sendMessage(targetEn
                ? "§7Use §e/hytrgui play " + replayName + " §7to watch"
                : "§7使用命令 §e/hytrgui play " + replayName + " §7观看");
        targetPlayer.sendMessage("");
        sender.sendMessage(Lang.t(sender, "§a已向 §e" + targetPlayer.getName() + " §a发送回放分享!",
                "§aReplay shared to §e" + targetPlayer.getName() + "§a!"));
    }
    /** 获取插件配置 */
    public PluginConfig getPluginConfig() {
        return pluginConfig;
    }
    /** 获取全局玩法配置 */
    public GlobalGameConfig getGlobalGameConfig() {
        return globalGameConfig;
    }
    /** 获取录制管理器 */
    public RecordingManager getRecordingManager() {
        return recordingManager;
    }
    /** 获取录制监听器 */
    public RecordingListener getRecordingListener() {
        return recordingListener;
    }
    /** 获取回放管理器 */
    public ReplayManager getReplayManager() {
        return replayManager;
    }
    /** 获取编辑管理器 */
    public EditManager getEditManager() {
        return editManager;
    }
    /** 获取备注管理器 */
    public RemarkManager getRemarkManager() {
        return remarkManager;
    }
    /** 获取片段编辑界面 */
    public EditSegmentsGUI getEditSegmentsGUI() {
        return editSegmentsGUI;
    }
    /** 获取回放更多界面 */
    public ReplayMoreGUI getReplayMoreGUI() {
        return replayMoreGUI;
    }
    /** 获取回放存储目录 */
    public java.io.File getStorageDir() {
        if (storageManager instanceof FileStorageManager) {
            return ((FileStorageManager) storageManager).getStorageDir();
        }
        return getDataFolder();
    }
    /** 获取存储管理器 */
    public StorageManager getStorageManager() {
        return storageManager;
    }
    /** 获取世界管理器 */
    public WorldManager getWorldManager() {
        return worldManager;
    }
    /** 获取回放列表界面 */
    public ReplayGUI getReplayGUI() {
        return replayGUI;
    }
    /** 获取分享回放界面 */
    public ShareReplayGUI getShareReplayGUI() {
        return shareReplayGUI;
    }
    /** 获取集成管理器 */
    public IntegrationManager getIntegrationManager() {
        return integrationManager;
    }
    /** 获取回放控制器 */
    public ReplayControls getReplayControls() {
        return replayControls;
    }
    /** 获取玩家选择界面 */
    public PlayerSelectGUI getPlayerSelectGUI() {
        return playerSelectGUI;
    }
    /** 初始化数据包服务 */
    private void initPacketService() {
        if (Bukkit.getPluginManager().isPluginEnabled("ProtocolLib")) {
            try {
                Class.forName("com.comphenix.protocol.ProtocolLibrary");
                packetService = new ProtocolLibPacketService();
                getLogger().info("检测到ProtocolLib，使用ProtocolLibPacketService");
            } catch (ClassNotFoundException e) {
                packetService = new NMSPacketService();
                getLogger().info("ProtocolLib不可用，回退到NMSPacketService");
            }
        } else {
            packetService = new NMSPacketService();
            getLogger().info("未检测到ProtocolLib，使用NMSPacketService");
        }
    }
    /** 获取数据包服务 */
    public PacketService getPacketService() {
        return packetService;
    }
    /** 获取计费录制管理器 */
    public BillingRecordManager getBillingRecordManager() {
        return billingRecordManager;
    }
    /** 获取皮肤缓存 */
    public SkinCache getSkinCache() {
        return skinCache;
    }
    /** 获取余额管理器 */
    public BalanceManager getBalanceManager() {
        return balanceManager;
    }
    /** 获取天卡管理器 */
    public DayCardManager getDayCardManager() {
        return dayCardManager;
    }
    /** 获取数据库管理器 */
    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }
    /** 获取录制界面 */
    public RecordGUI getRecordGUI() {
        return recordGUI;
    }
    /** 获取举报录制管理器 */
    public ReportRecordManager getReportRecordManager() {
        return reportRecordManager;
    }
    /** 获取插件API实例 */
    public SheepReplayAPI getAPI() {
        return api;
    }
    /** 处理调试开关命令 */
    private void handleDebugCommand(CommandSender sender, String[] args) {
        if (isRecordMode()) {
            sender.sendMessage(Lang.t(sender, "§c调试功能仅在回放模式可用!",
                    "§cDebug mode is only available in replay mode!"));
            return;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage(Lang.t(sender, "§c只有玩家可以使用此命令!", "§cOnly players can use this command!"));
            return;
        }
        Player admin = (Player) sender;
        if (!admin.hasPermission("SheepReplay.admin") && !admin.hasPermission("SheepReplay.debug")) {
            admin.sendMessage(Lang.t(admin, "§c你没有使用调试功能的权限!", "§cYou do not have permission to use debug mode!"));
            return;
        }
        if (args.length < 2) {
            admin.sendMessage(Lang.t(admin, "§e用法: /hytr debug <on|off>", "§eUsage: /hytr debug <on|off>"));
            admin.sendMessage(Lang.t(admin, "§7开启后会在回放中输出所有玩家的攻击距离信息",
                    "§7Shows all players' attack distance info in replays when on"));
            return;
        }
        if (replayManager == null) {
            admin.sendMessage(Lang.t(admin, "§c当前没有正在进行的回放!", "§cThere is no active replay!"));
            return;
        }
        ReplayInstance instance = replayManager.getInstanceForPlayer(admin);
        if (instance == null) {
            admin.sendMessage(Lang.t(admin, "§c你当前不在回放世界中!", "§cYou are not in a replay world!"));
            return;
        }
        String action = args[1].toLowerCase();
        if (action.equals("on")) {
            instance.setDebugMode(true);
            admin.sendMessage(Lang.t(admin, "§a已开启攻击距离调试模式", "§aAttack distance debug enabled"));
            admin.sendMessage(Lang.t(admin, "§7所有玩家攻击时会在聊天框显示多种距离计算方式",
                    "§7All attack actions will show distance calculations in chat"));
        } else if (action.equals("off")) {
            instance.setDebugMode(false);
            admin.sendMessage(Lang.t(admin, "§a已关闭攻击距离调试模式", "§aAttack distance debug disabled"));
        } else {
            admin.sendMessage(Lang.t(admin, "§c无效的操作! 请使用 on 或 off", "§cInvalid action! Use on or off"));
        }
    }
    /** 处理举报监听开关命令 */
    private void handleReportToggleCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("SheepReplay.admin") && !sender.isOp()) {
            sender.sendMessage(Lang.t(sender, "§c你没有权限!", "§cYou do not have permission!"));
            return;
        }
        if (reportRecordManager == null) {
            sender.sendMessage(Lang.t(sender, "§c举报录制功能不可用（非录制模式）!",
                    "§cReport recording is unavailable (not in RECORD mode)!"));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Lang.t(sender, "§e用法: /hytr report <on|off|status>", "§eUsage: /hytr report <on|off|status>"));
            sender.sendMessage(Lang.t(sender, "§7开启后玩家可使用 /report <玩家名或UUID> 举报玩家，触发检测录制",
                    "§7When on, players can use /report <player or UUID> to report and trigger recording"));
            return;
        }
        switch (args[1].toLowerCase()) {
            case "on":
                reportRecordManager.setReportCommandEnabled(true);
                sender.sendMessage(Lang.t(sender, "§a/report 举报命令监听已开启", "§a/report command listener enabled"));
                break;
            case "off":
                reportRecordManager.setReportCommandEnabled(false);
                sender.sendMessage(Lang.t(sender, "§a/report 举报命令监听已关闭", "§a/report command listener disabled"));
                break;
            case "status":
                sender.sendMessage(Lang.t(sender,
                        "§e/report 监听状态: " + (reportRecordManager.isReportCommandEnabled() ? "§a开启" : "§c关闭"),
                        "§e/report listener status: " + (reportRecordManager.isReportCommandEnabled() ? "§aON" : "§cOFF")));
                break;
            default:
                sender.sendMessage(Lang.t(sender, "§c用法: /hytr report <on|off|status>",
                        "§cUsage: /hytr report <on|off|status>"));
        }
    }
    /** 启动余额定时刷新任务 */
    private void startBalanceUpdateTask() {
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (recordGUI != null) {
                recordGUI.updateAllGUIs();
            }
        }, 100, 100);
    }
    private boolean isVersion1_8 = false;
    /** 加载时检测1.8版本 */
    @Override
    public void onLoad() {
        String version = org.bukkit.Bukkit.getVersion();
        if (version.contains("1.8")) {
            isVersion1_8 = true;
        }
    }
    /** 是否为1.8版本 */
    public boolean isVersion1_8() {
        return isVersion1_8;
    }
}