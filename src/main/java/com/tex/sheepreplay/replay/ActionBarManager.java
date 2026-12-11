package com.tex.sheepreplay.replay;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.util.Lang;
import com.tex.sheepreplay.util.VersionUtil;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** 管理回放进度动作栏显示 */
public class ActionBarManager {
    private final SheepReplay plugin;
    private BukkitRunnable updateTask;
    private ReplayInstance currentInstance;
    private static final int TICKS_PER_SECOND = 20;
    private static Class<?> iChatBaseComponentClass;
    private static Class<?> chatSerializerClass;
    private static Method aMethod;
    private static Class<?> packetClass;
    private static Class<?> craftPlayerClass;
    private static Method getHandleMethod;
    private static Field playerConnectionField;
    private static Method sendPacketMethod;
    private static Class<?> chatMessageTypeClass;
    private static Object gameInfoEnum;
    private static boolean reflectionInitialized = false;
    private static boolean is1_8;
    static {
        try {
            is1_8 = VersionUtil.is1_8();
            iChatBaseComponentClass = VersionUtil.getNMSClass("IChatBaseComponent");
            try {
                chatSerializerClass = Class.forName(iChatBaseComponentClass.getName() + "$ChatSerializer");
            } catch (ClassNotFoundException e) {
                chatSerializerClass = VersionUtil.getNMSClass("ChatSerializer");
            }
            aMethod = chatSerializerClass.getMethod("a", String.class);
            packetClass = VersionUtil.getNMSClass("PacketPlayOutChat");
            craftPlayerClass = VersionUtil.getCraftClass("entity.CraftPlayer");
            getHandleMethod = craftPlayerClass.getMethod("getHandle");
            Class<?> entityPlayerClass = VersionUtil.getNMSClass("EntityPlayer");
            playerConnectionField = entityPlayerClass.getField("playerConnection");
            Class<?> playerConnectionClass = VersionUtil.getNMSClass("PlayerConnection");
            Class<?> packetBaseClass = VersionUtil.getNMSClass("Packet");
            sendPacketMethod = playerConnectionClass.getMethod("sendPacket", packetBaseClass);
            if (!is1_8) {
                try {
                    chatMessageTypeClass = VersionUtil.getNMSClass("ChatMessageType");
                    gameInfoEnum = Enum.valueOf((Class<Enum>) chatMessageTypeClass, "GAME_INFO");
                } catch (Exception e) {
                    chatMessageTypeClass = null;
                    gameInfoEnum = null;
                }
            }
            reflectionInitialized = true;
        } catch (Exception e) {
            System.err.println("[ActionBarManager] 反射初始化失败: " + e.getMessage());
            e.printStackTrace();
            reflectionInitialized = false;
        }
    }
    /** 构造方法并保存插件实例 */
    public ActionBarManager(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 向观众发送当前进度动作栏 */
    public void showProgress(Player viewer, int currentTick, int totalTicks) {
        String progressText = formatProgress(currentTick, totalTicks);
        sendActionBar(viewer, progressText);
    }
    /** 向观众展示回放实例进度 */
    public void showProgress(ReplayInstance instance, Player viewer) {
        sendActionBar(viewer, formatProgress(instance, viewer));
    }
    /** 向实例所有观众发送进度 */
    public void showProgressToAll(ReplayInstance instance) {
        for (Player viewer : instance.getViewers().values()) {
            sendActionBar(viewer, formatProgress(instance, viewer));
        }
    }
    /** 向全服在线玩家发送进度 */
    public void showProgressToAll(int currentTick, int totalTicks) {
        String progressText = formatProgress(currentTick, totalTicks);
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            sendActionBar(viewer, progressText);
        }
    }
    /** 格式化回放实例的进度文本 */
    public String formatProgress(ReplayInstance instance, Player viewer) {
        int currentTick = instance.getCurrentTick();
        int totalTicks = instance.getCurrentSession() != null ? instance.getCurrentSession().getTotalTicks() : 0;
        double speed = instance.getSpeed();
        String status;
        if (instance.getState() == ReplayInstance.ReplayState.PLAYING) {
            status = Lang.t(viewer, "§a正在播放", "§aPlaying");
        } else if (instance.getState() == ReplayInstance.ReplayState.PAUSED) {
            status = Lang.t(viewer, "§c已暂停", "§cPaused");
        } else {
            status = Lang.t(viewer, "§c已结束", "§cFinished");
        }
        String progress = "§e" + formatTime(currentTick) + "/" + formatTime(totalTicks);
        String speedText = "§6" + formatSpeed(speed) + "x";
        return status + "    " + progress + "   " + speedText;
    }
    /** 格式化当前刻度的进度文本 */
    public String formatProgress(int currentTick, int totalTicks) {
        String currentTime = formatTime(currentTick);
        String totalTime = formatTime(totalTicks);
        int percentage = calculatePercentage(currentTick, totalTicks);
        return String.format("§7[%s §8/ §e%s§7] §8| §6%d%%", currentTime, totalTime, percentage);
    }
    /** 将游戏刻数转换为分秒格式 */
    private String formatTime(int ticks) {
        int totalSeconds = ticks / TICKS_PER_SECOND;
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }
    /** 计算当前回放进度百分比 */
    private int calculatePercentage(int currentTick, int totalTicks) {
        if (totalTicks <= 0) {
            return 0;
        }
        return (int) ((double) currentTick / totalTicks * 100);
    }
    /** 格式化倍速数值为简洁文本 */
    private String formatSpeed(double speed) {
        if (speed == (long) speed) {
            return String.valueOf((long) speed);
        }
        return String.format("%.2f", speed).replaceAll("0+$", "").replaceAll("\\.$", "");
    }
    /** 通过反射发送动作栏数据包 */
    @SuppressWarnings("unchecked")
    private void sendActionBar(Player player, String message) {
        if (!reflectionInitialized) {
            return;
        }
        try {
            String processed = org.bukkit.ChatColor.translateAlternateColorCodes('&', message);
            String escaped = processed.replace("\\", "\\\\")
                                       .replace("\"", "\\\"")
                                       .replace("\n", "\\n");
            String json = "{\"text\": \"" + escaped + "\"}";
            Object chatComponent = aMethod.invoke(null, json);
            Object packet;
            if (is1_8) {
                packet = packetClass.getConstructor(iChatBaseComponentClass, byte.class)
                        .newInstance(chatComponent, (byte) 2);
            } else {
                if (chatMessageTypeClass != null && gameInfoEnum != null) {
                    packet = packetClass.getConstructor(iChatBaseComponentClass, chatMessageTypeClass)
                            .newInstance(chatComponent, gameInfoEnum);
                } else {
                    packet = packetClass.getConstructor(iChatBaseComponentClass, byte.class)
                            .newInstance(chatComponent, (byte) 2);
                }
            }
            Object craftPlayer = craftPlayerClass.cast(player);
            Object handle = getHandleMethod.invoke(craftPlayer);
            Object playerConnection = playerConnectionField.get(handle);
            sendPacketMethod.invoke(playerConnection, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("发送ActionBar失败: " + e.getMessage());
        }
    }
    /** 清空玩家的动作栏显示 */
    public void clearActionBar(Player player) {
        sendActionBar(player, "");
    }
    /** 清空实例所有观众的动作栏 */
    public void clearActionBarFromAll(ReplayInstance instance) {
        for (Player viewer : instance.getViewers().values()) {
            clearActionBar(viewer);
        }
    }
    /** 清空全服玩家的动作栏 */
    public void clearActionBarFromAll() {
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            clearActionBar(viewer);
        }
    }
    /** 启动实例进度的定时刷新任务 */
    public void startUpdateTask(ReplayInstance instance) {
        stopUpdateTask();
        this.currentInstance = instance;
        updateTask = new BukkitRunnable() {
            /** 定时向观众发送进度 */
            @Override
            public void run() {
                if (currentInstance != null && 
                    currentInstance.getCurrentSession() != null &&
                    (currentInstance.getState() == ReplayInstance.ReplayState.PLAYING ||
                     currentInstance.getState() == ReplayInstance.ReplayState.PAUSED ||
                     currentInstance.getState() == ReplayInstance.ReplayState.FINISHED)) {
                    showProgressToAll(currentInstance);
                }
            }
        };
        updateTask.runTaskTimer(plugin, 0, 2);
    }
    /** 启动播放状态的定时刷新任务 */
    public void startUpdateTask() {
        stopUpdateTask();
        updateTask = new BukkitRunnable() {
            /** 定时刷新播放中的回放进度 */
            @Override
            public void run() {
                if (currentInstance != null && 
                    currentInstance.getState() == ReplayInstance.ReplayState.PLAYING) {
                    showProgressToAll(currentInstance);
                }
            }
        };
        updateTask.runTaskTimer(plugin, 0, 2);
    }
    /** 停止进度刷新任务 */
    public void stopUpdateTask() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
    }
}
