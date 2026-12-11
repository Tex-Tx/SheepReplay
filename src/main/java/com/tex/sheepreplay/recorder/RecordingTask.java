package com.tex.sheepreplay.recorder;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import com.comphenix.protocol.wrappers.WrappedSignedProperty;
import com.tex.sheepreplay.util.NMSUtil;
import com.tex.sheepreplay.util.VersionUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import com.tex.sheepreplay.model.EntityData;
import org.bukkit.scheduler.BukkitRunnable;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.AttackDistanceData;
import com.tex.sheepreplay.model.BlockPlaceData;
import com.tex.sheepreplay.model.InventoryItemData;
import com.tex.sheepreplay.model.PlayerSnapshot;
import com.tex.sheepreplay.model.PotionEffectData;
import com.tex.sheepreplay.model.ProjectileData;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.model.ScoreboardData;
import com.tex.sheepreplay.model.SoundData;
import com.tex.sheepreplay.model.TickData;
import com.tex.sheepreplay.model.WorldSnapshot;
import com.tex.sheepreplay.serialization.SerializationUtil;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
/** 录制任务，周期采集回放数据 */
public class RecordingTask extends BukkitRunnable {
    private static final int BLOCK_FLUSH_TICKS = 600;
    private final SheepReplay plugin;
    private final ReplaySession session;
    private World world;
    private int currentTick;
    private final java.util.Set<UUID> swingingPlayers;
    private final java.util.Set<UUID> damagedPlayers;
    private final ConcurrentLinkedQueue<AttackDistanceData> pendingAttackDistances;
    private final ConcurrentLinkedQueue<BlockPlaceData> pendingBlockPlaces;
    private final File blockDir;
    private final Executor asyncExecutor;
    private int flushedTick = 0;
    private int blockIndex = 0;
    private CompletableFuture<Void> flushChain = CompletableFuture.completedFuture(null);
    /** 构造方法，初始化录制状态 */
    public RecordingTask(SheepReplay plugin, ReplaySession session, World world) {
        this.plugin = plugin;
        this.session = session;
        this.world = world;
        this.currentTick = 0;
        this.swingingPlayers = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
        this.damagedPlayers = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
        this.pendingAttackDistances = new ConcurrentLinkedQueue<>();
        this.pendingBlockPlaces = new ConcurrentLinkedQueue<>();
        this.blockDir = getBlockDir(plugin);
        if (!blockDir.exists()) {
            blockDir.mkdirs();
        }
        this.asyncExecutor = r -> plugin.getServer().getScheduler().runTaskAsynchronously(plugin, r::run);
    }
    /** 获取分块临时目录 */
    public static File getBlockDir(SheepReplay plugin) {
        return new File(plugin.getDataFolder(), "recording_tmp");
    }
    /** 清理所有分块临时文件 */
    public static void cleanupAllBlockFiles(SheepReplay plugin) {
        File dir = getBlockDir(plugin);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                f.delete();
            }
        }
    }
    /** 每tick执行的数据采集 */
    @Override
    public void run() {
        if (!session.isRecording()) {
            cancel();
            return;
        }
        long timestamp = System.currentTimeMillis();
        TickData tickData = new TickData(currentTick, timestamp);
        if (session.getCreatorId() != null) {
            Player creator = plugin.getServer().getPlayer(session.getCreatorId());
            if (creator != null && creator.isOnline()) {
                world = creator.getWorld();
            }
        }
        if (world != null) {
            tickData.setWorldName(world.getName());
        }
        List<Player> players = new ArrayList<>(plugin.getIntegrationManager().getCurrentProvider().getPlayers());
        if (world != null) {
            Set<UUID> onlineIds = new HashSet<>();
            for (Player online : players) {
                onlineIds.add(online.getUniqueId());
            }
            for (org.bukkit.entity.Entity entity : new ArrayList<>(world.getEntities())) {
                if (entity instanceof Player && !onlineIds.contains(entity.getUniqueId())) {
                    players.add((Player) entity);
                }
            }
        }
        for (Player player : players) {
            if (world != null && !player.getWorld().equals(world)) {
                continue;
            }
            if (plugin.getBillingRecordManager() != null
                    && plugin.getBillingRecordManager().isSinglePlayerMode(session.getCreatorId())) {
                if (!player.getUniqueId().equals(session.getCreatorId())) {
                    continue;
                }
            }
            PlayerSnapshot snapshot;
            try {
                snapshot = createPlayerSnapshot(player);
            } catch (Exception e) {
                plugin.getLogger().warning("为玩家 " + player.getName() + " 创建快照失败: " + e.getMessage());
                continue;
            }
            tickData.addPlayerSnapshot(snapshot);
            if (snapshot.isUsingItem()) {
                String consumeSound = getConsumeSoundName(player.getItemInHand());
                if (consumeSound != null && currentTick % 10 == 0) {
                    org.bukkit.Location ploc = player.getLocation();
                    tickData.addSound(new SoundData(
                            consumeSound, ploc.getX(), ploc.getY(), ploc.getZ(), 1.0f, 1.0f));
                }
            }
            if (!session.getParticipantNames().containsKey(player.getUniqueId())) {
                session.addParticipant(player.getUniqueId(), player.getName());
                if (session.getMetadata() != null) {
                    session.getMetadata().getParticipantIds().add(player.getUniqueId());
                }
            }
        }
        captureScoreboardData(tickData);
        World recordWorld = world;
        if (recordWorld != null) {
            for (Entity entity : new ArrayList<>(recordWorld.getEntities())) {
                EntityType type = entity.getType();
                if (type == EntityType.PLAYER || type == EntityType.DROPPED_ITEM) {
                    continue;
                }
                org.bukkit.Location loc = entity.getLocation();
                org.bukkit.util.Vector vel = entity.getVelocity();
                if (entity instanceof org.bukkit.entity.Projectile) {
                    org.bukkit.entity.Projectile projectile = (org.bukkit.entity.Projectile) entity;
                    UUID shooterId = null;
                    if (projectile.getShooter() instanceof Player) {
                        shooterId = ((Player) projectile.getShooter()).getUniqueId();
                    }
                    ProjectileData projectileData = new ProjectileData(
                            entity.getUniqueId(), shooterId, type.name(),
                            loc.getX(), loc.getY(), loc.getZ(),
                            vel.getX(), vel.getY(), vel.getZ(),
                            entity.isOnGround(), loc.getYaw(), loc.getPitch());
                    tickData.addProjectile(projectileData);
                    continue;
                }
                EntityData entityData = new EntityData();
                entityData.setEntityId(entity.getUniqueId());
                entityData.setEntityIntId(entity.getEntityId());
                entityData.setEntityType(type.name());
                entityData.setX(loc.getX());
                entityData.setY(loc.getY());
                entityData.setZ(loc.getZ());
                entityData.setYaw(loc.getYaw());
                entityData.setPitch(loc.getPitch());
                entityData.setOnGround(entity.isOnGround());
                entityData.setVelocityX(vel.getX());
                entityData.setVelocityY(vel.getY());
                entityData.setVelocityZ(vel.getZ());
                if (entity instanceof org.bukkit.entity.TNTPrimed) {
                    org.bukkit.entity.TNTPrimed tnt = (org.bukkit.entity.TNTPrimed) entity;
                    entityData.setFuseTicks(tnt.getFuseTicks());
                }
                if (entity instanceof org.bukkit.entity.ItemFrame) {
                    org.bukkit.entity.ItemFrame frame = (org.bukkit.entity.ItemFrame) entity;
                    org.bukkit.inventory.ItemStack frameItem = frame.getItem();
                    if (frameItem != null && frameItem.getType() != Material.AIR) {
                        entityData.setFrameItemId(frameItem.getTypeId());
                        entityData.setFrameItemData(frameItem.getData() != null ? frameItem.getData().getData() : 0);
                    }
                } else if (entity instanceof org.bukkit.entity.Painting) {
                    entityData.setPaintingArt(((org.bukkit.entity.Painting) entity).getArt().ordinal());
                }
                if (entity.getCustomName() != null && !entity.getCustomName().isEmpty()) {
                    entityData.setCustomName(entity.getCustomName());
                }
                if (entity instanceof org.bukkit.entity.LivingEntity) {
                    org.bukkit.entity.LivingEntity living = (org.bukkit.entity.LivingEntity) entity;
                    org.bukkit.inventory.ItemStack[] armor = living.getEquipment().getArmorContents();
                    org.bukkit.inventory.ItemStack heldItem = living.getEquipment().getItemInHand();
                    int[] equipmentIds = new int[5];
                    int[] equipmentMetadata = new int[5];
                    for (int i = 0; i < 4; i++) {
                        if (armor[i] != null && armor[i].getType() != Material.AIR) {
                            equipmentIds[i + 1] = armor[i].getTypeId();
                            equipmentMetadata[i + 1] = armor[i].getData().getData();
                        } else {
                            equipmentIds[i + 1] = 0;
                            equipmentMetadata[i + 1] = 0;
                        }
                    }
                    if (heldItem != null && heldItem.getType() != Material.AIR) {
                        equipmentIds[0] = heldItem.getTypeId();
                        equipmentMetadata[0] = heldItem.getData().getData();
                    } else {
                        equipmentIds[0] = 0;
                        equipmentMetadata[0] = 0;
                    }
                    entityData.setEquipmentIds(equipmentIds);
                    entityData.setEquipmentMetadata(equipmentMetadata);
                }
                tickData.addEntity(entityData);
            }
        }
        while (!pendingAttackDistances.isEmpty()) {
            AttackDistanceData attackData = pendingAttackDistances.poll();
            if (attackData != null) {
                attackData.setTick(currentTick);
                tickData.addAttackDistance(attackData);
            }
        }
        while (!pendingBlockPlaces.isEmpty()) {
            BlockPlaceData placeData = pendingBlockPlaces.poll();
            if (placeData != null) {
                placeData.setTick(currentTick);
                tickData.addBlockPlace(placeData);
            }
        }
        session.addTickData(tickData);
        swingingPlayers.clear();
        damagedPlayers.clear();
        currentTick++;
        maybeFlushBlock();
    }
    /** 定期将数据分块落盘。预留最后一个tick不冲刷：事件监听器常在tick间隙把事件写入最新tick，
     *  若该tick已被冲刷则事件会丢失（分块序列化后到达的修改无法进入回放文件） */
    private void maybeFlushBlock() {
        int end = session.getTickDataList().size() - 1;
        if (end - flushedTick < BLOCK_FLUSH_TICKS) {
            return;
        }
        List<TickData> block = new ArrayList<>(session.getTickDataList().subList(flushedTick, end));
        int idx = blockIndex++;
        flushedTick = end;
        submitBlockWrite(block, idx);
    }
    /** 异步写分块数据到磁盘 */
    private void submitBlockWrite(List<TickData> block, int idx) {
        File file = new File(blockDir, session.getName() + ".part." + idx);
        flushChain = flushChain.thenRunAsync(() -> {
            try {
                SerializationUtil.writeTickBlock(block, file);
            } catch (Exception e) {
                plugin.getLogger().severe("录制分块落盘失败: " + file.getName() + ": " + e.getMessage());
            }
        }, asyncExecutor);
    }
    /** 结束录制并落盘保存：先冲刷全部剩余tick（含最后tick及其后写入的事件），再执行保存动作，最后清理临时分块 */
    public void finalizeRecording(ReplaySession session, Runnable saveAction) {
        int end = session.getTickDataList().size();
        if (end > flushedTick) {
            List<TickData> block = new ArrayList<>(session.getTickDataList().subList(flushedTick, end));
            int idx = blockIndex++;
            flushedTick = end;
            submitBlockWrite(block, idx);
        }
        String replayName = session.getName();
        flushChain = flushChain.exceptionally(e -> null).thenRunAsync(() -> {
            try {
                saveAction.run();
            } catch (Throwable t) {
                plugin.getLogger().severe("保存回放失败: " + replayName + ": " + t.getMessage());
            } finally {
                cleanupBlocks();
            }
        }, asyncExecutor);
    }
    /** 获取已落盘分块数量 */
    public int getBlockCount() {
        return blockIndex;
    }
    /** 获取分块临时目录 */
    public File getBlockDir() {
        return blockDir;
    }
    /** 清理会话分块临时文件 */
    public void cleanupBlocks() {
        File[] files = blockDir.listFiles((dir, n) -> n.startsWith(session.getName() + ".part."));
        if (files != null) {
            for (File f : files) {
                f.delete();
            }
        }
    }
    /** 创建玩家完整状态快照 */
    private PlayerSnapshot createPlayerSnapshot(Player player) {
        PlayerSnapshot snapshot = new PlayerSnapshot(player.getUniqueId(), player.getName());
        snapshot.setX(player.getLocation().getX());
        snapshot.setY(player.getLocation().getY());
        snapshot.setZ(player.getLocation().getZ());
        snapshot.setYaw(player.getLocation().getYaw());
        snapshot.setPitch(player.getLocation().getPitch());
        snapshot.setHeadYaw(player.getLocation().getYaw());
        snapshot.setHealth((int) player.getHealth());
        snapshot.setMaxHealth((int) player.getMaxHealth());
        snapshot.setHunger(player.getFoodLevel());
        snapshot.setSaturation(player.getSaturation());
        snapshot.setExhaustion(player.getExhaustion());
        snapshot.setArmorPoints(player.getInventory().getArmorContents().length);
        snapshot.setExperienceLevel(player.getLevel());
        snapshot.setExperienceProgress(player.getExp());
        snapshot.setHeldItemSlot(player.getInventory().getHeldItemSlot());
        ItemStack[] armor = player.getInventory().getArmorContents();
        int[] armorIds = new int[4];
        int[] armorMetadata = new int[4];
        for (int i = 0; i < 4; i++) {
            if (armor[i] != null && armor[i].getType() != Material.AIR) {
                armorIds[i] = armor[i].getTypeId();
                Material type = armor[i].getType();
                if (type == Material.LEATHER_HELMET || type == Material.LEATHER_CHESTPLATE ||
                    type == Material.LEATHER_LEGGINGS || type == Material.LEATHER_BOOTS) {
                    if (armor[i].hasItemMeta() && armor[i].getItemMeta() instanceof LeatherArmorMeta) {
                        LeatherArmorMeta meta = (LeatherArmorMeta) armor[i].getItemMeta();
                        Color color = meta.getColor();
                        armorMetadata[i] = (color.getRed() << 16) | (color.getGreen() << 8) | color.getBlue();
                    } else {
                        armorMetadata[i] = 0;
                    }
                } else {
                    armorMetadata[i] = armor[i].getData().getData();
                }
            } else {
                armorIds[i] = 0;
                armorMetadata[i] = 0;
            }
        }
        snapshot.setArmor(armorIds);
        snapshot.setArmorMetadata(armorMetadata);
        ItemStack heldItem = player.getInventory().getItemInHand();
        if (heldItem != null && heldItem.getType() != Material.AIR) {
            snapshot.setHeldItemId(heldItem.getTypeId());
            snapshot.setHeldItemMetadata(heldItem.getData().getData());
            snapshot.setHeldItemAmount(heldItem.getAmount());
        } else {
            snapshot.setHeldItemId(0);
            snapshot.setHeldItemMetadata(0);
            snapshot.setHeldItemAmount(0);
        }
        snapshot.setOnGround(player.isOnGround());
        snapshot.setSprinting(player.isSprinting());
        snapshot.setSneaking(player.isSneaking());
        snapshot.setFlying(player.isFlying());
        snapshot.setSwinging(swingingPlayers.contains(player.getUniqueId()));
        snapshot.setDamaged(damagedPlayers.contains(player.getUniqueId()));
        snapshot.setSpectator(player.getGameMode() == org.bukkit.GameMode.SPECTATOR);
        snapshot.setUsingItem(isUsingItem(player));
        snapshot.setOnFire(player.getFireTicks() > 0);
        snapshot.setArrowCount(getArrowCount(player));
        org.bukkit.inventory.ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && i < 41; i++) {
            InventoryItemData itemData = InventoryItemData.fromItemStack(contents[i]);
            snapshot.setInventoryItem(i, itemData);
        }
        org.bukkit.inventory.ItemStack[] armorContents = player.getInventory().getArmorContents();
        for (int i = 0; i < armorContents.length && i < 4; i++) {
            snapshot.setInventoryItem(36 + i, InventoryItemData.fromItemStack(armorContents[i]));
        }
        java.util.List<PotionEffectData> effects = new java.util.ArrayList<>();
        for (org.bukkit.potion.PotionEffect effect : player.getActivePotionEffects()) {
            effects.add(PotionEffectData.fromBukkitEffect(effect));
        }
        snapshot.setPotionEffects(effects);
        Entity vehicle = player.getVehicle();
        if (vehicle != null) {
            snapshot.setVehicleId(vehicle.getUniqueId());
            snapshot.setVehicleType(vehicle.getType().name());
            snapshot.setVehicleEntityId(vehicle.getEntityId());
            snapshot.setVehicleX(vehicle.getLocation().getX());
            snapshot.setVehicleY(vehicle.getLocation().getY());
            snapshot.setVehicleZ(vehicle.getLocation().getZ());
            snapshot.setVehicleYaw(vehicle.getLocation().getYaw());
            snapshot.setVehiclePitch(vehicle.getLocation().getPitch());
        }
        WrappedGameProfile profile = WrappedGameProfile.fromPlayer(player);
        for (WrappedSignedProperty property : profile.getProperties().get("textures")) {
            snapshot.setSkinTexture(property.getValue());
            snapshot.setSkinSignature(property.getSignature());
            break;
        }
        java.util.Map<String, String[]> allProps = new java.util.HashMap<>();
        for (Map.Entry<String, java.util.Collection<WrappedSignedProperty>> entry : profile.getProperties().asMap().entrySet()) {
            String key = entry.getKey();
            java.util.Collection<WrappedSignedProperty> props = entry.getValue();
            if (props != null && !props.isEmpty()) {
                WrappedSignedProperty prop = props.iterator().next();
                allProps.put(key, new String[]{prop.getValue(), prop.getSignature()});
            }
        }
        snapshot.setProfileProperties(allProps);
        return snapshot;
    }
    /** 判断玩家是否正在使用物品 */
    private boolean isUsingItem(Player player) {
        try {
            String pkg = plugin.getServer().getClass().getPackage().getName();
            String version = pkg.substring(pkg.lastIndexOf('.') + 1);
            String craft = "org.bukkit.craftbukkit." + version + ".";
            Object craftPlayer = Class.forName(craft + "entity.CraftPlayer")
                .getMethod("getHandle").invoke(player);
            try {
                java.lang.reflect.Method method = craftPlayer.getClass().getMethod("isHandRaised");
                boolean result = (boolean) method.invoke(craftPlayer);
                if (result) {
                    return true;
                }
            } catch (Exception ignored) {
            }
            try {
                java.lang.reflect.Field activeItemField = null;
                Class<?> currentClass = craftPlayer.getClass();
                while (currentClass != null && currentClass != Object.class) {
                    try {
                        activeItemField = currentClass.getDeclaredField("activeItemStack");
                        break;
                    } catch (NoSuchFieldException e) {
                        currentClass = currentClass.getSuperclass();
                    }
                }
                if (activeItemField != null) {
                    activeItemField.setAccessible(true);
                    Object activeItem = activeItemField.get(craftPlayer);
                    if (activeItem != null) {
                        return true;
                    }
                }
            } catch (Exception ignored) {
            }
            try {
                java.lang.reflect.Field inUseCountField = null;
                Class<?> currentClass = craftPlayer.getClass();
                while (currentClass != null && currentClass != Object.class) {
                    try {
                        inUseCountField = currentClass.getDeclaredField("itemInUseCount");
                        break;
                    } catch (NoSuchFieldException e) {
                        currentClass = currentClass.getSuperclass();
                    }
                }
                if (inUseCountField != null) {
                    inUseCountField.setAccessible(true);
                    Object v = inUseCountField.get(craftPlayer);
                    if (v instanceof Integer) {
                        int count = (Integer) v;
                        if (count > 0) {
                            return true;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            try {
                Object watcher = craftPlayer.getClass().getMethod("getDataWatcher").invoke(craftPlayer);
                Class<?> dwClass = watcher.getClass();
                byte flags = 0;
                byte idx8 = 0;
                try {
                    flags = (Byte) dwClass.getMethod("getByte", int.class).invoke(watcher, 0);
                } catch (Exception ignored) {
                }
                try {
                    idx8 = (Byte) dwClass.getMethod("getByte", int.class).invoke(watcher, 8);
                } catch (Exception ignored) {
                }
                if ((flags & 0x10) != 0 || (idx8 & 1) != 0) {
                    return true;
                }
            } catch (Exception ignored) {
            }
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }
    /** 获取饮食动作音效名称 */
    private String getConsumeSoundName(ItemStack hand) {
        if (hand == null || hand.getType() == Material.AIR) {
            return null;
        }
        Material type = hand.getType();
        if (type == Material.POTION || type == Material.GLASS_BOTTLE || type == Material.MILK_BUCKET
                || "SPLASH_POTION".equals(type.name()) || "LINGERING_POTION".equals(type.name())) {
            return VersionUtil.is1_8()
                    ? "random.drink" : "entity.generic.drink";
        }
        if (type.isEdible()) {
            return VersionUtil.is1_8()
                    ? "random.eat" : "entity.generic.eat";
        }
        return null;
    }
    /** 获取玩家箭矢数量 */
    private int getArrowCount(Player player) {
        try {
            String pkg = plugin.getServer().getClass().getPackage().getName();
            String version = pkg.substring(pkg.lastIndexOf('.') + 1);
            String nms = "net.minecraft.server." + version + ".";
            String craft = "org.bukkit.craftbukkit." + version + ".";
            Object craftPlayer = Class.forName(craft + "entity.CraftPlayer")
                .getMethod("getHandle").invoke(player);
            Object dataWatcher = craftPlayer.getClass()
                .getMethod("getDataWatcher").invoke(craftPlayer);
            Class<?> dwClass = Class.forName(nms + "DataWatcher");
            Class<?> dwoClass = Class.forName(nms + "DataWatcherObject");
            Class<?> dwsClass = Class.forName(nms + "DataWatcherSerializer");
            Class<?> dwrClass = Class.forName(nms + "DataWatcherRegistry");
            Object intSerializer = dwrClass.getField("b").get(null);
            Object dwo = dwoClass.getConstructor(int.class, dwsClass)
                .newInstance(9, intSerializer);
            java.lang.reflect.Method getMethod = dwClass.getMethod("get", dwoClass);
            Object value = getMethod.invoke(dataWatcher, dwo);
            if (value instanceof Integer) {
                return (Integer) value;
            }
        } catch (Exception e) {
        }
        return 0;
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
    /** 获取当前录制tick */
    public int getCurrentTick() {
        return currentTick;
    }
    /** 标记玩家正在挥手 */
    public void markPlayerSwinging(UUID playerId) {
        swingingPlayers.add(playerId);
    }
    /** 标记玩家受伤 */
    public void markPlayerDamaged(UUID playerId) {
        damagedPlayers.add(playerId);
    }
    /** 采集计分板数据 */
    private void captureScoreboardData(TickData tickData) {
        java.util.Set<String> recordedTeams = new java.util.HashSet<>();
        java.util.List<org.bukkit.scoreboard.Scoreboard> scoreboardsToScan = new java.util.ArrayList<>();
        try {
            org.bukkit.scoreboard.Scoreboard mainSb = Bukkit.getScoreboardManager() != null
                    ? Bukkit.getScoreboardManager().getMainScoreboard() : null;
            if (mainSb != null) {
                scoreboardsToScan.add(mainSb);
            }
        } catch (Exception ignored) {
        }
        for (Player player : new ArrayList<>(plugin.getServer().getOnlinePlayers())) {
            try {
                org.bukkit.scoreboard.Scoreboard psb = player.getScoreboard();
                if (psb != null && !scoreboardsToScan.contains(psb)) {
                    scoreboardsToScan.add(psb);
                }
            } catch (Exception ignored) {
            }
        }
        for (org.bukkit.scoreboard.Scoreboard sb : scoreboardsToScan) {
            for (org.bukkit.scoreboard.Team team : sb.getTeams()) {
                if (recordedTeams.contains(team.getName())) {
                    continue;
                }
                recordedTeams.add(team.getName());
                ScoreboardData data = new ScoreboardData();
                data.addTeamPrefix(team.getName(), team.getPrefix());
                String colorName = "WHITE";
                try {
                    java.lang.reflect.Method getColorMethod = team.getClass().getMethod("getColor");
                    Object colorObj = getColorMethod.invoke(team);
                    if (colorObj instanceof org.bukkit.ChatColor) {
                        colorName = ((org.bukkit.ChatColor) colorObj).name();
                    }
                } catch (Exception e) {
                    String prefix = team.getPrefix();
                    if (prefix != null) {
                        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("§[0-9a-fk-or]");
                        java.util.regex.Matcher matcher = pattern.matcher(prefix);
                        if (matcher.find()) {
                            org.bukkit.ChatColor c = org.bukkit.ChatColor.getByChar(prefix.charAt(matcher.start() + 1));
                            if (c != null) {
                                colorName = c.name();
                            }
                        }
                    }
                }
                data.addTeamColor(team.getName(), colorName);
                for (String entry : team.getEntries()) {
                    try {
                        Player entryPlayer = Bukkit.getPlayer(entry);
                        if (entryPlayer != null) {
                            data.addPlayerTeam(entryPlayer.getUniqueId(), team.getName());
                        } else if (session != null && session.getParticipantNames() != null) {
                            for (Map.Entry<UUID, String> pEntry : session.getParticipantNames().entrySet()) {
                                if (pEntry.getValue().equalsIgnoreCase(entry)) {
                                    data.addPlayerTeam(pEntry.getKey(), team.getName());
                                    break;
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
                tickData.addScoreboardData(data);
            }
        }
    }
    /** 清空挥手玩家标记 */
    public void clearSwingingPlayers() {
        swingingPlayers.clear();
    }
    /** 获取录制会话 */
    public ReplaySession getSession() {
        return session;
    }
    /** 添加攻击距离数据 */
    public void addAttackDistance(AttackDistanceData attackData) {
        pendingAttackDistances.offer(attackData);
    }
    /** 添加待处理方块放置数据 */
    public void addBlockPlace(BlockPlaceData placeData) {
        pendingBlockPlaces.offer(placeData);
    }
}