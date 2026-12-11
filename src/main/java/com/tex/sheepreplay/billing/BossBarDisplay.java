package com.tex.sheepreplay.billing;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.util.NMSUtil;
import java.lang.reflect.Method;
/** Boss血条显示组件 */
public class BossBarDisplay {
    private final SheepReplay plugin;
    private final Player player;
    private final boolean modern; 
    private Object bossBar;       
    private Object nmsWither;     
    private int entityId;
    private int taskId = -1;
    private String title = "";
    private double progress = 1.0;
    /** 构造方法，创建血条并启动刷新 */
    public BossBarDisplay(SheepReplay plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.modern = isModern();
        if (modern) {
            createModernBossBar();
        } else {
            spawnWither();
        }
        taskId = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                remove();
                return;
            }
            if (modern) {
                pushModern();
            } else {
                pushWither();
            }
        }, 5L, 5L).getTaskId();
    }
    /** 更新血条标题和进度 */
    public void update(String title, double progress) {
        this.title = title == null ? "" : title;
        this.progress = progress < 0 ? 0 : (progress > 1 ? 1 : progress);
    }
    /** 移除血条并停止刷新任务 */
    public void remove() {
        if (taskId != -1) {
            plugin.getServer().getScheduler().cancelTask(taskId);
            taskId = -1;
        }
        if (modern) {
            removeModern();
        } else {
            destroyWither();
        }
    }
    /** 判断是否新版服务器 */
    private boolean isModern() {
        try {
            Class.forName("org.bukkit.boss.BossBar");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
    /** 创建新版Boss血条 */
    private void createModernBossBar() {
        try {
            Class<?> barColorClass = Class.forName("org.bukkit.boss.BarColor");
            Class<?> barStyleClass = Class.forName("org.bukkit.boss.BarStyle");
            Object green = barColorClass.getEnumConstants()[3]; 
            Object solid = barStyleClass.getEnumConstants()[0]; 
            Class<?> serverClass = player.getServer().getClass();
            try {
                Method create = serverClass.getMethod("createBossBar", String.class, barColorClass, barStyleClass);
                bossBar = create.invoke(player.getServer(), "", green, solid);
            } catch (NoSuchMethodException e) {
                Class<?> barFlagClass = Class.forName("org.bukkit.boss.BarFlag");
                Method create = serverClass.getMethod("createBossBar",
                        String.class, barColorClass, barStyleClass, java.lang.reflect.Array.newInstance(barFlagClass, 0).getClass());
                bossBar = create.invoke(player.getServer(), "", green, solid,
                        java.lang.reflect.Array.newInstance(barFlagClass, 0));
            }
            Method addPlayer = bossBar.getClass().getMethod("addPlayer", Player.class);
            addPlayer.invoke(bossBar, player);
        } catch (Exception e) {
            System.out.println("[BossBarDisplay] 1.9+ BossBar 创建失败: " + e.getMessage());
            e.printStackTrace();
        }
    }
    /** 推送新版血条数据 */
    private void pushModern() {
        try {
            if (bossBar == null) return;
            Method setTitle = bossBar.getClass().getMethod("setTitle", String.class);
            setTitle.invoke(bossBar, title);
            Method setProgress = bossBar.getClass().getMethod("setProgress", double.class);
            setProgress.invoke(bossBar, progress);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 移除新版血条 */
    private void removeModern() {
        try {
            if (bossBar == null) return;
            Method removeAll = bossBar.getClass().getMethod("removeAll");
            removeAll.invoke(bossBar);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 生成旧版凋灵血条 */
    private void spawnWither() {
        try {
            Class<?> entityWitherClass = NMSUtil.getNMSClass("EntityWither");
            Class<?> worldClass = NMSUtil.getNMSClass("World");
            Object nmsWorld = player.getWorld().getClass().getMethod("getHandle").invoke(player.getWorld());
            nmsWither = entityWitherClass.getConstructor(worldClass).newInstance(nmsWorld);
            entityId = NMSUtil.getEntityId(nmsWither);
            setEntityFlag(nmsWither, "setInvisible", true);
            setEntityFlag(nmsWither, "setInvulnerable", true);
            updateWitherPosition();
            Object spawnPacket = NMSUtil.getNMSClass("PacketPlayOutSpawnEntityLiving")
                    .getConstructor(NMSUtil.getNMSClass("EntityLiving"))
                    .newInstance(nmsWither);
            NMSUtil.sendPacket(player, spawnPacket);
            pushWither();
        } catch (Exception e) {
            System.out.println("[BossBarDisplay] 1.8 Wither 创建失败: " + e.getMessage());
            e.printStackTrace();
        }
    }
    /** 反射设置实体布尔标志 */
    private void setEntityFlag(Object entity, String methodName, boolean value) {
        try {
            entity.getClass().getMethod(methodName, boolean.class).invoke(entity, value);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 更新凋灵悬浮位置 */
    private void updateWitherPosition() {
        try {
            if (nmsWither == null) return;
            Location loc = player.getLocation();
            NMSUtil.setPosition(nmsWither, loc.getX(), loc.getY() + 50, loc.getZ());
            NMSUtil.setRotation(nmsWither, 0, 0);
            NMSUtil.sendPacket(player, NMSUtil.createPacketPlayOutEntityTeleport(nmsWither));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 推送凋灵血条数据包 */
    private void pushWither() {
        try {
            if (nmsWither == null) return;
            updateWitherPosition();
            Object dataWatcher = nmsWither.getClass().getMethod("getDataWatcher").invoke(nmsWither);
            Method watch = dataWatcher.getClass().getMethod("watch", int.class, Object.class);
            watch.invoke(dataWatcher, 2, title);
            watch.invoke(dataWatcher, 3, (byte) 1);
            int health = Math.max(1, (int) Math.round(progress * 300));
            watch.invoke(dataWatcher, 20, health);
            Object metaPacket = NMSUtil.getNMSClass("PacketPlayOutEntityMetadata")
                    .getConstructor(int.class, NMSUtil.getNMSClass("DataWatcher"), boolean.class)
                    .newInstance(entityId, dataWatcher, true);
            NMSUtil.sendPacket(player, metaPacket);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 销毁凋灵血条实体 */
    private void destroyWither() {
        try {
            if (nmsWither == null) return;
            NMSUtil.sendPacket(player, NMSUtil.createPacketPlayOutEntityDestroy(entityId));
            nmsWither = null;
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
