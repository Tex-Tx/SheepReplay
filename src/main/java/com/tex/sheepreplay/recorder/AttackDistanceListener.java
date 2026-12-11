package com.tex.sheepreplay.recorder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.AttackDistanceData;
import com.tex.sheepreplay.model.ReplaySession;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
/** 攻击距离与作弊行为检测监听器 */
public class AttackDistanceListener implements Listener {
    private final SheepReplay plugin;
    private final Map<UUID, Location> lastLocations = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastMoveTimes = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> lastMoveTicks = new ConcurrentHashMap<>();
    private final Map<UUID, Float> lastYaw = new ConcurrentHashMap<>();
    private final Map<UUID, Float> lastPitch = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastYawTime = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastAttackTimes = new ConcurrentHashMap<>();
    private final Map<UUID, Deque<Boolean>> recentHits = new ConcurrentHashMap<>(); 
    private final Map<UUID, Integer> consecutiveHits = new ConcurrentHashMap<>();
    private final Map<UUID, Deque<Double>> yHistory = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastYTime = new ConcurrentHashMap<>();
    /** 构造方法，初始化插件引用 */
    public AttackDistanceListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 记录玩家移动与视角数据 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getWorld() != to.getWorld()) return;
        lastLocations.put(playerId, to.clone());
        lastMoveTimes.put(playerId, System.currentTimeMillis());
        lastMoveTicks.put(playerId, lastMoveTicks.getOrDefault(playerId, 0) + 1);
        float yawDiff = Math.abs(to.getYaw() - from.getYaw());
        float pitchDiff = Math.abs(to.getPitch() - from.getPitch());
        lastYaw.put(playerId, to.getYaw());
        lastPitch.put(playerId, to.getPitch());
        lastYawTime.put(playerId, System.currentTimeMillis());
        Deque<Double> yHist = yHistory.computeIfAbsent(playerId, k -> new ArrayDeque<>());
        yHist.addLast(to.getY());
        if (yHist.size() > 20) yHist.removeFirst();
        lastYTime.put(playerId, System.currentTimeMillis());
    }
    /** 处理实体间攻击事件 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player) || !(event.getEntity() instanceof Player)) {
            return;
        }
        Player attacker = (Player) event.getDamager();
        Player victim = (Player) event.getEntity();
        RecordingTask recordingTask = plugin.getRecordingManager().getRecordingTask(attacker.getWorld().getName());
        if (recordingTask == null) {
            recordingTask = plugin.getRecordingManager().getRecordingTask(attacker.getUniqueId());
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
            !attacker.getUniqueId().equals(session.getCreatorId())) {
            return;
        }
        AttackDistanceData distanceData = createAttackDistanceData(attacker, victim);
        if (distanceData != null) {
            recordingTask.addAttackDistance(distanceData);
        }
    }
    /** 构建攻击距离分析数据 */
    private AttackDistanceData createAttackDistanceData(Player attacker, Player victim) {
        AttackDistanceData data = new AttackDistanceData();
        data.setAttackerUUID(attacker.getUniqueId());
        data.setVictimUUID(victim.getUniqueId());
        data.setAttackerName(attacker.getName());
        data.setVictimName(victim.getName());
        data.setTimestamp(System.currentTimeMillis());
        data.setAttackerPing(getPing(attacker));
        data.setVictimPing(getPing(victim));
        Vector attackerVel = attacker.getVelocity();
        Vector victimVel = victim.getVelocity();
        data.setAttackerSpeed(Math.sqrt(attackerVel.getX() * attackerVel.getX() + attackerVel.getZ() * attackerVel.getZ()));
        data.setVictimSpeed(Math.sqrt(victimVel.getX() * victimVel.getX() + victimVel.getZ() * victimVel.getZ()));
        data.setVictimVelocityX(victimVel.getX());
        data.setVictimVelocityY(victimVel.getY());
        data.setVictimVelocityZ(victimVel.getZ());
        Location attackerEye = attacker.getEyeLocation();
        Location victimEye = victim.getEyeLocation();
        double eyeDistance = calculateDistance(attackerEye, victimEye);
        data.setEyeDistance(eyeDistance);
        double hitboxDistance = calculateHitboxDistance(attacker, victim);
        data.setHitboxDistance(hitboxDistance);
        Location attackerFoot = attacker.getLocation();
        Location victimFoot = victim.getLocation();
        data.setFootDistance(calculateDistance(attackerFoot, victimFoot));
        double reachDistance = calculateReachDistance(attacker, victim);
        data.setReachDistance(reachDistance);
        double compensatedDistance = calculateCompensatedDistance(attacker, victim, data);
        data.setCompensatedDistance(compensatedDistance);
        ItemStack weapon = attacker.getItemInHand();
        data.setWeapon(weapon != null && weapon.getType() != Material.AIR ? weapon.getType().name() : "空手");
        data.setSprinting(attacker.isSprinting());
        data.setSneaking(attacker.isSneaking());
        int knockbackLevel = getKnockbackLevel(weapon);
        data.setKnockbackLevel(knockbackLevel);
        boolean hasWallBehind = checkWallBehind(victim, attacker.getLocation());
        data.setVictimHasWallBehind(hasWallBehind);
        detectMovementAnomalies(attacker, data);
        double lookAngle = calculateLookAngle(attacker, victim);
        data.setLookAngle(lookAngle);
        data.setAttackerYaw(attacker.getLocation().getYaw());
        data.setAttackerPitch(attacker.getLocation().getPitch());
        detectAimbot(attacker, data);
        detectAutoClick(attacker, data);
        detectFlyHack(attacker, data);
        detectInvalidMove(attacker, victim, data);
        return data;
    }
    /** 计算视线与目标的夹角 */
    private double calculateLookAngle(Player attacker, Player victim) {
        Location attackerEye = attacker.getEyeLocation();
        Location victimLoc = victim.getLocation().add(0, 1, 0); 
        double dx = victimLoc.getX() - attackerEye.getX();
        double dy = victimLoc.getY() - attackerEye.getY();
        double dz = victimLoc.getZ() - attackerEye.getZ();
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);
        float yaw = attackerEye.getYaw();
        float pitch = attackerEye.getPitch();
        double yawRad = Math.toRadians(yaw + 90);
        double pitchRad = Math.toRadians(pitch);
        double lookX = Math.cos(pitchRad) * Math.cos(yawRad);
        double lookY = -Math.sin(pitchRad);
        double lookZ = Math.cos(pitchRad) * Math.sin(yawRad);
        double targetDist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (targetDist < 0.1) return 0;
        double normX = dx / targetDist;
        double normY = dy / targetDist;
        double normZ = dz / targetDist;
        double dotProduct = lookX * normX + lookY * normY + lookZ * normZ;
        double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dotProduct))));
        return angle;
    }
    /** 检测自瞄作弊嫌疑 */
    private void detectAimbot(Player attacker, AttackDistanceData data) {
        UUID attackerId = attacker.getUniqueId();
        Float prevYaw = lastYaw.get(attackerId);
        Float prevPitch = lastPitch.get(attackerId);
        Long prevTime = lastYawTime.get(attackerId);
        if (prevYaw != null && prevPitch != null && prevTime != null) {
            float yawDiff = Math.abs(attacker.getLocation().getYaw() - prevYaw);
            float pitchDiff = Math.abs(attacker.getLocation().getPitch() - prevPitch);
            if (yawDiff > 180) yawDiff = 360 - yawDiff;
            long timeDiff = System.currentTimeMillis() - prevTime;
            if (timeDiff > 0) {
                double yawRate = (yawDiff / timeDiff) * 1000;
                double pitchRate = (pitchDiff / timeDiff) * 1000;
                data.setYawChangeRate(yawRate);
                data.setPitchChangeRate(pitchRate);
                if (yawRate > 180 && lookAngleToTarget(attacker, data) < 5) {
                    data.setSuspectAimbot(true);
                }
            }
        }
    }
    /** 获取数据中的视线夹角 */
    private double lookAngleToTarget(Player attacker, AttackDistanceData data) {
        return data.getLookAngle();
    }
    /** 检测自动点击嫌疑 */
    private void detectAutoClick(Player attacker, AttackDistanceData data) {
        UUID attackerId = attacker.getUniqueId();
        Long lastAttack = lastAttackTimes.get(attackerId);
        long now = System.currentTimeMillis();
        if (lastAttack != null) {
            long interval = now - lastAttack;
            data.setLastAttackInterval(interval);
        }
        lastAttackTimes.put(attackerId, now);
        Deque<Boolean> hits = recentHits.computeIfAbsent(attackerId, k -> new ArrayDeque<>());
        hits.addLast(true); 
        if (hits.size() > 10) hits.removeFirst();
        int hitCount = 0;
        for (Boolean hit : hits) {
            if (hit) hitCount++;
        }
        double hitRate = hits.size() > 0 ? hitCount / (double) hits.size() : 0;
        data.setRecentHitRate(hitRate);
        int consHits = consecutiveHits.getOrDefault(attackerId, 0) + 1;
        consecutiveHits.put(attackerId, consHits);
        data.setConsecutiveHits(consHits);
        if (hitRate > 0.95 && hits.size() >= 10) {
            data.setSuspectAutoClick(true);
        }
    }
    /** 检测飞行作弊嫌疑 */
    private void detectFlyHack(Player attacker, AttackDistanceData data) {
        UUID attackerId = attacker.getUniqueId();
        Deque<Double> yHist = yHistory.get(attackerId);
        if (yHist != null && yHist.size() >= 10) {
            double minY = Double.MAX_VALUE;
            double maxY = Double.MIN_VALUE;
            for (Double y : yHist) {
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
            }
            double yRange = maxY - minY;
            Location loc = attacker.getLocation();
            boolean inAir = true;
            for (int i = 1; i <= 3; i++) {
                Block below = loc.clone().subtract(0, i, 0).getBlock();
                if (below != null && below.getType().isSolid()) {
                    inAir = false;
                    break;
                }
            }
            if (inAir && yRange < 0.5) {
                data.setSuspectFly(true);
            }
            Vector vel = attacker.getVelocity();
            data.setAttackerYVelocity(vel.getY());
            if (inAir && Math.abs(vel.getY()) < 0.01 && attacker.getFallDistance() == 0) {
                data.setSuspectFly(true);
            }
        }
        if (attacker.getFallDistance() > 3.0 && attacker.getHealth() == attacker.getMaxHealth()) {
            data.setSuspectNoFall(true);
        }
    }
    /** 检测非法移动嫌疑 */
    private void detectInvalidMove(Player attacker, Player victim, AttackDistanceData data) {
        Location attackerLoc = attacker.getLocation();
        Location victimLoc = victim.getLocation();
        Vector attackerVel = attacker.getVelocity();
        Vector toVictim = victimLoc.toVector().subtract(attackerLoc.toVector());
        double velLen = attackerVel.length();
        double toVictimLen = toVictim.length();
        if (velLen > 0.01 && toVictimLen > 0.1) {
            double dot = (attackerVel.getX() * toVictim.getX() + 
                         attackerVel.getZ() * toVictim.getZ()) / (velLen * toVictimLen);
            data.setDirectionConsistency(dot);
            if (dot < -0.5 && attacker.isSprinting()) {
                data.setSuspectInvalidMove(true);
            }
        }
    }
    /** 获取武器击退附魔等级 */
    private int getKnockbackLevel(ItemStack weapon) {
        if (weapon == null || weapon.getType() == Material.AIR) {
            return 0;
        }
        try {
            if (weapon.containsEnchantment(org.bukkit.enchantments.Enchantment.KNOCKBACK)) {
                return weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.KNOCKBACK);
            }
        } catch (Exception e) {
        }
        return 0;
    }
    /** 检查受害者身后是否有墙 */
    private boolean checkWallBehind(Player victim, Location attackerLoc) {
        Location victimLoc = victim.getLocation();
        double dx = victimLoc.getX() - attackerLoc.getX();
        double dz = victimLoc.getZ() - attackerLoc.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 0.1) return false;
        double nx = dx / length;
        double nz = dz / length;
        for (int i = 1; i <= 2; i++) {
            double checkX = victimLoc.getX() + nx * i;
            double checkZ = victimLoc.getZ() + nz * i;
            for (int y = 0; y <= 2; y++) {
                Block block = victimLoc.getWorld().getBlockAt(
                    (int) Math.floor(checkX),
                    (int) Math.floor(victimLoc.getY()) + y,
                    (int) Math.floor(checkZ)
                );
                if (block != null && block.getType().isSolid() && block.getType() != Material.AIR) {
                    return true;
                }
            }
        }
        return false;
    }
    /** 检测移动异常如瞬移 */
    private void detectMovementAnomalies(Player attacker, AttackDistanceData data) {
        UUID attackerId = attacker.getUniqueId();
        Location currentLoc = attacker.getLocation();
        Location lastLoc = lastLocations.get(attackerId);
        Long lastTime = lastMoveTimes.get(attackerId);
        Integer moveTicks = lastMoveTicks.get(attackerId);
        if (lastLoc == null || lastTime == null) {
            return;
        }
        if (lastLoc.getWorld() != currentLoc.getWorld()) {
            return;
        }
        double distance = lastLoc.distance(currentLoc);
        long timeDiff = System.currentTimeMillis() - lastTime;
        double speed = timeDiff > 0 ? (distance / (timeDiff / 1000.0)) : 0;
        if (distance > 3.0 && timeDiff < 100) {
            data.setSuspectTeleport(true);
        }
        if (distance > 5.0 && moveTicks != null && moveTicks < 5) {
            data.setSuspectFakeLag(true);
        }
        data.setAttackerMoveDistance(distance);
        data.setAttackerMoveTicks(moveTicks != null ? moveTicks : 0);
    }
    /** 通过反射获取玩家延迟 */
    private int getPing(Player player) {
        try {
            java.lang.reflect.Method getPingMethod = player.getClass().getMethod("getPing");
            if (getPingMethod != null) {
                return (int) getPingMethod.invoke(player);
            }
        } catch (Exception e1) {
            try {
                java.lang.reflect.Method getHandle = player.getClass().getMethod("getHandle");
                Object entityPlayer = getHandle.invoke(player);
                java.lang.reflect.Field pingField = entityPlayer.getClass().getField("ping");
                return pingField.getInt(entityPlayer);
            } catch (Exception e2) {
            }
        }
        return 0;
    }
    /** 计算两位置间距离 */
    private double calculateDistance(Location loc1, Location loc2) {
        if (loc1.getWorld() != loc2.getWorld()) {
            return Double.MAX_VALUE;
        }
        return loc1.distance(loc2);
    }
    /** 计算碰撞箱间距离 */
    private double calculateHitboxDistance(Player attacker, Player victim) {
        Location attackerLoc = attacker.getLocation();
        Location victimLoc = victim.getLocation();
        if (attackerLoc.getWorld() != victimLoc.getWorld()) {
            return Double.MAX_VALUE;
        }
        double attackerWidth = 0.3; 
        double victimWidth = 0.3;
        double dx = Math.abs(attackerLoc.getX() - victimLoc.getX());
        double dz = Math.abs(attackerLoc.getZ() - victimLoc.getZ());
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
        double adjustedDistance = horizontalDistance - attackerWidth - victimWidth;
        return Math.max(0, adjustedDistance);
    }
    /** 计算攻击触及距离 */
    private double calculateReachDistance(Player attacker, Player victim) {
        Location attackerEye = attacker.getEyeLocation();
        Location victimBody = victim.getLocation().add(0, 1.0, 0);
        if (attackerEye.getWorld() != victimBody.getWorld()) {
            return Double.MAX_VALUE;
        }
        double dx = attackerEye.getX() - victimBody.getX();
        double dy = attackerEye.getY() - victimBody.getY();
        double dz = attackerEye.getZ() - victimBody.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
    /** 计算延迟补偿后距离 */
    private double calculateCompensatedDistance(Player attacker, Player victim, AttackDistanceData data) {
        Location attackerEye = attacker.getEyeLocation();
        Location victimLoc = victim.getLocation();
        int ping = data.getAttackerPing();
        if (ping <= 0) {
            ping = 50; 
        }
        double latencyTicks = ping / 50.0;
        Vector victimVel = victim.getVelocity();
        double compensatedX = victimLoc.getX() - victimVel.getX() * latencyTicks;
        double compensatedY = victimLoc.getY() - victimVel.getY() * latencyTicks;
        double compensatedZ = victimLoc.getZ() - victimVel.getZ() * latencyTicks;
        double dx = attackerEye.getX() - compensatedX;
        double dy = attackerEye.getY() - (compensatedY + 1.0); 
        double dz = attackerEye.getZ() - compensatedZ;
        double compensatedDistance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        compensatedDistance -= 0.6;
        return Math.max(0, compensatedDistance);
    }
}