package com.tex.sheepreplay.replay;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleEntityCollisionEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import com.tex.sheepreplay.SheepReplay;
/** 保护回放世界免受玩家破坏 */
public class WorldProtectionListener implements Listener {
    private final SheepReplay plugin;
    /** 构造方法并保存插件实例 */
    public WorldProtectionListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 判断世界是否为回放世界 */
    private boolean isReplayWorld(World world) {
        if (world == null) return false;
        ReplayManager rm = plugin.getReplayManager();
        if (rm == null) return false;
        if (rm.getInstances() == null) return false;
        String name = world.getName();
        for (ReplayInstance inst : rm.getInstances().values()) {
            if (inst == null) continue;
            if (name.equals(inst.getWorldName())) {
                return true;
            }
        }
        return false;
    }
    /** 判断玩家是否正在观看回放 */
    private boolean isReplaying(Player p) {
        return p != null && plugin.getReplayManager() != null && plugin.getReplayManager().isReplaying(p);
    }
    /** 取消回放世界中的方块破坏 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        if (isReplaying(event.getPlayer()) || isReplayWorld(event.getBlock().getWorld())) {
            event.setCancelled(true);
        }
    }
    /** 取消回放世界中的方块放置 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (isReplaying(event.getPlayer()) || isReplayWorld(event.getBlock().getWorld())) {
            event.setCancelled(true);
        }
    }
    /** 取消回放世界中的爆炸触发 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onExplosionPrime(org.bukkit.event.entity.ExplosionPrimeEvent event) {
        if (isReplayWorld(event.getEntity().getWorld())) {
            event.setCancelled(true);
            event.setRadius(0f);
        }
    }
    /** 取消回放世界中的实体爆炸 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (isReplayWorld(event.getLocation().getWorld())) {
            event.setCancelled(true);
            event.blockList().clear();
        }
    }
    /** 处理回放世界中投掷物命中 */
    @EventHandler
    public void onProjectileHit(org.bukkit.event.entity.ProjectileHitEvent event) {
        if (event.getEntity() != null && isReplayWorld(event.getEntity().getWorld())) {
            try {
                if (event.getEntity() instanceof org.bukkit.entity.EnderPearl) {
                    ((org.bukkit.entity.EnderPearl) event.getEntity()).setShooter(null);
                }
            } catch (Exception ignored) {
            }
        }
    }
    /** 取消回放相关实体的攻击伤害 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        World w = event.getEntity().getWorld();
        if (event.getDamager() instanceof Player) {
            Player damager = (Player) event.getDamager();
            if (isReplaying(damager)) {
                event.setCancelled(true);
                return;
            }
        }
        if (isReplayWorld(w)) {
            event.setCancelled(true);
            return;
        }
        if (event.getEntity() instanceof Player) {
            Player player = (Player) event.getEntity();
            if (isReplaying(player)) {
                event.setCancelled(true);
            }
        }
    }
    /** 取消回放世界载具的伤害 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Vehicle && isReplayWorld(event.getEntity().getWorld())) {
            event.setCancelled(true);
        }
    }
    /** 取消怪物选中回放观众 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityTarget(EntityTargetEvent event) {
        Entity target = event.getTarget();
        if (target instanceof Player) {
            Player player = (Player) target;
            if (isReplaying(player)) {
                event.setCancelled(true);
            }
        }
    }
    /** 禁止回放观众拾取物品 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerPickupItem(PlayerPickupItemEvent event) {
        if (isReplaying(event.getPlayer())) {
            event.setCancelled(true);
        }
    }
    /** 禁止在回放世界中乘坐载具 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (!isReplayWorld(event.getVehicle().getWorld())) {
            return;
        }
        event.setCancelled(true);
    }
    /** 取消回放世界载具的碰撞 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleEntityCollision(VehicleEntityCollisionEvent event) {
        if (!isReplayWorld(event.getVehicle().getWorld())) {
            return;
        }
        event.setCancelled(true);
        try {
            event.getVehicle().setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            if (event.getEntity() != null) {
                event.getEntity().setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            }
        } catch (Throwable ignored) {
        }
    }
    /** 取消回放世界载具被破坏 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleDamage(VehicleDamageEvent event) {
        if (isReplayWorld(event.getVehicle().getWorld())) {
            event.setCancelled(true);
            try {
                event.getVehicle().setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            } catch (Throwable ignored) {
            }
        }
    }
    /** 取消回放世界载具被摧毁 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleDestroy(VehicleDestroyEvent event) {
        if (isReplayWorld(event.getVehicle().getWorld())) {
            event.setCancelled(true);
            try {
                event.getVehicle().setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            } catch (Throwable ignored) {
            }
        }
    }
    /** 阻止回放世界载具的移动 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleMove(VehicleMoveEvent event) {
        if (!isReplayWorld(event.getVehicle().getWorld())) {
            return;
        }
        try {
            Vehicle v = event.getVehicle();
            v.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
        } catch (Throwable ignored) {
        }
    }
}
