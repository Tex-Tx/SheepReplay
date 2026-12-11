package com.tex.sheepreplay.replay;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.tex.sheepreplay.util.NMSUtil;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.gui.GuiTracker;
import com.tex.sheepreplay.model.PlayerSnapshot;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.model.TickData;
import com.tex.sheepreplay.util.Lang;
import java.util.*;
/** 回放玩家选择界面 */
public class PlayerSelectGUI implements Listener {
    private static final String TITLE = "§6选择玩家";
    private final SheepReplay plugin;
    private final Map<UUID, UUID> spectatorTargets = new HashMap<>();
    private final Map<UUID, Integer> playerPages = new HashMap<>();
    private final Set<UUID> openingPlayers = new HashSet<>();
    private final Set<UUID> recentInteract = new HashSet<>();
    /** 构造玩家选择界面 */
    public PlayerSelectGUI(SheepReplay plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        try {
            ProtocolLibrary.getProtocolManager().addPacketListener(new PacketAdapter(
                    plugin, PacketType.Play.Client.USE_ENTITY) {
                @Override
                public void onPacketReceiving(PacketEvent event) {
                    if (event.isCancelled()) return;
                    Player player = event.getPlayer();
                    if (player == null || !player.isOnline()) return;
                    ReplayInstance instance = PlayerSelectGUI.this.plugin.getReplayManager().getInstanceForPlayer(player);
                    if (instance == null) return;
                    NPCManager npcManager = instance.getNPCManager();
                    if (npcManager == null) return;
                    PacketContainer packet = event.getPacket();
                    int targetEntityId;
                    try {
                        targetEntityId = packet.getIntegers().readSafely(0);
                    } catch (Exception e) { return; }
                    // 只响应 INTERACT_AT (action=2)，避免1.8协议重复触发
                    boolean interactAt = false;
                    try {
                        Object raw = packet.getEntityUseActions().size() > 0
                                ? packet.getEntityUseActions().read(0)
                                : null;
                        if (raw != null) {
                            String name = raw.toString();
                            if ("INTERACT_AT".equals(name)) interactAt = true;
                        } else {
                            int actionId = packet.getIntegers().read(1);
                            if (actionId == 2) interactAt = true;
                        }
                    } catch (Exception e) {
                        try {
                            int actionId = packet.getIntegers().read(1);
                            if (actionId == 2) interactAt = true;
                        } catch (Exception ignored) {}
                    }
                    if (!interactAt) return;
                    NPCManager.NPC npc = null;
                    for (NPCManager.NPC candidate : npcManager.getAllNPCs()) {
                        if (candidate.getEntityId() == targetEntityId) {
                            npc = candidate;
                            break;
                        }
                    }
                    if (npc == null) return;
                    UUID targetId = npc.getUuid();
                    UUID current = getSpectatorTarget(player);
                    if (targetId.equals(current)) return;
                    // 防重复触发：1秒内同一玩家只处理一次
                    UUID playerId = player.getUniqueId();
                    if (!recentInteract.add(playerId)) return;
                    Bukkit.getScheduler().runTaskLater(PlayerSelectGUI.this.plugin, () -> recentInteract.remove(playerId), 20L);
                    event.setCancelled(true);
                    Bukkit.getScheduler().runTask(PlayerSelectGUI.this.plugin, () -> {
                        startSpectating(player, targetId, npcManager);
                        player.sendMessage(Lang.t(player, "§a已切换到第一人称观战模式", "§aSwitched to first-person spectate mode"));
                    });
                }
            });
        } catch (Exception e) {
            plugin.getLogger().warning("注册NPC右键第一人称监听失败: " + e.getMessage());
        }
    }
    /** 打开选择界面 */
    public void open(Player viewer) {
        open(viewer, 0);
    }
    /** 打开指定页的选择界面 */
    public void open(Player viewer, int page) {
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(viewer);
        if (instance == null) return;
        if (!openingPlayers.add(viewer.getUniqueId())) return;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            java.util.LinkedHashMap<UUID, PlayerSnapshot> byId = collectSnapshots(instance);
            List<PlayerSnapshot> snapshots = new ArrayList<>(byId.values());
            int totalPages = Math.max(1, (snapshots.size() + 8) / 9);
            int curPage = page;
            if (curPage < 0) curPage = 0;
            if (curPage >= totalPages) curPage = totalPages - 1;
            int openPage = curPage; 
            int start = curPage * 9;
            int end = Math.min(snapshots.size(), start + 9);
            Map<Integer, ItemStack> slots = new HashMap<>();
            int slot = 9;
            for (int i = start; i < end; i++) {
                slots.put(slot++, buildSkull(viewer, snapshots.get(i)));
            }
            if (curPage > 0) {
                slots.put(18, createNavItem(Lang.t(viewer, "§a上一页", "§aPrevious"), Lang.t(viewer, "§7点击查看上一页", "§7Click for previous page")));
            }
            if (curPage < totalPages - 1) {
                slots.put(26, createNavItem(Lang.t(viewer, "§a下一页", "§aNext"), Lang.t(viewer, "§7点击查看下一页", "§7Click for next page")));
            }
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                openingPlayers.remove(viewer.getUniqueId());
                if (!viewer.isOnline()) return;
                ReplayInstance current = plugin.getReplayManager().getInstanceForPlayer(viewer);
                if (current != instance) return;
                playerPages.put(viewer.getUniqueId(), openPage);
                Inventory inv = Bukkit.createInventory(null, 27, TITLE);
                for (Map.Entry<Integer, ItemStack> e : slots.entrySet()) {
                    inv.setItem(e.getKey(), e.getValue());
                }
                GuiTracker.open(viewer, GuiTracker.PLAYER_LIST);
                viewer.openInventory(inv);
            });
        });
    }
    /** 收集所有玩家快照 */
    private java.util.LinkedHashMap<UUID, PlayerSnapshot> collectSnapshots(ReplayInstance instance) {
        java.util.LinkedHashMap<UUID, PlayerSnapshot> byId = new java.util.LinkedHashMap<>();
        for (Map.Entry<UUID, PlayerSnapshot> e : new java.util.HashMap<>(instance.getPlayerSnapshots()).entrySet()) {
            PlayerSnapshot live = e.getValue();
            PlayerSnapshot copy = copySnapshot(live);
            byId.putIfAbsent(e.getKey(), copy);
        }
        NPCManager npcManager = instance.getNPCManager();
        if (npcManager != null) {
            for (NPCManager.NPC npc : npcManager.getAllNPCs()) {
                PlayerSnapshot s = byId.get(npc.getUuid());
                if (s == null) {
                    s = new PlayerSnapshot(npc.getUuid(), npc.getName());
                    if (npc.getSkinTexture() != null) {
                        s.setSkinTexture(npc.getSkinTexture());
                    }
                    if (npc.getSkinSignature() != null) {
                        s.setSkinSignature(npc.getSkinSignature());
                    }
                    byId.put(npc.getUuid(), s);
                } else if (s.getSkinTexture() == null) {
                    if (npc.getSkinTexture() != null) {
                        s.setSkinTexture(npc.getSkinTexture());
                    }
                    if (npc.getSkinSignature() != null) {
                        s.setSkinSignature(npc.getSkinSignature());
                    }
                }
            }
        }
        ReplaySession session = instance.getCurrentSession();
        if (session != null) {
            if (session.getParticipantNames() != null) {
                for (Map.Entry<UUID, String> e : session.getParticipantNames().entrySet()) {
                    if (e.getValue() != null) {
                        byId.putIfAbsent(e.getKey(), new PlayerSnapshot(e.getKey(), e.getValue()));
                    }
                }
            }
            boolean needSkin = false;
            for (PlayerSnapshot s : byId.values()) {
                if (s.getSkinTexture() == null) {
                    needSkin = true;
                    break;
                }
            }
            if (needSkin) {
                int scanLimit = Math.min(session.getTotalTicks(), 200);
                for (int t = 0; t < scanLimit; t++) {
                    TickData td = session.getTickData(t);
                    if (td != null) {
                        for (PlayerSnapshot snap : td.getPlayerSnapshots()) {
                            PlayerSnapshot existing = byId.get(snap.getPlayerId());
                            if (existing != null && existing.getSkinTexture() == null) {
                                existing.setSkinTexture(snap.getSkinTexture());
                                existing.setSkinSignature(snap.getSkinSignature());
                            }
                        }
                    }
                }
            }
        }
        return byId;
    }
    /** 复制玩家快照 */
    private static PlayerSnapshot copySnapshot(PlayerSnapshot src) {
        PlayerSnapshot copy = new PlayerSnapshot(src.getPlayerId(), src.getPlayerName());
        copy.setSkinTexture(src.getSkinTexture());
        copy.setSkinSignature(src.getSkinSignature());
        copy.setWorldName(src.getWorldName());
        return copy;
    }
    /** 构建玩家头颅物品 */
    private ItemStack buildSkull(Player viewer, PlayerSnapshot snap) {
        ItemStack skull = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        String name = snap.getPlayerName() != null ? snap.getPlayerName() : snap.getPlayerId().toString().substring(0, 8);
        meta.setDisplayName("§e" + name);
        List<String> lore = new ArrayList<>();
        lore.add("§8" + snap.getPlayerId().toString());
        // 多世界回放：显示玩家当前所在录制世界(竞技场)
        if (snap.getWorldName() != null && !snap.getWorldName().isEmpty()) {
            lore.add(Lang.t(viewer, "§7所在竞技场: §f" + snap.getWorldName(),
                    "§7Arena: §f" + snap.getWorldName()));
        }
        lore.add(Lang.t(viewer, "§7左键: 传送到该玩家", "§7Left-click: Teleport to player"));
        lore.add(Lang.t(viewer, "§7右键: 第一人称观战", "§7Right-click: First-person spectate"));
        meta.setLore(lore);
        skull.setItemMeta(meta);
        String texture = null;
        String signature = null;
        String[] cachedSkin = plugin.getSkinCache().get(snap.getPlayerId());
        if (cachedSkin != null) {
            texture = cachedSkin[0];
            signature = cachedSkin[1];
        } else {
            texture = snap.getSkinTexture();
            signature = snap.getSkinSignature();
        }
        NMSUtil.applySnapshotSkin(
                skull, snap.getPlayerId(), name, texture, signature);
        return skull;
    }
    /** 创建翻页导航按钮 */
    private ItemStack createNavItem(String name, String lore) {
        ItemStack item = new ItemStack(Material.ARROW);
        org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }
    /** 处理界面点击事件 */
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player viewer = (Player) event.getWhoClicked();
        if (!GuiTracker.is(viewer, GuiTracker.PLAYER_LIST)) return;
        if (!event.getView().getTitle().equals(TITLE)) return;
        event.setCancelled(true);
        ItemStack item = event.getCurrentItem();
        if (item == null || item.getType() == Material.AIR) return;
        int slot = event.getSlot();
        if (slot == 18) {
            int page = playerPages.getOrDefault(viewer.getUniqueId(), 0);
            open(viewer, page - 1);
            return;
        }
        if (slot == 26) {
            int page = playerPages.getOrDefault(viewer.getUniqueId(), 0);
            open(viewer, page + 1);
            return;
        }
        if (!(item.getItemMeta() instanceof SkullMeta)) return;
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        UUID targetId = null;
        List<String> lore = meta.getLore();
        if (lore != null && !lore.isEmpty() && lore.get(0).startsWith("§8")) {
            try {
                targetId = UUID.fromString(lore.get(0).substring(2));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (targetId == null) {
            String ownerName = meta.getOwner();
            if (ownerName != null) {
                targetId = Bukkit.getOfflinePlayer(ownerName).getUniqueId();
            }
        }
        if (targetId == null) return;
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(viewer);
        if (instance == null) {
            viewer.closeInventory();
            return;
        }
        NPCManager npcManager = instance.getNPCManager();
        if (npcManager == null) {
            viewer.closeInventory();
            return;
        }
        if (event.getClick() == ClickType.RIGHT) {
            startSpectating(viewer, targetId, npcManager);
            viewer.sendMessage(Lang.t(viewer, "§a已切换到第一人称观战模式", "§aSwitched to first-person spectate mode"));
        } else {
            teleportToPlayer(viewer, targetId, npcManager);
            viewer.sendMessage(Lang.t(viewer, "§a已传送到该玩家", "§aTeleported to player"));
        }
        viewer.closeInventory();
        GuiTracker.clear(viewer);
    }
    /** 传送到目标玩家(多世界回放：按快照世界解析回放世界并跨世界传送) */
    private void teleportToPlayer(Player viewer, UUID targetId, NPCManager npcManager) {
        NPCManager.NPC npc = npcManager.getNPC(targetId);
        if (npc != null && npc.getLocation() != null) {
            crossWorldTeleport(viewer, npc.getLocation(), npcManager);
            return;
        }
        ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(viewer);
        if (instance != null) {
            PlayerSnapshot snap = instance.getPlayerSnapshot(targetId);
            // 按快照记录的录制世界解析对应回放世界，未记录时回退当前回放世界
            org.bukkit.World targetWorld = npcManager.resolveReplayWorld(snap != null ? snap.getWorldName() : null);
            if (snap != null && targetWorld != null) {
                org.bukkit.Location loc = new org.bukkit.Location(
                        targetWorld,
                        snap.getX(), snap.getY(), snap.getZ(),
                        snap.getYaw(), snap.getPitch());
                crossWorldTeleport(viewer, loc, npcManager);
            }
        }
    }
    /** 跨世界传送：传送后同步NPC可见性(移除旧世界NPC/重生新世界NPC) */
    private void crossWorldTeleport(Player viewer, org.bukkit.Location loc, NPCManager npcManager) {
        boolean crossWorld = loc.getWorld() != null && viewer.getWorld() != null
                && !loc.getWorld().equals(viewer.getWorld());
        viewer.teleport(loc);
        if (crossWorld) {
            // 跨世界传送后客户端清空实体，需重同步NPC可见性并补发装备/元数据
            npcManager.syncViewerWorlds(viewer);
        }
    }
    /** 开始第一人称观战(多世界回放：先跨世界传送到目标所在回放世界再挂摄像机) */
    private void startSpectating(Player viewer, UUID targetId, NPCManager npcManager) {
        NPCManager.NPC npc = npcManager.getNPC(targetId);
        if (npc == null) {
            viewer.sendMessage(Lang.t(viewer, "§c该玩家暂无NPC实体", "§cNo NPC entity for this player"));
            return;
        }
        try {
            org.bukkit.Location loc = npc.getLocation();
            PlayerSnapshot snapshot = npcManager.getLastSnapshot(targetId);
            if (snapshot != null) {
                // 按快照记录的录制世界解析对应回放世界，保证跨世界观战坐标正确
                org.bukkit.World targetWorld = npcManager.resolveReplayWorld(snapshot.getWorldName());
                if (targetWorld != null) {
                    loc = new org.bukkit.Location(targetWorld,
                            snapshot.getX(), snapshot.getY(), snapshot.getZ(),
                            snapshot.getYaw(), snapshot.getPitch());
                }
            }
            if (loc != null) {
                // 先把观看者传送到目标世界(跨世界时客户端重置实体)，再同步NPC并发摄像机
                crossWorldTeleport(viewer, loc, npcManager);
                npc.spawn(loc, viewer, false);
            }
            viewer.setGameMode(GameMode.SPECTATOR);
            sendCameraPacket(viewer, npc.getEntityId());
            spectatorTargets.put(viewer.getUniqueId(), targetId);
        } catch (Exception e) {
            plugin.getLogger().warning("设置第一人称观战失败: " + e.getMessage());
        }
    }
    /** 发送第一人称摄像机包 */
    private void sendCameraPacket(Player viewer, int entityId) {
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.CAMERA);
            packet.getIntegers().write(0, entityId);
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("发送摄像机包失败: " + e.getMessage());
        }
    }
    /** 跨世界传送后重发第一人称摄像机(客户端切世界会重置视角，ReplayInstance调用) */
    public void resendCamera(Player viewer, int entityId) {
        if (viewer == null || !viewer.isOnline()) {
            return;
        }
        sendCameraPacket(viewer, entityId);
    }
    /** 停止第一人称观战 */
    public void stopSpectating(Player viewer) {
        stopSpectating(viewer, null, true);
    }
    public UUID getSpectatorTarget(Player viewer) {
        return viewer == null ? null : spectatorTargets.get(viewer.getUniqueId());
    }
    public void stopSpectating(Player viewer, org.bukkit.Location targetLoc, boolean teleport) {
        UUID targetId = spectatorTargets.remove(viewer.getUniqueId());
        if (targetId == null) return;
        if (teleport) {
            try {
                if (targetLoc == null) {
                    ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(viewer);
                    if (instance != null && instance.getNPCManager() != null) {
                        PlayerSnapshot snap = instance.getPlayerSnapshot(targetId);
                        // 按快照记录的录制世界解析对应回放世界(多世界回放)
                        org.bukkit.World targetWorld = instance.getNPCManager()
                                .resolveReplayWorld(snap != null ? snap.getWorldName() : null);
                        if (snap != null && targetWorld != null) {
                            targetLoc = new org.bukkit.Location(targetWorld,
                                    snap.getX(), snap.getY(), snap.getZ(), snap.getYaw(), snap.getPitch());
                        } else {
                            NPCManager.NPC npc = instance.getNPCManager().getNPC(targetId);
                            if (npc != null) targetLoc = npc.getLocation();
                        }
                    }
                }
                if (targetLoc != null && viewer.isOnline()) {
                    viewer.teleport(targetLoc);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("退出观战传送失败: " + e.getMessage());
            }
        }
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.CAMERA);
            packet.getIntegers().write(0, viewer.getEntityId());
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
            viewer.setGameMode(GameMode.SURVIVAL);
            viewer.setAllowFlight(true);
            viewer.setFlying(true);
        } catch (Exception e) {
            plugin.getLogger().warning("退出观战模式失败: " + e.getMessage());
        }
    }
    /** 判断是否观战中 */
    public boolean isSpectating(Player viewer) {
        return spectatorTargets.containsKey(viewer.getUniqueId());
    }
    /** 处理潜行退出观战 */
    @EventHandler
    public void onSneak(org.bukkit.event.player.PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        if (event.isSneaking() && isSpectating(player)) {
            stopSpectating(player);
            player.sendMessage(Lang.t(player, "§a已退出第一人称观战", "§aExited first-person spectate"));
        }
    }
    /** 处理玩家退出清理 */
    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        spectatorTargets.remove(event.getPlayer().getUniqueId());
    }
}