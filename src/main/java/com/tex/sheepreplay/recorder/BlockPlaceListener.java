package com.tex.sheepreplay.recorder;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.BlockPlaceData;
import com.tex.sheepreplay.model.ReplaySession;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
/** 方块放置行为分析与作弊检测监听器 */
public class BlockPlaceListener implements Listener {
    private final SheepReplay plugin;
    private final Map<UUID, Long> firstPlaceTime = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> placeCounts = new ConcurrentHashMap<>();
    private final Map<UUID, Location> lastPlaceLocations = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastClickTime = new ConcurrentHashMap<>();
    private final Map<UUID, Deque<Long>> clickIntervals = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> consecutivePlaces = new ConcurrentHashMap<>();
    private final Map<UUID, Long> airStartTime = new ConcurrentHashMap<>();
    private final Map<UUID, Double> startY = new ConcurrentHashMap<>();
    /** 构造方法，初始化插件引用 */
    public BlockPlaceListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 处理方块放置事件 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        RecordingTask recordingTask = plugin.getRecordingManager().getRecordingTask(player.getWorld().getName());
        if (recordingTask == null) {
            recordingTask = plugin.getRecordingManager().getRecordingTask(player.getUniqueId());
        }
        if (recordingTask == null) {
            return;
        }
        ReplaySession session = recordingTask.getSession();
        if (session == null) {
            return;
        }
        if (plugin.getBillingRecordManager() != null &&
            plugin.getBillingRecordManager().isSinglePlayerMode(session.getCreatorId()) &&
            !player.getUniqueId().equals(session.getCreatorId())) {
            return;
        }
        BlockPlaceData placeData = createBlockPlaceData(player, event);
        if (placeData != null) {
            recordingTask.addBlockPlace(placeData);
        }
    }
    /** 构建方块放置分析数据 */
    private BlockPlaceData createBlockPlaceData(Player player, BlockPlaceEvent event) {
        BlockPlaceData data = new BlockPlaceData();
        UUID playerId = player.getUniqueId();
        data.setPlayerUUID(playerId);
        data.setPlayerName(player.getName());
        data.setTimestamp(System.currentTimeMillis());
        Block block = event.getBlockPlaced();
        data.setBlockType(block.getType().name());
        data.setBlockX(block.getX());
        data.setBlockY(block.getY());
        data.setBlockZ(block.getZ());
        Location playerLoc = player.getLocation();
        data.setPlayerX(playerLoc.getX());
        data.setPlayerY(playerLoc.getY());
        data.setPlayerZ(playerLoc.getZ());
        data.setPlayerYaw(playerLoc.getYaw());
        data.setPlayerPitch(playerLoc.getPitch());
        data.setSprinting(player.isSprinting());
        data.setSneaking(player.isSneaking());
        data.setFlying(player.isFlying());
        data.setFallDistance(player.getFallDistance());
        org.bukkit.util.Vector velocity = player.getVelocity();
        double speed = Math.sqrt(velocity.getX() * velocity.getX() + velocity.getZ() * velocity.getZ());
        data.setSpeed(speed);
        int placeIndex = placeCounts.getOrDefault(playerId, 0) + 1;
        placeCounts.put(playerId, placeIndex);
        data.setPlaceIndex(placeIndex);
        Long firstTime = firstPlaceTime.get(playerId);
        if (firstTime == null) {
            firstPlaceTime.put(playerId, System.currentTimeMillis());
            data.setAvgPlaceSpeed(1.0);
        } else {
            long elapsed = System.currentTimeMillis() - firstTime;
            double avgSpeed = elapsed > 0 ? (placeIndex / (elapsed / 1000.0)) : 0;
            data.setAvgPlaceSpeed(avgSpeed);
        }
        Location lastLoc = lastPlaceLocations.get(playerId);
        if (lastLoc != null && lastLoc.getWorld() == block.getWorld()) {
            double dist = lastLoc.distance(block.getLocation());
            data.setDistanceToLast(dist);
        } else {
            data.setDistanceToLast(0);
        }
        lastPlaceLocations.put(playerId, block.getLocation().clone());
        boolean isOnEdge = checkOnEdge(player, block);
        data.setOnEdge(isOnEdge);
        double distanceToPlayer = playerLoc.distance(block.getLocation().add(0.5, 0.5, 0.5));
        data.setDistanceToPlayer(distanceToPlayer);
        data.setVerticalOffset(block.getY() - playerLoc.getY());
        detectClickFrequency(player, data);
        detectAirPlacement(player, block, data);
        detectBackwardPlacement(player, block, data);
        detectPerfectPlacement(player, block, data);
        double lookAngle = calculateLookAngle(player, block);
        data.setLookAngle(lookAngle);
        detectAnomalies(player, block, data);
        return data;
    }
    /** 检测点击频率异常 */
    private void detectClickFrequency(Player player, BlockPlaceData data) {
        UUID playerId = player.getUniqueId();
        long now = System.currentTimeMillis();
        Long lastClick = lastClickTime.get(playerId);
        if (lastClick != null) {
            long interval = now - lastClick;
            data.setClickInterval(interval);
            Deque<Long> intervals = clickIntervals.computeIfAbsent(playerId, k -> new ArrayDeque<>());
            intervals.addLast(interval);
            if (intervals.size() > 10) intervals.removeFirst();
            double avgInterval = intervals.stream().mapToLong(Long::longValue).average().orElse(100);
            data.setClicksPerSecond(1000.0 / avgInterval);
        }
        lastClickTime.put(playerId, now);
        int consPlaces = consecutivePlaces.getOrDefault(playerId, 0) + 1;
        consecutivePlaces.put(playerId, consPlaces);
        data.setConsecutivePlaces(consPlaces);
        Deque<Long> intervals = clickIntervals.get(playerId);
        if (intervals != null && intervals.size() >= 5) {
            double avgInterval = intervals.stream().mapToLong(Long::longValue).average().orElse(100);
            double variance = intervals.stream()
                .mapToDouble(i -> Math.pow(i - avgInterval, 2))
                .average().orElse(0);
            if (variance < 100 && avgInterval < 100) { 
                data.setSuspectAutoClick(true);
            }
        }
    }
    /** 检测空中放置方块 */
    private void detectAirPlacement(Player player, Block block, BlockPlaceData data) {
        Location playerLoc = player.getLocation();
        boolean inAir = true;
        for (int i = 1; i <= 3; i++) {
            Block below = playerLoc.clone().subtract(0, i, 0).getBlock();
            if (below != null && below.getType().isSolid()) {
                inAir = false;
                break;
            }
        }
        data.setInAir(inAir);
        if (inAir) {
            UUID playerId = player.getUniqueId();
            Long startTime = airStartTime.get(playerId);
            if (startTime == null) {
                airStartTime.put(playerId, System.currentTimeMillis());
                startY.put(playerId, playerLoc.getY());
            } else {
                long airTime = System.currentTimeMillis() - startTime;
                data.setAirTime(airTime);
            }
            if (player.getFallDistance() > 3.0 && player.getHealth() == player.getMaxHealth()) {
                data.setNoFallDamage(true);
                data.setSuspectFly(true);
            }
        } else {
            airStartTime.remove(player.getUniqueId());
            startY.remove(player.getUniqueId());
        }
    }
    /** 检测背身放置方块 */
    private void detectBackwardPlacement(Player player, Block block, BlockPlaceData data) {
        Location playerLoc = player.getLocation();
        Location blockLoc = block.getLocation();
        float yaw = playerLoc.getYaw();
        double yawRad = Math.toRadians(yaw + 90);
        double lookX = Math.cos(yawRad);
        double lookZ = Math.sin(yawRad);
        double dx = blockLoc.getX() - playerLoc.getX();
        double dz = blockLoc.getZ() - playerLoc.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > 0.1) {
            dx /= dist;
            dz /= dist;
            double dot = lookX * dx + lookZ * dz;
            if (dot < -0.5) {
                data.setBackwardPlace(true);
            }
        }
    }
    /** 检测完美放置方块 */
    private void detectPerfectPlacement(Player player, Block block, BlockPlaceData data) {
        double distance = data.getDistanceToPlayer();
        double lookAngle = data.getLookAngle();
        if (distance >= 2.8 && distance <= 4.5 && lookAngle < 5) {
            data.setPerfectPlacement(true);
        }
    }
    /** 计算视线与方块夹角 */
    private double calculateLookAngle(Player player, Block block) {
        Location playerEye = player.getEyeLocation();
        Location blockCenter = block.getLocation().add(0.5, 0.5, 0.5);
        double dx = blockCenter.getX() - playerEye.getX();
        double dy = blockCenter.getY() - playerEye.getY();
        double dz = blockCenter.getZ() - playerEye.getZ();
        double targetDist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (targetDist < 0.1) return 0;
        float yaw = playerEye.getYaw();
        float pitch = playerEye.getPitch();
        double yawRad = Math.toRadians(yaw + 90);
        double pitchRad = Math.toRadians(pitch);
        double lookX = Math.cos(pitchRad) * Math.cos(yawRad);
        double lookY = -Math.sin(pitchRad);
        double lookZ = Math.cos(pitchRad) * Math.sin(yawRad);
        double normX = dx / targetDist;
        double normY = dy / targetDist;
        double normZ = dz / targetDist;
        double dotProduct = lookX * normX + lookY * normY + lookZ * normZ;
        double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dotProduct))));
        return angle;
    }
    /** 检查玩家是否悬空边缘 */
    private boolean checkOnEdge(Player player, Block placedBlock) {
        Location playerLoc = player.getLocation();
        Block playerBlock = playerLoc.getBlock();
        Block below = playerBlock.getRelative(BlockFace.DOWN);
        if (below != null && below.getType().isSolid()) {
            return false; 
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block nearby = playerBlock.getRelative(dx, -1, dz);
                if (nearby != null && nearby.getType().isSolid()) {
                    return false;
                }
            }
        }
        return true; 
    }
    /** 检测放置异常行为 */
    private void detectAnomalies(Player player, Block placedBlock, BlockPlaceData data) {
        Location playerLoc = player.getLocation();
        Location blockLoc = placedBlock.getLocation();
        if (data.getAvgPlaceSpeed() > 4.0 && data.getDistanceToLast() > 1.0 && data.isOnEdge()) {
            data.setSuspectScaffold(true);
        }
        float yaw = playerLoc.getYaw();
        float pitch = playerLoc.getPitch();
        double yawRad = Math.toRadians(yaw);
        double lookX = -Math.sin(yawRad);
        double lookZ = Math.cos(yawRad);
        double dx = blockLoc.getX() - playerLoc.getX();
        double dz = blockLoc.getZ() - playerLoc.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length > 0.1) {
            double normX = dx / length;
            double normZ = dz / length;
            double dotProduct = lookX * normX + lookZ * normZ;
            if (dotProduct < -0.5 && data.getDistanceToLast() > 2.0) {
                data.setSuspectAimbot(true);
            }
        }
        double placeDistance = playerLoc.distance(blockLoc.clone().add(0.5, 0.5, 0.5));
        if (placeDistance > 5.0) { 
            data.setSuspectImpossible(true);
        }
        if (player.getFallDistance() > 10.0 && data.getAvgPlaceSpeed() > 3.0) {
            data.setSuspectScaffold(true);
        }
    }
    /** 重置玩家统计数据 */
    public void resetStats(UUID playerId) {
        firstPlaceTime.remove(playerId);
        placeCounts.remove(playerId);
        lastPlaceLocations.remove(playerId);
    }
}