package com.tex.sheepreplay.util;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
/** 基于铁砧界面的文本输入弹窗 */
public class AnvilGUI implements Listener {
    private static final String NMS_PREFIX = "net.minecraft.server.v1_12_R1.";
    private static final String CRAFT_PREFIX = "org.bukkit.craftbukkit.v1_12_R1.";
    private static final String PAPER_NAME = "请输入文本:";
    private final JavaPlugin plugin;
    private final Player player;
    private final Consumer<String> callback;
    private final String paperName;
    private Object container;
    private BukkitTask timeoutTask;
    private boolean done = false;
    /** 私有构造方法初始化输入弹窗 */
    private AnvilGUI(JavaPlugin plugin, Player player, Consumer<String> callback, String paperName) {
        this.plugin = plugin;
        this.player = player;
        this.callback = callback;
        this.paperName = paperName == null ? PAPER_NAME : paperName;
    }
    /** 以默认提示打开铁砧输入界面 */
    public static AnvilGUI open(JavaPlugin plugin, Player player, Consumer<String> callback) {
        return open(plugin, player, PAPER_NAME, callback);
    }
    /** 以指定提示打开铁砧输入界面 */
    public static AnvilGUI open(JavaPlugin plugin, Player player, String paperName, Consumer<String> callback) {
        AnvilGUI gui = new AnvilGUI(plugin, player, callback, paperName);
        return gui.open() ? gui : null;
    }
    /** 通过反射打开铁砧输入容器 */
    private boolean open() {
        try {
            Object entityPlayer = craftHandle();
            Class<?> epClass = entityPlayer.getClass();
            Object playerInventory = findField(epClass, "inventory").get(entityPlayer);
            Object world = findField(epClass, "world").get(entityPlayer);
            Class<?> blockPositionClass = Class.forName(NMS_PREFIX + "BlockPosition");
            Object blockPosition = blockPositionClass.getConstructor(int.class, int.class, int.class).newInstance(0, 0, 0);
            Class<?> containerClass = Class.forName(NMS_PREFIX + "ContainerAnvil");
            List<Object> ctorCandidates = Arrays.asList(playerInventory, entityPlayer, world, blockPosition);
            Constructor<?> ctor = findAnvilConstructor(containerClass, ctorCandidates);
            if (ctor == null) {
                dumpConstructors(containerClass);
                return false;
            }
            Object container = ctor.newInstance(pickArgs(ctor, ctorCandidates));
            this.container = container;
            findField(containerClass, "checkReachable").setBoolean(container, false);
            int counter = nextContainerCounter(entityPlayer, epClass);
            if (counter < 0) counter = windowIdOfActiveContainer(entityPlayer, epClass) + 1;
            if (counter < 1) counter = 1;
            findField(containerClass, "windowId").setInt(container, counter);
            findField(epClass, "activeContainer").set(entityPlayer, container);
            Object slot0Packet = null;
            try {
                Class<?> craftItemStackClass = Class.forName(CRAFT_PREFIX + "inventory.CraftItemStack");
                Object nmsPaper = craftItemStackClass.getMethod("asNMSCopy", ItemStack.class)
                        .invoke(null, namedPaper(paperName));
                slot0Packet = setSlotPacket(counter, 0, nmsPaper);
            } catch (Exception e) {
                plugin.getLogger().warning("[AnvilGUI] 构造槽0纸张失败: " + e);
            }
            Class<?> chatCompClass = Class.forName(NMS_PREFIX + "ChatComponentText");
            Object title = chatCompClass.getConstructor(String.class).newInstance("输入文本");
            Class<?> chatBaseClass = Class.forName(NMS_PREFIX + "IChatBaseComponent");
            Class<?> packetClass = Class.forName(NMS_PREFIX + "PacketPlayOutOpenWindow");
            Object packet = packetClass.getConstructor(int.class, String.class, chatBaseClass, int.class)
                    .newInstance(counter, "minecraft:anvil", title, 0);
            sendPacket(entityPlayer, packet);
            if (slot0Packet != null) sendPacket(entityPlayer, slot0Packet);
            Bukkit.getPluginManager().registerEvents(this, plugin);
            timeoutTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!done) finish(null);
            }, 1200L);
            return true;
        } catch (Exception e) {
            Throwable cause = e.getCause();
            plugin.getLogger().warning("[AnvilGUI] 打开铁砧失败: " + e
                    + (cause != null ? " (原因: " + cause + ")" : ""));
            return false;
        }
    }
    /** 处理铁砧界面的点击事件 */
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!event.getWhoClicked().equals(player)) return;
        if (done) return;
        event.setCancelled(true);
        String text = readText();
        String cleaned = stripPrefix(text);
        if (event.getRawSlot() == 2 || (cleaned != null && !cleaned.isEmpty())) {
            finish(cleaned);
        }
    }
    /** 玩家关闭铁砧时结束输入 */
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!event.getPlayer().equals(player)) return;
        if (done) return;
        finish(null); 
    }
    /** 玩家退出时结束输入流程 */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (!event.getPlayer().equals(player)) return;
        finish(null);
    }
    /** 结束输入并回调处理文本 */
    private void finish(String text) {
        if (done) return;
        done = true;
        if (timeoutTask != null) timeoutTask.cancel();
        HandlerList.unregisterAll(this);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                player.closeInventory();
                callback.accept(text);
            }
        });
    }
    /** 获取并递增容器窗口编号 */
    private int nextContainerCounter(Object entityPlayer, Class<?> epClass) {
        for (Class<?> c = epClass; c != null; c = c.getSuperclass()) {
            for (String name : new String[]{"nextContainerCounter", "containerCounter", "nextWindowId"}) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    int value = f.getInt(entityPlayer) + 1;
                    f.setInt(entityPlayer, value);
                    return value;
                } catch (Exception ignore) {
                }
            }
        }
        return -1;
    }
    /** 获取当前活动容器的窗口号 */
    private int windowIdOfActiveContainer(Object entityPlayer, Class<?> epClass) {
        try {
            Object active = findField(epClass, "activeContainer", "c").get(entityPlayer);
            if (active == null) return 0;
            Field id = findField(active.getClass(), "windowId", "g");
            return (id == null) ? 0 : id.getInt(active);
        } catch (Exception e) {
            return 0;
        }
    }
    /** 构造更新槽位物品的数据包 */
    private Object setSlotPacket(int windowId, int slot, Object nmsItem) throws Exception {
        Class<?> packetClass = Class.forName(NMS_PREFIX + "PacketPlayOutSetSlot");
        return packetClass.getConstructor(int.class, int.class, Class.forName(NMS_PREFIX + "ItemStack"))
                .newInstance(windowId, slot, nmsItem);
    }
    /** 向玩家连接发送指定数据包 */
    private void sendPacket(Object entityPlayer, Object packet) throws Exception {
        Object connection = entityPlayer.getClass().getField("playerConnection").get(entityPlayer);
        Method send = connection.getClass().getMethod("sendPacket", Class.forName(NMS_PREFIX + "Packet"));
        send.invoke(connection, packet);
    }
    /** 按多个名称查找类字段 */
    private Field findField(Class<?> clazz, String... names) {
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            for (String name : names) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return f;
                } catch (NoSuchFieldException ignore) {
                }
            }
        }
        return null;
    }
    /** 查找铁砧容器的匹配构造器 */
    private Constructor<?> findAnvilConstructor(Class<?> containerClass, List<Object> candidates) {
        for (Constructor<?> c : containerClass.getDeclaredConstructors()) {
            if (c.getParameterCount() < 1 || c.getParameterCount() > 5) continue;
            boolean ok = true;
            for (Class<?> p : c.getParameterTypes()) {
                boolean any = false;
                for (Object arg : candidates) {
                    if (p.isInstance(arg)) {
                        any = true;
                        break;
                    }
                }
                if (!any) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                try {
                    c.setAccessible(true);
                    return c;
                } catch (Exception ignore) {
                }
            }
        }
        return null;
    }
    /** 按构造器参数类型挑选实参 */
    private Object[] pickArgs(Constructor<?> ctor, List<Object> candidates) {
        Class<?>[] params = ctor.getParameterTypes();
        Object[] args = new Object[params.length];
        for (int i = 0; i < params.length; i++) {
            for (Object arg : candidates) {
                if (params[i].isInstance(arg)) {
                    args[i] = arg;
                    break;
                }
            }
        }
        return args;
    }
    /** 输出容器构造器的调试信息 */
    private void dumpConstructors(Class<?> containerClass) {
        StringBuilder sb = new StringBuilder();
        for (Constructor<?> c : containerClass.getDeclaredConstructors()) {
            sb.append("\n  ").append(Modifier.toString(c.getModifiers())).append(" ContainerAnvil(");
            Class<?>[] ps = c.getParameterTypes();
            for (int i = 0; i < ps.length; i++) {
                if (i > 0) sb.append(", ");
                sb.append(ps[i].getName());
            }
            sb.append(")");
        }
        plugin.getLogger().warning("[AnvilGUI] 找不到匹配的 ContainerAnvil 构造器，可用签名:" + sb);
    }
    /** 读取铁砧输入框的文本 */
    private String readText() {
        try {
            Field textField = findField(container.getClass(), "a", "renameText");
            if (textField == null) return "";
            Object value = textField.get(container);
            return value == null ? "" : value.toString();
        } catch (Exception e) {
            return "";
        }
    }
    /** 去除输入文本的前缀提示 */
    private String stripPrefix(String text) {
        if (text == null) return "";
        String t = text.trim();
        if (paperName != null && !paperName.isEmpty() && t.startsWith(paperName)) {
            t = t.substring(paperName.length()).trim();
        }
        return t;
    }
    /** 创建带名称的输入纸张 */
    private ItemStack namedPaper(String text) {
        ItemStack paper = new ItemStack(Material.PAPER, 1);
        ItemMeta meta = paper.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(text == null ? "" : text);
            paper.setItemMeta(meta);
        }
        return paper;
    }
    /** 获取玩家的 NMS 句柄对象 */
    private Object craftHandle() throws Exception {
        Class<?> craftPlayerClass = Class.forName(CRAFT_PREFIX + "entity.CraftPlayer");
        Object craftPlayer = craftPlayerClass.cast(player);
        return craftPlayerClass.getMethod("getHandle").invoke(craftPlayer);
    }
}