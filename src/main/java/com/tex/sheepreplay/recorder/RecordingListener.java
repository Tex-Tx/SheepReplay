package com.tex.sheepreplay.recorder;
import org.bukkit.block.Block;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Vector;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.api.BlockClearEvent;
import com.tex.sheepreplay.api.BlockSetEvent;
import com.tex.sheepreplay.model.EntityData;
import com.tex.sheepreplay.model.GameEvent;
import com.tex.sheepreplay.model.ParticleData;
import com.tex.sheepreplay.model.ProjectileData;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.model.SoundData;
import com.tex.sheepreplay.model.TickData;
import com.tex.sheepreplay.util.NMSUtil;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
/** 游戏事件录制监听器 */
public class RecordingListener implements Listener {
    private final SheepReplay plugin;
    private final Map<UUID, Block> lastOpenedChests = new HashMap<>();
    /** 构造方法，初始化插件引用 */
    public RecordingListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 判断是否记录该玩家事件 */
    private boolean shouldRecordPlayerEvent(Player player, ReplaySession session) {
        if (session == null) {
            return true;
        }
        if (plugin.getBillingRecordManager() == null) {
            return true;
        }
        if (plugin.getBillingRecordManager().isSinglePlayerMode(session.getCreatorId())) {
            return player.getUniqueId().equals(session.getCreatorId());
        }
        return true;
    }
    /** 获取所有活跃录制会话 */
    private java.util.List<ReplaySession> getAllActiveSessions() {
        java.util.List<ReplaySession> sessions = new java.util.ArrayList<>();
        sessions.addAll(plugin.getRecordingManager().getActiveRecordings().values());
        for (org.bukkit.World world : plugin.getServer().getWorlds()) {
            ReplaySession worldSession = plugin.getRecordingManager().getActiveSession(world.getName());
            if (worldSession != null) {
                sessions.add(worldSession);
            }
        }
        return sessions;
    }
    /** 查找会话对应的录制任务 */
    private RecordingTask getRecordingTaskForSession(ReplaySession session) {
        for (Map.Entry<UUID, RecordingTask> entry : plugin.getRecordingManager().getRecordingTasks().entrySet()) {
            if (entry.getValue().getSession() == session) {
                return entry.getValue();
            }
        }
        for (org.bukkit.World world : plugin.getServer().getWorlds()) {
            RecordingTask task = plugin.getRecordingManager().getWorldRecordingTask(world.getName());
            if (task != null && task.getSession() == session) {
                return task;
            }
        }
        return null;
    }
    /** 记录方块放置事件 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        if (event.isCancelled()) {
            return;
        }
        Player player = event.getPlayer();
        org.bukkit.block.Block block = event.getBlock();
        org.bukkit.block.Block replacedBlock = event.getBlockReplacedState().getBlock();
        int oldBlockId = replacedBlock.getTypeId();
        int oldBlockMetadata = replacedBlock.getData();
        if (oldBlockId == block.getTypeId() && oldBlockMetadata == block.getData()) {
            oldBlockId = 0;
            oldBlockMetadata = 0;
        }
        UUID playerId = player != null ? player.getUniqueId() : null;
        String playerName = player != null ? player.getName() : "[非玩家]";
        GameEvent gameEvent = GameEvent.blockPlace(
                block.getX(),
                block.getY(),
                block.getZ(),
                block.getTypeId(),
                block.getData(),
                oldBlockId,
                oldBlockMetadata,
                playerId,
                playerName,
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 记录方块破坏事件 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        if (event.isCancelled()) {
            return;
        }
        Player player = event.getPlayer();
        org.bukkit.block.Block block = event.getBlock();
        UUID playerId = player != null ? player.getUniqueId() : null;
        String playerName = player != null ? player.getName() : "[非玩家]";
        GameEvent gameEvent = GameEvent.blockBreak(
                block.getX(),
                block.getY(),
                block.getZ(),
                block.getTypeId(),
                block.getData(),
                playerId,
                playerName,
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 记录玩家放水/放岩浆（液块源放置） */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        if (event.isCancelled()) {
            return;
        }
        Player player = event.getPlayer();
        org.bukkit.block.Block clicked = event.getBlockClicked();
        if (clicked == null || clicked.getWorld() == null) {
            return;
        }
        org.bukkit.block.Block target = clicked.getRelative(event.getBlockFace());
        // 依据手持水桶/岩浆桶判断放置的液体类型
        int liquidId = 9; // 静止的水
        org.bukkit.inventory.ItemStack hand = player != null ? player.getItemInHand() : null;
        if (hand != null && hand.getType() != null
                && (hand.getType() == org.bukkit.Material.LAVA_BUCKET
                || (hand.getType().name() != null && hand.getType().name().contains("LAVA")))) {
            liquidId = 11; // 静止的岩浆
        }
        GameEvent gameEvent = GameEvent.blockPlace(
                target.getX(),
                target.getY(),
                target.getZ(),
                liquidId,
                0,
                target.getTypeId(),
                target.getData(),
                player != null ? player.getUniqueId() : null,
                player != null ? player.getName() : "[系统]",
                System.currentTimeMillis()
        );
        addEventToRecordingForWorld(gameEvent, clicked.getWorld().getName());
    }
    /** 记录玩家收水/收岩浆（液块移除） */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        if (event.isCancelled()) {
            return;
        }
        Player player = event.getPlayer();
        org.bukkit.block.Block block = event.getBlockClicked();
        if (block == null || block.getWorld() == null) {
            return;
        }
        int liquidId = block.getTypeId();
        GameEvent gameEvent = GameEvent.blockBreak(
                block.getX(),
                block.getY(),
                block.getZ(),
                liquidId,
                block.getData(),
                player != null ? player.getUniqueId() : null,
                player != null ? player.getName() : "[系统]",
                System.currentTimeMillis()
        );
        addEventToRecordingForWorld(gameEvent, block.getWorld().getName());
    }
    /** 记录液体流动，使水/岩浆在回放中逐步蔓延 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockFromTo(BlockFromToEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        org.bukkit.block.Block from = event.getBlock();
        org.bukkit.block.Block to = event.getToBlock();
        if (from == null || to == null || to.getWorld() == null) {
            return;
        }
        int fromId = from.getTypeId();
        if (fromId != 8 && fromId != 9 && fromId != 10 && fromId != 11) {
            return;
        }
        GameEvent gameEvent = GameEvent.blockPlace(
                to.getX(),
                to.getY(),
                to.getZ(),
                fromId,
                from.getData(),
                to.getTypeId(),
                to.getData(),
                null,
                "[流体]",
                System.currentTimeMillis()
        );
        addEventToRecordingForWorld(gameEvent, to.getWorld().getName());
    }
    /** 记录玩家聊天事件 */
    @EventHandler
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getPlayer();
        String teamName = null;
        String teamPrefix = null;
        String teamColor = null;
        try {
            org.bukkit.scoreboard.Scoreboard sb = player.getScoreboard();
            if (sb != null) {
                org.bukkit.scoreboard.Team team = sb.getEntryTeam(player.getName());
                if (team != null) {
                    teamName = team.getName();
                    teamPrefix = team.getPrefix();
                    teamColor = extractTeamColor(team, teamPrefix);
                }
            }
        } catch (Exception e) {
        }
        GameEvent gameEvent = GameEvent.chatMessage(
                event.getMessage(),
                player.getUniqueId(),
                player.getName(),
                teamName,
                teamPrefix,
                teamColor,
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 提取队伍颜色代码 */
    private String extractTeamColor(org.bukkit.scoreboard.Team team, String prefix) {
        try {
            java.lang.reflect.Method getColorMethod = team.getClass().getMethod("getColor");
            Object colorObj = getColorMethod.invoke(team);
            if (colorObj instanceof org.bukkit.ChatColor) {
                org.bukkit.ChatColor color = (org.bukkit.ChatColor) colorObj;
                return color == org.bukkit.ChatColor.WHITE || color == org.bukkit.ChatColor.RESET ? null : color.name();
            }
        } catch (Exception ignored) {
        }
        if (prefix != null) {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("§[0-9a-fk-or]").matcher(prefix);
            if (matcher.find()) {
                org.bukkit.ChatColor color = org.bukkit.ChatColor.getByChar(prefix.charAt(matcher.start() + 1));
                if (color != null && color != org.bukkit.ChatColor.WHITE && color != org.bukkit.ChatColor.RESET) {
                    return color.name();
                }
            }
        }
        return null;
    }
    /** 记录玩家死亡事件 */
    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getEntity();
        Player killer = player.getKiller();
        UUID killerId = killer != null ? killer.getUniqueId() : null;
        String killerName = killer != null ? killer.getName() : null;
        String deathMessage = localizeDeathKey(event.getDeathMessage(), player.getName(), killerName);
        GameEvent gameEvent = GameEvent.playerDeath(
                player.getUniqueId(),
                player.getName(),
                killerId,
                killerName,
                deathMessage,
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 本地化死亡消息键名 */
    private String localizeDeathKey(String raw, String playerName, String killerName) {
        if (raw == null || raw.isEmpty() || !raw.matches("[a-z0-9_.]+")) {
            return raw;
        }
        try {
            String pkg = plugin.getServer().getClass().getPackage().getName();
            String version = pkg.substring(pkg.lastIndexOf('.') + 1);
            String nms = "net.minecraft.server." + version + ".";
            Class<?> localeI18n = Class.forName(nms + "LocaleI18n");
            String translated = (String) localeI18n.getMethod("get", String.class)
                    .invoke(null, raw);
            if (translated == null || translated.isEmpty() || translated.equals(raw)) {
                return raw;
            }
            translated = translated.replace("%1$s", playerName == null ? "?" : playerName);
            if (killerName != null) {
                translated = translated.replace("%2$s", killerName);
            }
            return translated;
        } catch (Exception e) {
            return raw;
        }
    }
    /** 记录实体受伤事件 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player target = (Player) event.getEntity();
        Player attacker = null;
        if (event instanceof EntityDamageByEntityEvent) {
            EntityDamageByEntityEvent damageEvent = (EntityDamageByEntityEvent) event;
            if (damageEvent.getDamager() instanceof Player) {
                attacker = (Player) damageEvent.getDamager();
            }
        }
        final Player finalAttacker = attacker;
        for (ReplaySession session : getAllActiveSessions()) {
            if (!session.isRecording()) {
                continue;
            }
            boolean isSinglePlayer = plugin.getBillingRecordManager() != null 
                    && plugin.getBillingRecordManager().isSinglePlayerMode(session.getCreatorId());
            boolean targetIsCreator = target.getUniqueId().equals(session.getCreatorId());
            boolean attackerIsCreator = finalAttacker != null && finalAttacker.getUniqueId().equals(session.getCreatorId());
            if (isSinglePlayer && !targetIsCreator && !attackerIsCreator) {
                continue; 
            }
            UUID attackerId = null;
            String attackerName = null;
            if (finalAttacker != null) {
                attackerId = finalAttacker.getUniqueId();
                attackerName = finalAttacker.getName();
                GameEvent animationEvent = GameEvent.playerAnimation(
                        finalAttacker.getUniqueId(),
                        finalAttacker.getName(),
                        System.currentTimeMillis()
                );
                int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
                if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                    session.getTickDataList().get(lastTick).addEvent(animationEvent);
                }
                RecordingTask task = getRecordingTaskForSession(session);
                if (task != null) {
                    task.markPlayerSwinging(finalAttacker.getUniqueId());
                }
            }
            if (event.isCancelled()) {
                continue;
            }
            GameEvent gameEvent = GameEvent.damage(
                    target.getUniqueId(),
                    target.getName(),
                    attackerId,
                    attackerName,
                    event.getDamage(),
                    System.currentTimeMillis()
            );
            int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
            if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                session.getTickDataList().get(lastTick).addEvent(gameEvent);
            }
            RecordingTask task = getRecordingTaskForSession(session);
            if (task != null) {
                task.markPlayerDamaged(target.getUniqueId());
            }
        }
    }
    /** 记录玩家加入事件 */
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getPlayer();
        GameEvent gameEvent = GameEvent.playerJoin(
                player.getUniqueId(),
                player.getName(),
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 记录玩家退出事件 */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getPlayer();
        GameEvent gameEvent = GameEvent.playerLeave(
                player.getUniqueId(),
                player.getName(),
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 记录玩家拾取物品事件 */
    @EventHandler
    public void onPlayerPickupItem(PlayerPickupItemEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getPlayer();
        org.bukkit.entity.Item item = event.getItem();
        org.bukkit.inventory.ItemStack itemStack = item.getItemStack();
        int itemData = 0;
        if (itemStack.getData() != null) {
            itemData = itemStack.getData().getData();
        }
        GameEvent gameEvent = GameEvent.itemPickup(
                item.getLocation().getX(),
                item.getLocation().getY(),
                item.getLocation().getZ(),
                itemStack.getType().getId(),
                itemStack.getAmount(),
                itemData,
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 记录玩家消耗物品事件 */
    @EventHandler
    public void onPlayerConsumeItem(PlayerItemConsumeEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getPlayer();
        org.bukkit.inventory.ItemStack item = event.getItem();
        if (item == null) {
            return;
        }
        org.bukkit.Location loc = player.getLocation();
        int itemData = 0;
        if (item.getData() != null) {
            itemData = item.getData().getData();
        }
        GameEvent gameEvent = GameEvent.itemConsume(
                player.getUniqueId(),
                player.getName(),
                loc.getX(),
                loc.getY(),
                loc.getZ(),
                item.getTypeId(),
                item.getAmount(),
                itemData,
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
        GameEvent armEvent = GameEvent.playerAnimation(player.getUniqueId(), player.getName(), System.currentTimeMillis());
        addEventToRecording(armEvent, player);
        int itemId = item.getTypeId();
        boolean isPotion = itemId == 373; 
        boolean isMilk = itemId == 335;   
        if (!isPotion && !isMilk) {
            ParticleData eatParticle = new ParticleData();
            eatParticle.setParticleType("ITEM_CRACK");
            eatParticle.setX(loc.getX());
            eatParticle.setY(loc.getY() + 1.5); 
            eatParticle.setZ(loc.getZ());
            eatParticle.setOffsetX(0.3f);
            eatParticle.setOffsetY(0.3f);
            eatParticle.setOffsetZ(0.3f);
            eatParticle.setSpeed(0.1f);
            eatParticle.setCount(8);
            eatParticle.setDataString(itemId + "_" + itemData);
            for (ReplaySession session : getAllActiveSessions()) {
                if (!session.isRecording()) continue;
                if (!shouldRecordPlayerEvent(player, session)) continue;
                int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
                if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                    session.getTickDataList().get(lastTick).addParticle(eatParticle);
                }
            }
        }
    }
    /** 记录箱子打开事件 */
    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Block chestBlock = getChestBlock(event);
        if (chestBlock == null) {
            return;
        }
        Player player = event.getPlayer() instanceof Player ? (Player) event.getPlayer() : null;
        if (player == null) {
            return;
        }
        lastOpenedChests.put(player.getUniqueId(), chestBlock);
        GameEvent gameEvent = GameEvent.chestAction(
                chestBlock.getX(),
                chestBlock.getY(),
                chestBlock.getZ(),
                chestBlock.getTypeId(),
                1,
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 记录箱子关闭事件 */
    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Block chestBlock = getChestBlock(event);
        if (chestBlock == null) {
            chestBlock = lastOpenedChests.get(event.getPlayer().getUniqueId());
            if (chestBlock == null) {
                return;
            }
        }
        Player player = event.getPlayer() instanceof Player ? (Player) event.getPlayer() : null;
        if (player == null) {
            return;
        }
        GameEvent gameEvent = GameEvent.chestAction(
                chestBlock.getX(),
                chestBlock.getY(),
                chestBlock.getZ(),
                chestBlock.getTypeId(),
                0,
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 记录投射物投掷（音效 + 立即记录生成，确保箭等投射物射出即出现） */
    @EventHandler
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        if (!(event.getEntity().getShooter() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity().getShooter();
        org.bukkit.Location loc = player.getLocation();
        EntityType type = event.getEntity().getType();
        boolean is1_8 = plugin.isVersion1_8();
        // 立即记录投射物数据，避免因生成时机/过快消失导致回放中看不到
        recordProjectileLaunch(event.getEntity(), player);
        if (type == EntityType.ENDER_PEARL) {
            addSoundToRecording("random.enderpearl", loc.getX(), loc.getY(), loc.getZ(), 0.5F, 1.0F, loc.getWorld().getName());
        } else if (type == EntityType.ARROW) {
            addSoundToRecording(is1_8 ? "random.bow" : "entity.arrow.shoot", loc.getX(), loc.getY(), loc.getZ(), 1.0F, 1.0F, loc.getWorld().getName());
        }
    }
    /** 立即记录一次投射物生成数据 */
    private void recordProjectileLaunch(Projectile projectile, Player shooter) {
        org.bukkit.util.Vector velocity = projectile.getVelocity();
        ProjectileData data = new ProjectileData(
                projectile.getUniqueId(),
                shooter != null ? shooter.getUniqueId() : null,
                projectile.getType().name(),
                projectile.getLocation().getX(),
                projectile.getLocation().getY(),
                projectile.getLocation().getZ(),
                velocity.getX(),
                velocity.getY(),
                velocity.getZ(),
                projectile.isOnGround(),
                projectile.getLocation().getYaw(),
                projectile.getLocation().getPitch()
        );
        if (projectile instanceof org.bukkit.entity.ThrownPotion) {
            recordPotionInfo((org.bukkit.entity.ThrownPotion) projectile, data);
        }
        addProjectileToRecording(data, shooter);
    }
    /** 记录钓鱼竿抛出/收回音效与水花粒子 */
    @EventHandler
    public void onPlayerFish(PlayerFishEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null || player.getLocation() == null) {
            return;
        }
        org.bukkit.Location playerLoc = player.getLocation();
        org.bukkit.entity.FishHook hook = event.getHook();
        org.bukkit.Location hookLoc = hook != null ? hook.getLocation() : null;
        // 统一记录 1.9+ 语义音效名：回放端多为 1.12.2，1.8 的 random.bow 在该版本不存在会导致无声。
        PlayerFishEvent.State state = event.getState();
        if (state == PlayerFishEvent.State.FISHING) {
            // 抛出鱼竿
            addSoundToRecording("entity.fishing_bobber.throw",
                    playerLoc.getX(), playerLoc.getY(), playerLoc.getZ(), 1.0F, 1.0F, playerLoc.getWorld().getName());
        } else if (state == PlayerFishEvent.State.IN_GROUND
                || state == PlayerFishEvent.State.CAUGHT_FISH
                || state == PlayerFishEvent.State.CAUGHT_ENTITY) {
            // 收回鱼竿：玩家位置收回音效 + 钩子处水花
            addSoundToRecording("entity.fishing_bobber.retrieve",
                    playerLoc.getX(), playerLoc.getY(), playerLoc.getZ(), 1.0F, 1.0F, playerLoc.getWorld().getName());
            if (hookLoc != null) {
                ParticleData particle = new ParticleData();
                particle.setParticleType("WATER_SPLASH");
                particle.setX(hookLoc.getX());
                particle.setY(hookLoc.getY());
                particle.setZ(hookLoc.getZ());
                particle.setOffsetX(0.4f);
                particle.setOffsetY(0.4f);
                particle.setOffsetZ(0.4f);
                particle.setSpeed(0.3f);
                particle.setCount(20);
                addParticleToRecording(particle, player);
            }
        }
    }
    /** 记录药水喷溅效果 */
    @EventHandler
    public void onPotionSplash(PotionSplashEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        org.bukkit.entity.ThrownPotion potion = event.getEntity();
        org.bukkit.Location loc = potion.getLocation();
        if (loc == null) {
            return;
        }
        // 落在玩家身上破裂时，破裂点应在受击玩家身体，而不是药水实体(可能已在贴地)的脚部。
        // 优先取受击实体位置，保证回放中"在玩家身上碎裂"而不在地板。
        java.util.Collection<org.bukkit.entity.LivingEntity> affected = event.getAffectedEntities();
        if (affected != null && !affected.isEmpty()) {
            java.util.Iterator<org.bukkit.entity.LivingEntity> it = affected.iterator();
            org.bukkit.Location hitLoc = it.hasNext() ? it.next().getLocation() : null;
            if (hitLoc != null) {
                loc = hitLoc.clone();
                loc.setY(hitLoc.getY() + 1.0);
            }
        }
        org.bukkit.Color color = null;
        try {
            org.bukkit.inventory.ItemStack item = getPotionItem(potion);
            if (item != null && item.getType() == org.bukkit.Material.POTION) {
                org.bukkit.potion.Potion bukkitPotion = org.bukkit.potion.Potion.fromItemStack(item);
                java.util.Collection<org.bukkit.potion.PotionEffect> effects = bukkitPotion.getEffects();
                if (effects != null && !effects.isEmpty()) {
                    color = getEffectColor(effects.iterator().next().getType());
                }
            }
        } catch (Exception ignored) {
        }
        int rgb = color != null
                ? (color.getRed() << 16) | (color.getGreen() << 8) | color.getBlue()
                : 0xFFFFFF;
        ParticleData particle = new ParticleData();
        particle.setParticleType("SPELL_MOB");
        particle.setX(loc.getX());
        particle.setY(loc.getY() + 0.5);
        particle.setZ(loc.getZ());
        particle.setOffsetX(1.2f);
        particle.setOffsetY(1.2f);
        particle.setOffsetZ(1.2f);
        particle.setSpeed(0.5f);
        particle.setCount(120);
        particle.setDataString(String.valueOf(rgb));
        for (ReplaySession session : getAllActiveSessions()) {
            if (!session.isRecording()) {
                continue;
            }
            int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
            if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                session.getTickDataList().get(lastTick).addParticle(particle);
            }
        }
        // 喷溅药水破碎是玻璃碎裂声(random.glass)，不是水花声(random.splash)
        addSoundToRecording("random.glass", loc.getX(), loc.getY(), loc.getZ(), 0.8F, 1.0F, loc.getWorld().getName());
    }
    /** 记录可交互方块操作 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        if (block.getType() == org.bukkit.Material.CHEST ||
            block.getType() == org.bukkit.Material.TRAPPED_CHEST ||
            block.getType() == org.bukkit.Material.ENDER_CHEST) {
            lastOpenedChests.put(event.getPlayer().getUniqueId(), block);
        }
        if (!isToggleableBlock(block.getType())) {
            return;
        }
        Player player = event.getPlayer();
        checkAndRecordBlockChange(block, player);
        if (isDoorBlock(block.getType())) {
            byte meta = block.getData();
            int otherY = (meta & 0x08) != 0 ? block.getY() - 1 : block.getY() + 1;
            Block otherHalf = block.getWorld().getBlockAt(block.getX(), otherY, block.getZ());
            if (isDoorBlock(otherHalf.getType())) {
                checkAndRecordBlockChange(otherHalf, player);
            }
        }
    }
    /** 延迟检查方块状态变化 */
    private void checkAndRecordBlockChange(Block block, Player player) {
        final int x = block.getX();
        final int y = block.getY();
        final int z = block.getZ();
        final int typeId = block.getTypeId();
        final byte oldMeta = block.getData();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (block.getWorld() == null) return;
            Block current = block.getWorld().getBlockAt(x, y, z);
            if (current.getTypeId() != typeId) {
                return; 
            }
            byte newMeta = current.getData();
            if (newMeta != oldMeta) {
                GameEvent gameEvent = GameEvent.blockStateChange(
                        x, y, z,
                        typeId, newMeta,
                        typeId, oldMeta,
                        System.currentTimeMillis()
                );
                addEventToRecording(gameEvent, player);
            }
        }, 1);
    }
    /** 记录红石引起的变化 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockRedstone(org.bukkit.event.block.BlockRedstoneEvent event) {
        if (!plugin.getRecordingManager().isRecording()) return;
        Block block = event.getBlock();
        if (block == null) return;
        if (isToggleableBlock(block.getType())) {
            checkAndRecordBlockChange(block, null);
        }
    }
    /** 记录方块物理事件 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPhysics(org.bukkit.event.block.BlockPhysicsEvent event) {
        if (!plugin.getRecordingManager().isRecording()) return;
        Block block = event.getBlock();
        if (block == null) return;
        if (isToggleableBlock(block.getType())) {
            checkAndRecordBlockChange(block, null);
            if (isDoorBlock(block.getType())) {
                byte meta = block.getData();
                int otherY = (meta & 0x08) != 0 ? block.getY() - 1 : block.getY() + 1;
                Block otherHalf = block.getWorld().getBlockAt(block.getX(), otherY, block.getZ());
                if (isDoorBlock(otherHalf.getType())) {
                    checkAndRecordBlockChange(otherHalf, null);
                }
            }
        }
    }
    /** 判断是否为门类方块 */
    private boolean isDoorBlock(org.bukkit.Material material) {
        switch (material) {
            case WOODEN_DOOR:
            case IRON_DOOR_BLOCK:
            case SPRUCE_DOOR:
            case BIRCH_DOOR:
            case JUNGLE_DOOR:
            case ACACIA_DOOR:
            case DARK_OAK_DOOR:
                return true;
            default:
                return false;
        }
    }
    /** 判断是否可开关方块 */
    private boolean isToggleableBlock(org.bukkit.Material material) {
        if (isDoorBlock(material)) return true;
        switch (material) {
            case TRAP_DOOR:
            case IRON_TRAPDOOR:
            case FENCE_GATE:
            case SPRUCE_FENCE_GATE:
            case BIRCH_FENCE_GATE:
            case JUNGLE_FENCE_GATE:
            case ACACIA_FENCE_GATE:
            case DARK_OAK_FENCE_GATE:
            case LEVER:
            case STONE_BUTTON:
            case WOOD_BUTTON:
            case RAILS:
            case POWERED_RAIL:
            case DETECTOR_RAIL:
            case ACTIVATOR_RAIL:
            case WOOD_PLATE:
            case STONE_PLATE:
            case IRON_PLATE:
            case GOLD_PLATE:
            case REDSTONE_LAMP_ON:
            case REDSTONE_LAMP_OFF:
                return true;
            default:
                return false;
        }
    }
    /** 获取事件对应的箱子方块 */
    private Block getChestBlock(InventoryEvent event) {
        org.bukkit.inventory.InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof DoubleChest) {
            DoubleChest dc = (DoubleChest) holder;
            if (dc.getLeftSide() instanceof org.bukkit.block.Chest) {
                return ((org.bukkit.block.Chest) dc.getLeftSide()).getBlock();
            }
            return dc.getLocation().getBlock();
        }
        if (holder instanceof org.bukkit.block.BlockState) {
            return ((org.bukkit.block.BlockState) holder).getBlock();
        }
        if (event.getView().getPlayer() instanceof Player) {
            Player p = (Player) event.getView().getPlayer();
            Block last = lastOpenedChests.get(p.getUniqueId());
            if (last != null) {
                return last;
            }
            try {
                Block target = p.getTargetBlock((java.util.Set<org.bukkit.Material>) null, 5);
                if (target != null && (target.getType() == org.bukkit.Material.CHEST ||
                        target.getType() == org.bukkit.Material.TRAPPED_CHEST ||
                        target.getType() == org.bukkit.Material.ENDER_CHEST)) {
                    return target;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }
    /** 获取药水效果颜色 */
    private org.bukkit.Color getEffectColor(org.bukkit.potion.PotionEffectType type) {
        try {
            java.lang.reflect.Method method = type.getClass().getMethod("getColor");
            Object result = method.invoke(type);
            return result instanceof org.bukkit.Color ? (org.bukkit.Color) result : null;
        } catch (Exception e) {
        }
        try {
            Class<?> mobEffectListClass = NMSUtil.getNMSClass("MobEffectList");
            java.lang.reflect.Field byIdField = mobEffectListClass.getField("byId");
            Object[] byId = (Object[]) byIdField.get(null);
            int effectId = type.getId();
            if (effectId >= 0 && effectId < byId.length && byId[effectId] != null) {
                java.lang.reflect.Method getColorMethod = byId[effectId].getClass().getMethod("getColor");
                int rgb = (int) getColorMethod.invoke(byId[effectId]);
                return org.bukkit.Color.fromRGB(rgb);
            }
        } catch (Exception ex) {
        }
        return null;
    }
    /** 记录喷溅药水的颜色与item伤害值 */
    private void recordPotionInfo(org.bukkit.entity.ThrownPotion potion, ProjectileData data) {
        try {
            org.bukkit.inventory.ItemStack item = getPotionItem(potion);
            if (item == null) {
                return;
            }
            data.setPotionItemDamage(item.getDurability() & 0xFFFF);
            if (item.getType() != org.bukkit.Material.POTION) {
                return;
            }
            org.bukkit.potion.Potion bukkitPotion = org.bukkit.potion.Potion.fromItemStack(item);
            java.util.Collection<org.bukkit.potion.PotionEffect> effects = bukkitPotion.getEffects();
            if (effects != null && !effects.isEmpty()) {
                org.bukkit.Color color = getEffectColor(effects.iterator().next().getType());
                if (color != null) {
                    data.setPotionColor((color.getRed() << 16) | (color.getGreen() << 8) | color.getBlue());
                }
            }
        } catch (Exception ignored) {
        }
    }
    /** 获取喷溅药水的物品。
     *  播放/录制都在 1.8.8：ThrownPotion.getItem() 是 1.9 才加的，这里直接调会抛
     *  NoSuchMethodError 被吞掉导致拿不到药水颜色/伤害，退回成普通水。因此先试 Bukkit
     *  getItem()，失败再用反射调 NMS EntityPotion.getItem() 读 damage 构造水瓶。 */
    private org.bukkit.inventory.ItemStack getPotionItem(org.bukkit.entity.ThrownPotion potion) {
        try {
            return potion.getItem();
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Method getHandle = potion.getClass().getMethod("getHandle");
            Object handle = getHandle.invoke(potion);
            java.lang.reflect.Method getItem = handle.getClass().getMethod("getItem");
            Object nms = getItem.invoke(handle);
            short damage = 0;
            try {
                Object v = nms.getClass().getMethod("getData").invoke(nms);
                damage = (short) ((Number) v).intValue();
            } catch (Throwable ignored) {
            }
            return new org.bukkit.inventory.ItemStack(org.bukkit.Material.POTION, 1, damage);
        } catch (Throwable ignored) {
            return null;
        }
    }
    /** 添加声音到录制会话 */
    private void addSoundToRecording(String soundName, double x, double y, double z, float volume, float pitch, String worldName) {
        for (ReplaySession session : getAllActiveSessions()) {
            if (!session.isRecording()) {
                continue;
            }
            if (!isWorldRecording(session, worldName)) {
                continue;
            }
            int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
            if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                session.getTickDataList().get(lastTick).addSound(new SoundData(soundName, x, y, z, volume, pitch));
            }
        }
    }
    /** 添加事件到录制会话 */
    private void addEventToRecording(GameEvent event) {
        addEventToRecording(event, (Player) null);
    }
    /** 添加事件到所有活跃会话 */
    private void addEventToRecording(GameEvent event, Player player) {
        for (ReplaySession session : getAllActiveSessions()) {
            if (!session.isRecording()) {
                continue;
            }
            if (player != null && !shouldRecordPlayerEvent(player, session)) {
                continue;
            }
            // 按会话过滤：玩家事件只写入其所在世界对应的会话，避免跨世界对决互相串入数据/参与者
            if (player != null && !isWorldRecording(session, player.getWorld().getName())) {
                continue;
            }
            if (player != null && !session.getParticipantNames().containsKey(player.getUniqueId())) {
                session.addParticipant(player.getUniqueId(), player.getName());
                if (session.getMetadata() != null) {
                    session.getMetadata().getParticipantIds().add(player.getUniqueId());
                }
            }
            if (session.getTickDataList().isEmpty()) {
                TickData newTick = new TickData(0, System.currentTimeMillis());
                session.addTickData(newTick);
            }
            int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
            if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                session.getTickDataList().get(lastTick).addEvent(event);
            }
        }
    }
    /** 添加事件到匹配指定世界的所有活跃会话（供无玩家主体的方块事件使用） */
    private void addEventToRecordingForWorld(GameEvent event, String worldName) {
        for (ReplaySession session : getAllActiveSessions()) {
            if (!session.isRecording()) {
                continue;
            }
            if (!isWorldRecording(session, worldName)) {
                continue;
            }
            if (session.getTickDataList().isEmpty()) {
                TickData newTick = new TickData(0, System.currentTimeMillis());
                session.addTickData(newTick);
            }
            int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
            if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                session.getTickDataList().get(lastTick).addEvent(event);
            }
        }
    }
    /** 判断会话是否录制该世界 */
    private boolean isWorldRecording(ReplaySession session, String worldName) {
        if (session == null || worldName == null) {
            return false;
        }
        if (session.getCreatorId() != null) {
            Player creator = plugin.getServer().getPlayer(session.getCreatorId());
            if (creator != null && creator.isOnline()) {
                return creator.getWorld().getName().equals(worldName);
            }
            // creatorId 为占位随机 UUID（世界录制）或玩家已离线时，
            // 退回按元数据世界名判断，否则玩家方块/投射物等事件会被全部过滤掉
        }
        if (session.getMetadata() != null) {
            String sessionWorld = session.getMetadata().getWorldName();
            if (sessionWorld != null) {
                return sessionWorld.equals(worldName) || sessionWorld.endsWith("_" + worldName);
            }
        }
        return false;
    }
    /** 判断实体是否在录制世界 */
    private boolean isEntityInRecordingWorld(ReplaySession session, Entity entity) {
        if (session == null || entity == null) {
            return false;
        }
        String entityWorld = entity.getWorld().getName();
        return isWorldRecording(session, entityWorld);
    }
    /** 记录玩家挥手动画 */
    @EventHandler
    public void onPlayerAnimation(PlayerAnimationEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getPlayer();
        GameEvent gameEvent = GameEvent.playerAnimation(
                player.getUniqueId(),
                player.getName(),
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
        for (ReplaySession session : getAllActiveSessions()) {
            if (!session.isRecording()) {
                continue;
            }
            if (!shouldRecordPlayerEvent(player, session)) {
                continue;
            }
            RecordingTask task = getRecordingTaskForSession(session);
            if (task != null) {
                task.markPlayerSwinging(player.getUniqueId());
            }
        }
    }
    /** 记录实体生成事件 */
    @EventHandler
    public void onEntitySpawn(EntitySpawnEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Entity entity = event.getEntity();
        EntityType entityType = entity.getType();
        if (entityType == EntityType.PLAYER) {
            return;
        }
        if (entity instanceof Projectile) {
            Projectile projectile = (Projectile) entity;
            Player shooter = null;
            if (projectile.getShooter() instanceof Player) {
                shooter = (Player) projectile.getShooter();
            }
            UUID shooterId = null;
            if (shooter != null) {
                shooterId = shooter.getUniqueId();
            }
            Vector velocity = projectile.getVelocity();
            ProjectileData data = new ProjectileData(
                    entity.getUniqueId(),
                    shooterId,
                    entityType.name(),
                    entity.getLocation().getX(),
                    entity.getLocation().getY(),
                    entity.getLocation().getZ(),
                    velocity.getX(),
                    velocity.getY(),
                    velocity.getZ(),
                    entity.isOnGround(),
                    entity.getLocation().getYaw(),
                    entity.getLocation().getPitch()
            );
            if (entity instanceof org.bukkit.entity.ThrownPotion) {
                recordPotionInfo((org.bukkit.entity.ThrownPotion) entity, data);
            }
            addProjectileToRecording(data, shooter);
        } else if (entity instanceof org.bukkit.entity.Item) {
            org.bukkit.entity.Item droppedItem = (org.bukkit.entity.Item) entity;
            Entity lastEntity = null;
            try {
                java.lang.reflect.Field ownerField = org.bukkit.entity.Item.class.getDeclaredField("owner");
                ownerField.setAccessible(true);
                lastEntity = (Entity) ownerField.get(droppedItem);
            } catch (Exception ignored) {}
            Player ownerPlayer = lastEntity instanceof Player ? (Player) lastEntity : null;
            org.bukkit.inventory.ItemStack itemStack = droppedItem.getItemStack();
            org.bukkit.util.Vector velocity = droppedItem.getVelocity();
            int itemData = 0;
            if (itemStack.getData() != null) {
                itemData = itemStack.getData().getData();
            }
            GameEvent gameEvent = GameEvent.itemDrop(
                    droppedItem.getLocation().getX(),
                    droppedItem.getLocation().getY(),
                    droppedItem.getLocation().getZ(),
                    itemStack.getType().getId(),
                    itemStack.getAmount(),
                    itemData,
                    velocity.getX(),
                    velocity.getY(),
                    velocity.getZ(),
                    System.currentTimeMillis()
            );
            addEventToRecording(gameEvent, ownerPlayer);
        } else {
            EntityData data = new EntityData(
                    entity.getUniqueId(),
                    entityType.name(),
                    entity.getLocation().getX(),
                    entity.getLocation().getY(),
                    entity.getLocation().getZ(),
                    entity.getLocation().getYaw(),
                    entity.getLocation().getPitch(),
                    entity.isOnGround()
            );
            data.setEntityIntId(entity.getEntityId());
            data.setVelocityX(entity.getVelocity().getX());
            data.setVelocityY(entity.getVelocity().getY());
            data.setVelocityZ(entity.getVelocity().getZ());
            addEntityToRecording(data);
        }
    }
    /** 记录实体死亡事件 */
    @EventHandler
    public void onEntityDeath(org.bukkit.event.entity.EntityDeathEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Entity entity = event.getEntity();
        if (entity.getType() == EntityType.PLAYER) {
            return;
        }
        GameEvent gameEvent = GameEvent.entityDestroy(
                entity.getUniqueId(),
                entity.getEntityId(),
                entity.getType().ordinal(),
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent);
    }
    /** 记录实体爆炸事件 */
    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        org.bukkit.Location loc = event.getLocation();
        java.util.List<org.bukkit.block.Block> blocks = event.blockList();
        int[] explosionBlocks = new int[blocks.size() * 3];
        int[] explosionBlockIds = new int[blocks.size()];
        int[] explosionBlockMetadata = new int[blocks.size()];
        int idx = 0;
        for (org.bukkit.block.Block block : blocks) {
            explosionBlocks[idx] = block.getX();
            explosionBlocks[idx + 1] = block.getY();
            explosionBlocks[idx + 2] = block.getZ();
            explosionBlockIds[idx / 3] = block.getTypeId();
            explosionBlockMetadata[idx / 3] = block.getData();
            idx += 3;
        }
        GameEvent gameEvent = GameEvent.explosion(
                loc.getX(),
                loc.getY(),
                loc.getZ(),
                0f,
                explosionBlocks,
                explosionBlockIds,
                explosionBlockMetadata,
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent);
    }
    /** 记录投掷物命中效果 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onProjectileHit(org.bukkit.event.entity.ProjectileHitEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        org.bukkit.entity.Projectile proj = event.getEntity();
        if (proj == null) return;
        org.bukkit.Location loc = proj.getLocation();
        if (loc == null || loc.getWorld() == null) return;
        EntityType type = proj.getType();
        Player shooter = proj.getShooter() instanceof Player ? (Player) proj.getShooter() : null;
        if (type == EntityType.ENDER_PEARL) {
            ParticleData p1 = new ParticleData();
            p1.setParticleType("PORTAL");
            p1.setX(loc.getX()); p1.setY(loc.getY() + 0.5); p1.setZ(loc.getZ());
            p1.setOffsetX(0.8f); p1.setOffsetY(0.8f); p1.setOffsetZ(0.8f);
            p1.setSpeed(0.5f); p1.setCount(64);
            addParticleToRecording(p1, shooter);
            ParticleData p2 = new ParticleData();
            p2.setParticleType("SPELL_WITCH");
            p2.setX(loc.getX()); p2.setY(loc.getY() + 0.5); p2.setZ(loc.getZ());
            p2.setOffsetX(0.5f); p2.setOffsetY(0.5f); p2.setOffsetZ(0.5f);
            p2.setSpeed(0.2f); p2.setCount(32);
            addParticleToRecording(p2, shooter);
            addSoundToRecording("mob.endermen.portal", loc.getX(), loc.getY(), loc.getZ(), 1.0F, 1.0F, loc.getWorld().getName());
        } else if (type == EntityType.EGG) {
            ParticleData p = new ParticleData();
            p.setParticleType("ITEM_CRACK");
            p.setX(loc.getX()); p.setY(loc.getY() + 0.2); p.setZ(loc.getZ());
            p.setOffsetX(0.2f); p.setOffsetY(0.2f); p.setOffsetZ(0.2f);
            p.setSpeed(0.1f); p.setCount(16);
            p.setDataString("344:0");
            addParticleToRecording(p, shooter);
        } else if (type == EntityType.SNOWBALL) {
            ParticleData p = new ParticleData();
            p.setParticleType("SNOWBALL");
            p.setX(loc.getX()); p.setY(loc.getY() + 0.2); p.setZ(loc.getZ());
            p.setOffsetX(0.2f); p.setOffsetY(0.2f); p.setOffsetZ(0.2f);
            p.setSpeed(0.1f); p.setCount(16);
            addParticleToRecording(p, shooter);
        } else if (type == EntityType.FIREBALL || type == EntityType.SMALL_FIREBALL) {
            ParticleData p = new ParticleData();
            p.setParticleType("EXPLOSION_LARGE");
            p.setX(loc.getX()); p.setY(loc.getY() + 0.5); p.setZ(loc.getZ());
            p.setOffsetX(0.5f); p.setOffsetY(0.5f); p.setOffsetZ(0.5f);
            p.setSpeed(0.1f); p.setCount(1);
            addParticleToRecording(p, shooter);
            addSoundToRecording("random.explode", loc.getX(), loc.getY(), loc.getZ(), 1.0F, 1.0F, loc.getWorld().getName());
        }
    }
    /** 向录制会话添加粒子 */
    private void addParticleToRecording(ParticleData data, Player player) {
        for (ReplaySession session : getAllActiveSessions()) {
            if (!session.isRecording()) {
                continue;
            }
            if (player != null && !shouldRecordPlayerEvent(player, session)) {
                continue;
            }
            int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
            if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                session.getTickDataList().get(lastTick).addParticle(data);
            }
        }
    }
    /** 向录制会话添加投掷物 */
    private void addProjectileToRecording(ProjectileData data, Player shooter) {
        for (ReplaySession session : getAllActiveSessions()) {
            if (!session.isRecording()) {
                continue;
            }
            if (shooter != null && !shouldRecordPlayerEvent(shooter, session)) {
                continue;
            }
            int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
            if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                session.getTickDataList().get(lastTick).addProjectile(data);
            }
        }
    }
    /** 向录制会话添加实体 */
    private void addEntityToRecording(EntityData data) {
        for (ReplaySession session : getAllActiveSessions()) {
            if (!session.isRecording()) {
                continue;
            }
            int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
            if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                session.getTickDataList().get(lastTick).addEntity(data);
            }
        }
    }
    /** 记录方块清除事件 */
    @EventHandler
    public void onBlockClear(BlockClearEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getPlayer();
        GameEvent gameEvent = GameEvent.blockBreak(
                event.getX(),
                event.getY(),
                event.getZ(),
                event.getBlockId(),
                event.getBlockData(),
                player != null ? player.getUniqueId() : null,
                player != null ? player.getName() : "[系统]",
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
    /** 记录方块设置事件 */
    @EventHandler
    public void onBlockSet(BlockSetEvent event) {
        if (!plugin.getRecordingManager().isRecording()) {
            return;
        }
        Player player = event.getPlayer();
        GameEvent gameEvent = GameEvent.blockPlace(
                event.getX(),
                event.getY(),
                event.getZ(),
                event.getBlockId(),
                event.getBlockData(),
                event.getOldBlockId(),
                event.getOldBlockData(),
                player != null ? player.getUniqueId() : null,
                player != null ? player.getName() : "[系统]",
                System.currentTimeMillis()
        );
        addEventToRecording(gameEvent, player);
    }
}