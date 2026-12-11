package com.tex.sheepreplay.replay;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.PlayerInfoData;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import com.comphenix.protocol.wrappers.WrappedSignedProperty;
import com.tex.sheepreplay.util.Lang;
import com.tex.sheepreplay.util.NMSUtil;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.PlayerSnapshot;
import com.tex.sheepreplay.model.PotionEffectData;
import com.tex.sheepreplay.model.InventoryItemData;
import com.tex.sheepreplay.util.VersionUtil;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
/** 回放NPC管理器 */
public class NPCManager {
    private final SheepReplay plugin;
    private final TabListManager tabListManager;
    private final Map<UUID, NPC> npcs;
    private final Map<UUID, PlayerSnapshot> lastSnapshots;
    private final Map<UUID, Integer> forceSyncCounters = new ConcurrentHashMap<>();
    private final Set<Player> viewers;
    private int nextEntityId;
    private final Map<UUID, Integer> playerEntityIds = new ConcurrentHashMap<>();
    private World replayWorld;
    /** 多世界连续录制：录制世界名 -> 回放世界 */
    private final Map<String, World> worldMap = new ConcurrentHashMap<>();
    private final Set<Integer> pendingTaskIds = new HashSet<>();
    private final Map<UUID, Integer> vehicleEntities = new ConcurrentHashMap<>(); 
    private final Map<UUID, String> vehicleTypes = new ConcurrentHashMap<>(); 
    private int nextVehicleEntityId = 60000; 
    private final Map<UUID, String[]> npcTeamInfo = new ConcurrentHashMap<>();
    private String botName;
    private String botDifficulty;
    public static final String NPC_NAME_SUFFIX = "§r";
    /** 构建带后缀的游戏档案名 */
    public static String buildGameProfileName(String name) {
        String base = (name == null) ? "" : name;
        if (base.length() > 14) {
            base = base.substring(0, 14);
        }
        return base + NPC_NAME_SUFFIX;
    }
    /** 初始化NPC管理器 */
    public NPCManager(SheepReplay plugin, TabListManager tabListManager) {
        this.plugin = plugin;
        this.tabListManager = tabListManager;
        this.npcs = new ConcurrentHashMap<>();
        this.lastSnapshots = new ConcurrentHashMap<>();
        this.viewers = Collections.newSetFromMap(new ConcurrentHashMap<>());
        this.nextEntityId = 50000;
    }
    /** 设置回放世界 */
    public void setReplayWorld(World world) {
        this.replayWorld = world;
    }
    /** 注册多世界回放的世界映射(录制世界名 -> 回放世界，多世界连续录制) */
    public void registerWorld(String recordingWorldName, World world) {
        if (recordingWorldName != null && world != null) {
            worldMap.put(recordingWorldName, world);
        }
    }
    /** 按录制世界名解析回放世界：未登记或为空时回退当前回放世界 */
    private World resolveWorld(String recordingWorldName) {
        if (recordingWorldName != null) {
            World mapped = worldMap.get(recordingWorldName);
            if (mapped != null) {
                return mapped;
            }
        }
        return replayWorld != null ? replayWorld : plugin.getServer().getWorlds().get(0);
    }
    /** 按录制世界名解析回放世界(公开接口，供GUI跨世界传送/观战使用) */
    public World resolveReplayWorld(String recordingWorldName) {
        return resolveWorld(recordingWorldName);
    }
    /** 获取多世界回放已登记的录制世界名集合(供GUI展示) */
    public Set<String> getRegisteredWorldNames() {
        return Collections.unmodifiableSet(worldMap.keySet());
    }
    /** 设置Bot信息用于NPC名称后缀 */
    public void setBotInfo(String botName, String botDifficulty) {
        this.botName = botName;
        this.botDifficulty = botDifficulty;
    }
    /** 根据难度获取带颜色的格式化后缀 */
    private static String formatDifficultySuffix(String difficulty) {
        if (difficulty == null || difficulty.isEmpty()) {
            return "";
        }
        String color;
        switch (difficulty.toUpperCase()) {
            case "EASY": color = "§a"; break;
            case "NORMAL": color = "§e"; break;
            case "HARD": color = "§c"; break;
            case "HACKER": color = "§4"; break;
            default: color = "§f"; break;
        }
        return " " + color + "§l[" + difficulty + "]";
    }
    /** 添加观看者并同步NPC */
    public void addViewer(Player player) {
        viewers.add(player);
        for (Map.Entry<UUID, NPC> entry : npcs.entrySet()) {
            UUID playerId = entry.getKey();
            NPC npc = entry.getValue();
            PlayerSnapshot snapshot = lastSnapshots.get(playerId);
            boolean freshlySpawned = false;
            // 多世界回放：仅生成与观看者同世界的NPC
            if (npc.location != null && npc.location.getWorld() != null
                    && player.getWorld() != null && !npc.location.getWorld().equals(player.getWorld())) {
                continue;
            }
            if (npc.location != null) {
                freshlySpawned = npc.spawn(npc.location, player, false);
            }
            if (snapshot != null) {
                final PlayerSnapshot snap = snapshot;
                final boolean wasFresh = freshlySpawned;
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    if (wasFresh) {
                        npc.forceUpdateEquipment(snap);
                        npc.lastSentEffects = new java.util.ArrayList<>();
                    }
                    npc.updateEquipment(snap);
                    npc.updateMetadata(snap);
                    npc.updatePotionEffects(snap);
                    if (snap.isInVehicle()) {
                        syncVehicleToViewer(player, snap, npc);
                    }
                }, 2);
            }
        }
    }
    /** 移除观看者 */
    public void removeViewer(Player player) {
        viewers.remove(player);
    }
    /** 为重连玩家重生NPC */
    public void respawnForReturningViewer(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        viewers.add(player);
        for (Map.Entry<UUID, NPC> entry : npcs.entrySet()) {
            NPC npc = entry.getValue();
            // 多世界回放：仅重生与观看者同世界的NPC
            if (npc.location != null && npc.location.getWorld() != null
                    && player.getWorld() != null && !npc.location.getWorld().equals(player.getWorld())) {
                continue;
            }
            npc.respawnForViewer(player, npc.location);
            PlayerSnapshot snapshot = lastSnapshots.get(entry.getKey());
            if (snapshot != null) {
                final PlayerSnapshot snap = snapshot;
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    npc.forceUpdateEquipment(snap);
                    npc.lastSentEffects = new java.util.ArrayList<>();
                    npc.updateEquipment(snap);
                    npc.updateMetadata(snap);
                    npc.updatePotionEffects(snap);
                }, 2);
            }
        }
    }
    /** 构建队伍显示名 */
    private static String buildTeamDisplayName(String prefix, String colorName, String playerName) {
        if (prefix != null && !prefix.isEmpty()) {
            return prefix + playerName;
        }
        try {
            ChatColor color = ChatColor.valueOf(colorName);
            if (color != ChatColor.WHITE && color != ChatColor.RESET) {
                return color.toString() + playerName;
            }
        } catch (Exception ignored) {
        }
        return playerName;
    }
    /** 更新NPC的TAB显示名 */
    public void updateNPCTabDisplayName(UUID playerId, String teamPrefix, ChatColor teamColor) {
        if (playerId == null) {
            return;
        }
        if (teamColor == null) {
            teamColor = ChatColor.WHITE;
        }
        npcTeamInfo.put(playerId, new String[]{teamPrefix != null ? teamPrefix : "", teamColor.name()});
        NPC npc = npcs.get(playerId);
        if (npc != null) {
            npc.setTeamTabDisplayName(teamPrefix, teamColor);
        }
    }
    /** 获取观看者集合 */
    public Set<Player> getViewers() {
        return Collections.unmodifiableSet(viewers);
    }
    /** 分配玩家实体ID */
    private int nextEntityIdFor(UUID playerId) {
        return playerEntityIds.computeIfAbsent(playerId, k -> nextEntityId++);
    }
    /** 根据快照生成NPC */
    public void spawnNPC(PlayerSnapshot snapshot) {
        UUID playerId = snapshot.getPlayerId();
        if (npcs.containsKey(playerId)) {
            return;
        }
        String displayName = snapshot.isSpectator() ? "[旁观]" + snapshot.getPlayerName() : snapshot.getPlayerName();
        String[] teamInfo = npcTeamInfo.get(playerId);
        if (teamInfo != null && !snapshot.isSpectator()) {
            displayName = buildTeamDisplayName(teamInfo[0], teamInfo[1], snapshot.getPlayerName());
        }
        // 检查是否是Bot（使用更宽松的匹配）
        if (botName != null && snapshot.getPlayerName() != null) {
            String playerName = snapshot.getPlayerName();
            // 移除颜色代码后比较
            String cleanPlayerName = playerName.replaceAll("§[0-9a-fk-or]", "");
            String cleanBotName = botName.replaceAll("§[0-9a-fk-or]", "");
            if (cleanPlayerName.equals(cleanBotName) || playerName.contains(cleanBotName) || cleanPlayerName.contains(botName)) {
                displayName = displayName + formatDifficultySuffix(botDifficulty);
                plugin.getLogger().info("[NPCManager] 为Bot添加难度后缀: " + playerName + " -> " + displayName);
            }
        }
        int entityId = nextEntityIdFor(playerId);
        NPC npc = new NPC(entityId, playerId, snapshot.getPlayerName(), displayName, snapshot.isSpectator());
        npc.setSkin(snapshot.getSkinTexture(), snapshot.getSkinSignature());
        npc.setProfileProperties(snapshot.getProfileProperties());
        npcs.put(playerId, npc);
        lastSnapshots.put(playerId, snapshot);
        Location loc = new Location(resolveWorld(snapshot.getWorldName()),
                snapshot.getX(), snapshot.getY(), snapshot.getZ(),
                snapshot.getYaw(), snapshot.getPitch());
        for (Player viewer : viewers) {
            // 多世界回放：仅对与NPC同世界的观看者生成
            if (loc.getWorld() != null && viewer.getWorld() != null
                    && !loc.getWorld().equals(viewer.getWorld())) {
                continue;
            }
            npc.spawn(loc, viewer, false);
            final PlayerSnapshot snap = snapshot;
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                npc.updateEquipment(snap);
                npc.updateMetadata(snap);
                npc.updatePotionEffects(snap);
            }, 2);
        }
        fetchAndApplySkin(npc, snapshot);
    }
    /** 生成NPC并同步装备 */
    public void spawnNPCWithEquipment(PlayerSnapshot snapshot) {
        UUID playerId = snapshot.getPlayerId();
        if (npcs.containsKey(playerId)) {
            NPC npc = npcs.get(playerId);
            if (!snapshot.isInVehicle()) {
                Location loc = new Location(resolveWorld(snapshot.getWorldName()),
                        snapshot.getX(), snapshot.getY(), snapshot.getZ(),
                        snapshot.getYaw(), snapshot.getPitch());
                npc.teleport(loc, snapshot.isOnGround());
            }
            npc.updateEquipment(snapshot);
            npc.updateMetadata(snapshot);
            npc.updatePotionEffects(snapshot);
            if (snapshot.isSwinging()) {
                npc.playAnimation();
            }
            if (snapshot.isDamaged()) {
                npc.playHurtAnimation();
            }
            lastSnapshots.put(playerId, snapshot);
            return;
        }
        String displayName = snapshot.isSpectator() ? "[旁观]" + snapshot.getPlayerName() : snapshot.getPlayerName();
        String[] teamInfo = npcTeamInfo.get(playerId);
        if (teamInfo != null && !snapshot.isSpectator()) {
            displayName = buildTeamDisplayName(teamInfo[0], teamInfo[1], snapshot.getPlayerName());
        }
        // 检查是否是Bot（使用更宽松的匹配）
        if (botName != null && snapshot.getPlayerName() != null) {
            String playerName = snapshot.getPlayerName();
            // 移除颜色代码后比较
            String cleanPlayerName = playerName.replaceAll("§[0-9a-fk-or]", "");
            String cleanBotName = botName.replaceAll("§[0-9a-fk-or]", "");
            if (cleanPlayerName.equals(cleanBotName) || playerName.contains(cleanBotName) || cleanPlayerName.contains(botName)) {
                displayName = displayName + formatDifficultySuffix(botDifficulty);
                plugin.getLogger().info("[NPCManager] 为Bot添加难度后缀: " + playerName + " -> " + displayName);
            }
        }
        int entityId = nextEntityIdFor(playerId);
        NPC npc = new NPC(entityId, playerId, snapshot.getPlayerName(), displayName, snapshot.isSpectator());
        npc.setSkin(snapshot.getSkinTexture(), snapshot.getSkinSignature());
        npc.setProfileProperties(snapshot.getProfileProperties());
        npcs.put(playerId, npc);
        lastSnapshots.put(playerId, snapshot);
        Location loc = new Location(resolveWorld(snapshot.getWorldName()),
                snapshot.getX(), snapshot.getY(), snapshot.getZ(),
                snapshot.getYaw(), snapshot.getPitch());
        for (Player viewer : viewers) {
            // 多世界回放：仅对与NPC同世界的观看者生成
            if (loc.getWorld() != null && viewer.getWorld() != null
                    && !loc.getWorld().equals(viewer.getWorld())) {
                continue;
            }
            npc.spawn(loc, viewer, false);
        }
        npc.updateEquipment(snapshot);
        npc.updateMetadata(snapshot);
        npc.updatePotionEffects(snapshot);
        fetchAndApplySkin(npc, snapshot);
    }
    /** 获取并应用玩家皮肤 */
    private void fetchAndApplySkin(NPC npc, PlayerSnapshot snapshot) {
        final String playerName = snapshot.getPlayerName();
        final UUID playerId = snapshot.getPlayerId();
        String[] onlineSkin = SkinFetcher.fetchSkinFromOnline(playerName);
        if (onlineSkin != null && onlineSkin[0] != null) {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (npcs.get(playerId) != npc) return;
                npc.refreshSkin(onlineSkin[0], onlineSkin[1], lastSnapshots.get(playerId));
            });
            return;
        }
        SkinFetcher.fetchSkin(playerName).thenAccept(skin -> {
            if (skin == null || skin[0] == null) {
                plugin.getLogger().info("在线API未获取到皮肤: " + playerName + ", 回退录制皮肤");
                return;
            }
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (npcs.get(playerId) != npc) {
                    return;
                }
                PlayerSnapshot last = lastSnapshots.get(playerId);
                npc.refreshSkin(skin[0], skin[1], last);
            });
        });
    }
    /** 根据快照更新NPC状态 */
    public void updateNPC(PlayerSnapshot snapshot) {
        UUID playerId = snapshot.getPlayerId();
        NPC npc = npcs.get(playerId);
        if (npc == null) {
            spawnNPC(snapshot);
            return;
        }
        PlayerSnapshot lastSnapshot = lastSnapshots.get(playerId);
        boolean forceSync = forceSyncCounters.merge(playerId, 1, Integer::sum) % 20 == 0;
        if (lastSnapshot != null) {
            boolean isInVehicle = snapshot.isInVehicle();
            boolean wasInVehicle = lastSnapshot.isInVehicle();
            if (!isInVehicle) {
                if (!positionsEqual(lastSnapshot, snapshot)) {
                    Location loc = new Location(resolveWorld(snapshot.getWorldName()),
                            snapshot.getX(), snapshot.getY(), snapshot.getZ(),
                            snapshot.getYaw(), snapshot.getPitch());
                    npc.teleport(loc, snapshot.isOnGround());
                } else if (lastSnapshot.getYaw() != snapshot.getYaw() || lastSnapshot.getPitch() != snapshot.getPitch()) {
                    npc.look(snapshot.getYaw(), snapshot.getPitch());
                }
            } else if (!wasInVehicle && isInVehicle) {
                spawnVehicle(snapshot, npc);
            } else if (wasInVehicle && !isInVehicle) {
                removeVehicle(playerId, npc);
                Location loc = new Location(resolveWorld(snapshot.getWorldName()),
                        snapshot.getX(), snapshot.getY(), snapshot.getZ(),
                        snapshot.getYaw(), snapshot.getPitch());
                npc.teleport(loc, snapshot.isOnGround());
            } else if (isInVehicle) {
                updateVehiclePosition(snapshot, npc);
                if (!vehicleEntities.containsKey(playerId)) {
                    spawnVehicle(snapshot, npc);
                }
                if (lastSnapshot.getHeadYaw() != snapshot.getHeadYaw()) {
                    npc.updateHeadRotation(snapshot.getHeadYaw());
                }
                if (lastSnapshot.getYaw() != snapshot.getYaw()) {
                    npc.look(snapshot.getYaw(), snapshot.getPitch());
                }
            }
            if (lastSnapshot.getHeadYaw() != snapshot.getHeadYaw()) {
                npc.updateHeadRotation(snapshot.getHeadYaw());
            }
            if (forceSync) {
                npc.forceUpdateEquipment(snapshot);
            } else {
                npc.updateEquipment(snapshot);
            }
            if (forceSync ||
                lastSnapshot.isOnFire() != snapshot.isOnFire() ||
                lastSnapshot.isSneaking() != snapshot.isSneaking() ||
                lastSnapshot.isSprinting() != snapshot.isSprinting() ||
                lastSnapshot.isUsingItem() != snapshot.isUsingItem() ||
                lastSnapshot.getArrowCount() != snapshot.getArrowCount() ||
                lastSnapshot.isSpectator() != snapshot.isSpectator() ||
                lastSnapshot.getHealth() != snapshot.getHealth()) {
                npc.updateMetadata(snapshot);
            }
            if (lastSnapshot.isSpectator() != snapshot.isSpectator()) {
                String baseName = snapshot.getPlayerName();
                String newDisplayName;
                String[] teamInfo = npcTeamInfo.get(playerId);
                String teamPrefix = "";
                if (teamInfo != null) {
                    teamPrefix = buildTeamDisplayName(teamInfo[0], teamInfo[1], "");
                }
                if (snapshot.isSpectator()) {
                    newDisplayName = teamPrefix + "[旁观]" + baseName;
                } else if (teamInfo != null) {
                    newDisplayName = teamPrefix + baseName;
                } else {
                    newDisplayName = baseName;
                }
                npc.updateDisplayName(newDisplayName);
            }
            if (snapshot.isSwinging()) {
                npc.playAnimation();
            }
            if (!lastSnapshot.getPotionEffects().equals(snapshot.getPotionEffects())) {
                npc.updatePotionEffects(snapshot);
            }
        } else {
            Location loc = new Location(resolveWorld(snapshot.getWorldName()),
                    snapshot.getX(), snapshot.getY(), snapshot.getZ(),
                    snapshot.getYaw(), snapshot.getPitch());
            npc.teleport(loc, snapshot.isOnGround());
            npc.updateEquipment(snapshot);
            npc.updateMetadata(snapshot);
            npc.updatePotionEffects(snapshot);
            if (snapshot.isInVehicle()) {
                spawnVehicle(snapshot, npc);
            }
        }
        if (snapshot.isDamaged()) {
            npc.playHurtAnimation();
        }
        lastSnapshots.put(playerId, snapshot);
    }
    /** 强制生成玩家载具 */
    public void forceSpawnVehicle(PlayerSnapshot snapshot) {
        NPC npc = npcs.get(snapshot.getPlayerId());
        if (npc != null) {
            spawnVehicle(snapshot, npc);
        }
    }
    /** 生成载具并挂载NPC */
    private void spawnVehicle(PlayerSnapshot snapshot, NPC npc) {
        UUID playerId = snapshot.getPlayerId();
        String vehicleType = snapshot.getVehicleType();
        if (vehicleEntities.containsKey(playerId)) {
            removeVehicle(playerId, npc);
        }
        double vx = snapshot.getVehicleX();
        double vy = snapshot.getVehicleY();
        double vz = snapshot.getVehicleZ();
        float vyaw = snapshot.getVehicleYaw();
        org.bukkit.World world = resolveWorld(snapshot.getWorldName());
        Location loc = new Location(world, vx, vy, vz, vyaw, 0);
        String vehicleTag = "vehicle_" + playerId.toString();
        for (org.bukkit.entity.Entity entity : world.getEntities()) {
            if (entity.hasMetadata(vehicleTag)) {
                int existingId = entity.getEntityId();
                vehicleEntities.put(playerId, existingId);
                vehicleTypes.put(playerId, vehicleType);
                for (Player viewer : viewers) {
                    sendMountPacket(viewer, existingId, npc.entityId);
                }
                plugin.getLogger().info("[Vehicle] 复用已存在载具: " + vehicleType + "，entityId=" + existingId + "，玩家 " + snapshot.getPlayerName());
                return;
            }
        }
        org.bukkit.entity.Entity vehicle = null;
        try {
            switch (vehicleType) {
                case "BOAT":
                    vehicle = world.spawn(loc, org.bukkit.entity.Boat.class);
                    break;
                case "MINECART":
                    vehicle = world.spawn(loc, org.bukkit.entity.Minecart.class);
                    break;
                default:
                    org.bukkit.entity.EntityType livingType = getVehicleEntityType(vehicleType);
                    if (livingType == null) {
                        livingType = resolveLivingVehicleType(vehicleType);
                    }
                    if (livingType != null) {
                        vehicle = world.spawnEntity(loc, livingType);
                    } else {
                        plugin.getLogger().warning("[Vehicle] 不支持的载具类型: " + vehicleType);
                        return;
                    }
                    break;
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[Vehicle] Bukkit生成载具失败: " + e.getMessage());
            return;
        }
        if (vehicle == null) {
            plugin.getLogger().warning("[Vehicle] 载具生成失败");
            return;
        }
        if (vehicle instanceof org.bukkit.entity.LivingEntity) {
            try {
                ((org.bukkit.entity.LivingEntity) vehicle).setAI(false);
            } catch (Throwable ignored) {
            }
        }
        vehicle.setGravity(false);
        vehicle.setInvulnerable(true);
        vehicle.setSilent(true);
        vehicle.setMetadata(vehicleTag, new org.bukkit.metadata.FixedMetadataValue(plugin, true));
        int vehicleEntityId = vehicle.getEntityId();
        vehicleEntities.put(playerId, vehicleEntityId);
        vehicleTypes.put(playerId, vehicleType);
        for (Player viewer : viewers) {
            sendMountPacket(viewer, vehicleEntityId, npc.entityId);
        }
        final int vid = vehicleEntityId;
        final int pid = npc.entityId;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            for (Player viewer : viewers) {
                sendMountPacket(viewer, vid, pid);
            }
        }, 3);
        plugin.getLogger().info("[Vehicle] 生成载具: " + vehicleType + "，entityId=" + vehicleEntityId + "，玩家 " + snapshot.getPlayerName());
    }
    /** 预留的载具生成方法 */
    private void spawnVehicleEntity(Player viewer, int entityId, String vehicleType, double x, double y, double z, float yaw) {
    }
    /** 解析生物类载具类型 */
    private org.bukkit.entity.EntityType resolveLivingVehicleType(String vehicleType) {
        try {
            org.bukkit.entity.EntityType type = org.bukkit.entity.EntityType.valueOf(vehicleType);
            if (type.isAlive() && type.isSpawnable()) {
                return type;
            }
        } catch (IllegalArgumentException ignored) {
        }
        return null;
    }
    /** 载具名转实体类型 */
    private org.bukkit.entity.EntityType getVehicleEntityType(String vehicleType) {
        switch (vehicleType) {
            case "BOAT":
                return org.bukkit.entity.EntityType.BOAT;
            case "HORSE":
                return org.bukkit.entity.EntityType.HORSE;
            case "PIG":
                return org.bukkit.entity.EntityType.PIG;
            case "MINECART":
            case "MINECART_TNT":
            case "MINECART_CHEST":
            case "MINECART_FURNACE":
            case "MINECART_HOPPER":
            case "MINECART_MOB_SPAWNER":
                return org.bukkit.entity.EntityType.MINECART;
            case "DONKEY":
                return org.bukkit.entity.EntityType.DONKEY;
            case "MULE":
                return org.bukkit.entity.EntityType.MULE;
            case "LLAMA":
                return org.bukkit.entity.EntityType.LLAMA;
            default:
                return null;
        }
    }
    /** 发送骑乘关系数据包 */
    private void sendMountPacket(Player viewer, int vehicleId, int passengerId) {
        try {
            PacketContainer mountPacket = new PacketContainer(PacketType.Play.Server.MOUNT);
            if (VersionUtil.is1_8()) {
                mountPacket.getIntegers().write(0, passengerId);
                mountPacket.getIntegers().write(1, vehicleId);
                plugin.getLogger().info("[Vehicle] 1.8 MOUNT包: passenger=" + passengerId + ", vehicle=" + vehicleId + ", viewer=" + viewer.getName());
            } else {
                mountPacket.getIntegers().write(0, vehicleId);
                mountPacket.getIntegerArrays().write(0, new int[]{passengerId});
                plugin.getLogger().info("[Vehicle] 1.9+ MOUNT包: vehicle=" + vehicleId + ", passengers=[" + passengerId + "], viewer=" + viewer.getName());
            }
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, mountPacket);
            plugin.getLogger().info("[Vehicle] MOUNT包发送成功: vehicle=" + vehicleId + ", passenger=" + passengerId);
        } catch (Exception e) {
            plugin.getLogger().warning("[Vehicle] 发送骑乘包失败: " + e.getMessage());
            e.printStackTrace();
        }
    }
    /** 更新载具位置 */
    private void updateVehiclePosition(PlayerSnapshot snapshot, NPC npc) {
        UUID playerId = snapshot.getPlayerId();
        Integer vehicleEntityId = vehicleEntities.get(playerId);
        if (vehicleEntityId == null) {
            return;
        }
        double vx = snapshot.getVehicleX();
        double vy = snapshot.getVehicleY();
        double vz = snapshot.getVehicleZ();
        float vyaw = snapshot.getVehicleYaw();
        if (replayWorld != null) {
            for (org.bukkit.entity.Entity entity : replayWorld.getEntities()) {
                if (entity.getEntityId() == vehicleEntityId) {
                    Location loc = new Location(replayWorld, vx, vy, vz, vyaw, 0);
                    entity.teleport(loc);
                    if (entity instanceof org.bukkit.entity.Boat) {
                        updateBoatPaddleAnimation(entity, snapshot);
                    }
                    break;
                }
            }
        }
        for (Player viewer : viewers) {
            sendEntityTeleportPacket(viewer, vehicleEntityId, vx, vy, vz, vyaw);
        }
    }
    /** 更新船桨划动动画 */
    private void updateBoatPaddleAnimation(org.bukkit.entity.Entity boat, PlayerSnapshot snapshot) {
        try {
            if (!VersionUtil.is1_8()) {
                Object nmsEntity = boat.getClass().getMethod("getHandle").invoke(boat);
                if (nmsEntity == null) return;
                Object dataWatcher = nmsEntity.getClass().getMethod("getDataWatcher").invoke(nmsEntity);
                if (dataWatcher == null) return;
                int paddleIndex = VersionUtil.is1_13OrAbove() ? 19 : 18;
                boolean isPaddling = snapshot.isUsingItem(); 
                Class<?> dataWatcherClass = dataWatcher.getClass();
                java.lang.reflect.Method setMethod = null;
                for (java.lang.reflect.Method m : dataWatcherClass.getMethods()) {
                    if (m.getName().equals("set") && m.getParameterCount() == 2) {
                        setMethod = m;
                        break;
                    }
                }
                if (setMethod != null) {
                    Class<?> dataWatcherObjectClass = VersionUtil.getNMSClass("DataWatcherObject");
                    if (dataWatcherObjectClass != null) {
                        Class<?> dataWatcherSerializerClass = VersionUtil.getNMSClass("DataWatcherSerializer");
                        Class<?> booleanSerializerClass = VersionUtil.getNMSClass("DataWatcherRegistry");
                        if (booleanSerializerClass != null) {
                            java.lang.reflect.Field booleanField = null;
                            for (java.lang.reflect.Field f : booleanSerializerClass.getFields()) {
                                if (f.getType().equals(dataWatcherSerializerClass) && 
                                    (f.getName().contains("BOOLEAN") || f.getName().contains("b"))) {
                                    booleanField = f;
                                    break;
                                }
                            }
                            if (booleanField != null) {
                                Object serializer = booleanField.get(null);
                                Object dwo = dataWatcherObjectClass.getConstructor(int.class, dataWatcherSerializerClass)
                                    .newInstance(paddleIndex, serializer);
                                byte paddleState = (byte) (isPaddling ? 3 : 0); 
                                setMethod.invoke(dataWatcher, dwo, paddleState);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
        }
    }
    /** 发送实体传送数据包 */
    private void sendEntityTeleportPacket(Player viewer, int entityId, double x, double y, double z, float yaw) {
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.ENTITY_TELEPORT);
            packet.getIntegers().write(0, entityId);
            if (VersionUtil.is1_8()) {
                packet.getIntegers().write(1, (int) Math.floor(x * 32.0D));
                packet.getIntegers().write(2, (int) Math.floor(y * 32.0D));
                packet.getIntegers().write(3, (int) Math.floor(z * 32.0D));
                packet.getBytes().write(0, (byte) (yaw * 256.0F / 360.0F));
                packet.getBytes().write(1, (byte) 0);
            } else {
                packet.getDoubles().write(0, x);
                packet.getDoubles().write(1, y);
                packet.getDoubles().write(2, z);
                packet.getBytes().write(0, (byte) (yaw * 256.0F / 360.0F));
                packet.getBytes().write(1, (byte) 0);
            }
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("[Vehicle] 发送载具传送包失败: " + e.getMessage());
        }
    }
    /** 移除玩家载具 */
    private void removeVehicle(UUID playerId, NPC npc) {
        Integer vehicleEntityId = vehicleEntities.remove(playerId);
        vehicleTypes.remove(playerId);
        if (vehicleEntityId != null) {
            if (npc != null) {
                for (Player viewer : viewers) {
                    sendUnmountPacket(viewer, vehicleEntityId, npc.getEntityId());
                }
            }
            if (replayWorld != null) {
                for (org.bukkit.entity.Entity entity : replayWorld.getEntities()) {
                    if (entity.getEntityId() == vehicleEntityId) {
                        entity.remove();
                        break;
                    }
                }
            }
        }
    }
    /** 发送解除骑乘数据包 */
    private void sendUnmountPacket(Player viewer, int vehicleId, int passengerId) {
        try {
            PacketContainer mountPacket = new PacketContainer(PacketType.Play.Server.MOUNT);
            if (VersionUtil.is1_8()) {
                mountPacket.getIntegers().write(0, passengerId);
                mountPacket.getIntegers().write(1, -1);
            } else {
                mountPacket.getIntegers().write(0, vehicleId);
                mountPacket.getIntegerArrays().write(0, new int[0]);
            }
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, mountPacket);
        } catch (Exception e) {
            plugin.getLogger().warning("[Vehicle] 发送解除骑乘包失败: " + e.getMessage());
        }
    }
    /** 发送实体销毁数据包 */
    private void sendEntityDestroyPacket(Player viewer, int entityId) {
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.ENTITY_DESTROY);
            packet.getIntegerArrays().write(0, new int[]{entityId});
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("[Vehicle] 发送实体销毁包失败: " + e.getMessage());
        }
    }
    /** 向观看者同步骑乘状态 */
    private void syncVehicleToViewer(Player viewer, PlayerSnapshot snapshot, NPC npc) {
        UUID playerId = snapshot.getPlayerId();
        Integer vehicleEntityId = vehicleEntities.get(playerId);
        if (vehicleEntityId == null) {
            return;
        }
        sendMountPacket(viewer, vehicleEntityId, npc.entityId);
    }
    /** 判断两快照坐标相同 */
    private boolean positionsEqual(PlayerSnapshot a, PlayerSnapshot b) {
        return Math.abs(a.getX() - b.getX()) < 0.001
                && Math.abs(a.getY() - b.getY()) < 0.001
                && Math.abs(a.getZ() - b.getZ()) < 0.001;
    }
    /** 判断两快照装备相同 */
    private boolean equipmentEqual(PlayerSnapshot a, PlayerSnapshot b) {
        if (a.getHeldItemId() != b.getHeldItemId()) return false;
        if (a.getHeldItemMetadata() != b.getHeldItemMetadata()) return false;
        if (a.getHeldItemAmount() != b.getHeldItemAmount()) return false;
        int[] armorA = a.getArmor();
        int[] armorB = b.getArmor();
        int[] metaA = a.getArmorMetadata();
        int[] metaB = b.getArmorMetadata();
        for (int i = 0; i < 4; i++) {
            if (armorA[i] != armorB[i] || metaA[i] != metaB[i]) {
                return false;
            }
        }
        return true;
    }
    /** 移除指定玩家的NPC */
    public void despawnNPC(UUID playerId) {
        NPC npc = npcs.remove(playerId);
        lastSnapshots.remove(playerId);
        forceSyncCounters.remove(playerId);
        if (npc != null) {
            removeVehicle(playerId, npc);
        }
        if (npc == null) return;
        npc.despawn();
    }
    /** 清除NPC快照差量缓存，下次updateNPC时全量刷新位置/装备/元数据 */
    public void forceRefreshNPC(UUID playerId) {
        lastSnapshots.remove(playerId);
    }
    /** 血量兜底：0血会让客户端自行移除实体，最低保持0.5 */
    private float clampHealth(float health) {
        return Math.max(0.5F, health);
    }
    /** 移除全部NPC和载具 */
    public void despawnAllNPCs() {
        for (UUID playerId : new ArrayList<>(npcs.keySet())) {
            despawnNPC(playerId);
        }
        vehicleEntities.clear();
        vehicleTypes.clear();
    }
    /** 播放玩家挥手动画 */
    public void playAnimation(UUID playerId) {
        NPC npc = npcs.get(playerId);
        if (npc != null) {
            npc.playAnimation();
        }
    }
    /** 播放玩家受击动画 */
    public void playHurtAnimation(UUID playerId) {
        NPC npc = npcs.get(playerId);
        if (npc != null) {
            npc.playHurtAnimation();
        }
    }
    /** 获取NPC位置 */
    public org.bukkit.Location getNPCLocation(UUID playerId) {
        NPC npc = npcs.get(playerId);
        if (npc != null) {
            return npc.location;
        }
        return null;
    }
    /** 随机获取一个NPC位置 */
    public org.bukkit.Location getRandomNPCLocation() {
        if (npcs.isEmpty()) {
            return null;
        }
        List<NPC> list = new ArrayList<>(npcs.values());
        return list.get(new java.util.Random().nextInt(list.size())).location;
    }
    /** 强制刷新所有NPC装备 */
    public void forceUpdateAllEquipment() {
        for (Map.Entry<UUID, PlayerSnapshot> entry : lastSnapshots.entrySet()) {
            UUID playerId = entry.getKey();
            PlayerSnapshot snapshot = entry.getValue();
            NPC npc = npcs.get(playerId);
            if (npc != null && snapshot != null) {
                npc.forceUpdateEquipment(snapshot);
            }
        }
    }
    /** 获取NPC数量 */
    public int getNPCCount() {
        return npcs.size();
    }
    /** 判断NPC是否存在 */
    public boolean hasNPC(UUID playerId) {
        return npcs.containsKey(playerId);
    }
    /** 向观看者同步全部NPC */
    public void syncViewers() {
        for (Player viewer : viewers) {
            for (Map.Entry<UUID, NPC> entry : npcs.entrySet()) {
                NPC npc = entry.getValue();
                Location loc = new Location(resolveWorld(null),
                        entry.getKey().hashCode() % 100, 64,
                        entry.getKey().hashCode() % 100);
                PlayerSnapshot snapshot = lastSnapshots.get(entry.getKey());
                if (snapshot != null) {
                    loc = new Location(resolveWorld(snapshot.getWorldName()),
                            snapshot.getX(), snapshot.getY(), snapshot.getZ(),
                            snapshot.getYaw(), snapshot.getPitch());
                }
                // 多世界回放：仅对与NPC同世界的观看者生成
                if (loc.getWorld() != null && viewer.getWorld() != null
                        && !loc.getWorld().equals(viewer.getWorld())) {
                    continue;
                }
                boolean freshlySpawned = npc.spawn(loc, viewer, false);
                if (snapshot != null) {
                    if (freshlySpawned) {
                        npc.forceUpdateEquipment(snapshot);
                        npc.lastSentEffects = new java.util.ArrayList<>();
                        npc.updateMetadata(snapshot);
                    }
                    npc.updateEquipment(snapshot);
                    npc.updatePotionEffects(snapshot);
                }
            }
        }
    }
    /** 按观看者当前世界同步NPC可见性(多世界回放)：离开旧世界移除NPC，进入新世界重生该世界NPC */
    public void syncViewerWorlds(Player viewer) {
        if (viewer == null || !viewer.isOnline()) {
            return;
        }
        for (Map.Entry<UUID, NPC> entry : npcs.entrySet()) {
            NPC npc = entry.getValue();
            Location loc = npc.getLocation();
            boolean sameWorld = loc != null && loc.getWorld() != null
                    && viewer.getWorld() != null && loc.getWorld().equals(viewer.getWorld());
            if (!sameWorld) {
                // 观看者已不在此NPC所在世界：从其客户端移除，防止坐标重叠时串台
                npc.despawnForViewer(viewer);
                continue;
            }
            if (!npc.isSpawnedFor(viewer)) {
                PlayerSnapshot snapshot = lastSnapshots.get(entry.getKey());
                if (snapshot == null || loc == null) {
                    continue;
                }
                npc.respawnForViewer(viewer, loc);
                final NPC fnpc = npc;
                final PlayerSnapshot snap = snapshot;
                final Player fviewer = viewer;
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    if (fnpc.isSpawnedFor(fviewer) && fviewer.isOnline()) {
                        fnpc.forceUpdateEquipment(snap);
                        fnpc.lastSentEffects = new java.util.ArrayList<>();
                        fnpc.updateMetadata(snap);
                        fnpc.updatePotionEffects(snap);
                    }
                }, 2);
            }
        }
    }
    /** 清理NPC与载具资源 */
    public void cleanup() {
        cancelAllPendingTasks();
        despawnAllNPCs();
        removeAllVehicleEntities();
        vehicleEntities.clear();
        vehicleTypes.clear();
    }
    /** 移除世界中的载具实体 */
    private void removeAllVehicleEntities() {
        if (replayWorld == null) return;
        // 多世界回放：载具可能分布在主世界与各额外回放世界
        java.util.Set<org.bukkit.World> worlds = new java.util.HashSet<>();
        worlds.add(replayWorld);
        worlds.addAll(worldMap.values());
        for (Integer entityId : vehicleEntities.values()) {
            if (entityId == null) continue;
            for (org.bukkit.World world : worlds) {
                for (org.bukkit.entity.Entity entity : world.getEntities()) {
                    if (entity.getEntityId() == entityId) {
                        entity.remove();
                        break;
                    }
                }
            }
        }
    }
    /** 全量清理含观看者列表 */
    public void fullCleanup() {
        cancelAllPendingTasks();
        despawnAllNPCs();
        viewers.clear();
    }
    /** 获取指定NPC对象 */
    public NPC getNPC(UUID playerId) {
        return npcs.get(playerId);
    }
    /** 获取全部NPC列表 */
    public java.util.List<NPC> getAllNPCs() {
        return new java.util.ArrayList<>(npcs.values());
    }
    /** 获取玩家最新快照 */
    public PlayerSnapshot getLastSnapshot(UUID playerId) {
        return lastSnapshots.get(playerId);
    }
    /** 登记待取消任务ID */
    private void trackTaskId(int taskId) {
        pendingTaskIds.add(taskId);
    }
    /** 注销任务ID */
    private void untrackTaskId(int taskId) {
        pendingTaskIds.remove(taskId);
    }
    /** 取消所有待处理任务 */
    public void cancelAllPendingTasks() {
        for (int taskId : new ArrayList<>(pendingTaskIds)) {
            plugin.getServer().getScheduler().cancelTask(taskId);
            pendingTaskIds.remove(taskId);
        }
    }
    /** NPC实体封装类 */
    public class NPC {
        private static final double POSITION_THRESHOLD = 0.01;
        private static final float ROTATION_THRESHOLD = 1.0f;
        private static final String NAMETAG_TEAM_PREFIX = "hyt_";
        private final int entityId;
        private final UUID uuid;
        private final UUID profileUuid;
        private final String name;
        private final String gameProfileName;
        private final String nametagTeamName;
        private String displayName;
        private String tabDisplayName;
        private boolean spectator;
        private Location location;
        private String skinTexture;
        private String skinSignature;
        private java.util.Map<String, String[]> profileProperties;
        private java.util.List<PotionEffectData> lastSentEffects;
        private boolean pendingPotionReapply;
        private final java.util.Set<UUID> spawnedViewers = new java.util.HashSet<>();
        private double lastSentX;
        private double lastSentY;
        private double lastSentZ;
        private float lastSentYaw;
        private float lastSentPitch;
        private boolean lastSentOnGround;
        private final org.bukkit.inventory.ItemStack[] lastEquipment = new org.bukkit.inventory.ItemStack[5];
        /** 初始化NPC基础信息 */
        public NPC(int entityId, UUID uuid, String name, String displayName, boolean spectator) {
            this.entityId = entityId;
            this.uuid = uuid;
            this.profileUuid = new UUID(0x4E504353L, entityId);
            this.name = name;
            this.gameProfileName = buildGameProfileName(name);
            this.nametagTeamName = NAMETAG_TEAM_PREFIX + entityId;
            this.displayName = displayName;
            this.tabDisplayName = displayName;
            this.spectator = spectator;
            this.lastSentEffects = new java.util.ArrayList<>();
            this.lastSentX = Double.MAX_VALUE;
            this.lastSentY = Double.MAX_VALUE;
            this.lastSentZ = Double.MAX_VALUE;
            this.lastSentYaw = Float.MAX_VALUE;
        }
        /** 获取实体ID */
        public int getEntityId() { return entityId; }
        /** 获取位置副本 */
        public Location getLocation() { return location != null ? location.clone() : null; }
        /** 观看者是否与NPC同世界(多世界回放防串台过滤) */
        private boolean visibleTo(Player viewer) {
            return location == null || location.getWorld() == null
                    || viewer == null || viewer.getWorld() == null
                    || viewer.getWorld().equals(location.getWorld());
        }
        /** 该观看者客户端是否已生成此NPC */
        public boolean isSpawnedFor(Player viewer) {
            return viewer != null && spawnedViewers.contains(viewer.getUniqueId());
        }
        /** 仅对单个观看者移除NPC(观看者切换回放世界时) */
        public void despawnForViewer(Player viewer) {
            if (viewer == null || !viewer.isOnline() || !spawnedViewers.remove(viewer.getUniqueId())) {
                return;
            }
            try {
                WrappedGameProfile profile = createGameProfile();
                if (tabListManager != null) {
                    tabListManager.removeNPCFromTab(viewer, profile);
                } else {
                    PacketContainer infoRemove = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
                    infoRemove.getModifier().writeDefaults();
                    PlayerInfoData data = new PlayerInfoData(profile, 1, EnumWrappers.NativeGameMode.SURVIVAL,
                            WrappedChatComponent.fromText(displayName));
                    infoRemove.getPlayerInfoDataLists().write(0, Collections.singletonList(data));
                    infoRemove.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.REMOVE_PLAYER);
                    ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, infoRemove);
                }
                PacketContainer destroyPacket = new PacketContainer(PacketType.Play.Server.ENTITY_DESTROY);
                destroyPacket.getModifier().writeDefaults();
                destroyPacket.getIntegerArrays().write(0, new int[]{entityId});
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, destroyPacket);
            } catch (Exception e) {
                plugin.getLogger().warning("移除跨世界NPC失败: " + e.getMessage());
            }
        }
        /** 获取玩家名 */
        public String getName() {
            return name;
        }
        /** 获取玩家UUID */
        public UUID getUuid() {
            return uuid;
        }
        /** 获取皮肤材质 */
        public String getSkinTexture() {
            return skinTexture;
        }
        /** 获取皮肤签名 */
        public String getSkinSignature() {
            return skinSignature;
        }
        /** 设置皮肤数据 */
        public void setSkin(String texture, String signature) {
            this.skinTexture = texture;
            this.skinSignature = signature;
        }
        /** 设置档案属性 */
        public void setProfileProperties(java.util.Map<String, String[]> properties) {
            this.profileProperties = properties;
        }
        /** 刷新皮肤并重生NPC */
        public void refreshSkin(String texture, String signature, PlayerSnapshot snapshot) {
            this.skinTexture = texture;
            this.skinSignature = signature;
            if (this.profileProperties == null) {
                this.profileProperties = new java.util.HashMap<>();
            }
            this.profileProperties.put("textures", new String[]{texture, signature});
            WrappedGameProfile profile = createGameProfile();
            PacketContainer destroyPacket = new PacketContainer(PacketType.Play.Server.ENTITY_DESTROY);
            destroyPacket.getModifier().writeDefaults();
            destroyPacket.getIntegerArrays().write(0, new int[]{entityId});
            for (Player viewer : viewers) {
                if (tabListManager != null) {
                    tabListManager.removeNPCFromTab(viewer, profile);
                } else {
                    PacketContainer infoRemove = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
                    infoRemove.getModifier().writeDefaults();
                    PlayerInfoData data = new PlayerInfoData(profile, 1, EnumWrappers.NativeGameMode.SURVIVAL,
                            WrappedChatComponent.fromText(displayName));
                    infoRemove.getPlayerInfoDataLists().write(0, Collections.singletonList(data));
                    infoRemove.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.REMOVE_PLAYER);
                    ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, infoRemove);
                }
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, destroyPacket);
            }
            spawnedViewers.clear();
            final PlayerSnapshot snap = snapshot;
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                for (Player viewer : viewers) {
                    if (location != null) {
                        spawn(location, viewer, false);
                    }
                }
                if (snap != null) {
                    forceUpdateEquipment(snap);
                    updateMetadata(snap);
                    updatePotionEffects(snap);
                }
            }, 2);
        }
        /** 创建游戏档案对象 */
        private WrappedGameProfile createGameProfile() {
            WrappedGameProfile profile = new WrappedGameProfile(profileUuid, gameProfileName);
            if (profileProperties != null && !profileProperties.isEmpty()) {
                for (Map.Entry<String, String[]> entry : profileProperties.entrySet()) {
                    String[] data = entry.getValue();
                    if (data != null && data.length >= 2 && data[0] != null) {
                        profile.getProperties().put(entry.getKey(),
                            new WrappedSignedProperty(entry.getKey(), data[0],
                                data.length > 1 ? data[1] : null));
                    }
                }
            } else if (skinTexture != null && skinSignature != null) {
                profile.getProperties().put("textures",
                    new WrappedSignedProperty("textures", skinTexture, skinSignature));
            }
            return profile;
        }
        /** 判断位置是否已变化 */
        private boolean hasLocationChanged(Location newLoc, boolean newOnGround) {
            if (newLoc == null) {
                return false;
            }
            boolean posChanged = Math.abs(newLoc.getX() - lastSentX) > POSITION_THRESHOLD
                    || Math.abs(newLoc.getY() - lastSentY) > POSITION_THRESHOLD
                    || Math.abs(newLoc.getZ() - lastSentZ) > POSITION_THRESHOLD;
            boolean rotChanged = Math.abs(newLoc.getYaw() - lastSentYaw) > ROTATION_THRESHOLD
                    || Math.abs(newLoc.getPitch() - lastSentPitch) > ROTATION_THRESHOLD;
            boolean groundChanged = newOnGround != lastSentOnGround;
            return posChanged || rotChanged || groundChanged;
        }
        /** 更新NPC显示名 */
        public void updateDisplayName(String newDisplayName) {
            this.displayName = newDisplayName;
            this.tabDisplayName = newDisplayName;
            WrappedGameProfile profile = createGameProfile();
            for (Player viewer : viewers) {
                if (tabListManager != null) {
                    tabListManager.removeNPCFromTab(viewer, profile);
                    tabListManager.addNPCToTab(viewer, profile, 0, displayName);
                } else {
                    PacketContainer infoRemove = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
                    infoRemove.getModifier().writeDefaults();
                    PlayerInfoData data = new PlayerInfoData(profile, 1, EnumWrappers.NativeGameMode.SURVIVAL, WrappedChatComponent.fromText(displayName));
                    infoRemove.getPlayerInfoDataLists().write(0, Collections.singletonList(data));
                    infoRemove.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.REMOVE_PLAYER);
                    ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, infoRemove);
                    PacketContainer infoAdd = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
                    infoAdd.getModifier().writeDefaults();
                    infoAdd.getPlayerInfoDataLists().write(0, Collections.singletonList(data));
                    infoAdd.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.ADD_PLAYER);
                    ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, infoAdd);
                }
            }
            applyCustomNameToNametag(newDisplayName);
            applyNametagPrefix(computeNametagPrefix(newDisplayName));
        }
        /** 设置TAB队伍显示名 */
        public void setTeamTabDisplayName(String teamPrefix, ChatColor teamColor) {
            String prefix = teamPrefix != null ? teamPrefix : "";
            String newTabName;
            if (!prefix.isEmpty()) {
                newTabName = prefix + name;
            } else if (teamColor != null && teamColor != ChatColor.WHITE && teamColor != ChatColor.RESET) {
                newTabName = teamColor.toString() + name;
            } else {
                newTabName = name;
            }
            this.tabDisplayName = newTabName;
            WrappedGameProfile profile = createGameProfile();
            for (Player viewer : viewers) {
                if (tabListManager != null) {
                    tabListManager.removeNPCFromTab(viewer, profile);
                    tabListManager.addNPCToTab(viewer, profile, 0, tabDisplayName);
                } else {
                    PacketContainer infoRemove = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
                    infoRemove.getModifier().writeDefaults();
                    PlayerInfoData removeData = new PlayerInfoData(profile, 1, EnumWrappers.NativeGameMode.SURVIVAL,
                            WrappedChatComponent.fromText(tabDisplayName));
                    infoRemove.getPlayerInfoDataLists().write(0, Collections.singletonList(removeData));
                    infoRemove.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.REMOVE_PLAYER);
                    try {
                        ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, infoRemove);
                    } catch (Exception e) {
                        plugin.getLogger().warning("发送NPC TAB移除包失败: " + e.getMessage());
                    }
                    PacketContainer infoAdd = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
                    infoAdd.getModifier().writeDefaults();
                    PlayerInfoData addData = new PlayerInfoData(profile, 1, EnumWrappers.NativeGameMode.SURVIVAL,
                            WrappedChatComponent.fromText(tabDisplayName));
                    infoAdd.getPlayerInfoDataLists().write(0, Collections.singletonList(addData));
                    infoAdd.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.ADD_PLAYER);
                    try {
                        ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, infoAdd);
                    } catch (Exception e) {
                        plugin.getLogger().warning("发送NPC TAB显示名更新包失败: " + e.getMessage());
                    }
                }
            }
        }
        /** 设置头顶名称标签 */
        public void applyCustomNameToNametag(String customName) {
            try {
                if (VersionUtil.is1_8()) {
                    Class<?> dwClass = VersionUtil.getNMSClass("DataWatcher");
                    Object watcher = dwClass.newInstance();
                    java.lang.reflect.Method addMethod = dwClass.getMethod("a", int.class, Object.class);
                    addMethod.invoke(watcher, 2, customName);   
                    addMethod.invoke(watcher, 3, (byte) 0x20);  
                    Class<?> packetClass = VersionUtil.getNMSClass("PacketPlayOutEntityMetadata");
                    Object nmsPacket = packetClass.getConstructor(int.class, dwClass, boolean.class)
                            .newInstance(entityId, watcher, true);
                    sendNMSPacket(nmsPacket);
                } else {
                    Class<?> entityClass = VersionUtil.getNMSClass("Entity");
                    Class<?> dwClass = VersionUtil.getNMSClass("DataWatcher");
                    Object watcher = dwClass.getConstructor(entityClass).newInstance(new Object[]{null});
                    Class<?> dwoClass = VersionUtil.getNMSClass("DataWatcherObject");
                    Class<?> dwsClass = VersionUtil.getNMSClass("DataWatcherSerializer");
                    Object stringSerializer = findDataWatcherSerializer("java.lang.String");
                    Object boolSerializer = findDataWatcherSerializer("java.lang.Boolean");
                    if (stringSerializer == null || boolSerializer == null) {
                        plugin.getLogger().warning("找不到DataWatcher序列化器 string=" + stringSerializer + " bool=" + boolSerializer);
                        return;
                    }
                    Object dwoName = dwoClass.getConstructor(int.class, dwsClass).newInstance(2, stringSerializer);
                    dwClass.getMethod("register", dwoClass, Object.class).invoke(watcher, dwoName, customName);
                    Object dwoVisible = dwoClass.getConstructor(int.class, dwsClass).newInstance(3, boolSerializer);
                    dwClass.getMethod("register", dwoClass, Object.class).invoke(watcher, dwoVisible, true);
                    Class<?> packetClass = VersionUtil.getNMSClass("PacketPlayOutEntityMetadata");
                    Object nmsPacket = packetClass.getConstructor(int.class, dwClass, boolean.class)
                            .newInstance(entityId, watcher, true);
                    sendNMSPacket(nmsPacket);
                }
            } catch (Throwable e) {
                plugin.getLogger().warning("发送自定义名称元数据失败(" + customName + "): " + e);
            }
        }
        /** 查找序列化器对象 */
        private static Object findDataWatcherSerializer(String typeName) {
            try {
                Class<?> dwrClass = VersionUtil.getNMSClass("DataWatcherRegistry");
                if (dwrClass == null) {
                    return null;
                }
                for (java.lang.reflect.Field field : dwrClass.getDeclaredFields()) {
                    java.lang.reflect.Type generic = field.getGenericType();
                    if (generic != null && generic.getTypeName().contains(typeName)) {
                        try {
                            field.setAccessible(true);
                            Object value = field.get(null);
                            if (value != null) {
                                return value;
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            return null;
        }
        /** 计算名称前缀部分 */
        private String computeNametagPrefix(String fullDisplay) {
            if (fullDisplay == null || name == null || fullDisplay.length() <= name.length() || !fullDisplay.endsWith(name)) {
                return "";
            }
            return fullDisplay.substring(0, fullDisplay.length() - name.length());
        }
        /** 应用头顶前缀给观看者 */
        public void applyNametagPrefix(String prefix) {
            for (Player viewer : viewers) {
                applyNametagPrefixToViewer(viewer, prefix);
            }
        }
        /** 对单个观看者应用前缀 */
        private void applyNametagPrefixToViewer(Player viewer, String prefix) {
            try {
                org.bukkit.scoreboard.Scoreboard scoreboard = viewer.getScoreboard();
                if (scoreboard == null) {
                    return;
                }
                String safePrefix = (prefix == null || prefix.isEmpty()) ? "" : prefix;
                if (safePrefix.length() > 16) safePrefix = safePrefix.substring(0, 16);
                boolean inOtherTeam = false;
                for (org.bukkit.scoreboard.Team t : scoreboard.getTeams()) {
                    if (t.getName().equals(nametagTeamName)) {
                        continue;
                    }
                    if (t.hasEntry(gameProfileName)) {
                        inOtherTeam = true;
                        break;
                    }
                }
                if (safePrefix.isEmpty() && inOtherTeam) {
                    return;
                }
                org.bukkit.scoreboard.Team team = scoreboard.getTeam(nametagTeamName);
                if (team == null) {
                    team = scoreboard.registerNewTeam(nametagTeamName);
                }
                team.setPrefix(safePrefix);
                if (!safePrefix.isEmpty() || !inOtherTeam) {
                    for (org.bukkit.scoreboard.Team t : scoreboard.getTeams()) {
                        if (t == team) {
                            continue;
                        }
                        if (t.hasEntry(gameProfileName)) {
                            try {
                                t.removeEntry(gameProfileName);
                            } catch (Exception ignored) {
                            }
                        }
                    }
                    if (!team.hasEntry(gameProfileName)) {
                        team.addEntry(gameProfileName);
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().warning("应用头顶标签前缀失败(" + name + "): " + e.getMessage());
            }
        }
        /** 生成NPC（延迟发送） */
        public boolean spawn(Location loc, Player player) {
            return spawn(loc, player, true);
        }
        /** 生成NPC给指定观看者 */
        public boolean spawn(Location loc, Player player, boolean delaySpawn) {
            if (!spawnedViewers.add(player.getUniqueId())) {
                this.location = loc;
                return false;
            }
            this.location = loc;
            this.lastSentX = loc.getX();
            this.lastSentY = loc.getY();
            this.lastSentZ = loc.getZ();
            this.lastSentYaw = loc.getYaw();
            this.lastSentPitch = loc.getPitch();
            this.lastSentOnGround = false;
            WrappedGameProfile profile = createGameProfile();
            PacketContainer infoAdd = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
            infoAdd.getModifier().writeDefaults();
            PlayerInfoData data = new PlayerInfoData(profile, 1, EnumWrappers.NativeGameMode.SURVIVAL, WrappedChatComponent.fromText(tabDisplayName));
            infoAdd.getPlayerInfoDataLists().write(0, Collections.singletonList(data));
            infoAdd.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.ADD_PLAYER);
            ProtocolLibrary.getProtocolManager().sendServerPacket(player, infoAdd);
            PacketContainer spawnPacket = new PacketContainer(PacketType.Play.Server.NAMED_ENTITY_SPAWN);
            spawnPacket.getModifier().writeDefaults();
            spawnPacket.getIntegers().write(0, entityId);
            if (VersionUtil.is1_8()) {
                spawnPacket.getIntegers().write(1, (int) Math.floor(loc.getX() * 32.0D));
                spawnPacket.getIntegers().write(2, (int) Math.floor(loc.getY() * 32.0D));
                spawnPacket.getIntegers().write(3, (int) Math.floor(loc.getZ() * 32.0D));
                spawnPacket.getBytes().write(0, (byte) (loc.getYaw() * 256.0F / 360.0F));
                spawnPacket.getBytes().write(1, (byte) (loc.getPitch() * 256.0F / 360.0F));
                spawnPacket.getIntegers().write(4, 0);
                applySkinFlagsToSpawnPacket(spawnPacket);
            } else {
                spawnPacket.getUUIDs().write(0, profileUuid);
                spawnPacket.getDoubles().write(0, loc.getX());
                spawnPacket.getDoubles().write(1, loc.getY());
                spawnPacket.getDoubles().write(2, loc.getZ());
                spawnPacket.getBytes().write(0, (byte) (loc.getYaw() * 256.0F / 360.0F));
                spawnPacket.getBytes().write(1, (byte) (loc.getPitch() * 256.0F / 360.0F));
                applySkinFlagsToSpawnPacket(spawnPacket);
            }
            if (delaySpawn) {
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    ProtocolLibrary.getProtocolManager().sendServerPacket(player, spawnPacket);
                    applyCustomNameToNametag(displayName);
                    applyNametagPrefixToViewer(player, computeNametagPrefix(displayName));
                }, 2);
            } else {
                ProtocolLibrary.getProtocolManager().sendServerPacket(player, spawnPacket);
                applyCustomNameToNametag(displayName);
                applyNametagPrefixToViewer(player, computeNametagPrefix(displayName));
            }
            return true;
        }
        /** 为观看者重新生成NPC */
        public void respawnForViewer(Player player, Location loc) {
            if (player == null || !player.isOnline() || loc == null) {
                return;
            }
            spawnedViewers.remove(player.getUniqueId());
            spawn(loc, player, false);
        }
        /** 设置生成包皮肤标志 */
        private void applySkinFlagsToSpawnPacket(PacketContainer spawnPacket) {
            try {
                int skinFlagsIndex = VersionUtil.getSkinFlagsIndex();
                Object watcher;
                if (VersionUtil.is1_8()) {
                    Class<?> dwClass = VersionUtil.getNMSClass("DataWatcher");
                    watcher = dwClass.newInstance();
                    dwClass.getMethod("a", int.class, Object.class).invoke(watcher, skinFlagsIndex, (byte) 0xFF);
                } else {
                    Class<?> entityClass = VersionUtil.getNMSClass("Entity");
                    Class<?> dwClass = VersionUtil.getNMSClass("DataWatcher");
                    watcher = dwClass.getConstructor(entityClass).newInstance(new Object[]{null});
                    Class<?> dwrClass = VersionUtil.getNMSClass("DataWatcherRegistry");
                    Object byteSerializer = dwrClass.getField("a").get(null);
                    Class<?> dwoClass = VersionUtil.getNMSClass("DataWatcherObject");
                    Class<?> dwsClass = VersionUtil.getNMSClass("DataWatcherSerializer");
                    Object dwo = dwoClass.getConstructor(int.class, dwsClass).newInstance(skinFlagsIndex, byteSerializer);
                    dwClass.getMethod("register", dwoClass, Object.class).invoke(watcher, dwo, (byte) 0xFF);
                }
                Object handle = spawnPacket.getHandle();
                Class<?> dwClass = VersionUtil.getNMSClass("DataWatcher");
                for (java.lang.reflect.Field field : handle.getClass().getDeclaredFields()) {
                    if (dwClass.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        field.set(handle, watcher);
                        return;
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().warning("在生成数据包中设置皮肤标志失败: " + e.getMessage());
            }
        }
        /** 传送NPC到指定位置 */
        public void teleport(Location loc, boolean onGround) {
            if (!hasLocationChanged(loc, onGround)) {
                this.location = loc;
                return;
            }
            this.location = loc;
            this.lastSentX = loc.getX();
            this.lastSentY = loc.getY();
            this.lastSentZ = loc.getZ();
            this.lastSentYaw = loc.getYaw();
            this.lastSentPitch = loc.getPitch();
            this.lastSentOnGround = onGround;
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.ENTITY_TELEPORT);
            packet.getModifier().writeDefaults();
            packet.getIntegers().write(0, entityId);
            if (VersionUtil.is1_8()) {
                packet.getIntegers().write(1, (int) Math.floor(loc.getX() * 32.0D));
                packet.getIntegers().write(2, (int) Math.floor(loc.getY() * 32.0D));
                packet.getIntegers().write(3, (int) Math.floor(loc.getZ() * 32.0D));
                packet.getBytes().write(0, (byte) (loc.getYaw() * 256.0F / 360.0F));
                packet.getBytes().write(1, (byte) (loc.getPitch() * 256.0F / 360.0F));
            } else {
                packet.getDoubles().write(0, loc.getX());
                packet.getDoubles().write(1, loc.getY());
                packet.getDoubles().write(2, loc.getZ());
                packet.getBytes().write(0, (byte) (loc.getYaw() * 256.0F / 360.0F));
                packet.getBytes().write(1, (byte) (loc.getPitch() * 256.0F / 360.0F));
                packet.getBooleans().write(0, onGround);
            }
            for (Player viewer : viewers) {
                if (!spawnedViewers.contains(viewer.getUniqueId()) || !visibleTo(viewer)) {
                    continue;
                }
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
            }
        }
        /** 更新NPC朝向视角 */
        public void look(float yaw, float pitch) {
            this.lastSentYaw = yaw;
            this.lastSentPitch = pitch;
            if (location != null) {
                location.setYaw(yaw);
                location.setPitch(pitch);
            }
            PacketContainer lookPacket = new PacketContainer(PacketType.Play.Server.ENTITY_LOOK);
            lookPacket.getModifier().writeDefaults();
            lookPacket.getIntegers().write(0, entityId);
            lookPacket.getBytes().write(0, (byte) (yaw * 256.0F / 360.0F));
            lookPacket.getBytes().write(1, (byte) (pitch * 256.0F / 360.0F));
            lookPacket.getBooleans().write(0, true);
            PacketContainer headPacket = new PacketContainer(PacketType.Play.Server.ENTITY_HEAD_ROTATION);
            headPacket.getModifier().writeDefaults();
            headPacket.getIntegers().write(0, entityId);
            headPacket.getBytes().write(0, (byte) (yaw * 256.0F / 360.0F));
            for (Player viewer : viewers) {
                if (!spawnedViewers.contains(viewer.getUniqueId()) || !visibleTo(viewer)) {
                    continue;
                }
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, lookPacket);
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, headPacket);
            }
        }
        /** 更新头部旋转 */
        public void updateHeadRotation(float yaw) {
            PacketContainer headPacket = new PacketContainer(PacketType.Play.Server.ENTITY_HEAD_ROTATION);
            headPacket.getModifier().writeDefaults();
            headPacket.getIntegers().write(0, entityId);
            headPacket.getBytes().write(0, (byte) (yaw * 256.0F / 360.0F));
            for (Player viewer : viewers) {
                if (!spawnedViewers.contains(viewer.getUniqueId()) || !visibleTo(viewer)) {
                    continue;
                }
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, headPacket);
            }
        }
        /** 更新NPC装备 */
        public void updateEquipment(PlayerSnapshot snapshot) {
            if (snapshot.getInventory() != null && !snapshot.getInventory().isEmpty()) {
                InventoryItemData chestData = snapshot.getInventoryItem(38);
                if (chestData != null) {
                    updateEquipmentSlot(3, chestData.toItemStack());
                } else {
                    updateEquipmentSlot(3, new ItemStack(Material.AIR));
                }
                InventoryItemData helmetData = snapshot.getInventoryItem(39);
                if (helmetData != null) {
                    updateEquipmentSlot(4, helmetData.toItemStack());
                } else {
                    updateEquipmentSlot(4, new ItemStack(Material.AIR));
                }
                InventoryItemData leggingsData = snapshot.getInventoryItem(37);
                if (leggingsData != null) {
                    updateEquipmentSlot(2, leggingsData.toItemStack());
                } else {
                    updateEquipmentSlot(2, new ItemStack(Material.AIR));
                }
                InventoryItemData bootsData = snapshot.getInventoryItem(36);
                if (bootsData != null) {
                    updateEquipmentSlot(1, bootsData.toItemStack());
                } else {
                    updateEquipmentSlot(1, new ItemStack(Material.AIR));
                }
                InventoryItemData mainHandData = snapshot.getInventoryItem(snapshot.getHeldItemSlot());
                if (mainHandData != null) {
                    updateEquipmentSlot(0, mainHandData.toItemStack());
                } else {
                    updateEquipmentSlot(0, new ItemStack(Material.AIR));
                }
            } else {
                int[] armor = snapshot.getArmor();
                int[] armorMeta = snapshot.getArmorMetadata();
                for (int i = 0; i < 4; i++) {
                    ItemStack item = null;
                    if (armor[i] != 0) {
                        Material material = Material.getMaterial(armor[i]);
                        if (material != null) {
                            item = new ItemStack(material, 1, (short) 0);
                            if (material == Material.LEATHER_HELMET || material == Material.LEATHER_CHESTPLATE ||
                                material == Material.LEATHER_LEGGINGS || material == Material.LEATHER_BOOTS) {
                                LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
                                int colorValue = armorMeta[i];
                                int r = (colorValue >> 16) & 0xFF;
                                int g = (colorValue >> 8) & 0xFF;
                                int b = colorValue & 0xFF;
                                meta.setColor(Color.fromRGB(r, g, b));
                                item.setItemMeta(meta);
                            }
                        }
                    }
                    if (item == null) {
                        item = new ItemStack(Material.AIR);
                    }
                    updateEquipmentSlot(i + 1, item);
                }
                ItemStack heldItem = null;
                if (snapshot.getHeldItemId() != 0) {
                    Material material = Material.getMaterial(snapshot.getHeldItemId());
                    if (material != null) {
                        heldItem = new ItemStack(material, snapshot.getHeldItemAmount(), (short) snapshot.getHeldItemMetadata());
                    }
                }
                if (heldItem == null) {
                    heldItem = new ItemStack(Material.AIR);
                }
                updateEquipmentSlot(0, heldItem);
            }
        }
        /** 强制刷新NPC装备 */
        public void forceUpdateEquipment(PlayerSnapshot snapshot) {
            java.util.Arrays.fill(lastEquipment, null);
            updateEquipment(snapshot);
        }
        /** 更新单个装备槽位 */
        private void updateEquipmentSlot(int slot, ItemStack item) {
            org.bukkit.inventory.ItemStack sent = (item == null || item.getType() == Material.AIR) ? null : item;
            if (java.util.Objects.equals(sent, lastEquipment[slot])) {
                return;
            }
            lastEquipment[slot] = sent;
            try {
                PacketContainer packet = new PacketContainer(PacketType.Play.Server.ENTITY_EQUIPMENT);
                packet.getIntegers().write(0, entityId);
                if (VersionUtil.is1_8()) {
                    packet.getIntegers().write(1, slot);
                    if (item == null || item.getType() == Material.AIR) {
                        packet.getItemModifier().write(0, null);
                    } else {
                        packet.getItemModifier().write(0, item);
                    }
                } else {
                    EnumWrappers.ItemSlot itemSlot;
                    switch (slot) {
                        case 0: itemSlot = EnumWrappers.ItemSlot.MAINHAND; break;
                        case 1: itemSlot = EnumWrappers.ItemSlot.FEET; break;
                        case 2: itemSlot = EnumWrappers.ItemSlot.LEGS; break;
                        case 3: itemSlot = EnumWrappers.ItemSlot.CHEST; break;
                        case 4: itemSlot = EnumWrappers.ItemSlot.HEAD; break;
                        default: itemSlot = EnumWrappers.ItemSlot.MAINHAND;
                    }
                    packet.getItemSlots().write(0, itemSlot);
                    if (item == null || item.getType() == Material.AIR) {
                        packet.getItemModifier().write(0, new ItemStack(Material.AIR));
                    } else {
                        packet.getItemModifier().write(0, item);
                    }
                }
                for (Player viewer : viewers) {
                    if (!visibleTo(viewer)) {
                        continue;
                    }
                    ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("更新装备槽位 " + slot + " 失败: " + e.getMessage());
            }
        }
        /** 播放挥手动画包 */
        public void playAnimation() {
            PacketContainer animationPacket = new PacketContainer(PacketType.Play.Server.ANIMATION);
            animationPacket.getModifier().writeDefaults();
            animationPacket.getIntegers().write(0, entityId);
            animationPacket.getIntegers().write(1, 0);
            for (Player viewer : viewers) {
                if (!spawnedViewers.contains(viewer.getUniqueId()) || !visibleTo(viewer)) {
                    continue;
                }
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, animationPacket);
            }
        }
        /** 播放受击动画包 */
        public void playHurtAnimation() {
            if (viewers.isEmpty()) {
                plugin.getLogger().warning("无法播放受击动画: 没有观看者");
                return;
            }
            if (location == null) {
                plugin.getLogger().warning("无法播放受击动画: NPC尚未生成 (location为null)");
                return;
            }
            try {
                PacketContainer statusPacket = new PacketContainer(PacketType.Play.Server.ENTITY_STATUS);
                statusPacket.getModifier().writeDefaults();
                statusPacket.getIntegers().write(0, entityId);
                statusPacket.getBytes().write(0, (byte) 2);
                for (Player viewer : viewers) {
                    if (!spawnedViewers.contains(viewer.getUniqueId()) || !visibleTo(viewer)) {
                        continue;
                    }
                    ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, statusPacket);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("发送受击动画数据包失败: " + e.getMessage());
            }
        }
        /** 计算药水粒子颜色 */
        private int calculatePotionColor(java.util.List<PotionEffectData> effects) {
            if (effects == null || effects.isEmpty()) {
                return 0;
            }
            float r = 0, g = 0, b = 0;
            float totalWeight = 0;
            for (PotionEffectData effect : effects) {
                if (!effect.hasParticles()) continue;
                int effectId = effect.getEffectId();
                org.bukkit.Color color = getPotionColorById(effectId);
                if (color != null) {
                    int weight = effect.getAmplifier() + 1;
                    r += color.getRed() * weight;
                    g += color.getGreen() * weight;
                    b += color.getBlue() * weight;
                    totalWeight += weight;
                }
            }
            if (totalWeight <= 0) return 0;
            int red = (int) (r / totalWeight);
            int green = (int) (g / totalWeight);
            int blue = (int) (b / totalWeight);
            return (red << 16) | (green << 8) | blue;
        }
        /** 判断是否有环境效果 */
        private boolean isAnyAmbient(java.util.List<PotionEffectData> effects) {
            if (effects == null || effects.isEmpty()) return false;
            for (PotionEffectData effect : effects) {
                if (effect.isAmbient()) return true;
            }
            return false;
        }
        /** 按效果ID取颜色 */
        private static org.bukkit.Color getPotionColorById(int effectId) {
            switch (effectId) {
                case 1: return org.bukkit.Color.fromRGB(0x7C, 0xAF, 0xC6); 
                case 2: return org.bukkit.Color.fromRGB(0x5A, 0x6C, 0x81); 
                case 3: return org.bukkit.Color.fromRGB(0xD9, 0xC0, 0x43); 
                case 4: return org.bukkit.Color.fromRGB(0x4A, 0x42, 0x17); 
                case 5: return org.bukkit.Color.fromRGB(0x93, 0x24, 0x23); 
                case 6: return org.bukkit.Color.fromRGB(0xF8, 0x24, 0x23); 
                case 7: return org.bukkit.Color.fromRGB(0x43, 0x0A, 0x09); 
                case 8: return org.bukkit.Color.fromRGB(0x22, 0xFF, 0x4C); 
                case 9: return org.bukkit.Color.fromRGB(0x55, 0x1D, 0x4A); 
                case 10: return org.bukkit.Color.fromRGB(0xCD, 0x5C, 0xAB); 
                case 11: return org.bukkit.Color.fromRGB(0x99, 0x45, 0x3A); 
                case 12: return org.bukkit.Color.fromRGB(0xE4, 0x9A, 0x3A); 
                case 13: return org.bukkit.Color.fromRGB(0x2E, 0x52, 0x99); 
                case 14: return org.bukkit.Color.fromRGB(0x7F, 0x83, 0x92); 
                case 15: return org.bukkit.Color.fromRGB(0x1F, 0x1F, 0x23); 
                case 16: return org.bukkit.Color.fromRGB(0x1F, 0x1F, 0xA1); 
                case 17: return org.bukkit.Color.fromRGB(0x58, 0x76, 0x53); 
                case 18: return org.bukkit.Color.fromRGB(0x48, 0x4D, 0x48); 
                case 19: return org.bukkit.Color.fromRGB(0x4E, 0x93, 0x31); 
                case 20: return org.bukkit.Color.fromRGB(0x35, 0x2A, 0x27); 
                case 21: return org.bukkit.Color.fromRGB(0xF8, 0x7D, 0x23); 
                case 22: return org.bukkit.Color.fromRGB(0x25, 0x52, 0xA5); 
                case 23: return org.bukkit.Color.fromRGB(0xF8, 0x7D, 0x23); 
                case 24: return org.bukkit.Color.fromRGB(0x94, 0xA0, 0x61); 
                case 25: return org.bukkit.Color.fromRGB(0xCE, 0xFF, 0xFF); 
                default: return org.bukkit.Color.fromRGB(0xFF, 0xFF, 0xFF);
            }
        }
        /** 更新NPC元数据 */
        public void updateMetadata(PlayerSnapshot snapshot) {
            sendMetadataPacket(snapshot);
        }
        /** 发送元数据数据包 */
        private void sendMetadataPacket(PlayerSnapshot snapshot) {
            byte status = 0;
            if (snapshot.isOnFire()) {
                status |= 0x01;
            }
            if (snapshot.isSneaking()) {
                status |= 0x02;
            }
            if (snapshot.isSprinting()) {
                status |= 0x08;
            }
            if (snapshot.isUsingItem()) {
                status |= 0x10;
            }
            if (snapshot.isSpectator()) {
                status |= 0x40; 
            }
            try {
                int potionColor = calculatePotionColor(snapshot.getPotionEffects());
                boolean ambient = isAnyAmbient(snapshot.getPotionEffects());
                if (VersionUtil.is1_8()) {
                    Class<?> dwClass = VersionUtil.getNMSClass("DataWatcher");
                    Object watcher = dwClass.newInstance();
                    java.lang.reflect.Method addMethod = dwClass.getMethod("a", int.class, Object.class);
                    addMethod.invoke(watcher, 0, status);
                    // 血量同步：1.8 实体血量位于 DataWatcher index 6，clamp 防止 0 血导致客户端移除实体
                    addMethod.invoke(watcher, 6, Float.valueOf(clampHealth(snapshot.getHealth())));
                    addMethod.invoke(watcher, 7, Integer.valueOf(potionColor));
                    addMethod.invoke(watcher, 8, Byte.valueOf((byte) (ambient ? 1 : 0)));
                    Class<?> packetClass = VersionUtil.getNMSClass("PacketPlayOutEntityMetadata");
                    Object nmsPacket = packetClass.getConstructor(int.class, dwClass, boolean.class)
                            .newInstance(entityId, watcher, true);
                    sendNMSPacket(nmsPacket);
                } else {
                    Class<?> entityClass = VersionUtil.getNMSClass("Entity");
                    Class<?> dwClass = VersionUtil.getNMSClass("DataWatcher");
                    Object watcher = dwClass.getConstructor(entityClass).newInstance(new Object[]{null});
                    Class<?> dwrClass = VersionUtil.getNMSClass("DataWatcherRegistry");
                    Object byteSerializer = dwrClass.getField("a").get(null);
                    Class<?> dwoClass = VersionUtil.getNMSClass("DataWatcherObject");
                    Class<?> dwsClass = VersionUtil.getNMSClass("DataWatcherSerializer");
                    java.lang.reflect.Method registerMethod = dwClass.getMethod("register", dwoClass, Object.class);
                    Object dwo0 = dwoClass.getConstructor(int.class, dwsClass).newInstance(0, byteSerializer);
                    registerMethod.invoke(watcher, dwo0, status);
                    // 血量同步：1.9+ 实体血量位于 index 7，客户端血条/雷达据此显示真实血量
                    try {
                        Object floatSerializer = findDataWatcherSerializer("java.lang.Float");
                        if (floatSerializer != null) {
                            // clamp 防止 0 血导致客户端自行移除实体（死亡 NPC 兜底）
                            Object dwoHealth = dwoClass.getConstructor(int.class, dwsClass).newInstance(7, floatSerializer);
                            registerMethod.invoke(watcher, dwoHealth, Float.valueOf(clampHealth(snapshot.getHealth())));
                        }
                    } catch (Exception e) {
                        plugin.getLogger().warning("设置NPC血量失败: " + e.getMessage());
                    }
                    if (snapshot.isUsingItem()) {
                        try {
                            Object dwoHandStatus = dwoClass.getConstructor(int.class, dwsClass).newInstance(6, byteSerializer);
                            registerMethod.invoke(watcher, dwoHandStatus, (byte) 0x01); 
                        } catch (Exception e) {
                            plugin.getLogger().warning("设置手部状态失败: " + e.getMessage());
                        }
                    }
                    if (potionColor > 0) {
                        try {
                            Object intSerializer = findDataWatcherSerializer("java.lang.Integer");
                            Object boolSerializer = findDataWatcherSerializer("java.lang.Boolean");
                            if (intSerializer != null) {
                                Object dwoPotion = dwoClass.getConstructor(int.class, dwsClass).newInstance(8, intSerializer);
                                registerMethod.invoke(watcher, dwoPotion, Integer.valueOf(potionColor));
                            }
                            if (boolSerializer != null) {
                                Object dwoAmbient = dwoClass.getConstructor(int.class, dwsClass).newInstance(9, boolSerializer);
                                registerMethod.invoke(watcher, dwoAmbient, Boolean.valueOf(ambient));
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    Class<?> packetClass = VersionUtil.getNMSClass("PacketPlayOutEntityMetadata");
                    Object nmsPacket = packetClass.getConstructor(int.class, dwClass, boolean.class)
                            .newInstance(entityId, watcher, true);
                    sendNMSPacket(nmsPacket);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("发送元数据数据包失败: " + e.getMessage());
            }
        }
        /** 反射发送NMS数据包 */
        private void sendNMSPacket(Object nmsPacket) throws Exception {
            Class<?> craftPlayerClass = VersionUtil.getCraftClass("entity.CraftPlayer");
            java.lang.reflect.Method getHandle = craftPlayerClass.getMethod("getHandle");
            Class<?> entityPlayerClass = VersionUtil.getNMSClass("EntityPlayer");
            java.lang.reflect.Field connField = entityPlayerClass.getField("playerConnection");
            Class<?> playerConnectionClass = VersionUtil.getNMSClass("PlayerConnection");
            Class<?> packetBaseClass = VersionUtil.getNMSClass("Packet");
            java.lang.reflect.Method sendPacket = playerConnectionClass.getMethod("sendPacket", packetBaseClass);
            for (Player viewer : viewers) {
                if (!visibleTo(viewer)) {
                    continue;
                }
                Object ep = getHandle.invoke(viewer);
                Object conn = connField.get(ep);
                sendPacket.invoke(conn, nmsPacket);
            }
        }
        /** 更新NPC药水效果 */
        public void updatePotionEffects(PlayerSnapshot snapshot) {
            java.util.List<PotionEffectData> effects = snapshot.getPotionEffects();
            if (effects == null || effects.isEmpty()) {
                if (!lastSentEffects.isEmpty()) {
                    for (PotionEffectData oldEffect : lastSentEffects) {
                        sendRemoveEffectPacket(oldEffect.getEffectId());
                    }
                    lastSentEffects.clear();
                    sendMetadataPacket(snapshot);
                }
                return;
            }
            if (effects.equals(lastSentEffects)) {
                return;
            }
            for (PotionEffectData oldEffect : lastSentEffects) {
                boolean stillExists = false;
                for (PotionEffectData newEffect : effects) {
                    if (oldEffect.getEffectId() == newEffect.getEffectId()) {
                        stillExists = true;
                        break;
                    }
                }
                if (!stillExists) {
                    sendRemoveEffectPacket(oldEffect.getEffectId());
                }
            }
            for (PotionEffectData effectData : effects) {
                org.bukkit.potion.PotionEffect effect = effectData.toBukkitEffect();
                if (effect == null) continue;
                boolean alreadySent = false;
                for (PotionEffectData lastEffect : lastSentEffects) {
                    if (lastEffect.getEffectId() == effectData.getEffectId() &&
                        lastEffect.getAmplifier() == effectData.getAmplifier() &&
                        lastEffect.isAmbient() == effectData.isAmbient() &&
                        lastEffect.hasParticles() == effectData.hasParticles()) {
                        alreadySent = true;
                        break;
                    }
                }
                if (alreadySent) {
                    continue;
                }
                sendEffectPacketToViewers(effect, effectData);
            }
            lastSentEffects = new java.util.ArrayList<>(effects);
            sendMetadataPacket(snapshot);
            if (!lastSentEffects.isEmpty() && !pendingPotionReapply) {
                pendingPotionReapply = true;
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    pendingPotionReapply = false;
                    reapplyPotionEffects();
                    sendMetadataPacket(snapshot);
                }, 20);
            }
        }
        /** 发送药水效果数据包 */
        private void sendEffectPacketToViewers(org.bukkit.potion.PotionEffect effect, PotionEffectData effectData) {
            try {
                if (VersionUtil.is1_8()) {
                    Object packet = NMSUtil.createPacketPlayOutEntityEffect(
                            entityId, effect.getType().getId(), 999999,
                            effect.getAmplifier(), effectData.isAmbient(), effectData.hasParticles());
                    if (packet != null) {
                        for (Player viewer : viewers) {
                            NMSUtil.sendPacket(viewer, packet);
                        }
                    }
                    return;
                }
                PacketContainer packet = new PacketContainer(PacketType.Play.Server.ENTITY_EFFECT);
                packet.getIntegers().write(0, entityId);
                try {
                    if (packet.getBytes().size() >= 3 && packet.getIntegers().size() >= 2) {
                        packet.getBytes().write(0, (byte) (effect.getType().getId() & 255));
                        packet.getBytes().write(1, (byte) (effect.getAmplifier() & 255));
                        byte flags = 0;
                        if (effectData.isAmbient()) flags |= 0x01;
                        if (effectData.hasParticles()) flags |= 0x02;
                        packet.getBytes().write(2, flags);
                        packet.getIntegers().write(1, 999999);
                    } else if (packet.getIntegers().size() >= 4) {
                        packet.getIntegers().write(1, effect.getType().getId());
                        packet.getIntegers().write(2, effect.getAmplifier());
                        packet.getIntegers().write(3, 999999);
                        if (packet.getBytes().size() > 0) {
                            byte flags = 0;
                            if (effectData.isAmbient()) flags |= 0x01;
                            if (effectData.hasParticles()) flags |= 0x02;
                            packet.getBytes().write(0, flags);
                        }
                    } else {
                        if (packet.getIntegers().size() > 1) {
                            packet.getIntegers().write(1, effect.getType().getId());
                        }
                        if (packet.getIntegers().size() > 2) {
                            packet.getIntegers().write(2, 999999);
                        }
                        if (packet.getBytes().size() > 0) {
                            packet.getBytes().write(0, (byte) (effect.getAmplifier() & 255));
                        }
                    }
                } catch (Exception e) {
                    plugin.getLogger().warning("[Debug] 药水效果包字段写入失败: " + e.getMessage());
                }
                for (Player viewer : viewers) {
                    ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("发送药水效果失败: " + e.getMessage());
            }
        }
        /** 重新应用已发送效果 */
        private void reapplyPotionEffects() {
            if (lastSentEffects == null || lastSentEffects.isEmpty() || viewers.isEmpty()) {
                return;
            }
            for (PotionEffectData effectData : lastSentEffects) {
                org.bukkit.potion.PotionEffect effect = effectData.toBukkitEffect();
                if (effect == null) continue;
                sendEffectPacketToViewers(effect, effectData);
            }
        }
        /** 发送移除效果数据包 */
        private void sendRemoveEffectPacket(int effectId) {
            try {
                if (VersionUtil.is1_8()) {
                    Object packet = NMSUtil.createPacketPlayOutRemoveEntityEffect(entityId, effectId);
                    if (packet != null) {
                        for (Player viewer : viewers) {
                            NMSUtil.sendPacket(viewer, packet);
                        }
                    }
                    return;
                }
                PacketContainer removePacket = new PacketContainer(PacketType.Play.Server.REMOVE_ENTITY_EFFECT);
                removePacket.getIntegers().write(0, entityId);
                if (removePacket.getIntegers().size() > 1) {
                    removePacket.getIntegers().write(1, effectId);
                } else if (removePacket.getBytes().size() > 0) {
                    removePacket.getBytes().write(0, (byte) effectId);
                }
                for (Player viewer : viewers) {
                    try {
                        // 1.20.5(协议766)+ 的 remove_mob_effect 字段已改变，经 Via 翻译给新客户端会解码失败断线。
                        // 跳过此装饰性移除包(效果随即会重加)，规避跨版本翻译，避免 "Failed to decode remove_mob_effect"。
                        if (viewer != null && getPlayerProtocol(viewer) >= 766) {
                            continue;
                        }
                        ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, removePacket);
                    } catch (Exception e) {
                        plugin.getLogger().warning("移除药水效果失败: " + e.getMessage());
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().warning("创建移除效果数据包失败: " + e.getMessage());
            }
        }

        /* 缓存 ViaVersion API(运行时反射，不编译依赖)；未装时返回 0 */
        private static Object viaAPI;
        private static boolean viaChecked = false;
        /** 通过 ViaVersion 获取观看玩家的协议版本；无法检测时返回 0(0<766 视为不跳过) */
        private static int getPlayerProtocol(Player player) {
            try {
                if (!viaChecked) {
                    viaChecked = true;
                    Plugin via = Bukkit.getPluginManager().getPlugin("ViaVersion");
                    if (via != null) {
                        Class<?> viaClass = via.getClass().getClassLoader()
                                .loadClass("com.viaversion.viaversion.api.Via");
                        viaAPI = viaClass.getMethod("getAPI").invoke(null);
                    }
                }
                if (viaAPI == null) {
                    return 0;
                }
                return (Integer) viaAPI.getClass().getMethod("getPlayerVersion", UUID.class)
                        .invoke(viaAPI, player.getUniqueId());
            } catch (Throwable t) {
                return 0;
            }
        }
        /** 销毁NPC实体 */
        public void despawn() {
            spawnedViewers.clear();
            WrappedGameProfile profile = new WrappedGameProfile(profileUuid, gameProfileName);
            if (skinTexture != null && skinSignature != null) {
                profile.getProperties().put("textures", new WrappedSignedProperty("textures", skinTexture, skinSignature));
            }
            PacketContainer destroyPacket = new PacketContainer(PacketType.Play.Server.ENTITY_DESTROY);
            destroyPacket.getModifier().writeDefaults();
            destroyPacket.getIntegerArrays().write(0, new int[]{entityId});
            for (Player viewer : viewers) {
                if (tabListManager != null) {
                    tabListManager.removeNPCFromTab(viewer, profile);
                } else {
                    PacketContainer infoRemove = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
                    infoRemove.getModifier().writeDefaults();
                    PlayerInfoData data = new PlayerInfoData(profile, 1, EnumWrappers.NativeGameMode.SURVIVAL, WrappedChatComponent.fromText(displayName));
                    infoRemove.getPlayerInfoDataLists().write(0, Collections.singletonList(data));
                    infoRemove.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.REMOVE_PLAYER);
                    ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, infoRemove);
                }
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, destroyPacket);
            }
        }
    }
    /** 刷新观看者的NPC TAB列表 */
    public void refreshAllNPCTabForViewer(Player viewer) {
        if (tabListManager == null) return;
        for (NPC npc : npcs.values()) {
            String displayName = npc.spectator
                    ? Lang.t(viewer, "[旁观]", "[Spectator]") + npc.name
                    : npc.name;
            npc.displayName = displayName;
            npc.tabDisplayName = displayName;
            WrappedGameProfile profile = npc.createGameProfile();
            tabListManager.removeNPCFromTab(viewer, profile);
            tabListManager.addNPCToTab(viewer, profile, 0, displayName);
        }
    }
}