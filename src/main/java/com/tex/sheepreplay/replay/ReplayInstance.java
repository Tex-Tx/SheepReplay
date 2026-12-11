package com.tex.sheepreplay.replay;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.PacketContainer;
import com.tex.sheepreplay.model.*;
import com.tex.sheepreplay.util.NMSUtil;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.ProjectileData;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.model.ScoreboardData;
import com.tex.sheepreplay.model.SoundData;
import com.tex.sheepreplay.model.TickData;
import com.tex.sheepreplay.util.Lang;
import com.tex.sheepreplay.util.VersionUtil;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
/** 单场回放实例管理 */
public class ReplayInstance {
    private static final int SKIP_EFFECTS_BEHIND_TICKS = 10;
    private static final long SLOW_TICK_WARNING_MS = 50;
    private static final int PERF_LOG_INTERVAL_TICKS = 100;
    private final SheepReplay plugin;
    private final String worldName;
    private World replayWorld;
    private ReplaySession currentSession;
    private boolean editModeActive;
    private NPCManager npcManager;
    private ScoreboardManager scoreboardManager;
    private ActionBarManager actionBarManager;
    private TabListManager tabListManager;
    private Map<UUID, Player> viewers;
    private Map<UUID, org.bukkit.entity.Entity> replayEntities;
    private int projectileTeleportCounter; 
    private Map<UUID, PlayerSnapshot> playerSnapshots;
    private Map<UUID, String> playerTeams;
    private Map<String, String> teamPrefixes;
    private Map<String, String> teamColors;
    private Map<String, Integer> lastBlockBreakProgress;
    private Map<String, int[]> activeBlockBreaks;
    private Map<String, Integer> activeBlockBreakLastTick;
    private final Map<UUID, Integer> npcLastSeenTick = new HashMap<>();
    private static final int NPC_REMOVE_AFTER_MISSING_TICKS = 40;
    private final Map<UUID, Integer> entityLastSeenTick = new HashMap<>();
    private static final int ENTITY_REMOVE_AFTER_MISSING_TICKS = 40;
    /** 数据包方式渲染的虚拟鱼钩浮标：录音投射物UUID -> 分配的浮标实体id */
    private final Map<UUID, Integer> fishingHookPacketIds = new HashMap<>();
    private int nextFishingHookEntityId = 70000;
    private UUID hostId;
    private int currentTick;
    private double speed;
    private double targetSpeed;
    private volatile java.util.List<EditSegment> editSegments;
    private long nextTickDueTime;
    private ReplayState state;
    private long startTime;
    private BukkitRunnable tickTask;
    private BukkitRunnable freezeTask;
    private BukkitRunnable voidCheckTask;
    private final Object seekLock = new Object();
    private int pendingForceUpdateTaskId = -1;
    private long tickTimeAccumulator;
    private int tickCount;
    private long maxTickTime;
    private boolean debugMode;
    private final java.util.Set<UUID> particlesDisabledViewers = new java.util.HashSet<>();
    private final java.util.Set<UUID> nightVisionViewers = new java.util.HashSet<>();
    private static final java.util.Map<UUID, Float> flightSpeedViewers = new java.util.HashMap<>();
    public static final float DEFAULT_FLY_SPEED = 0.1f;
    private java.util.Set<UUID> debugPlayers; 
    private Map<UUID, Integer> attackCounts; 
    private Map<UUID, java.util.List<Integer>> pingHistory; 
    private Map<UUID, Integer> totalAttacks; 
    private Map<UUID, Integer> hitAttacks; 
    private Map<UUID, java.util.List<Float>> yawHistory; 
    private final java.util.Queue<GameEvent> pendingBlockPlaces = new java.util.LinkedList<>();
    /** 回放状态枚举 */
    public enum ReplayState {
        PLAYING, PAUSED, FINISHED
    }
    /** 初始化回放实例 */
    public ReplayInstance(SheepReplay plugin, String worldName) {
        this.plugin = plugin;
        this.worldName = worldName;
        this.viewers = new HashMap<>();
        this.replayEntities = new HashMap<>();
        this.playerSnapshots = new HashMap<>();
        this.playerTeams = new HashMap<>();
        this.teamPrefixes = new HashMap<>();
        this.teamColors = new HashMap<>();
        this.lastBlockBreakProgress = new HashMap<>();
        this.activeBlockBreaks = new HashMap<>();
        this.activeBlockBreakLastTick = new HashMap<>();
        this.currentTick = 0;
        this.speed = 1;
        this.targetSpeed = 1;
        this.state = ReplayState.PAUSED;
        this.startTime = System.currentTimeMillis();
        this.tickTimeAccumulator = 0;
        this.tickCount = 0;
        this.maxTickTime = 0;
        this.debugMode = false;
        this.debugPlayers = new java.util.HashSet<>();
        this.attackCounts = new HashMap<>();
        this.pingHistory = new HashMap<>();
        this.totalAttacks = new HashMap<>();
        this.hitAttacks = new HashMap<>();
        this.yawHistory = new HashMap<>();
    }
    /** 启动回放会话 */
    public boolean startReplay(ReplaySession session) {
        if (session == null) {
            return false;
        }
        this.currentSession = session;
        this.currentTick = 0;
        this.speed = 1;
        this.targetSpeed = 1;
        this.state = ReplayState.PAUSED;
        this.startTime = System.currentTimeMillis();
        this.tickTimeAccumulator = 0;
        this.tickCount = 0;
        this.maxTickTime = 0;
        this.tabListManager = new TabListManager(plugin);
        this.npcManager = new NPCManager(plugin, tabListManager);
        this.npcManager.setReplayWorld(replayWorld);
        if (session.getMetadata() != null) {
            String botName = session.getMetadata().getBotName();
            String botDifficulty = session.getMetadata().getBotDifficulty();
            if (botName != null || botDifficulty != null) {
                this.npcManager.setBotInfo(botName, botDifficulty);
                plugin.getLogger().info("已设置Bot信息到NPCManager: botName=" + botName + ", difficulty=" + botDifficulty);
            }
        }
        this.scoreboardManager = new ScoreboardManager(plugin);
        this.scoreboardManager.setCurrentSession(session);
        this.actionBarManager = new ActionBarManager(plugin);
        if (this.editSegments == null || this.editSegments.isEmpty()) {
            if (session.getMetadata() != null) {
                java.util.List<EditSegment> stored =
                        session.getMetadata().getEditSegments();
                if (stored != null && !stored.isEmpty()) {
                    this.editSegments = stored;
                }
            }
        }
        startVoidCheckTask();
        plugin.getLogger().info("回放实例已启动: " + worldName);
        return true;
    }
    /** 回滚方块到录制前状态 */
    private void resetWorldToInitialState() {
        if (currentSession == null || replayWorld == null) {
            return;
        }
        int reverseCount = 0;
        for (int t = currentSession.getTotalTicks() - 1; t >= 0; t--) {
            TickData tickData = currentSession.getTickData(t);
            if (tickData == null) {
                continue;
            }
            java.util.List<GameEvent> events = tickData.getEvents();
            for (int i = events.size() - 1; i >= 0; i--) {
                GameEvent event = events.get(i);
                switch (event.getType()) {
                    case BLOCK_PLACE:
                        reverseBlockPlace(event);
                        reverseCount++;
                        break;
                    case BLOCK_BREAK:
                        reverseBlockBreak(event);
                        reverseCount++;
                        break;
                    case BED_DESTROY:
                        reverseBedDestroy(event);
                        reverseCount++;
                        break;
                    case EXPLOSION:
                        reverseExplosion(event);
                        reverseCount++;
                        break;
                    case BLOCK_STATE_CHANGE:
                        reverseBlockStateChange(event);
                        reverseCount++;
                        break;
                    default:
                        break;
                }
            }
        }
        if (reverseCount > 0) {
            plugin.getLogger().info("[Replay] 已重置 " + reverseCount + " 个方块事件到录制前状态");
        }
    }
    /** 添加观看者（非访客） */
    public void addViewer(Player player) {
        addViewer(player, false);
    }
    /** 添加观看者并初始化界面 */
    public void addViewer(Player player, boolean isGuest) {
        if (hostId == null) {
            hostId = player.getUniqueId();
        }
        viewers.put(player.getUniqueId(), player);
        if (tabListManager != null || scoreboardManager != null) {
            scheduleTabResync(player);
        }
        if (scoreboardManager != null) {
            scoreboardManager.syncViewerTeam(getViewerNames());
            if (currentSession != null) {
                scoreboardManager.createScoreboard(player, currentSession);
                scoreboardManager.updateScoreboard(player);
            }
            applyCurrentTeamsToViewer(player);
        }
        if (npcManager != null) {
            npcManager.addViewer(player);
        }
        if (actionBarManager != null) {
            actionBarManager.showProgress(this, player);
        }
        pushClearWeatherToViewer(player);
        applyFlightSpeed(player);
        applyNightVision(player);
        plugin.getLogger().info("玩家 " + player.getName() + " 加入回放");
    }
    /** 判断是否为归属者 */
    public boolean isHost(Player player) {
        return player.getUniqueId().equals(hostId);
    }
    /** 获取归属者ID */
    public UUID getHostId() {
        return hostId;
    }
    /** 刷新观看者TAB列表 */
    private void refreshTabListForViewer(Player viewer) {
        if (tabListManager == null) return;
        tabListManager.applyReplayTab(viewer, viewers.keySet());
    }
    /** 获取在线观看者名字 */
    private java.util.Set<String> getViewerNames() {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Player v : viewers.values()) {
            if (v != null && v.isOnline()) {
                names.add(v.getName());
            }
        }
        return names;
    }
    /** 延迟多次同步TAB */
    private void scheduleTabResync(Player joined) {
        for (long delay : new long[]{3L, 20L, 45L}) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                for (Player v : new java.util.ArrayList<>(viewers.values())) {
                    if (v == null || !v.isOnline()) {
                        continue;
                    }
                    if (scoreboardManager != null) {
                        scoreboardManager.syncViewerTeam(getViewerNames());
                    }
                    refreshTabListForViewer(v);
                }
            }, delay);
        }
    }
    /** 给观看者应用当前队伍 */
    private void applyCurrentTeamsToViewer(Player viewer) {
        if (scoreboardManager == null) {
            return;
        }
        for (Map.Entry<UUID, String> e : playerTeams.entrySet()) {
            UUID playerId = e.getKey();
            PlayerSnapshot snap = playerSnapshots.get(playerId);
            if (snap != null && snap.isSpectator()) {
                continue;
            }
            String teamName = e.getValue();
            String prefix = teamPrefixes.getOrDefault(teamName, "");
            String colorName = teamColors.getOrDefault(teamName, "WHITE");
            org.bukkit.ChatColor color;
            try {
                color = org.bukkit.ChatColor.valueOf(colorName);
            } catch (IllegalArgumentException ex) {
                color = org.bukkit.ChatColor.WHITE;
            }
            scoreboardManager.updatePlayerTeam(viewer, playerId, teamName, prefix, color);
        }
        if (npcManager != null) {
            for (Map.Entry<UUID, String> e : playerTeams.entrySet()) {
                UUID playerId = e.getKey();
                PlayerSnapshot snap = playerSnapshots.get(playerId);
                if (snap != null && snap.isSpectator()) {
                    continue;
                }
                String teamName = e.getValue();
                String prefix = teamPrefixes.getOrDefault(teamName, "");
                String colorName = teamColors.getOrDefault(teamName, "WHITE");
                org.bukkit.ChatColor color;
                try {
                    color = org.bukkit.ChatColor.valueOf(colorName);
                } catch (IllegalArgumentException ex) {
                    color = org.bukkit.ChatColor.WHITE;
                }
                npcManager.updateNPCTabDisplayName(e.getKey(), prefix, color);
            }
        }
    }
    /** 推送晴天给观看者 */
    private void pushClearWeatherToViewer(Player player) {
        sendGameState(player, 1, 0.0F);
        sendGameState(player, 2, 0.0F);
        player.resetPlayerWeather();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (viewers.containsKey(player.getUniqueId())) {
                sendGameState(player, 1, 0.0F);
                sendGameState(player, 2, 0.0F);
                player.resetPlayerWeather();
            }
        }, 5L);
    }
    /** 发送游戏状态数据包 */
    private void sendGameState(Player player, int reason, float value) {
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.GAME_STATE_CHANGE);
            packet.getIntegers().write(0, reason);
            packet.getFloat().write(0, value);
            ProtocolLibrary.getProtocolManager().sendServerPacket(player, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("发送天气状态包失败(" + reason + "): " + e.getMessage());
        }
    }
    /** 应用回放初始帧 */
    public void applyInitialFrame() {
        if (currentSession == null || npcManager == null) {
            return;
        }
        TickData firstFrame = null;
        int searchLimit = Math.min(currentSession.getTotalTicks(), currentTick + 60);
        for (int t = currentTick; t < searchLimit; t++) {
            TickData td = currentSession.getTickData(t);
            if (td != null && td.getPlayerSnapshots() != null && !td.getPlayerSnapshots().isEmpty()) {
                firstFrame = td;
                break;
            }
        }
        if (firstFrame == null) {
            firstFrame = currentSession.getTickData(currentTick);
        }
        if (firstFrame != null) {
            applyTickData(firstFrame, true);
        }
        updateDisplay();
        startActionBarUpdate();
    }
    /** 移除观看者并处理退出 */
    public void removeViewer(Player player) {
        viewers.remove(player.getUniqueId());
        boolean hostLeaving = player.getUniqueId().equals(hostId) && !viewers.isEmpty();
        if (hostLeaving) {
            hostId = null; 
            java.util.List<Player> guests = new java.util.ArrayList<>(viewers.values());
            for (Player guest : guests) {
                if (guest.isOnline()) {
                    try {
                        plugin.getReplayControls().exitReplay(guest);
                    } catch (Exception e) {
                        plugin.getLogger().warning("归属者离开时让观看者退出回放失败: " + e.getMessage());
                    }
                } else {
                    removeViewer(guest);
                }
            }
        }
        if (tabListManager != null) {
            tabListManager.showAllPlayers(player);
            for (Player existingViewer : viewers.values()) {
                refreshTabListForViewer(existingViewer);
            }
        }
        if (scoreboardManager != null) {
            scoreboardManager.removeScoreboard(player);
            scoreboardManager.removePlayerFromSpectatorTeam(player);
            if (!viewers.isEmpty()) {
                scoreboardManager.syncViewerTeam(getViewerNames());
            }
        }
        plugin.getLogger().info("玩家 " + player.getName() + " 离开回放");
        if (viewers.isEmpty()) {
            stopReplay();
        }
    }
    /** 静默移除观看者（不触发完整退出逻辑，但必须停止向该玩家发送NPC包） */
    public void removeViewerSilently(Player player) {
        viewers.remove(player.getUniqueId());
        if (npcManager != null) {
            npcManager.removeViewer(player);
        }
        if (tabListManager != null) {
            tabListManager.showAllPlayers(player);
        }
        if (scoreboardManager != null) {
            scoreboardManager.removeScoreboard(player);
            scoreboardManager.removePlayerFromSpectatorTeam(player);
        }
    }
    /** 为观看者重生NPC */
    public void respawnNPCsForViewer(Player player) {
        if (npcManager != null) {
            npcManager.respawnForReturningViewer(player);
        }
    }
    /** 设置记分板编辑模式 */
    public void setScoreboardEditMode(boolean editMode) {
        this.editModeActive = editMode;
        if (scoreboardManager != null) {
            scoreboardManager.setEditMode(editMode);
            for (Player viewer : viewers.values()) {
                if (viewer.isOnline()) {
                    scoreboardManager.createScoreboard(viewer, currentSession);
                    scoreboardManager.updateScoreboard(viewer);
                }
            }
        }
    }
    /** 刷新观看者记分板 */
    public void refreshScoreboardForViewer(Player viewer) {
        if (scoreboardManager == null || viewer == null || !viewer.isOnline() || currentSession == null) {
            return;
        }
        scoreboardManager.createScoreboard(viewer, currentSession);
        scoreboardManager.updateScoreboard(viewer);
    }
    /** 编辑后重载回放会话 */
    public void reloadSessionForEdit(ReplaySession newSession, Player editor) {
        if (newSession == null) {
            return;
        }
        if (tickTask != null) {
            tickTask.cancel();
        }
        if (freezeTask != null) {
            freezeTask.cancel();
        }
        if (voidCheckTask != null) {
            voidCheckTask.cancel();
        }
        startReplay(newSession);
        if (npcManager != null && editor != null) {
            npcManager.addViewer(editor);
        }
        if (scoreboardManager != null && editor != null && currentSession != null) {
            scoreboardManager.setEditMode(true);
            scoreboardManager.createScoreboard(editor, currentSession);
            scoreboardManager.updateScoreboard(editor);
        }
        this.editModeActive = true;
        if (actionBarManager != null && editor != null) {
            actionBarManager.showProgress(this, editor);
        }
        applyInitialFrame();
    }
    /** 推进回放tick */
    public void advanceTick() {
        if (state != ReplayState.PLAYING || currentSession == null) {
            return;
        }
        if (editSegments != null && !editSegments.isEmpty()) {
            advanceTickWithSegments();
            return;
        }
        long tickStart = System.currentTimeMillis();
        long now = System.currentTimeMillis();
        long expectedElapsed = (long) ((now - startTime) * speed / 50);
        int maxCatchUp = Math.max(3, (int) Math.ceil(speed));
        int ticksToAdvance = (int) Math.min(expectedElapsed - currentTick, maxCatchUp);
        if (ticksToAdvance <= 0) {
            return;
        }
        boolean skipEffects = (expectedElapsed - currentTick) > SKIP_EFFECTS_BEHIND_TICKS;
        for (int i = 0; i < ticksToAdvance; i++) {
            if (currentTick >= currentSession.getTotalTicks()) {
                state = ReplayState.FINISHED;
                flushPendingBlockPlaces();
                stopTickTask();
                notifyReplayFinished();
                plugin.getLogger().info("回放结束: " + worldName);
                return;
            }
            TickData tickData = currentSession.getTickData(currentTick);
            if (tickData != null) {
                applyTickData(tickData, skipEffects);
            }
            currentTick++;
        }
        updateDisplay();
        for (Player viewer : viewers.values()) {
            try {
                if (viewer.isOnline()) {
                    double maxHealth = viewer.getMaxHealth();
                    if (viewer.getHealth() < maxHealth) {
                        viewer.setHealth(maxHealth);
                    }
                    if (viewer.getFoodLevel() < 20) {
                        viewer.setFoodLevel(20);
                    }
                    if (viewer.getSaturation() < 20f) {
                        viewer.setSaturation(20f);
                    }
                }
            } catch (Exception e) {
            }
        }
        if (speed != targetSpeed) {
            speed = targetSpeed;
            startTime = (long) (now - (currentTick * 50L / speed));
        }
        long tickTime = System.currentTimeMillis() - tickStart;
        tickTimeAccumulator += tickTime;
        tickCount++;
        if (tickTime > maxTickTime) {
            maxTickTime = tickTime;
        }
        if (tickTime > SLOW_TICK_WARNING_MS) {
            plugin.getLogger().warning("[Replay-Perf] 慢Tick警告 <" + worldName + ">: " + tickTime + "ms, 当前tick=" + currentTick);
        }
        if (tickCount >= PERF_LOG_INTERVAL_TICKS) {
            long avgTickTime = tickTimeAccumulator / tickCount;
            plugin.getLogger().info("[Replay-Perf] 回放<" + worldName + ">: 平均tick耗时=" + avgTickTime + "ms, 最大=" + maxTickTime + "ms, 当前tick=" + currentTick + "/" + currentSession.getTotalTicks() + ", 速度=" + speed);
            tickTimeAccumulator = 0;
            tickCount = 0;
            maxTickTime = 0;
        }
    }
    /** 按片段速度推进tick */
    private void advanceTickWithSegments() {
        long now = System.currentTimeMillis();
        if (nextTickDueTime == 0) {
            nextTickDueTime = now;
        }
        double baseSpeed = Math.max(0.25, targetSpeed);
        int maxStep = Math.max(3, (int) Math.ceil(baseSpeed));
        int advanced = 0;
        while (now >= nextTickDueTime && advanced < maxStep) {
            if (currentTick >= currentSession.getTotalTicks()) {
                state = ReplayState.FINISHED;
                flushPendingBlockPlaces();
                stopTickTask();
                notifyReplayFinished();
                plugin.getLogger().info("回放结束: " + worldName);
                return;
            }
            TickData tickData = currentSession.getTickData(currentTick);
            if (tickData != null) {
                applyTickData(tickData, false);
            }
            currentTick++;
            advanced++;
            nextTickDueTime += (long) Math.max(1, 50.0 / (baseSpeed * segmentSpeedAt(currentTick)));
        }
        if (nextTickDueTime < now - 1000L) {
            nextTickDueTime = now;
        }
        updateDisplay();
        for (Player viewer : viewers.values()) {
            try {
                if (viewer.isOnline()) {
                    double maxHealth = viewer.getMaxHealth();
                    if (viewer.getHealth() < maxHealth) {
                        viewer.setHealth(maxHealth);
                    }
                    if (viewer.getFoodLevel() < 20) {
                        viewer.setFoodLevel(20);
                    }
                    if (viewer.getSaturation() < 20f) {
                        viewer.setSaturation(20f);
                    }
                }
            } catch (Exception e) {
            }
        }
    }
    /** 查询tick所在片段速度 */
    private double segmentSpeedAt(int tick) {
        if (editSegments != null) {
            for (EditSegment seg : editSegments) {
                if (seg.contains(tick)) {
                    return seg.getSpeed();
                }
            }
        }
        return 1.0;
    }
    /** 设置编辑片段列表 */
    public void setEditSegments(java.util.List<EditSegment> list) {
        this.editSegments = list;
        if (this.editSegments == null || this.editSegments.isEmpty()) {
            this.nextTickDueTime = 0;
        }
    }
    /** 获取编辑片段列表 */
    public java.util.List<EditSegment> getEditSegments() {
        return editSegments;
    }
    /** 执行待放置方块事件 */
    public void flushPendingBlockPlaces() {
        while (!pendingBlockPlaces.isEmpty()) {
            GameEvent event = pendingBlockPlaces.poll();
            if (event != null) {
                applyBlockPlace(event);
            }
        }
    }
    /** 应用tick数据（含特效） */
    private void applyTickData(TickData tickData) {
        applyTickData(tickData, false);
    }
    /** 应用tick数据（可跳特效） */
    private void applyTickData(TickData tickData, boolean skipEffects) {
        if (tickData == null || npcManager == null) {
            return;
        }
        flushPendingBlockPlaces();
        for (PlayerSnapshot snapshot : tickData.getPlayerSnapshots()) {
            PlayerSnapshot prevSnapshot = playerSnapshots.get(snapshot.getPlayerId());
            if (prevSnapshot != null && prevSnapshot.isSpectator() != snapshot.isSpectator()) {
                playerTeams.remove(snapshot.getPlayerId());
            }
            npcManager.updateNPC(snapshot);
            playerSnapshots.put(snapshot.getPlayerId(), snapshot);
            npcLastSeenTick.put(snapshot.getPlayerId(), currentTick);
        }
        for (UUID playerId : new java.util.ArrayList<>(npcLastSeenTick.keySet())) {
            if (currentTick - npcLastSeenTick.get(playerId) > NPC_REMOVE_AFTER_MISSING_TICKS) {
                npcManager.despawnNPC(playerId);
                npcLastSeenTick.remove(playerId);
            }
        }
        for (GameEvent event : tickData.getEvents()) {
            if (event.getType() == GameEvent.EventType.BLOCK_PLACE) {
                if (state == ReplayState.PLAYING) {
                    pendingBlockPlaces.add(event);
                } else {
                    applyBlockPlace(event);
                }
            } else if (event.getType() == GameEvent.EventType.BLOCK_BREAK) {
                applyBlockBreak(event);
            } else if (event.getType() == GameEvent.EventType.BLOCK_STATE_CHANGE) {
                applyBlockStateChange(event);
            } else if (event.getType() == GameEvent.EventType.BED_DESTROY) {
                applyBedDestroy(event);
            } else if (event.getType() == GameEvent.EventType.PLAYER_DEATH) {
                UUID deadId = event.getPlayerId();
                org.bukkit.Location deathLoc = null;
                if (deadId != null && replayWorld != null) {
                    PlayerSnapshot snap = playerSnapshots.get(deadId);
                    if (snap != null) {
                        deathLoc = new org.bukkit.Location(replayWorld, snap.getX(), snap.getY(), snap.getZ(), snap.getYaw(), snap.getPitch());
                    } else if (npcManager != null) {
                        NPCManager.NPC npc = npcManager.getNPC(deadId);
                        if (npc != null) deathLoc = npc.getLocation();
                    }
                }
                if (deadId != null && plugin.getPlayerSelectGUI() != null) {
                    PlayerSelectGUI psg = plugin.getPlayerSelectGUI();
                    for (Player v : new java.util.ArrayList<>(viewers.values())) {
                        if (v != null && v.isOnline() && deadId.equals(psg.getSpectatorTarget(v))) {
                            psg.stopSpectating(v, deathLoc, true);
                            v.sendMessage(Lang.t(v, "§c目标玩家已死亡，已退出第一人称观战", "§cTarget player died, exited first-person spectate"));
                        }
                    }
                }
                // 死亡兜底：能TP就TP到死亡位置，别销毁；NPC不存在时才走despawn（no-op）
                NPCManager.NPC deadNPC = npcManager.getNPC(deadId);
                if (deadNPC != null) {
                    org.bukkit.Location tpLoc = deathLoc != null ? deathLoc : deadNPC.getLocation();
                    if (tpLoc != null) {
                        deadNPC.teleport(tpLoc, true);
                    }
                    npcManager.forceRefreshNPC(deadId);
                } else {
                    npcManager.despawnNPC(deadId);
                }
                npcLastSeenTick.remove(deadId);
                if (!skipEffects) {
                    sendDeathMessage(event);
                    if (deathLoc != null) {
                        replayWorld.strikeLightningEffect(deathLoc);
                    }
                }
            } else if (event.getType() == GameEvent.EventType.PLAYER_JOIN) {
                if (!skipEffects) {
                    sendJoinMessage(event);
                }
            } else if (event.getType() == GameEvent.EventType.PLAYER_LEAVE) {
                npcManager.despawnNPC(event.getPlayerId());
                npcLastSeenTick.remove(event.getPlayerId());
                if (!skipEffects) {
                    sendLeaveMessage(event);
                }
            } else if (event.getType() == GameEvent.EventType.CHAT_MESSAGE) {
                if (!skipEffects) {
                    sendChatMessage(event);
                }
            } else if (event.getType() == GameEvent.EventType.PLAYER_ANIMATION) {
                applyPlayerAnimation(event);
            } else if (event.getType() == GameEvent.EventType.ENTITY_DESTROY) {
                applyEntityDestroy(event);
            } else if (event.getType() == GameEvent.EventType.DAMAGE) {
                applyPlayerDamage(event);
            } else if (event.getType() == GameEvent.EventType.BLOCK_BREAK_ANIMATION) {
                applyBlockBreakAnimation(event);
            } else if (event.getType() == GameEvent.EventType.ITEM_DROP) {
                if (!skipEffects) {
                    applyItemDrop(event);
                }
            } else if (event.getType() == GameEvent.EventType.ITEM_PICKUP) {
                if (!skipEffects) {
                    applyItemPickup(event);
                }
            } else if (event.getType() == GameEvent.EventType.CHEST_ACTION) {
                applyChestAction(event);
            } else if (event.getType() == GameEvent.EventType.ITEM_CONSUME) {
                if (!skipEffects) {
                    applyItemConsume(event);
                }
            } else if (event.getType() == GameEvent.EventType.EXPLOSION) {
                applyExplosion(event);
            } else if (event.getType() == GameEvent.EventType.GAME_END) {
                if (!skipEffects) {
                    applyGameEnd(event);
                }
            }
        }
        if (!skipEffects) {
            for (ParticleData particle : tickData.getParticles()) {
                applyParticleEffect(particle);
            }
        }
        for (ProjectileData projectile : tickData.getProjectiles()) {
            applyProjectileEffect(projectile);
        }
        for (EntityData entity : tickData.getEntities()) {
            org.bukkit.entity.Entity ent = replayEntities.get(entity.getEntityId());
            if (ent != null && !ent.isValid()) {
                replayEntities.remove(entity.getEntityId());
                ent = null;
            }
            if (ent != null) {
                Location loc = new Location(replayWorld,
                        entity.getX(), entity.getY(), entity.getZ(),
                        entity.getYaw(), entity.getPitch());
                if (ent instanceof org.bukkit.entity.Hanging) {
                    org.bukkit.Location cur = ent.getLocation();
                    double dx = cur.getX() - entity.getX();
                    double dy = cur.getY() - entity.getY();
                    double dz = cur.getZ() - entity.getZ();
                    if (dx * dx + dy * dy + dz * dz > 0.25) {
                        try {
                            ent.teleport(loc);
                        } catch (Exception ignored) {
                        }
                    }
                } else {
                    ent.teleport(loc);
                    if (ent instanceof org.bukkit.entity.TNTPrimed) {
                        ((org.bukkit.entity.TNTPrimed) ent).setFuseTicks(99999);
                    }
                    ent.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
                }
                if (ent instanceof org.bukkit.entity.LivingEntity && entity.getEquipmentIds() != null) {
                    org.bukkit.entity.LivingEntity living = (org.bukkit.entity.LivingEntity) ent;
                    org.bukkit.inventory.EntityEquipment equipment = living.getEquipment();
                    int[] ids = entity.getEquipmentIds();
                    int[] meta = entity.getEquipmentMetadata();
                    if (ids.length >= 5) {
                        for (int i = 0; i < 4; i++) {
                            if (ids[i + 1] > 0) {
                                org.bukkit.Material mat = org.bukkit.Material.getMaterial(ids[i + 1]);
                                if (mat != null) {
                                    org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(mat, 1, (short) meta[i + 1]);
                                    org.bukkit.inventory.ItemStack[] armor = equipment.getArmorContents();
                                    armor[i] = item;
                                    equipment.setArmorContents(armor);
                                }
                            }
                        }
                        if (ids[0] > 0) {
                            org.bukkit.Material mat = org.bukkit.Material.getMaterial(ids[0]);
                            if (mat != null) {
                                equipment.setItemInHand(new org.bukkit.inventory.ItemStack(mat, 1, (short) meta[0]));
                            }
                        }
                    }
                }
            } else {
                applyEntityEffect(entity);
            }
        }
        for (EntityData e : tickData.getEntities()) {
            entityLastSeenTick.put(e.getEntityId(), currentTick);
        }
        for (ProjectileData p : tickData.getProjectiles()) {
            entityLastSeenTick.put(p.getEntityId(), currentTick);
        }
        java.util.Iterator<java.util.Map.Entry<UUID, Integer>> lastSeenIt = entityLastSeenTick.entrySet().iterator();
        while (lastSeenIt.hasNext()) {
            java.util.Map.Entry<UUID, Integer> entry = lastSeenIt.next();
            if (currentTick - entry.getValue() > ENTITY_REMOVE_AFTER_MISSING_TICKS) {
                org.bukkit.entity.Entity stale = replayEntities.get(entry.getKey());
                if (stale != null && stale.getType() != org.bukkit.entity.EntityType.DROPPED_ITEM) {
                    stale.remove();
                    replayEntities.remove(entry.getKey());
                }
                // 虚拟鱼钩超时(被收回/离开范围)：向观看者发送销毁包
                Integer hookId = fishingHookPacketIds.remove(entry.getKey());
                if (hookId != null) {
                    destroyFishingHook(hookId);
                }
                lastSeenIt.remove();
            }
        }
        if (!skipEffects) {
            for (SoundData sound : tickData.getSounds()) {
                applySoundEffect(sound);
            }
        }
        for (ScoreboardData scoreboard : tickData.getScoreboardDataList()) {
            applyScoreboardData(scoreboard);
        }
        if (debugMode && tickData.getAttackDistances() != null && !tickData.getAttackDistances().isEmpty()) {
            for (AttackDistanceData attackData : tickData.getAttackDistances()) {
                outputAttackDistanceDebug(attackData);
            }
        }
        if (tickData.getAttackDistances() != null && !tickData.getAttackDistances().isEmpty()) {
            for (AttackDistanceData attackData : tickData.getAttackDistances()) {
                incrementAttackCount(attackData);
            }
        }
        if (debugMode && tickData.getBlockPlaces() != null && !tickData.getBlockPlaces().isEmpty()) {
            for (BlockPlaceData placeData : tickData.getBlockPlaces()) {
                outputBlockPlaceDebug(placeData);
            }
        }
        // 立即应用本tick缓存的方块放置，避免方块被积压到回放结束才统一呈现（保证绘画过程逐步可见）
        flushPendingBlockPlaces();
        refreshActiveBlockBreaks();
    }
    /** 应用方块放置事件 */
    private void applyBlockPlace(GameEvent event) {
        if (replayWorld == null) return;
        org.bukkit.block.Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        block.setTypeIdAndData(event.getBlockId(), (byte) event.getBlockMetadata(), false);
        org.bukkit.Material mat = org.bukkit.Material.getMaterial(event.getBlockId());
        if (mat != null && !viewers.isEmpty()) {
            org.bukkit.Location loc = new org.bukkit.Location(replayWorld, event.getBlockX(), event.getBlockY(), event.getBlockZ());
            String sound = blockSound(event.getBlockId());
            for (Player viewer : viewers.values()) {
                viewer.sendBlockChange(loc, mat, (byte) event.getBlockMetadata());
                viewer.playSound(loc, sound, 0.6F, 1.0F);
            }
        }
    }
    /** 获取方块破坏音效名 */
    private static String blockSound(int blockId) {
        boolean v18 = VersionUtil.is1_8();
        org.bukkit.Material mat = org.bukkit.Material.getMaterial(blockId);
        String fallback = v18 ? "dig.stone" : "block.stone.break";
        if (mat == null) {
            return fallback;
        }
        String name = mat.name();
        String breakKey = v18 ? "dig." : "block.";
        String suffix = v18 ? "" : ".break";
        if (name.contains("WOOD") || name.contains("FENCE") || name.contains("DOOR")
                || name.contains("SIGN") || name.contains("CHEST") || name.contains("BOOKSHELF")
                || name.contains("LOG") || name.contains("LADDER") || name.contains("TRAP")
                || name.contains("WORKBENCH") || name.contains("BOAT")) {
            return breakKey + "wood" + suffix;
        }
        if (name.contains("GRASS") || name.contains("DIRT") || name.contains("FARMLAND")
                || name.contains("MYCEL") || name.contains("PODZOL")) {
            return breakKey + "grass" + suffix;
        }
        if (name.contains("SAND")) {
            return breakKey + "sand" + suffix;
        }
        if (name.contains("GRAVEL")) {
            return breakKey + "gravel" + suffix;
        }
        if (name.contains("SNOW")) {
            return breakKey + "snow" + suffix;
        }
        if (name.contains("GLASS") || name.contains("ICE")) {
            return breakKey + "glass" + suffix;
        }
        if (name.contains("WOOL") || name.contains("CLOTH")) {
            return breakKey + "cloth" + suffix;
        }
        return fallback;
    }
    /** 应用方块破坏事件 */
    private void applyBlockBreak(GameEvent event) {
        if (replayWorld == null) return;
        org.bukkit.block.Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        block.setTypeId(0);
        String posKey = event.getBlockX() + "," + event.getBlockY() + "," + event.getBlockZ();
        activeBlockBreaks.remove(posKey);
        lastBlockBreakProgress.remove(posKey);
        activeBlockBreakLastTick.remove(posKey);
        if (!viewers.isEmpty()) {
            org.bukkit.Location loc = new org.bukkit.Location(replayWorld, event.getBlockX(), event.getBlockY(), event.getBlockZ());
            String sound = blockSound(event.getBlockId());
            for (Player viewer : viewers.values()) {
                viewer.sendBlockChange(loc, org.bukkit.Material.AIR, (byte) 0);
                viewer.playSound(loc, sound, 0.6F, 1.0F);
            }
        }
        try {
            PacketContainer clearPacket = new PacketContainer(PacketType.Play.Server.BLOCK_BREAK_ANIMATION);
            int fakeEntityId = 60000 + (event.getBlockX() * 31 + event.getBlockY() * 31 * 31 + event.getBlockZ() * 31 * 31 * 31) % 10000;
            clearPacket.getIntegers().write(0, fakeEntityId);
            com.comphenix.protocol.wrappers.BlockPosition pos =
                    new com.comphenix.protocol.wrappers.BlockPosition(event.getBlockX(), event.getBlockY(), event.getBlockZ());
            clearPacket.getBlockPositionModifier().write(0, pos);
            clearPacket.getIntegers().write(1, 10);
            for (Player viewer : viewers.values()) {
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, clearPacket);
            }
        } catch (Exception e) {
        }
        playBlockBreakParticles(event.getBlockX(), event.getBlockY(), event.getBlockZ(), event.getBlockId(), event.getBlockMetadata());
    }
    /** 应用床破坏事件 */
    private void applyBedDestroy(GameEvent event) {
        if (replayWorld == null) return;
        clearBedHalf(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        clearBedHalf(event.getBlockX() + 1, event.getBlockY(), event.getBlockZ());
        clearBedHalf(event.getBlockX() - 1, event.getBlockY(), event.getBlockZ());
        clearBedHalf(event.getBlockX(), event.getBlockY(), event.getBlockZ() + 1);
        clearBedHalf(event.getBlockX(), event.getBlockY(), event.getBlockZ() - 1);
    }
    /** 清除半张床方块 */
    private void clearBedHalf(int x, int y, int z) {
        org.bukkit.block.Block block = replayWorld.getBlockAt(x, y, z);
        if (block.getType() != org.bukkit.Material.AIR) {
            block.setType(org.bukkit.Material.AIR);
        }
        if (!viewers.isEmpty()) {
            org.bukkit.Location loc = new org.bukkit.Location(replayWorld, x, y, z);
            for (Player viewer : viewers.values()) {
                viewer.sendBlockChange(loc, org.bukkit.Material.AIR, (byte) 0);
            }
        }
    }
    /** 播放方块破坏粒子 */
    private void playBlockBreakParticles(int x, int y, int z, int blockId, int metadata) {
        if (replayWorld == null || viewers.isEmpty()) return;
        try {
            if (VersionUtil.is1_8()) {
                for (Player viewer : viewers.values()) {
                    try {
                        viewer.playEffect(new org.bukkit.Location(replayWorld, x + 0.5, y + 0.5, z + 0.5),
                                org.bukkit.Effect.STEP_SOUND, blockId);
                    } catch (Exception e2) {
                    }
                }
            } else {
                // 调用方(applyBlockBreak)已先把方块置为AIR，读实时方块只会拿到AIR材质，
                // 1.9+ 用AIR数据发 BLOCK_CRACK 会被客户端渲染成紫黑缺失纹理。
                // 必须用录制时记录的方块ID/数据值换算材质。
                org.bukkit.Material material = org.bukkit.Material.getMaterial(blockId);
                byte data = (byte) (metadata & 0xF);
                for (Player viewer : viewers.values()) {
                    spawnBlockCrack(viewer, material, data,
                            x + 0.5, y + 0.5, z + 0.5, 40);
                }
            }
        } catch (Exception e) {
        }
    }
    /** 生成方块碎裂粒子(基于实时方块) */
    private void spawnBlockCrack(Player viewer, org.bukkit.block.Block block, int count) {
        spawnBlockCrack(viewer, block.getType(), block.getData(),
                block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5, count);
    }
    /** 生成方块碎裂粒子(基于材质+数据值，跨版本时用录制ID换算，避免读到已变为AIR的实时方块) */
    private void spawnBlockCrack(Player viewer, org.bukkit.Material material, byte data,
                                 double x, double y, double z, int count) {
        try {
            if (material == null || !material.isBlock()) return;
            // MaterialData 携带数据值(1.8~1.12 均可用，能体现羊毛颜色等变体)；1.13+ 不再接受
            // 该类型，会抛异常后落到下方 BlockData 路径。
            try {
                viewer.spawnParticle(org.bukkit.Particle.BLOCK_CRACK,
                        x, y, z, count, 0.3, 0.3, 0.3, 0.1,
                        new org.bukkit.material.MaterialData(material, data));
                return;
            } catch (Exception e) {
            }
            try {
                java.lang.reflect.Method createBlockDataMethod = org.bukkit.Material.class.getMethod("createBlockData");
                Object blockData = createBlockDataMethod.invoke(material);
                viewer.spawnParticle(org.bukkit.Particle.BLOCK_CRACK,
                        x, y, z, count, 0.3, 0.3, 0.3, 0.1, blockData);
                return;
            } catch (Exception e) {
            }
            try {
                viewer.spawnParticle(org.bukkit.Particle.BLOCK_CRACK,
                        x, y, z, count, 0.3, 0.3, 0.3, 0.1, material.getId());
                return;
            } catch (Exception e) {
            }
            viewer.spawnParticle(org.bukkit.Particle.EXPLOSION_NORMAL,
                    x, y, z, 10, 0.3, 0.3, 0.3, 0.1);
        } catch (Exception e) {
        }
    }
    /** 播放挖掘进度粒子 */
    private void playMiningParticles(int x, int y, int z) {
        if (replayWorld == null || viewers.isEmpty()) return;
        org.bukkit.block.Block block = replayWorld.getBlockAt(x, y, z);
        if (block == null || block.getType() == org.bukkit.Material.AIR) return;
        try {
            if (VersionUtil.is1_8()) {
                int blockId = block.getTypeId();
                int metadata = block.getData();
                int data = (blockId << 4) | metadata;
                for (Player viewer : viewers.values()) {
                    Object packet = NMSUtil.createPacketPlayOutWorldParticles(
                            "blockcrack", x + 0.5f, y + 0.5f, z + 0.5f,
                            0.3f, 0.3f, 0.3f, 0.05f, 12, true, data);
                    if (packet != null) {
                        NMSUtil.sendPacket(viewer, packet);
                    }
                }
            } else {
                for (Player viewer : viewers.values()) {
                    spawnBlockCrack(viewer, block, 10);
                }
            }
        } catch (Exception e) {
        }
    }
    private int blockBreakAnimDebugCount = 0;
    /** 应用破坏进度动画 */
    private void applyBlockBreakAnimation(GameEvent event) {
        if (replayWorld == null || viewers.isEmpty()) return;
        int breakProgress = event.getBreakProgress();
        int blockX = event.getBlockX();
        int blockY = event.getBlockY();
        int blockZ = event.getBlockZ();
        String posKey = blockX + "," + blockY + "," + blockZ;
        int fakeEntityId = 60000 + (blockX * 31 + blockY * 31 * 31 + blockZ * 31 * 31 * 31) % 10000;
        blockBreakAnimDebugCount++;
        if (blockBreakAnimDebugCount <= 20) {
            plugin.getLogger().info("[ReplayBlockBreak] 进度=" + breakProgress + " 位置=(" + blockX + "," + blockY + "," + blockZ + ") 实体ID=" + fakeEntityId + " 观看者数=" + viewers.size());
        }
        if (breakProgress < 0) {
            activeBlockBreaks.remove(posKey);
            lastBlockBreakProgress.remove(posKey);
            activeBlockBreakLastTick.remove(posKey);
            sendBlockBreakPacket(fakeEntityId, blockX, blockY, blockZ, 10);
            return;
        }
        if (breakProgress == 0) {
            if (activeBlockBreaks.containsKey(posKey)) {
                activeBlockBreaks.remove(posKey);
                lastBlockBreakProgress.remove(posKey);
                activeBlockBreakLastTick.remove(posKey);
                sendBlockBreakPacket(fakeEntityId, blockX, blockY, blockZ, 10);
            }
            return;
        }
        playMiningParticles(blockX, blockY, blockZ);
        activeBlockBreaks.put(posKey, new int[]{fakeEntityId, breakProgress, blockX, blockY, blockZ});
        lastBlockBreakProgress.put(posKey, breakProgress);
        activeBlockBreakLastTick.put(posKey, currentTick);
        sendBlockBreakPacket(fakeEntityId, blockX, blockY, blockZ, breakProgress);
    }
    /** 发送破坏进度数据包 */
    private void sendBlockBreakPacket(int entityId, int x, int y, int z, int progress) {
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.BLOCK_BREAK_ANIMATION);
            int intCount = packet.getIntegers().size();
            int posCount = packet.getBlockPositionModifier().size();
            int byteCount = packet.getBytes().size();
            if (blockBreakAnimDebugCount <= 5) {
                plugin.getLogger().info("[ReplayBlockBreak] 数据包结构: ints=" + intCount + " positions=" + posCount + " bytes=" + byteCount);
            }
            if (posCount > 0) {
                com.comphenix.protocol.wrappers.BlockPosition pos =
                        new com.comphenix.protocol.wrappers.BlockPosition(x, y, z);
                packet.getIntegers().write(0, entityId);
                packet.getBlockPositionModifier().write(0, pos);
                if (intCount >= 2) {
                    packet.getIntegers().write(1, progress);
                } else {
                    packet.getBytes().write(0, (byte) progress);
                }
            } else {
                packet.getIntegers().write(0, entityId);
                packet.getIntegers().write(1, x);
                packet.getIntegers().write(2, y);
                packet.getIntegers().write(3, z);
                if (packet.getBytes().size() > 0) {
                    packet.getBytes().write(0, (byte) progress);
                } else if (intCount >= 5) {
                    packet.getIntegers().write(4, progress);
                }
            }
            for (Player viewer : viewers.values()) {
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[BlockBreakAnimation] 发送数据包失败: " + e.getMessage());
            e.printStackTrace();
        }
    }
    /** 刷新进行中的破坏动画 */
    private void refreshActiveBlockBreaks() {
        for (int[] data : activeBlockBreaks.values()) {
            sendBlockBreakPacket(data[0], data[2], data[3], data[4], data[1]);
        }
    }
    /** 应用物品掉落事件 */
    private void applyItemDrop(GameEvent event) {
        if (replayWorld == null) return;
        org.bukkit.Location loc = new org.bukkit.Location(replayWorld, event.getX(), event.getY(), event.getZ());
        org.bukkit.inventory.ItemStack itemStack = new org.bukkit.inventory.ItemStack(
                event.getItemId(),
                event.getItemAmount(),
                (short) event.getItemData()
        );
        org.bukkit.entity.Item item = replayWorld.dropItem(loc, itemStack);
        if (item != null) {
            org.bukkit.util.Vector velocity = new org.bukkit.util.Vector(
                    event.getVelocityX(),
                    event.getVelocityY(),
                    event.getVelocityZ()
            );
            item.setVelocity(velocity);
            replayEntities.put(item.getUniqueId(), item);
        }
    }
    /** 应用物品拾取事件 */
    private void applyItemPickup(GameEvent event) {
        if (replayWorld == null) return;
        org.bukkit.Location loc = new org.bukkit.Location(replayWorld, event.getX(), event.getY(), event.getZ());
        for (org.bukkit.entity.Entity entity : replayWorld.getNearbyEntities(loc, 1.0, 1.0, 1.0)) {
            if (entity instanceof org.bukkit.entity.Item) {
                org.bukkit.entity.Item item = (org.bukkit.entity.Item) entity;
                org.bukkit.inventory.ItemStack itemStack = item.getItemStack();
                if (itemStack.getTypeId() == event.getItemId() && 
                    itemStack.getAmount() == event.getItemAmount()) {
                    item.remove();
                    replayEntities.remove(item.getUniqueId());
                    break;
                }
            }
        }
    }
    /** 回退方块放置事件 */
    private void reverseBlockPlace(GameEvent event) {
        if (replayWorld == null) return;
        int oldBlockId = event.getOldBlockId();
        int oldBlockMetadata = event.getOldBlockMetadata();
        if (oldBlockId == event.getBlockId() && oldBlockMetadata == event.getBlockMetadata()) {
            oldBlockId = 0;
            oldBlockMetadata = 0;
        }
        org.bukkit.block.Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        block.setTypeIdAndData(oldBlockId, (byte) oldBlockMetadata, false);
        if (!viewers.isEmpty()) {
            org.bukkit.Location loc = new org.bukkit.Location(replayWorld, event.getBlockX(), event.getBlockY(), event.getBlockZ());
            org.bukkit.Material mat = org.bukkit.Material.getMaterial(oldBlockId);
            for (Player viewer : viewers.values()) {
                viewer.sendBlockChange(loc, mat != null ? mat : org.bukkit.Material.STONE, (byte) oldBlockMetadata);
            }
        }
    }
    /** 应用箱子开关事件 */
    private void applyChestAction(GameEvent event) {
        if (replayWorld == null || viewers.isEmpty()) return;
        org.bukkit.Location loc = new org.bukkit.Location(replayWorld, event.getBlockX(), event.getBlockY(), event.getBlockZ());
        boolean open = event.getBlockMetadata() == 1;
        int blockId = event.getBlockId() > 0 ? event.getBlockId() : 54;
        plugin.getLogger().fine("[ChestAction] 箱子" + (open ? "打开" : "关闭") + " at (" + event.getBlockX() + "," + event.getBlockY() + "," + event.getBlockZ() + ") blockId=" + blockId);
        sendChestAnimationPacket(loc, blockId, open);
        if (blockId == 54 || blockId == 146) {
            int[][] neighbors = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] offset : neighbors) {
                int nx = event.getBlockX() + offset[0];
                int nz = event.getBlockZ() + offset[1];
                org.bukkit.block.Block neighborBlock = replayWorld.getBlockAt(nx, event.getBlockY(), nz);
                if (neighborBlock != null && neighborBlock.getTypeId() == blockId) {
                    sendChestAnimationPacket(neighborBlock.getLocation(), blockId, open);
                }
            }
        }
        String soundName = open
                ? (VersionUtil.is1_8() ? "random.chestopen" : "block.chest.open")
                : (VersionUtil.is1_8() ? "random.chestclosed" : "block.chest.close");
        for (Player viewer : viewers.values()) {
            viewer.playSound(loc, soundName, 0.6F, 1.0F);
        }
    }
    /** 发送箱子开关动画包 */
    private void sendChestAnimationPacket(org.bukkit.Location loc, int blockId, boolean open) {
        try {
            Object packet = NMSUtil.createPacketPlayOutBlockAction(
                    loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), blockId, 1, open ? 1 : 0);
            if (packet != null) {
                for (Player viewer : viewers.values()) {
                    NMSUtil.sendPacket(viewer, packet);
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[ChestAction] 发送箱子开关动画数据包失败: " + e.getMessage());
            e.printStackTrace();
        }
    }
    /** 应用物品消耗事件 */
    private void applyItemConsume(GameEvent event) {
        if (replayWorld == null || viewers.isEmpty()) return;
        org.bukkit.Location loc = new org.bukkit.Location(replayWorld, event.getX(), event.getY(), event.getZ());
        boolean drink = event.getItemId() == 373 || event.getItemId() == 335; 
        org.bukkit.Sound sound = null;
        org.bukkit.Sound burpSound = null;
        if (drink) {
            try {
                sound = org.bukkit.Sound.valueOf("ENTITY_GENERIC_DRINK");
            } catch (Throwable e) {
                try {
                    sound = org.bukkit.Sound.valueOf("DRINK");
                } catch (Throwable ignored) {}
            }
        } else {
            try {
                sound = org.bukkit.Sound.valueOf("ENTITY_GENERIC_EAT");
            } catch (Throwable e) {
                try {
                    sound = org.bukkit.Sound.valueOf("EAT");
                } catch (Throwable ignored) {}
            }
            try {
                burpSound = org.bukkit.Sound.valueOf("ENTITY_PLAYER_BURP");
            } catch (Throwable e) {
                try {
                    burpSound = org.bukkit.Sound.valueOf("BURP");
                } catch (Throwable ignored) {}
            }
        }
        for (Player viewer : viewers.values()) {
            if (sound != null) {
                viewer.playSound(loc, sound, 1.0F, 1.0F);
            } else {
                viewer.playSound(loc, drink ? (VersionUtil.is1_8() ? "random.drink" : "entity.generic.drink")
                        : (VersionUtil.is1_8() ? "random.eat" : "entity.generic.eat"), 1.0F, 1.0F);
            }
            if (burpSound != null) {
                viewer.playSound(loc, burpSound, 1.0F, 1.0F);
            }
        }
        if (!drink && event.getItemId() > 0) {
            int itemId = event.getItemId();
            int itemData = event.getItemData();
            if (VersionUtil.is1_8()) {
                Object packet = NMSUtil.createPacketPlayOutWorldParticles(
                        "ITEM_CRACK",
                        (float) loc.getX(), (float) (loc.getY() + 1.5), (float) loc.getZ(),
                        0.25f, 0.25f, 0.25f,
                        0.1f, 16, true,
                        new int[]{itemId, itemData});
                if (packet != null) {
                    for (Player viewer : viewers.values()) {
                        if (particlesDisabledViewers.contains(viewer.getUniqueId())) continue;
                        NMSUtil.sendPacket(viewer, packet);
                    }
                }
            } else {
                org.bukkit.Material mat = org.bukkit.Material.getMaterial(itemId);
                if (mat != null) {
                    org.bukkit.inventory.ItemStack itemStack = new org.bukkit.inventory.ItemStack(mat, 1, (short) itemData);
                    for (Player viewer : viewers.values()) {
                        if (particlesDisabledViewers.contains(viewer.getUniqueId())) continue;
                        try {
                            viewer.spawnParticle(org.bukkit.Particle.ITEM_CRACK,
                                    loc.getX(), loc.getY() + 1.5, loc.getZ(),
                                    16, 0.25, 0.25, 0.25, 0.1, itemStack);
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }
        if (npcManager != null && event.getPlayerId() != null) {
            npcManager.playAnimation(event.getPlayerId());
        }
    }
    /** 应用方块状态变化 */
    private void applyBlockStateChange(GameEvent event) {
        if (replayWorld == null) return;
        org.bukkit.block.Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        block.setTypeIdAndData(event.getBlockId(), (byte) event.getBlockMetadata(), false);
        sendBlockStateToViewers(event.getBlockX(), event.getBlockY(), event.getBlockZ(), event.getBlockId(), event.getBlockMetadata());
    }
    /** 回退方块状态变化 */
    private void reverseBlockStateChange(GameEvent event) {
        if (replayWorld == null) return;
        org.bukkit.block.Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        block.setTypeIdAndData(event.getOldBlockId(), (byte) event.getOldBlockMetadata(), false);
        sendBlockStateToViewers(event.getBlockX(), event.getBlockY(), event.getBlockZ(), event.getOldBlockId(), event.getOldBlockMetadata());
    }
    /** 发送方块状态给观看者 */
    private void sendBlockStateToViewers(int x, int y, int z, int blockId, int metadata) {
        if (replayWorld == null || viewers.isEmpty()) return;
        org.bukkit.Location loc = new org.bukkit.Location(replayWorld, x, y, z);
        org.bukkit.Material mat = org.bukkit.Material.getMaterial(blockId);
        for (Player viewer : viewers.values()) {
            viewer.sendBlockChange(loc, mat != null ? mat : org.bukkit.Material.STONE, (byte) metadata);
        }
    }
    /** 回退箱子开关事件 */
    private void reverseChestAction(GameEvent event) {
        if (replayWorld == null || viewers.isEmpty()) return;
        org.bukkit.Location loc = new org.bukkit.Location(replayWorld, event.getBlockX(), event.getBlockY(), event.getBlockZ());
        boolean wasOpen = event.getBlockMetadata() == 1;
        int blockId = event.getBlockId() > 0 ? event.getBlockId() : 54;
        sendChestAnimationPacket(loc, blockId, !wasOpen);
        if (blockId == 54 || blockId == 146) {
            int[][] neighbors = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] offset : neighbors) {
                int nx = event.getBlockX() + offset[0];
                int nz = event.getBlockZ() + offset[1];
                org.bukkit.block.Block neighborBlock = replayWorld.getBlockAt(nx, event.getBlockY(), nz);
                if (neighborBlock != null && neighborBlock.getTypeId() == blockId) {
                    sendChestAnimationPacket(neighborBlock.getLocation(), blockId, !wasOpen);
                }
            }
        }
    }
    /** 回退方块破坏事件 */
    private void reverseBlockBreak(GameEvent event) {
        if (replayWorld == null) return;
        org.bukkit.block.Block block = replayWorld.getBlockAt(event.getBlockX(), event.getBlockY(), event.getBlockZ());
        block.setTypeIdAndData(event.getBlockId(), (byte) event.getBlockMetadata(), false);
        if (!viewers.isEmpty()) {
            org.bukkit.Location loc = new org.bukkit.Location(replayWorld, event.getBlockX(), event.getBlockY(), event.getBlockZ());
            org.bukkit.Material mat = org.bukkit.Material.getMaterial(event.getBlockId());
            for (Player viewer : viewers.values()) {
                viewer.sendBlockChange(loc, mat != null ? mat : org.bukkit.Material.STONE, (byte) event.getBlockMetadata());
            }
        }
    }
    /** 回退床破坏事件 */
    private void reverseBedDestroy(GameEvent event) {
        if (replayWorld == null) return;
        int dir = event.getBlockMetadata() & 3;
        int[][] dirOffsets = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};
        int otherX = event.getBlockX() + dirOffsets[dir][0];
        int otherZ = event.getBlockZ() + dirOffsets[dir][1];
        int otherMeta = ((dir + 2) & 3) | (event.getBlockMetadata() & 4);
        restoreBedHalf(event.getBlockX(), event.getBlockY(), event.getBlockZ(), event.getBlockId(), event.getBlockMetadata());
        restoreBedHalf(otherX, event.getBlockY(), otherZ, event.getBlockId(), otherMeta);
    }
    /** 恢复半张床方块 */
    private void restoreBedHalf(int x, int y, int z, int blockId, int metadata) {
        org.bukkit.block.Block block = replayWorld.getBlockAt(x, y, z);
        block.setTypeIdAndData(blockId, (byte) metadata, false);
        if (!viewers.isEmpty()) {
            org.bukkit.Location loc = new org.bukkit.Location(replayWorld, x, y, z);
            org.bukkit.Material mat = org.bukkit.Material.getMaterial(blockId);
            for (Player viewer : viewers.values()) {
                viewer.sendBlockChange(loc, mat != null ? mat : org.bukkit.Material.BED_BLOCK, (byte) metadata);
            }
        }
    }
    private static final Map<String, String> PARTICLE_NAME_MAPPING = new HashMap<String, String>() {{
        put("EXPLOSION_NORMAL", "explode");
        put("EXPLOSION_LARGE", "largeexplode");
        put("EXPLOSION_HUGE", "hugeexplosion");
        put("FIREWORKS_SPARK", "fireworksSpark");
        put("WATER_BUBBLE", "bubble");
        put("WATER_SPLASH", "splash");
        put("WATER_WAKE", "wake");
        put("SUSPENDED", "suspended");
        put("SUSPENDED_DEPTH", "depthsuspend");
        put("CRIT", "crit");
        put("CRIT_MAGIC", "magicCrit");
        put("SMOKE_NORMAL", "smoke");
        put("SMOKE_LARGE", "largesmoke");
        put("SPELL", "spell");
        put("SPELL_INSTANT", "instantSpell");
        put("SPELL_MOB", "mobSpell");
        put("SPELL_MOB_AMBIENT", "mobSpellAmbient");
        put("SPELL_WITCH", "witchMagic");
        put("DRAGON_BREATH", "dragonbreath");
        put("END_ROD", "endRod");
        put("DAMAGE_INDICATOR", "iconcrack_1_0");
        put("SWEEP_ATTACK", "sweepAttack");
        put("FALLING_DUST", "fallingdust");
        put("TOTEM", "totem");
        put("SPIT", "spit");
        put("SNOWBALL", "snowballpoof");
        put("SNOW_SHOVEL", "snowshovel");
        put("SLIME", "slime");
        put("HEART", "heart");
        put("VILLAGER_ANGRY", "angryVillager");
        put("VILLAGER_HAPPY", "happyVillager");
        put("ENCHANTMENT_TABLE", "enchantmenttable");
        put("NOTE", "note");
        put("PORTAL", "portal");
        put("ENDRMAN", "enderman");
        put("CLOUD", "cloud");
        put("BLOCK_CRACK", "blockcrack");
        put("BLOCK_DUST", "blockdust");
        put("WATER_DROP", "droplet");
        put("ITEM_TAKE", "take");
        put("MOB_APPEARANCE", "mobappearance");
        put("DRIP_WATER", "dripWater");
        put("DRIP_LAVA", "dripLava");
        put("VILLAGER_THUNDERCLOUD", "thrownEgg");
        put("FIRE", "fire");
        put("LAVA", "lava");
        put("FOOTSTEP", "footstep");
        put("MOBSPAWNER_FLAMES", "mobSpawner");
        put("REDSTONE", "reddust");
        put("RISING_RED_DUST", "risingRedDust");
        put("ITEM_CRACK", "itemcrack");
        put("POP", "pop");
        put("ENTITY_POOF", "poof");
        put("ENTITY_SPLASH", "splashed");
        put("ENTITY_HURT", "hurt");
        put("ENTITY_DEATH", "death");
        put("COW_MOOSHROOM", "angryMob");
        put("EVOKER_FANGS", "evokerFangs");
        put("EVOKER_SPELL", "evokerSpell");
        put("EVOKER_SUMMON", "evokerSummon");
        put("ILLUSIONER_MIRROR", "illusionerMirror");
        put("ILLUSIONER_SPELL", "illusionerSpell");
        put("WITCH_SPELL", "witchSpell");
        put("BLUE_SPARKLE", "blueSparkle");
        put("INSTANT_SPELL", "instantSpell");
        put("SPELL_WEAK", "weakMagic");
        put("BONE_MEAL", "boneMeal");
        put("BARRIER", "barrier");
        put("LEASH_HITCH", "leashhitch");
        put("MYCELIUM", "townaura");
        put("END_CRYSTAL", "endercrystal");
        put("ARROW", "arrow");
        put("TRIDENT", "trident");
        put("SPECTRAL_ARROW", "spectralArrow");
        put("DRAGON_DEATH", "dragonDeath");
        put("PILLAGER_CAPTAIN", "pillagerCaptain");
        put("RAID_OMEN", "raidOmen");
        put("RAID_HERO", "raidHero");
        put("RESPAWN_ANCHOR", "respawnAnchor");
        put("BLUE_ICE", "blueIce");
        put("SOUL_FIRE_FLAME", "soulFireFlame");
        put("SOUL", "soul");
        put("ASH", "ash");
        put("CRIMSON_SPORE", "crimsonSpore");
        put("WARPED_SPORE", "warpedSpore");
        put("NETHER_SPORE", "netherSpore");
        put("COMPOSTER", "composter");
        put("FLINT_AND_STEEL", "flintAndSteel");
        put("BEE", "bee");
        put("BEE_STING", "beeSting");
        put("DRIPPING_HONEY", "drippingHoney");
        put("FALLING_HONEY", "fallingHoney");
        put("LANDING_HONEY", "landingHoney");
        put("HONEYCOMB", "honeycomb");
        put("GLOW_SQUID_INK", "glowSquidInk");
        put("GLOW", "glow");
        put("WAX_ON", "waxOn");
        put("WAX_OFF", "waxOff");
        put("ELECTRIC_SPARK", "electricSpark");
        put("SCULK_SOUL", "sculkSoul");
        put("SCULK_CHARGE", "sculkCharge");
        put("SCULK_CHARGE_POP", "sculkChargePop");
        put("SONIC_BOOM", "sonicBoom");
        put("GUST", "gust");
        put("WIND_CHARGE", "windCharge");
        put("FROST", "frost");
        put("DUST_PLUME", "dustPlume");
        put("OBSIDIAN_TEAR", "obsidianTear");
        put("PORTAL_TRAVEL", "portalTravel");
        put("CHERRY_LEAVES", "cherryLeaves");
        put("VOID_FOG", "voidFog");
    }};
    /** 应用粒子特效 */
    private void applyParticleEffect(ParticleData particle) {
        if (replayWorld == null) {
            plugin.getLogger().fine("[ParticleEffect] 跳过 - replayWorld为空");
            return;
        }
        if (viewers.isEmpty()) {
            plugin.getLogger().fine("[ParticleEffect] 跳过 - 没有观看者");
            return;
        }
        if (VersionUtil.is1_8()) {
            try {
                String particleType = particle.getParticleType();
                String particleName;
                boolean isItemCrack = "ITEM_CRACK".equals(particleType);
                boolean isSpellMob = "SPELL_MOB".equals(particleType) || "SPELL_MOB_AMBIENT".equals(particleType);
                if (isItemCrack && particle.getDataString() != null) {
                    String[] parts = particle.getDataString().split("_");
                    if (parts.length >= 2) {
                        particleName = "iconcrack_" + parts[0] + "_" + parts[1];
                    } else {
                        particleName = "iconcrack_" + particle.getDataString() + "_0";
                    }
                } else {
                    particleName = PARTICLE_NAME_MAPPING.getOrDefault(particleType, particleType);
                }
                float offsetX = particle.getOffsetX();
                float offsetY = particle.getOffsetY();
                float offsetZ = particle.getOffsetZ();
                float speed = particle.getSpeed();
                int count = particle.getCount();
                int[] particleData = null;
                if (isItemCrack && particle.getDataString() != null) {
                    String[] parts = particle.getDataString().split("_");
                    if (parts.length >= 2) {
                        try {
                            particleData = new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
                        } catch (NumberFormatException ignored) {}
                    }
                } else if (isSpellMob && particle.getDataString() != null) {
                    try {
                        int rgb = Integer.parseInt(particle.getDataString());
                        particleData = new int[]{rgb};
                    } catch (NumberFormatException ignored) {}
                }
                plugin.getLogger().info("[ParticleEffect] 1.8 发送粒子: " + particleType + " -> " + particleName
                        + " at (" + particle.getX() + "," + particle.getY() + "," + particle.getZ()
                        + "), count=" + count + ", speed=" + speed);
                Object packet = NMSUtil.createPacketPlayOutWorldParticles(
                        particleName,
                        (float) particle.getX(), (float) particle.getY(), (float) particle.getZ(),
                        offsetX, offsetY, offsetZ,
                        speed, count, true,
                        particleData != null ? particleData : new int[0]);
                if (packet != null) {
                    for (Player viewer : viewers.values()) {
                        if (particlesDisabledViewers.contains(viewer.getUniqueId())) continue;
                        if (!viewerInTickWorld(viewer)) continue;
                        NMSUtil.sendPacket(viewer, packet);
                    }
                } else {
                    plugin.getLogger().warning("[ParticleEffect] 1.8 packet 构造失败: " + particleType);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("[ParticleEffect] 1.8.9 发送粒子失败: " + e.getMessage());
                e.printStackTrace();
            }
        } else {
            try {
                org.bukkit.Particle particleType = org.bukkit.Particle.valueOf(particle.getParticleType());
                plugin.getLogger().fine("[ParticleEffect] 1.9+ 发送粒子: " + particle.getParticleType() + 
                        " at (" + particle.getX() + "," + particle.getY() + "," + particle.getZ() + 
                        "), count: " + particle.getCount() + ", speed: " + particle.getSpeed());
                for (Player viewer : viewers.values()) {
                    if (particlesDisabledViewers.contains(viewer.getUniqueId())) {
                        continue;
                    }
                    if (!viewerInTickWorld(viewer)) {
                        continue;
                    }
                    if ((particleType == org.bukkit.Particle.SPELL_MOB || particleType == org.bukkit.Particle.SPELL_MOB_AMBIENT)
                            && particle.getDataString() != null) {
                        try {
                            // 1.9+ 的 MOB_SPELL 颜色用 offsetX/Y/Z 携带 R/G/B(0-255)，count 控制粒子数，
                            // 不能用打包成单个 int 的 rgb 作为 data(会得到错乱的色彩/扩散)。
                            int rgb = Integer.parseInt(particle.getDataString());
                            int r = (rgb >> 16) & 0xFF;
                            int g = (rgb >> 8) & 0xFF;
                            int b = rgb & 0xFF;
                            viewer.spawnParticle(particleType,
                                    particle.getX(), particle.getY(), particle.getZ(),
                                    particle.getCount(),
                                    (double) r, (double) g, (double) b,
                                    particle.getSpeed());
                            continue;
                        } catch (Exception ignored) {
                        }
                    }
                    if (particleType == org.bukkit.Particle.ITEM_CRACK && particle.getDataString() != null) {
                        try {
                            String[] parts = particle.getDataString().split("_");
                            if (parts.length >= 2) {
                                int itemId = Integer.parseInt(parts[0]);
                                int itemData = Integer.parseInt(parts[1]);
                                org.bukkit.Material mat = org.bukkit.Material.getMaterial(itemId);
                                if (mat != null) {
                                    org.bukkit.inventory.ItemStack itemStack = new org.bukkit.inventory.ItemStack(mat, 1, (short) itemData);
                                    viewer.spawnParticle(particleType,
                                            particle.getX(), particle.getY(), particle.getZ(),
                                            particle.getCount(),
                                            particle.getOffsetX(), particle.getOffsetY(), particle.getOffsetZ(),
                                            particle.getSpeed(), itemStack);
                                    continue;
                                }
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    if ((particleType == org.bukkit.Particle.BLOCK_CRACK || particleType == org.bukkit.Particle.BLOCK_DUST)
                            && particle.getDataString() != null) {
                        try {
                            // 1.8录制端把方块状态存成合成ID(id<<4|data)或"id_data"，需换算成回放端材质，
                            // 否则1.9+不带材质数据发BLOCK_CRACK会得到紫黑缺失纹理粒子
                            String raw = particle.getDataString();
                            int particleBlockId;
                            int particleBlockData;
                            if (raw.contains("_")) {
                                String[] parts = raw.split("_");
                                particleBlockId = Integer.parseInt(parts[0]);
                                particleBlockData = parts.length >= 2 ? (Integer.parseInt(parts[1]) & 0xF) : 0;
                            } else {
                                int combined = Integer.parseInt(raw);
                                particleBlockId = combined >> 4;
                                particleBlockData = combined & 0xF;
                            }
                            org.bukkit.Material mat = org.bukkit.Material.getMaterial(particleBlockId);
                            if (mat != null && mat.isBlock()) {
                                viewer.spawnParticle(particleType,
                                        particle.getX(), particle.getY(), particle.getZ(),
                                        particle.getCount(),
                                        particle.getOffsetX(), particle.getOffsetY(), particle.getOffsetZ(),
                                        particle.getSpeed(),
                                        new org.bukkit.material.MaterialData(mat, (byte) particleBlockData));
                                continue;
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    viewer.spawnParticle(particleType,
                            particle.getX(), particle.getY(), particle.getZ(),
                            particle.getCount(),
                            particle.getOffsetX(), particle.getOffsetY(), particle.getOffsetZ(),
                            particle.getSpeed());
                }
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("[ParticleEffect] 1.9+ 粒子类型未找到: " + particle.getParticleType());
            } catch (Exception e) {
                plugin.getLogger().warning("[ParticleEffect] 1.9+ 发送粒子失败: " + e.getMessage());
                e.printStackTrace();
            }
        }
    }
    /** 应用抛射物数据 */
    private void applyProjectileEffect(ProjectileData projectile) {
        if (replayWorld == null) return;
        Location loc = new Location(replayWorld,
                projectile.getX(), projectile.getY(), projectile.getZ(),
                projectile.getYaw(), projectile.getPitch());

        org.bukkit.entity.EntityType entityType;
        try {
            String typeStr = projectile.getEntityType();
            if (typeStr == null || typeStr.isEmpty()) {
                return;
            }
            entityType = org.bukkit.entity.EntityType.valueOf(typeStr);
        } catch (Exception e) {
            return;
        }

        // 鱼钩浮标：以数据包生成并附带钓线(指向投掷者NPC)，使抛/收可见。1.8 回放端沿用真实实体路径。
        if (entityType == org.bukkit.entity.EntityType.FISHING_HOOK && !VersionUtil.is1_8()) {
            applyFishingHookEffect(projectile);
            return;
        }

        org.bukkit.entity.Entity existing = replayEntities.get(projectile.getEntityId());
        if (existing != null && existing.isValid()) {
            existing.setVelocity(new org.bukkit.util.Vector(
                    projectile.getVelocityX(),
                    projectile.getVelocityY(),
                    projectile.getVelocityZ()));
            if (++projectileTeleportCounter % 20 == 0) {
                existing.teleport(loc);
            }
            return;
        }
        if (existing != null) {
            replayEntities.remove(projectile.getEntityId());
        }
        try {
            org.bukkit.entity.Entity arrow = replayWorld.spawnEntity(loc, entityType);
            if (arrow instanceof org.bukkit.entity.Projectile) {
                ((org.bukkit.entity.Projectile) arrow).setShooter(null);
            }
            if (arrow instanceof org.bukkit.entity.Explosive) {
                ((org.bukkit.entity.Explosive) arrow).setYield(0f);
            }
            if (arrow instanceof org.bukkit.entity.ThrownPotion) {
                applyPotionItem((org.bukkit.entity.ThrownPotion) arrow, projectile);
            }
            try {
                arrow.setGravity(false);
            } catch (Throwable ignored) {
            }
            try {
                java.lang.reflect.Method inv = org.bukkit.entity.Entity.class.getMethod("setInvulnerable", boolean.class);
                inv.invoke(arrow, true);
            } catch (Throwable ignored) {
            }
            arrow.setVelocity(new org.bukkit.util.Vector(
                    projectile.getVelocityX(),
                    projectile.getVelocityY(),
                    projectile.getVelocityZ()));
            replayEntities.put(projectile.getEntityId(), arrow);
        } catch (Exception e) {
            plugin.getLogger().fine("[ProjectileSpawn] 生成抛射物失败: " + entityType);
        }
    }
    /** 应用鱼钩浮标：以数据包生成浮标并附带钓线指向投掷者NPC，从而在1.9+回放端体现抛/收 */
    private void applyFishingHookEffect(ProjectileData projectile) {
        if (replayWorld == null || viewers.isEmpty()) return;
        Integer hookId = fishingHookPacketIds.get(projectile.getEntityId());
        if (hookId != null) {
            // 浮标已生成：仅发送传送包移动到录音位置
            sendFishingHookTeleport(hookId, projectile.getX(), projectile.getY(), projectile.getZ());
            return;
        }
        int packetId = nextFishingHookEntityId++;
        fishingHookPacketIds.put(projectile.getEntityId(), packetId);
        int ownerId = ownerEntityIdFor(projectile.getShooterId());
        for (Player viewer : viewers.values()) {
            sendFishingHookSpawn(viewer, packetId, ownerId,
                    projectile.getX(), projectile.getY(), projectile.getZ(),
                    projectile.getVelocityX(), projectile.getVelocityY(), projectile.getVelocityZ());
        }
    }
    /** 根据投掷者UUID获取回放中对应NPC的实体id，用于客户端绘制钓线 */
    private int ownerEntityIdFor(UUID shooterId) {
        if (shooterId == null || npcManager == null) return 0;
        NPCManager.NPC npc = npcManager.getNPC(shooterId);
        return npc != null ? npc.getEntityId() : 0;
    }
    /** 1.9-1.13 沿用的钓鱼浮标 legacy 对象类型id，客户端据 data(投掷者实体id) 画出钓线 */
    private static final int FISHING_HOOK_TYPE_ID = 90;
    /** 向单个观看者发送鱼钩浮标生成包(钓鱼浮标；objectData 指向投掷者NPC以绘制钓线) */
    private void sendFishingHookSpawn(Player viewer, int entityId, int ownerId,
                                      double x, double y, double z, double vx, double vy, double vz) {
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.SPAWN_ENTITY);
            packet.getModifier().writeDefaults();
            int integerCount = packet.getIntegers().size();
            int typeModifierSize = packet.getEntityTypeModifier().size();
            // 客户端 handleSpawnObject 用 data 槽的原始值查投掷者并要求 instanceof EntityPlayer，
            // 查不到则整个浮标包被静默丢弃(无浮标也无钓线)，因此 data 必须发 NPC 原始实体ID。
            int objectData = ownerId > 0 ? ownerId : 0;
            if (integerCount > 0) {
                packet.getIntegers().write(0, entityId);
            }
            if (packet.getUUIDs().size() > 0) {
                packet.getUUIDs().write(0, UUID.randomUUID());
            }
            if (typeModifierSize > 0) {
                // 1.14+：类型走专用 modifier，整数布局=[实体id, velX, velY, velZ, data]
                packet.getEntityTypeModifier().write(0, org.bukkit.entity.EntityType.FISHING_HOOK);
                if (integerCount >= 5) {
                    packet.getIntegers().write(4, objectData);
                } else if (integerCount >= 2) {
                    packet.getIntegers().write(1, objectData);
                }
            } else if (integerCount >= 8) {
                // 1.9-1.13(1.12.2 实测 ints=8)：[实体id, pitch, yaw, 类型, data, velX, velY, velZ]
                packet.getIntegers().write(3, FISHING_HOOK_TYPE_ID);
                packet.getIntegers().write(4, objectData);
            } else if (integerCount >= 3) {
                // 1.8 归一化布局：[实体id, 类型, data]
                packet.getIntegers().write(1, FISHING_HOOK_TYPE_ID);
                packet.getIntegers().write(2, objectData);
            }
            if (packet.getDoubles().size() >= 3) {
                packet.getDoubles().write(0, x);
                packet.getDoubles().write(1, y);
                packet.getDoubles().write(2, z);
            }
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
        } catch (Exception e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING,
                    "[FishingHook] 发送浮标生成包失败: " + e, e);
        }
    }
    /** 向全部观看者发送浮标传送包(1.9+为double坐标) */
    private void sendFishingHookTeleport(int entityId, double x, double y, double z) {
        for (Player viewer : viewers.values()) {
            try {
                PacketContainer packet = new PacketContainer(PacketType.Play.Server.ENTITY_TELEPORT);
                packet.getIntegers().write(0, entityId);
                if (VersionUtil.is1_8()) {
                    packet.getIntegers().write(1, (int) Math.floor(x * 32.0D));
                    packet.getIntegers().write(2, (int) Math.floor(y * 32.0D));
                    packet.getIntegers().write(3, (int) Math.floor(z * 32.0D));
                    packet.getBytes().write(0, (byte) 0);
                    packet.getBytes().write(1, (byte) 0);
                } else {
                    packet.getDoubles().write(0, x);
                    packet.getDoubles().write(1, y);
                    packet.getDoubles().write(2, z);
                    packet.getBytes().write(0, (byte) 0);
                    packet.getBytes().write(1, (byte) 0);
                }
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
            } catch (Exception ignored) {
            }
        }
    }
    /** 向全部观看者发送浮标销毁包 */
    private void destroyFishingHook(int entityId) {
        for (Player viewer : viewers.values()) {
            try {
                PacketContainer packet = new PacketContainer(PacketType.Play.Server.ENTITY_DESTROY);
                packet.getIntegerArrays().write(0, new int[]{entityId});
                ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
            } catch (Exception ignored) {
            }
        }
    }
    /** 销毁全部虚拟鱼钩浮标并清空记录(seek与停止回放时调用) */
    private void destroyAllFishingHooks() {
        for (Integer entityId : fishingHookPacketIds.values()) {
            destroyFishingHook(entityId);
        }
        fishingHookPacketIds.clear();
    }
    /** 为回放中的喷溅药水实体设置记录时的药水item，确保显示颜色正确 */
    private void applyPotionItem(org.bukkit.entity.ThrownPotion potion, ProjectileData projectile) {
        int rgb = projectile.getPotionColor();
        int damage = projectile.getPotionItemDamage();
        if (rgb < 0 && damage < 0) {
            return;
        }
        try {
            // 2. 构造颜色正确的喷溅药水 item
            org.bukkit.inventory.ItemStack item;
            if (rgb >= 0) {
                org.bukkit.Material mat = org.bukkit.Material.getMaterial("SPLASH_POTION");
                item = new org.bukkit.inventory.ItemStack(mat != null ? mat : org.bukkit.Material.POTION, 1);
                try {
                    org.bukkit.inventory.meta.PotionMeta meta = (org.bukkit.inventory.meta.PotionMeta) item.getItemMeta();
                    if (meta != null) {
                        meta.setColor(org.bukkit.Color.fromRGB(rgb));
                        item.setItemMeta(meta);
                    }
                } catch (Throwable ignored) {
                }
            } else {
                item = new org.bukkit.inventory.ItemStack(org.bukkit.Material.POTION, 1, (short) damage);
            }
            // 1. 优先用 Bukkit setItem（若该版本提供）
            try {
                java.lang.reflect.Method setItem = potion.getClass().getMethod("setItem", org.bukkit.inventory.ItemStack.class);
                setItem.invoke(potion, item);
                return;
            } catch (Throwable ignored) {
            }
            // 2. NMS 兜底：用 asNMSCopy 带上 NBT(药水颜色)。1.9+ 类型/颜色在 NBT 而非 damage，
            //    不能像老代码那样按 damage 造水瓶(1.12 上会渲染成无色普通水瓶)。
            try {
                java.lang.reflect.Method getHandle = potion.getClass().getMethod("getHandle");
                Object handle = getHandle.invoke(potion);
                Object nmsItem = NMSUtil.toNmsItemStack(item);
                if (nmsItem != null) {
                    java.lang.reflect.Method setNmsItem = handle.getClass().getMethod("setItem", nmsItem.getClass());
                    setNmsItem.invoke(handle, nmsItem);
                }
            } catch (Throwable ignored) {
            }
        } catch (Exception e) {
            plugin.getLogger().fine("[PotionItem] 设置药水item失败");
        }
    }
    /** 生成回放实体 */
    private void applyEntityEffect(EntityData entity) {
        if (replayWorld == null) return;
        org.bukkit.entity.EntityType entityType;
        try {
            entityType = org.bukkit.entity.EntityType.valueOf(entity.getEntityType());
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("[EntitySpawn] 未知实体类型: " + entity.getEntityType());
            return;
        }
        if (plugin.isVersion1_8() && entityType == org.bukkit.entity.EntityType.DROPPED_ITEM) {
            return;
        }
        // 过滤末影龙和凋零骷髅
        String typeName = entityType.name();
        if (entityType == org.bukkit.entity.EntityType.ENDER_DRAGON 
            || typeName.equals("WITHER_SKELETON")
            || typeName.contains("DRAGON") || typeName.contains("WITHER")) {
            return;
        }
        if (entityType == org.bukkit.entity.EntityType.BOAT ||
            entityType == org.bukkit.entity.EntityType.MINECART) {
            int entIntId = entity.getEntityIntId();
            UUID entUuid = entity.getEntityId();
            for (PlayerSnapshot snapshot : playerSnapshots.values()) {
                if (!snapshot.isInVehicle()) {
                    continue;
                }
                boolean intMatch = snapshot.getVehicleEntityId() > 0
                        && entIntId > 0
                        && snapshot.getVehicleEntityId() == entIntId;
                boolean uuidMatch = snapshot.getVehicleId() != null
                        && entUuid != null
                        && snapshot.getVehicleId().equals(entUuid);
                if (intMatch || uuidMatch) {
                    return; 
                }
            }
        }
        Location loc = new Location(replayWorld,
                entity.getX(), entity.getY(), entity.getZ(),
                entity.getYaw(), entity.getPitch());
        org.bukkit.entity.Entity ent = null;
        try {
            ent = replayWorld.spawnEntity(loc, entityType);
        } catch (Exception e) {
            plugin.getLogger().warning("[EntitySpawn] 生成实体 " + entityType + " 于 " + loc + " 失败: " + e.getMessage());
            return;
        }
        if (ent instanceof org.bukkit.entity.LivingEntity) {
            ((org.bukkit.entity.LivingEntity) ent).setAI(false);
        }
        if (ent instanceof org.bukkit.entity.Vehicle) {
            try {
                ent.setGravity(false);
            } catch (Throwable ignored) {
            }
            try {
                java.lang.reflect.Method inv = org.bukkit.entity.Entity.class.getMethod("setInvulnerable", boolean.class);
                inv.invoke(ent, true);
            } catch (Throwable ignored) {
            }
            ent.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
        }
        if (ent instanceof org.bukkit.entity.TNTPrimed) {
            org.bukkit.entity.TNTPrimed tnt = (org.bukkit.entity.TNTPrimed) ent;
            tnt.setFuseTicks(99999);
            tnt.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
        } else if (ent instanceof org.bukkit.entity.Explosive) {
            ((org.bukkit.entity.Explosive) ent).setYield(0f);
            ent.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
        } else if (!(ent instanceof org.bukkit.entity.Hanging)) {
            ent.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
        }
        if (entity.getCustomName() != null && !entity.getCustomName().isEmpty()) {
            ent.setCustomName(entity.getCustomName());
            ent.setCustomNameVisible(true);
        }
        if (ent instanceof org.bukkit.entity.ItemFrame && entity.getFrameItemId() > 0) {
            try {
                org.bukkit.Material mat = org.bukkit.Material.getMaterial(entity.getFrameItemId());
                if (mat != null) {
                    ((org.bukkit.entity.ItemFrame) ent).setItem(
                            new org.bukkit.inventory.ItemStack(mat, 1, (short) entity.getFrameItemData()));
                }
            } catch (Exception ignored) {
            }
        }
        if (ent instanceof org.bukkit.entity.Painting && entity.getPaintingArt() > 0) {
            try {
                org.bukkit.Art art = org.bukkit.Art.values()[entity.getPaintingArt()];
                ((org.bukkit.entity.Painting) ent).setArt(art, false);
            } catch (Exception ignored) {
            }
        }
        if (ent instanceof org.bukkit.entity.TNTPrimed && entity.getFuseTicks() > 0) {
            org.bukkit.entity.TNTPrimed tnt = (org.bukkit.entity.TNTPrimed) ent;
            int adjustedFuse = (int) (entity.getFuseTicks() / Math.max(speed, 1));
            if (adjustedFuse < 1) adjustedFuse = 1;
            tnt.setFuseTicks(adjustedFuse);
        }
        if (ent instanceof org.bukkit.entity.LivingEntity && entity.getEquipmentIds() != null) {
            org.bukkit.entity.LivingEntity living = (org.bukkit.entity.LivingEntity) ent;
            org.bukkit.inventory.EntityEquipment equipment = living.getEquipment();
            int[] ids = entity.getEquipmentIds();
            int[] meta = entity.getEquipmentMetadata();
            if (ids.length >= 5) {
                for (int i = 0; i < 4; i++) {
                    if (ids[i + 1] > 0) {
                        org.bukkit.Material mat = org.bukkit.Material.getMaterial(ids[i + 1]);
                        if (mat != null) {
                            org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(mat, 1, (short) meta[i + 1]);
                            equipment.setArmorContents(new org.bukkit.inventory.ItemStack[]{null, null, null, null});
                            equipment.setArmorContents(new org.bukkit.inventory.ItemStack[]{
                                i == 0 ? item : equipment.getArmorContents()[0],
                                i == 1 ? item : equipment.getArmorContents()[1],
                                i == 2 ? item : equipment.getArmorContents()[2],
                                i == 3 ? item : equipment.getArmorContents()[3]
                            });
                        }
                    }
                }
                if (ids[0] > 0) {
                    org.bukkit.Material mat = org.bukkit.Material.getMaterial(ids[0]);
                    if (mat != null) {
                        equipment.setItemInHand(new org.bukkit.inventory.ItemStack(mat, 1, (short) meta[0]));
                    }
                }
            }
        }
        replayEntities.put(entity.getEntityId(), ent);
    }
    /** 应用实体移除事件 */
    private void applyEntityDestroy(GameEvent event) {
        if (replayWorld == null) return;
        org.bukkit.entity.Entity entity = replayEntities.remove(event.getDestroyEntityId());
        if (entity != null) {
            entity.remove();
        }
    }
    /** 播放回放音效 */
    private void applySoundEffect(SoundData sound) {
        if (replayWorld == null) return;
        Location loc = new Location(replayWorld, sound.getX(), sound.getY(), sound.getZ());
        // 药水破碎音：1.8 为 random.glass；1.9+ 使用 block.glass.break。
        // 旧回放可能存的是 random.splash(错误水声)，一并纠正为玻璃碎裂声。
        String soundName = sound.getSoundName();
        if (!VersionUtil.is1_8() && ("random.glass".equals(soundName) || "random.splash".equals(soundName))) {
            soundName = "block.glass.break";
        } else if (!VersionUtil.is1_8() && "random.bow".equals(soundName)) {
            // 旧回放存的 1.8 random.bow 在 1.9+ 不存在，映射为弓箭射出音
            soundName = "entity.arrow.shoot";
        }
        for (Player viewer : viewers.values()) {
            if (!viewerInTickWorld(viewer)) {
                continue;
            }
            try {
                viewer.playSound(loc, soundName, sound.getVolume(), sound.getPitch());
            } catch (Exception ignored) {
            }
        }
    }
    /** 判断观看者是否在当前tick应用世界(多世界回放防串台特效/音效) */
    private boolean viewerInTickWorld(Player viewer) {
        return replayWorld == null || viewer == null || viewer.getWorld() == null
                || viewer.getWorld().equals(replayWorld);
    }
    /** 应用记分板队伍数据 */
    private void applyScoreboardData(ScoreboardData scoreboard) {
        if (scoreboardManager == null) return;
        if (scoreboard.getPlayerTeams().isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, String> entry : scoreboard.getPlayerTeams().entrySet()) {
            UUID playerId = entry.getKey();
            PlayerSnapshot snap = playerSnapshots.get(playerId);
            if (snap != null && snap.isSpectator()) {
                continue;
            }
            String teamName = entry.getValue();
            String prefix = scoreboard.getTeamPrefixes().getOrDefault(teamName, "");
            String colorName = scoreboard.getTeamColors().getOrDefault(teamName, "WHITE");
            String existingTeam = playerTeams.get(playerId);
            String existingPrefix = teamPrefixes.get(teamName);
            String existingColor = teamColors.get(teamName);
            if (!teamName.equals(existingTeam) || !prefix.equals(existingPrefix) || !colorName.equals(existingColor)) {
                org.bukkit.ChatColor color;
                try {
                    color = org.bukkit.ChatColor.valueOf(colorName);
                } catch (IllegalArgumentException e) {
                    color = org.bukkit.ChatColor.WHITE;
                }
                playerTeams.put(playerId, teamName);
                teamPrefixes.put(teamName, prefix);
                teamColors.put(teamName, colorName);
                for (Player viewer : viewers.values()) {
                    if (viewer != null && viewer.isOnline()) {
                        scoreboardManager.updatePlayerTeam(viewer, playerId, teamName, prefix, color);
                    }
                }
                if (npcManager != null) {
                    npcManager.updateNPCTabDisplayName(playerId, prefix, color);
                }
            }
        }
    }
    /** 获取玩家快照映射 */
    public Map<UUID, PlayerSnapshot> getPlayerSnapshots() {
        return playerSnapshots;
    }
    /** 获取玩家队伍名 */
    public String getPlayerTeam(UUID playerId) {
        return playerTeams.get(playerId);
    }
    /** 获取队伍前缀 */
    public String getTeamPrefix(String teamName) {
        return teamPrefixes.getOrDefault(teamName, "");
    }
    /** 获取队伍颜色 */
    public String getTeamColor(String teamName) {
        return teamColors.getOrDefault(teamName, "WHITE");
    }
    /** 获取插件实例 */
    public SheepReplay getPlugin() {
        return plugin;
    }
    /** 获取记分板管理器 */
    public ScoreboardManager getScoreboardManager() {
        return scoreboardManager;
    }
    /** 获取NPC管理器 */
    public NPCManager getNPCManager() {
        return npcManager;
    }
    /** 获取玩家快照 */
    public PlayerSnapshot getPlayerSnapshot(UUID playerId) {
        return playerSnapshots.get(playerId);
    }
    /** 应用玩家挥手动画 */
    private void applyPlayerAnimation(GameEvent event) {
        if (npcManager == null || event.getPlayerId() == null) return;
        if (npcManager.hasNPC(event.getPlayerId())) {
            npcManager.playAnimation(event.getPlayerId());
        }
    }
    /** 广播玩家死亡消息 */
    private void sendDeathMessage(GameEvent event) {
        if (viewers.isEmpty()) return;
        String raw = event.getDeathMessage();
        String killerName = event.getTargetName();
        String victimName = event.getPlayerName();
        boolean hasKiller = killerName != null && !killerName.isEmpty() && !killerName.equals("?");
        for (Player viewer : viewers.values()) {
            String body;
            if (hasKiller) {
                boolean en = Lang.isEnglish(viewer);
                if (en) {
                    body = "§c" + victimName + " §7was killed by §c" + killerName;
                } else {
                    body = "§c" + victimName + " §7被 §c" + killerName + " §7杀死了";
                }
            } else if (raw == null || raw.trim().isEmpty()) {
                body = Lang.t(viewer,
                        "§c" + victimName + " 死亡了",
                        "§c" + victimName + " died");
            } else {
                body = localizeDeathMessage(raw, viewer);
            }
            viewer.sendMessage(Lang.t(viewer, "§7[回放] ", "§7[Replay] ") + body);
        }
    }
    /** 本地化死亡消息 */
    private static String localizeDeathMessage(String raw, Player viewer) {
        if (Lang.isEnglish(viewer)) {
            return toEnglishDeath(raw);
        }
        return toChineseDeath(raw);
    }
    /** 转换死亡消息为中文 */
    private static String toChineseDeath(String msg) {
        String[][] rules = {
                {"^(.*) was killed by (.*) using (.*)$", "$1 被 $2 用 $3 杀死了"},
                {"^(.*) was slain by (.*)$", "$1 被 $2 杀死了"},
                {"^(.*) was killed by (.*)$", "$1 被 $2 杀死了"},
                {"^(.*) was shot by (.*)$", "$1 被 $2 射杀了"},
                {"^(.*) was blown up by (.*)$", "$1 被 $2 炸死了"},
                {"^(.*) was killed while trying to escape (.*)$", "$1 在逃离 $2 时被杀死了"},
                {"^(.*) was pricked to death$", "$1 被扎死了"},
                {"^(.*) drowned$", "$1 溺水身亡了"},
                {"^(.*) fell out of the world$", "$1 掉出了世界"},
                {"^(.*) fell from a high place$", "$1 从高处摔死了"},
                {"^(.*) fell off a ladder$", "$1 从梯子上摔下来了"},
                {"^(.*) fell off some vines$", "$1 从藤蔓上摔下来了"},
                {"^(.*) hit the ground too hard$", "$1 摔得太狠了"},
                {"^(.*) went up in flames$", "$1 在火焰中升天了"},
                {"^(.*) burned to death$", "$1 被烧死了"},
                {"^(.*) burnt to a crisp$", "$1 被烧成焦炭了"},
                {"^(.*) tried to swim in lava$", "$1 试图在岩浆里游泳"},
                {"^(.*) starved to death$", "$1 饿死了"},
                {"^(.*) suffocated in a wall$", "$1 在墙里窒息了"},
                {"^(.*) walked into a cactus$", "$1 撞上了仙人掌"},
                {"^(.*) was killed by magic$", "$1 被魔法杀死了"},
                {"^(.*) died$", "$1 死了"},
        };
        for (String[] rule : rules) {
            String out = msg.replaceAll(rule[0], rule[1]);
            if (!out.equals(msg)) {
                return out;
            }
        }
        return msg;
    }
    /** 转换死亡消息为英文 */
    private static String toEnglishDeath(String msg) {
        String[][] rules = {
                {"^(.*) 被 (.*) 用 (.*) 杀死了$", "$1 was killed by $2 using $3"},
                {"^(.*) 被 (.*) 杀死了$", "$1 was killed by $2"},
                {"^(.*) 被 (.*) 射杀了$", "$1 was shot by $2"},
                {"^(.*) 被 (.*) 炸死了$", "$1 was blown up by $2"},
                {"^(.*) 在逃离 (.*) 时被杀死了$", "$1 was killed while trying to escape $2"},
                {"^(.*) 被扎死了$", "$1 was pricked to death"},
                {"^(.*) 溺水身亡了$", "$1 drowned"},
                {"^(.*) 溺水而亡$", "$1 drowned"},
                {"^(.*) 从高处摔死了$", "$1 fell from a high place"},
                {"^(.*) 掉出了世界$", "$1 fell out of the world"},
                {"^(.*) 从梯子上摔下来了$", "$1 fell off a ladder"},
                {"^(.*) 从藤蔓上摔下来了$", "$1 fell off some vines"},
                {"^(.*) 摔得太狠了$", "$1 hit the ground too hard"},
                {"^(.*) 在火焰中升天了$", "$1 went up in flames"},
                {"^(.*) 被烧死了$", "$1 burned to death"},
                {"^(.*) 被烧成焦炭了$", "$1 burnt to a crisp"},
                {"^(.*) 试图在岩浆里游泳$", "$1 tried to swim in lava"},
                {"^(.*) 饿死了$", "$1 starved to death"},
                {"^(.*) 在墙里窒息了$", "$1 suffocated in a wall"},
                {"^(.*) 撞上了仙人掌$", "$1 walked into a cactus"},
                {"^(.*) 被魔法杀死了$", "$1 was killed by magic"},
                {"^(.*) 死了$", "$1 died"},
        };
        for (String[] rule : rules) {
            String out = msg.replaceAll(rule[0], rule[1]);
            if (!out.equals(msg)) {
                return out;
            }
        }
        return msg;
    }
    /** 对局结束回放：在败方位置生成无伤害闪电，并向观众发送比赛结果 */
    private void applyGameEnd(GameEvent event) {
        if (replayWorld == null) {
            return;
        }
        // 在败方位置生成闪电（仅视觉，无伤害）
        if (event.getX() != 0 || event.getY() != 0 || event.getZ() != 0) {
            try {
                Location loc = new Location(replayWorld, event.getX(), event.getY(), event.getZ());
                replayWorld.strikeLightningEffect(loc);
            } catch (Throwable ignored) {
            }
        }
        String winner = event.getPlayerName();
        String loserName = event.getTargetName();
        // 兜底：若胜/败者名称未捕获(旧回放/bot对象取不到)，从 summary("A 胜 B")中解析，确保两行能显示
        if ((winner == null || winner.isEmpty() || winner.equals("?")) || (loserName == null || loserName.isEmpty() || loserName.equals("?"))) {
            String summary = event.getMessage();
            if (summary != null && summary.contains(" 胜 ")) {
                int splitIdx = summary.indexOf(" 胜 ");
                if (splitIdx > 0) {
                    String w = summary.substring(0, splitIdx).trim();
                    String l = summary.substring(splitIdx + 3).trim();
                    if (winner == null || winner.isEmpty() || winner.equals("?")) {
                        winner = w;
                    }
                    if (loserName == null || loserName.isEmpty() || loserName.equals("?")) {
                        loserName = l;
                    }
                }
            }
        }
        String winnerResult = event.getWinnerResult();
        String loserResult = event.getLoserResult();
        for (Player viewer : new java.util.ArrayList<>(viewers.values())) {
            if (viewer == null || !viewer.isOnline()) {
                continue;
            }
            viewer.sendMessage("§e比赛结果§7 (点击查看)");
            if (winner != null && !winner.isEmpty() && !winner.equals("?")) {
                viewer.sendMessage("§a⬤ 胜者： §e" + winner + (winnerResult != null ? " §7- §a" + winnerResult : ""));
            }
            if (loserName != null && !loserName.isEmpty() && !loserName.equals("?")) {
                viewer.sendMessage("§c⬤ 败者： §e" + loserName + (loserResult != null ? " §7- §c" + loserResult : ""));
            }
        }
    }
    /** 广播回放聊天消息 */
    private void sendChatMessage(GameEvent event) {
        if (viewers.isEmpty() || event.getMessage() == null) return;
        String playerName = event.getPlayerName();
        for (Player viewer : viewers.values()) {
            // 无作者（玩家名为空）的消息按系统广播显示，不带 <作者> 前缀
            if (playerName == null || playerName.isEmpty()) {
                viewer.sendMessage(Lang.t(viewer,
                        "§7[回放] §e" + event.getMessage(),
                        "§7[Replay] §e" + event.getMessage()));
                continue;
            }
            String display = playerName;
            String teamPrefix = event.getTeamPrefix();
            if (teamPrefix != null && !teamPrefix.isEmpty()) {
                display = teamPrefix + "§f" + playerName;
            }
            String finalDisplay = display;
            viewer.sendMessage(Lang.t(viewer,
                    "§7[回放] §7<§f" + finalDisplay + "§7> §f" + event.getMessage(),
                    "§7[Replay] §7<§f" + finalDisplay + "§7> §f" + event.getMessage()));
        }
    }
    /** 广播玩家加入消息 */
    private void sendJoinMessage(GameEvent event) {
        if (viewers.isEmpty()) return;
        String playerName = event.getPlayerName() != null ? event.getPlayerName() : "?";
        for (Player viewer : viewers.values()) {
            viewer.sendMessage(Lang.t(viewer,
                    "§7[回放] §a" + playerName + " §e加入了游戏",
                    "§7[Replay] §a" + playerName + " §ejoined the game"));
        }
    }
    /** 广播玩家退出消息 */
    private void sendLeaveMessage(GameEvent event) {
        if (viewers.isEmpty()) return;
        String playerName = event.getPlayerName() != null ? event.getPlayerName() : "?";
        for (Player viewer : viewers.values()) {
            viewer.sendMessage(Lang.t(viewer,
                    "§7[回放] §e" + playerName + " §c退出了游戏",
                    "§7[Replay] §e" + playerName + " §cleft the game"));
        }
    }
    /** 应用玩家受伤事件 */
    private void applyPlayerDamage(GameEvent event) {
        if (npcManager == null || event.getTargetId() == null) return;
        org.bukkit.Location targetLoc = npcManager.getNPCLocation(event.getTargetId());
        if (targetLoc == null && replayWorld != null && playerSnapshots.containsKey(event.getTargetId())) {
            PlayerSnapshot snap = playerSnapshots.get(event.getTargetId());
            targetLoc = new org.bukkit.Location(replayWorld, snap.getX(), snap.getY(), snap.getZ());
        }
        if (npcManager.hasNPC(event.getTargetId())) {
            npcManager.playHurtAnimation(event.getTargetId());
            playDamageParticles(event.getTargetId());
        }
        if (targetLoc != null && replayWorld != null && !viewers.isEmpty()) {
            String hurtKey = VersionUtil.is1_8() ? "game.player.hurt" : "entity.player.hurt";
            for (Player viewer : viewers.values()) {
                viewer.playSound(targetLoc, hurtKey, 1.0F, 1.0F);
            }
        }
    }
    /** 播放受伤粒子效果 */
    private void playDamageParticles(UUID targetId) {
        if (replayWorld == null || viewers.isEmpty()) return;
        org.bukkit.Location loc = npcManager.getNPCLocation(targetId);
        if (loc == null) return;
        try {
            if (VersionUtil.is1_8()) {
                try {
                    com.comphenix.protocol.events.PacketContainer packet = new com.comphenix.protocol.events.PacketContainer(com.comphenix.protocol.PacketType.Play.Server.WORLD_PARTICLES);
                    packet.getModifier().writeDefaults();
                    packet.getStrings().write(0, "blockcrack_152_0");
                    packet.getBooleans().write(0, true);
                    packet.getFloat().write(0, (float) loc.getX());
                    packet.getFloat().write(1, (float) loc.getY() + 1);
                    packet.getFloat().write(2, (float) loc.getZ());
                    packet.getFloat().write(3, 0.5f);
                    packet.getFloat().write(4, 0.5f);
                    packet.getFloat().write(5, 0.5f);
                    packet.getFloat().write(6, 0.1f);
                    packet.getIntegers().write(0, 20);
                    for (Player viewer : viewers.values()) {
                        com.comphenix.protocol.ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
                    }
                } catch (Exception e) {
                    for (Player viewer : viewers.values()) {
                        viewer.playEffect(loc, org.bukkit.Effect.STEP_SOUND, 152);
                    }
                }
            } else {
                try {
                    for (Player viewer : viewers.values()) {
                        viewer.spawnParticle(org.bukkit.Particle.DAMAGE_INDICATOR,
                                loc.getX(), loc.getY() + 1, loc.getZ(),
                                10, 0.3, 0.5, 0.3, 0.1);
                    }
                } catch (Exception e) {
                    for (Player viewer : viewers.values()) {
                        viewer.spawnParticle(org.bukkit.Particle.EXPLOSION_NORMAL,
                                loc.getX(), loc.getY() + 1, loc.getZ(),
                                10, 0.3, 0.5, 0.3, 0.1);
                    }
                }
            }
        } catch (Exception e) {
        }
    }
    /** 应用爆炸事件 */
    private void applyExplosion(GameEvent event) {
        if (replayWorld == null) return;
        org.bukkit.Location center = new org.bukkit.Location(replayWorld, event.getX(), event.getY(), event.getZ());
        String explodeSound = plugin.isVersion1_8() ? "random.explode" : "entity.generic.explode";
        for (Player viewer : viewers.values()) {
            if (viewer == null || !viewer.isOnline()) continue;
            viewer.playSound(center, explodeSound, 1.0f, 1.0f);
            viewer.playEffect(center, org.bukkit.Effect.EXPLOSION_LARGE, 0);
            viewer.playEffect(center, org.bukkit.Effect.EXPLOSION, 0);
        }
        int[] blocks = event.getExplosionBlocks();
        if (blocks == null || blocks.length == 0) return;
        for (int i = 0; i < blocks.length; i += 3) {
            int x = blocks[i];
            int y = blocks[i + 1];
            int z = blocks[i + 2];
            org.bukkit.block.Block block = replayWorld.getBlockAt(x, y, z);
            int typeId = block.getTypeId();
            if (typeId != 0) {
                block.setTypeId(0);
                org.bukkit.Location loc = new org.bukkit.Location(replayWorld, x, y, z);
                for (Player viewer : viewers.values()) {
                    if (viewer == null || !viewer.isOnline()) continue;
                    viewer.sendBlockChange(loc, org.bukkit.Material.AIR, (byte) 0);
                    viewer.playEffect(loc, org.bukkit.Effect.STEP_SOUND, typeId);
                }
            }
        }
    }
    /** 回退爆炸破坏方块 */
    private void reverseExplosion(GameEvent event) {
        if (replayWorld == null) return;
        int[] blocks = event.getExplosionBlocks();
        int[] blockIds = event.getExplosionBlockIds();
        int[] blockMetadata = event.getExplosionBlockMetadata();
        if (blocks == null || blocks.length == 0 || blockIds == null) return;
        for (int i = 0; i < blocks.length; i += 3) {
            int x = blocks[i];
            int y = blocks[i + 1];
            int z = blocks[i + 2];
            int idx = i / 3;
            if (idx < blockIds.length) {
                org.bukkit.block.Block block = replayWorld.getBlockAt(x, y, z);
                byte meta = (byte) (blockMetadata != null && idx < blockMetadata.length ? blockMetadata[idx] : 0);
                block.setTypeIdAndData(blockIds[idx], meta, false);
                if (!viewers.isEmpty()) {
                    org.bukkit.Location loc = new org.bukkit.Location(replayWorld, x, y, z);
                    org.bukkit.Material mat = org.bukkit.Material.getMaterial(blockIds[idx]);
                    for (Player viewer : viewers.values()) {
                        viewer.sendBlockChange(loc, mat != null ? mat : org.bukkit.Material.STONE, meta);
                    }
                }
            }
        }
    }
    /** 跳转到指定tick */
    public void seekToTick(int targetTick) {
        if (currentSession == null) {
            plugin.getLogger().warning("[Seek] 无法跳转 - currentSession为空");
            return;
        }
        if (!seekLock.toString().equals(seekLock.toString())) {
            synchronized (seekLock) {
                doSeekToTick(targetTick);
            }
        } else {
            synchronized (seekLock) {
                doSeekToTick(targetTick);
            }
        }
    }
    /** 执行tick跳转 */
    private void doSeekToTick(int targetTick) {
        if (currentSession == null) {
            return;
        }
        flushPendingBlockPlaces();
        pendingBlockPlaces.clear();
        if (pendingForceUpdateTaskId != -1) {
            plugin.getServer().getScheduler().cancelTask(pendingForceUpdateTaskId);
            pendingForceUpdateTaskId = -1;
        }
        int originalTick = currentTick;
        if (targetTick < 0) {
            targetTick = 0;
        }
        if (targetTick >= currentSession.getTotalTicks()) {
            targetTick = currentSession.getTotalTicks() - 1;
        }
        if (npcManager != null) {
            npcManager.cleanup();
        }
        npcLastSeenTick.clear();
        for (int[] data : activeBlockBreaks.values()) {
            sendBlockBreakPacket(data[0], data[2], data[3], data[4], 10);
        }
        activeBlockBreaks.clear();
        activeBlockBreakLastTick.clear();
        lastBlockBreakProgress.clear();
        for (org.bukkit.entity.Entity entity : replayEntities.values()) {
            try {
                entity.remove();
            } catch (Exception e) {
                plugin.getLogger().warning("[Seek] 移除实体失败: " + e.getMessage());
            }
        }
        replayEntities.clear();
        entityLastSeenTick.clear();
        destroyAllFishingHooks();
        if (targetTick < currentTick) {
            for (int i = currentTick - 1; i >= targetTick; i--) {
                TickData tickData = currentSession.getTickData(i);
                if (tickData != null) {
                    for (GameEvent event : tickData.getEvents()) {
                        if (event.getType() == GameEvent.EventType.BLOCK_PLACE) {
                            reverseBlockPlace(event);
                        } else if (event.getType() == GameEvent.EventType.BLOCK_BREAK) {
                            reverseBlockBreak(event);
                        } else if (event.getType() == GameEvent.EventType.BED_DESTROY) {
                            reverseBedDestroy(event);
                        } else if (event.getType() == GameEvent.EventType.EXPLOSION) {
                            reverseExplosion(event);
                        } else if (event.getType() == GameEvent.EventType.BLOCK_STATE_CHANGE) {
                            reverseBlockStateChange(event);
                        } else if (event.getType() == GameEvent.EventType.CHEST_ACTION) {
                            reverseChestAction(event);
                        }
                    }
                }
            }
        } else {
            for (int i = currentTick; i <= targetTick; i++) {
                TickData tickData = currentSession.getTickData(i);
                if (tickData != null) {
                    for (GameEvent event : tickData.getEvents()) {
                        if (event.getType() == GameEvent.EventType.BLOCK_PLACE) {
                            applyBlockPlace(event);
                        } else if (event.getType() == GameEvent.EventType.BLOCK_BREAK) {
                            applyBlockBreak(event);
                        } else if (event.getType() == GameEvent.EventType.BED_DESTROY) {
                            applyBedDestroy(event);
                        } else if (event.getType() == GameEvent.EventType.EXPLOSION) {
                            applyExplosion(event);
                        } else if (event.getType() == GameEvent.EventType.BLOCK_STATE_CHANGE) {
                            applyBlockStateChange(event);
                        }
                    }
                }
            }
        }
        java.util.Map<UUID, PlayerSnapshot> lastSnapshots = new java.util.HashMap<>();
        java.util.Map<UUID, EntityData> targetEntities = new java.util.HashMap<>();
        java.util.Map<UUID, ProjectileData> targetProjectiles = new java.util.HashMap<>();
        java.util.Set<UUID> everPresentPlayers = new java.util.HashSet<>();
        for (int i = 0; i <= targetTick; i++) {
            TickData tickData = currentSession.getTickData(i);
            if (tickData != null) {
                for (PlayerSnapshot snapshot : tickData.getPlayerSnapshots()) {
                    lastSnapshots.put(snapshot.getPlayerId(), snapshot);
                    everPresentPlayers.add(snapshot.getPlayerId());
                }
            }
        }
        for (int i = targetTick + 1; i < currentSession.getTotalTicks(); i++) {
            TickData tickData = currentSession.getTickData(i);
            if (tickData != null) {
                for (PlayerSnapshot snapshot : tickData.getPlayerSnapshots()) {
                    UUID playerId = snapshot.getPlayerId();
                    if (!lastSnapshots.containsKey(playerId)) {
                        lastSnapshots.put(playerId, snapshot);
                        everPresentPlayers.add(playerId);
                    }
                }
            }
        }
        TickData targetTickData = currentSession.getTickData(targetTick);
        if (targetTickData != null) {
            for (EntityData entity : targetTickData.getEntities()) {
                targetEntities.put(entity.getEntityId(), entity);
            }
            for (ProjectileData projectile : targetTickData.getProjectiles()) {
                targetProjectiles.put(projectile.getEntityId(), projectile);
            }
        }
        java.util.Map<UUID, Integer> goneAtTick = new java.util.HashMap<>();
        for (int i = 0; i <= targetTick; i++) {
            TickData tickData = currentSession.getTickData(i);
            if (tickData != null) {
                for (GameEvent event : tickData.getEvents()) {
                    if ((event.getType() == GameEvent.EventType.PLAYER_DEATH || event.getType() == GameEvent.EventType.PLAYER_LEAVE)
                            && event.getPlayerId() != null) {
                        goneAtTick.put(event.getPlayerId(), i);
                    }
                }
            }
        }
        for (UUID playerId : new java.util.ArrayList<>(goneAtTick.keySet())) {
            int goneTick = goneAtTick.get(playerId);
            boolean hasLaterSnapshot = false;
            for (int i = goneTick + 1; i <= targetTick; i++) {
                TickData tickData = currentSession.getTickData(i);
                if (tickData != null) {
                    for (PlayerSnapshot snapshot : tickData.getPlayerSnapshots()) {
                        if (playerId.equals(snapshot.getPlayerId())) {
                            hasLaterSnapshot = true;
                            break;
                        }
                    }
                }
                if (hasLaterSnapshot) break;
            }
            if (!hasLaterSnapshot) {
                lastSnapshots.remove(playerId);
                everPresentPlayers.remove(playerId);
            }
        }
        if (npcManager != null) {
            for (PlayerSnapshot snapshot : lastSnapshots.values()) {
                try {
                    npcManager.spawnNPCWithEquipment(snapshot);
                } catch (Exception e) {
                    plugin.getLogger().warning("[Seek] NPC生成失败: " + snapshot.getPlayerName() + ": " + e.getMessage());
                }
                npcLastSeenTick.put(snapshot.getPlayerId(), targetTick);
            }
            for (PlayerSnapshot snapshot : lastSnapshots.values()) {
                npcManager.updateNPC(snapshot);
            }
            npcManager.forceUpdateAllEquipment();
            npcManager.syncViewers();
            if (editModeActive) {
                for (Player viewer : viewers.values()) {
                    if (viewer.isOnline()) {
                        scoreboardManager.forceRefresh(viewer);
                    }
                }
            }
        }
        for (EntityData entity : targetEntities.values()) {
            try {
                applyEntityEffect(entity);
                entityLastSeenTick.put(entity.getEntityId(), targetTick);
            } catch (Exception e) {
                plugin.getLogger().warning("[Seek] 实体生成失败: " + entity.getEntityType() + ": " + e.getMessage());
            }
        }
        for (ProjectileData projectile : targetProjectiles.values()) {
            try {
                applyProjectileEffect(projectile);
                entityLastSeenTick.put(projectile.getEntityId(), targetTick);
            } catch (Exception e) {
                plugin.getLogger().warning("[Seek] 投射物生成失败: " + projectile.getEntityType() + ": " + e.getMessage());
            }
        }
        if (debugMode) {
            attackCounts.clear();
            for (int i = 0; i <= targetTick; i++) {
                TickData tickData = currentSession.getTickData(i);
                if (tickData != null && tickData.getAttackDistances() != null) {
                    for (AttackDistanceData attackData : tickData.getAttackDistances()) {
                        UUID attackerId = attackData.getAttackerUUID();
                        int count = attackCounts.getOrDefault(attackerId, 0) + 1;
                        attackCounts.put(attackerId, count);
                        attackData.setAttackCount(count);
                    }
                }
            }
        }
        currentTick = targetTick;
        if (currentTick >= currentSession.getTotalTicks()) {
            state = ReplayState.FINISHED;
            notifyReplayFinished();
        } else if (state == ReplayState.PAUSED) {
            state = ReplayState.PAUSED;
        } else {
            state = ReplayState.PLAYING;
            startTime = (long) (System.currentTimeMillis() - (currentTick * 50L / speed));
            tickTimeAccumulator = 0;
            tickCount = 0;
            maxTickTime = 0;
            startTickTask();
            startActionBarUpdate();
        }
        updateDisplay();
    }
    /** 重播回放 */
    public void restartReplay() {
        if (currentSession == null) {
            return;
        }
        speed = Math.max(0.25, Math.min(4, targetSpeed));
        startTime = System.currentTimeMillis();
        for (Player viewer : viewers.values()) {
            if (scoreboardManager != null) {
                scoreboardManager.resetScoreboard(viewer);
            }
        }
        seekToTick(0);
        state = ReplayState.PLAYING;
        startTickTask();
        if (actionBarManager != null) {
            startActionBarUpdate();
        }
        plugin.getLogger().info("回放实例已重新开始: " + worldName);
    }
    /** 暂停回放 */
    public void pauseReplay() {
        if (state == ReplayState.PLAYING) {
            state = ReplayState.PAUSED;
            stopTickTask();
            flushPendingBlockPlaces();
            clearAllEntityVelocities();
            startFreezeTask();
            plugin.getLogger().info("回放已暂停: " + worldName);
        }
    }
    /** 清零所有实体速度 */
    private void clearAllEntityVelocities() {
        for (org.bukkit.entity.Entity entity : replayEntities.values()) {
            entity.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
        }
        if (replayWorld != null) {
            for (org.bukkit.entity.Entity entity : replayWorld.getEntities()) {
                if (entity instanceof org.bukkit.entity.Projectile ||
                    entity instanceof org.bukkit.entity.TNTPrimed ||
                    entity instanceof org.bukkit.entity.FallingBlock) {
                    entity.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
                }
            }
        }
    }
    /** 继续回放 */
    public void resumeReplay() {
        if (state == ReplayState.PAUSED) {
            state = ReplayState.PLAYING;
            startTime = (long) (System.currentTimeMillis() - (currentTick * 50L / speed));
            tickTimeAccumulator = 0;
            tickCount = 0;
            maxTickTime = 0;
            stopFreezeTask();
            startTickTask();
            startActionBarUpdate();
            plugin.getLogger().info("回放已继续: " + worldName);
        }
    }
    /** 设置回放速度 */
    public void setSpeed(double newSpeed) {
        this.targetSpeed = Math.max(0.25, Math.min(4, newSpeed));
        plugin.getLogger().info("回放速度已改为 " + newSpeed + "x: " + worldName);
    }
    /** 停止回放并清理 */
    public void stopReplay() {
        state = ReplayState.FINISHED;
        stopTickTask();
        stopFreezeTask();
        stopVoidCheckTask();
        stopActionBarUpdate();
        if (npcManager != null) {
            npcManager.fullCleanup();
        }
        for (org.bukkit.entity.Entity entity : replayEntities.values()) {
            entity.remove();
        }
        replayEntities.clear();
        destroyAllFishingHooks();
        for (Player viewer : viewers.values()) {
            if (scoreboardManager != null) {
                scoreboardManager.removeScoreboard(viewer);
                scoreboardManager.removePlayerFromSpectatorTeam(viewer);
            }
            if (actionBarManager != null) {
                actionBarManager.clearActionBar(viewer);
            }
        }
        viewers.clear();
        playerSnapshots.clear();
        playerTeams.clear();
        teamPrefixes.clear();
        teamColors.clear();
        plugin.getLogger().info("回放已停止: " + worldName);
    }
    /** 启动tick推进任务 */
    private void startTickTask() {
        if (tickTask != null) {
            safeCancel(tickTask);
        }
        tickTask = new BukkitRunnable() {
            @Override
            public void run() {
                advanceTick();
            }
        };
        tickTask.runTaskTimer(plugin, 0, 1);
    }
    /** 停止tick推进任务 */
    private void stopTickTask() {
        if (tickTask != null) {
            safeCancel(tickTask);
            tickTask = null;
        }
    }
    /** 安全取消任务 */
    private void safeCancel(BukkitRunnable runnable) {
        try {
            runnable.cancel();
        } catch (IllegalStateException e) {
            plugin.getLogger().fine("尝试取消未调度的任务");
        }
    }
    /** 启动实体冻结任务 */
    private void startFreezeTask() {
        if (freezeTask != null) {
            safeCancel(freezeTask);
        }
        freezeTask = new BukkitRunnable() {
            @Override
            public void run() {
                clearAllEntityVelocities();
            }
        };
        freezeTask.runTaskTimer(plugin, 0, 1);
    }
    /** 停止实体冻结任务 */
    private void stopFreezeTask() {
        if (freezeTask != null) {
            safeCancel(freezeTask);
            freezeTask = null;
        }
    }
    /** 启动虚空检测任务 */
    private void startVoidCheckTask() {
        stopVoidCheckTask();
        voidCheckTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (viewers.isEmpty() || npcManager == null) {
                    return;
                }
                for (Player viewer : viewers.values()) {
                    if (viewer == null || !viewer.isOnline()) {
                        continue;
                    }
                    // 第一人称观战时，把观众实体同步到被跟随NPC的位置：客户端声音衰减以玩家
                    // 实体位置为参照，不跟随CAMEARA包，不同步会导致NPC走远后声音消失。
                    PlayerSelectGUI psgui = plugin.getPlayerSelectGUI();
                    UUID specTarget = psgui != null ? psgui.getSpectatorTarget(viewer) : null;
                    if (specTarget != null) {
                        org.bukkit.Location followTarget = npcManager.getNPCLocation(specTarget);
                        boolean worldChanged = false;
                        if (followTarget != null) {
                            worldChanged = followTarget.getWorld() != null
                                    && !followTarget.getWorld().equals(viewer.getWorld());
                            viewer.teleport(followTarget);
                        }
                        // 观战同步在世界传送之后执行，避免被跟随NPC被当作跨世界NPC移除
                        npcManager.syncViewerWorlds(viewer);
                        if (worldChanged) {
                            // 跨世界传送后客户端重置视角并清空实体，先同步NPC再重发第一人称摄像机
                            NPCManager.NPC specNpc = npcManager.getNPC(specTarget);
                            if (specNpc != null) {
                                psgui.resendCamera(viewer, specNpc.getEntityId());
                            }
                        }
                        continue;
                    }
                    // 多世界回放：观看者/NPC跨世界后同步可见性(移除旧世界NPC/重生新世界NPC)
                    npcManager.syncViewerWorlds(viewer);
                    if (viewer.getLocation().getY() >= 0) {
                        continue;
                    }
                    teleportViewerToNPC(viewer);
                }
            }
        };
        voidCheckTask.runTaskTimer(plugin, 0, 5);
    }
    /** 停止虚空检测任务 */
    private void stopVoidCheckTask() {
        if (voidCheckTask != null) {
            safeCancel(voidCheckTask);
            voidCheckTask = null;
        }
    }
    /** 传送观看者到NPC */
    public void teleportViewerToNPC(Player viewer) {
        org.bukkit.Location target = npcManager.getNPCLocation(viewer.getUniqueId());
        if (target == null) {
            target = npcManager.getRandomNPCLocation();
        }
        if (target == null && replayWorld != null) {
            target = replayWorld.getSpawnLocation();
        }
        if (target != null) {
            viewer.teleport(target);
        }
    }
    /** 启动动作栏更新 */
    private void startActionBarUpdate() {
        if (actionBarManager != null) {
            actionBarManager.startUpdateTask(this);
        }
    }
    /** 停止动作栏更新 */
    private void stopActionBarUpdate() {
        if (actionBarManager != null) {
            actionBarManager.stopUpdateTask();
        }
    }
    /** 更新回放信息显示 */
    private void updateDisplay() {
        if (scoreboardManager != null && currentSession != null) {
            for (Player viewer : viewers.values()) {
                scoreboardManager.updateScoreboard(viewer);
            }
        }
        updateExperienceBar();
        cleanupStaleBlockBreaks();
    }
    /** 更新经验条进度 */
    private void updateExperienceBar() {
        if (currentSession == null || currentSession.getTotalTicks() <= 0) {
            return;
        }
        float progress = (float) currentTick / currentSession.getTotalTicks();
        if (progress > 1.0f) {
            progress = 1.0f;
        }
        if (progress < 0.0f) {
            progress = 0.0f;
        }
        int percent = Math.round(progress * 100);
        for (Player viewer : viewers.values()) {
            try {
                viewer.setExp(progress);
                viewer.setLevel(percent);
            } catch (Exception ignored) {
            }
        }
    }
    /** 清理过期破坏动画 */
    private void cleanupStaleBlockBreaks() {
        if (activeBlockBreaks.isEmpty()) {
            return;
        }
        int now = currentTick;
        java.util.Iterator<java.util.Map.Entry<String, int[]>> it = activeBlockBreaks.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<String, int[]> entry = it.next();
            Integer lastTick = activeBlockBreakLastTick.get(entry.getKey());
            if (lastTick != null && now - lastTick > 15) {
                int[] data = entry.getValue();
                sendBlockBreakPacket(data[0], data[2], data[3], data[4], 10);
                it.remove();
                activeBlockBreakLastTick.remove(entry.getKey());
                lastBlockBreakProgress.remove(entry.getKey());
            }
        }
    }
    /** 发放回放控制道具 */
    public void giveControlItems(Player player) {
        if (isHost(player)) {
            plugin.getReplayControls().giveControlItems(player);
        } else {
            plugin.getReplayControls().giveGuestControlItems(player);
        }
    }
    /** 设置观看者粒子开关 */
    public void setViewerParticles(UUID playerId, boolean enabled) {
        if (enabled) {
            particlesDisabledViewers.remove(playerId);
        } else {
            particlesDisabledViewers.add(playerId);
        }
    }
    /** 获取粒子开关状态 */
    public boolean isViewerParticlesEnabled(UUID playerId) {
        return !particlesDisabledViewers.contains(playerId);
    }
    /** 获取夜视开关状态 */
    public boolean isNightVisionEnabled(UUID playerId) {
        return nightVisionViewers.contains(playerId);
    }
    /** 设置夜视效果开关 */
    public void setNightVision(Player player, boolean enabled) {
        if (player == null) {
            return;
        }
        UUID pid = player.getUniqueId();
        if (enabled) {
            nightVisionViewers.add(pid);
            player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                    org.bukkit.potion.PotionEffectType.NIGHT_VISION, Integer.MAX_VALUE, 0, false, false));
        } else {
            nightVisionViewers.remove(pid);
            player.removePotionEffect(org.bukkit.potion.PotionEffectType.NIGHT_VISION);
        }
    }
    /** 应用夜视效果 */
    public void applyNightVision(Player player) {
        if (player == null) {
            return;
        }
        if (isNightVisionEnabled(player.getUniqueId())) {
            player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                    org.bukkit.potion.PotionEffectType.NIGHT_VISION, Integer.MAX_VALUE, 0, false, false));
        } else {
            player.removePotionEffect(org.bukkit.potion.PotionEffectType.NIGHT_VISION);
        }
    }
    public static final int[] SEEK_INTERVAL_TICKS = {1, 100, 200, 600, 1200};
    private final java.util.Map<UUID, Integer> seekIntervalViewers = new java.util.HashMap<>();
    /** 获取跳转档位索引 */
    public int getSeekIntervalIndex(UUID playerId) {
        Integer idx = seekIntervalViewers.get(playerId);
        return idx != null ? idx : 2;
    }
    /** 获取跳转时长tick数 */
    public int getSeekIntervalTicks(UUID playerId) {
        return SEEK_INTERVAL_TICKS[getSeekIntervalIndex(playerId)];
    }
    /** 切换跳转时长档位 */
    public int cycleSeekInterval(Player player) {
        if (player == null) {
            return 2;
        }
        UUID pid = player.getUniqueId();
        int next = (getSeekIntervalIndex(pid) + 1) % SEEK_INTERVAL_TICKS.length;
        seekIntervalViewers.put(pid, next);
        return next;
    }
    /** 获取飞行速度 */
    public float getFlightSpeed(UUID playerId) {
        return flightSpeedViewers.getOrDefault(playerId, DEFAULT_FLY_SPEED);
    }
    /** 获取飞行速度索引 */
    public int getFlightSpeedIndex(UUID playerId) {
        return flightSpeedIndexFor(getFlightSpeed(playerId));
    }
    /** 切换飞行速度档位 */
    public int cycleFlightSpeed(Player player) {
        if (player == null) {
            return 0;
        }
        UUID pid = player.getUniqueId();
        float cur = getFlightSpeed(pid);
        int idx = flightSpeedIndexFor(cur);
        float[] speeds = {0.1f, 0.2f, 0.3f, 0.5f};
        int next = (idx + 1) % speeds.length;
        float val = speeds[next];
        flightSpeedViewers.put(pid, val);
        player.setFlySpeed(val);
        return next;
    }
    /** 应用飞行速度 */
    public void applyFlightSpeed(Player player) {
        if (player != null) {
            player.setFlySpeed(getFlightSpeed(player.getUniqueId()));
        }
    }
    /** 查询速度对应档位 */
    private int flightSpeedIndexFor(float speed) {
        float[] speeds = {0.1f, 0.2f, 0.3f, 0.5f};
        for (int i = 0; i < speeds.length; i++) {
            if (Math.abs(speeds[i] - speed) < 0.001f) {
                return i;
            }
        }
        return 0;
    }
    /** 通知回放结束 */
    private void notifyReplayFinished() {
        try {
            if (plugin != null && plugin.getReplayControls() != null) {
                plugin.getReplayControls().updateToFinishedState(viewers.values());
            }
        } catch (Exception ignored) {
        }
    }
    /** 获取世界名 */
    public String getWorldName() {
        return worldName;
    }
    /** 获取回放世界 */
    public World getReplayWorld() {
        return replayWorld;
    }
    /** 设置回放世界 */
    public void setReplayWorld(World replayWorld) {
        this.replayWorld = replayWorld;
    }
    /** 获取当前回放会话 */
    public ReplaySession getCurrentSession() {
        return currentSession;
    }
    /** 获取当前tick */
    public int getCurrentTick() {
        return currentTick;
    }
    /** 获取回放速度 */
    public double getSpeed() {
        return targetSpeed;
    }
    /** 获取回放状态 */
    public ReplayState getState() {
        return state;
    }
    /** 判断是否有观看者 */
    public boolean hasViewers() {
        return !viewers.isEmpty();
    }
    /** 获取观看者映射 */
    public Map<UUID, Player> getViewers() {
        return viewers;
    }
    /** 获取TAB列表管理器 */
    public TabListManager getTabListManager() {
        return tabListManager;
    }
    /** 判断是否为观看者 */
    public boolean isViewer(Player player) {
        return viewers.containsKey(player.getUniqueId());
    }
    /** 刷新观看者NPC列表 */
    public void refreshNPCTabForViewer(Player viewer) {
        if (npcManager != null) {
            npcManager.refreshAllNPCTabForViewer(viewer);
        }
    }
    /** 刷新观看者语言界面 */
    public void refreshLanguageForViewer(Player viewer) {
        if (scoreboardManager != null) {
            scoreboardManager.refreshLanguage(viewer);
        }
        if (tabListManager != null) {
            refreshTabListForViewer(viewer);
        }
        refreshNPCTabForViewer(viewer);
        if (plugin.getReplayControls() != null) {
            plugin.getReplayControls().refreshLanguage(viewer);
        }
    }
    /** 设置调试模式开关 */
    public void setDebugMode(boolean enabled) {
        this.debugMode = enabled;
        if (!enabled) {
            debugPlayers.clear();
        }
    }
    /** 获取调试模式状态 */
    public boolean isDebugMode() {
        return debugMode;
    }
    /** 添加调试玩家 */
    public void addDebugPlayer(UUID playerId) {
        debugPlayers.add(playerId);
    }
    /** 移除调试玩家 */
    public void removeDebugPlayer(UUID playerId) {
        debugPlayers.remove(playerId);
    }
    /** 判断是否为调试玩家 */
    public boolean isDebugPlayer(UUID playerId) {
        return debugPlayers.contains(playerId);
    }
    /** 输出攻击距离调试 */
    private void outputAttackDistanceDebug(AttackDistanceData attackData) {
        for (Player viewer : viewers.values()) {
            if (viewer.hasPermission("SheepReplay.admin") || viewer.hasPermission("SheepReplay.debug")) {
                UUID attackerId = attackData.getAttackerUUID();
                String line1 = String.format(
                    "§e[攻击记录] §b%s §7-> §c%s §7| 第§e#%d§7次 | 距离: 眼§f%.2f §7箱§f%.2f §7补§f%.2f §7脚§f%.2f §7实§f%.2f",
                    attackData.getAttackerName(),
                    attackData.getVictimName(),
                    attackData.getAttackCount(),
                    attackData.getEyeDistance(),
                    attackData.getHitboxDistance(),
                    attackData.getCompensatedDistance(),
                    attackData.getFootDistance(),
                    attackData.getReachDistance()
                );
                double pingStab = getPingStability(attackerId);
                double hitRate = getHitRate(attackerId) * 100;
                double yawStab = getYawStability(attackerId);
                String knockbackStr = attackData.getKnockbackLevel() > 0 ? "§e" + attackData.getKnockbackLevel() : "§70";
                String wallStr = attackData.isVictimHasWallBehind() ? "§c有墙" : "§a无墙";
                String stateStr = attackData.isSprinting() ? "§a疾跑" : "§7步行";
                if (attackData.isSneaking()) stateStr += " §e潜行";
                String line2 = String.format(
                    "§7  网络: Ping§f%dms §7| 武器§f%s §7| 击退%s §7| 身后%s §7| %s §7| 视角§f%.1f°",
                    attackData.getAttackerPing(),
                    attackData.getWeapon() != null ? attackData.getWeapon() : "空手",
                    knockbackStr,
                    wallStr,
                    stateStr,
                    attackData.getLookAngle()
                );
                String line3 = String.format(
                    "§7  统计: Ping稳§f%.1f §7| 成功率§f%.0f%% §7| 朝向稳§f%.1f",
                    pingStab,
                    hitRate,
                    yawStab
                );
                String line4 = String.format(
                    "§7  §l总评: %s",
                    attackData.getRating()
                );
                viewer.sendMessage(line1);
                viewer.sendMessage(line2);
                viewer.sendMessage(line3);
                viewer.sendMessage(line4);
            }
        }
    }
    /** 输出方块放置调试 */
    private void outputBlockPlaceDebug(BlockPlaceData placeData) {
        for (Player viewer : viewers.values()) {
            if (viewer.hasPermission("SheepReplay.admin") || viewer.hasPermission("SheepReplay.debug")) {
                String line1 = String.format(
                    "§e[放置记录] §b%s §7| 第§e#%d§7次 | 方块§f%s §7| 位置§f%d,%d,%d",
                    placeData.getPlayerName(),
                    placeData.getPlaceIndex(),
                    placeData.getBlockType(),
                    placeData.getBlockX(),
                    placeData.getBlockY(),
                    placeData.getBlockZ()
                );
                String stateStr = placeData.isOnEdge() ? "§c边缘" : "§a安全";
                if (placeData.isSprinting()) stateStr += " §a疾跑";
                if (placeData.isSneaking()) stateStr += " §e潜行";
                if (placeData.isInAir()) stateStr += " §c空中";
                String line2 = String.format(
                    "§7  状态: %s §7| 速度§f%.2f §7| 视角§f%.1f° §7| 距玩家§f%.2f §7| 上次距§f%.2f",
                    stateStr,
                    placeData.getSpeed(),
                    placeData.getLookAngle(),
                    placeData.getDistanceToPlayer(),
                    placeData.getDistanceToLast()
                );
                String line3 = String.format(
                    "§7  频率: §f%.1f格/秒 §7| 点击§f%.1f/秒 §7| 连续§e%d次",
                    placeData.getAvgPlaceSpeed(),
                    placeData.getClicksPerSecond(),
                    placeData.getConsecutivePlaces()
                );
                String line4 = String.format(
                    "§7  §l总评: %s",
                    placeData.getRating()
                );
                viewer.sendMessage(line1);
                viewer.sendMessage(line2);
                viewer.sendMessage(line3);
                viewer.sendMessage(line4);
            }
        }
    }
    /** 获取调试玩家集合 */
    public java.util.Set<UUID> getDebugPlayers() {
        return new java.util.HashSet<>(debugPlayers);
    }
    /** 累计攻击统计数据 */
    private void incrementAttackCount(AttackDistanceData attackData) {
        UUID attackerId = attackData.getAttackerUUID();
        int count = attackCounts.getOrDefault(attackerId, 0) + 1;
        attackCounts.put(attackerId, count);
        attackData.setAttackCount(count);
        pingHistory.computeIfAbsent(attackerId, k -> new java.util.ArrayList<>()).add(attackData.getAttackerPing());
        totalAttacks.put(attackerId, totalAttacks.getOrDefault(attackerId, 0) + 1);
        hitAttacks.put(attackerId, hitAttacks.getOrDefault(attackerId, 0) + 1);
        PlayerSnapshot snapshot = playerSnapshots.get(attackerId);
        if (snapshot != null) {
            yawHistory.computeIfAbsent(attackerId, k -> new java.util.ArrayList<>()).add(snapshot.getYaw());
        }
    }
    /** 获取攻击次数 */
    public int getAttackCount(UUID playerId) {
        return attackCounts.getOrDefault(playerId, 0);
    }
    /** 获取延迟稳定性 */
    public double getPingStability(UUID playerId) {
        java.util.List<Integer> pings = pingHistory.get(playerId);
        if (pings == null || pings.size() < 2) return 0;
        double mean = pings.stream().mapToInt(Integer::intValue).average().orElse(0);
        double variance = pings.stream()
            .mapToDouble(p -> Math.pow(p - mean, 2))
            .average().orElse(0);
        return Math.sqrt(variance);
    }
    /** 获取攻击命中率 */
    public double getHitRate(UUID playerId) {
        int total = totalAttacks.getOrDefault(playerId, 0);
        int hits = hitAttacks.getOrDefault(playerId, 0);
        if (total == 0) return 0;
        return (double) hits / total;
    }
    /** 获取视角稳定性 */
    public double getYawStability(UUID playerId) {
        java.util.List<Float> yaws = yawHistory.get(playerId);
        if (yaws == null || yaws.size() < 3) return 180; 
        java.util.List<Float> diffs = new java.util.ArrayList<>();
        for (int i = 1; i < yaws.size(); i++) {
            float diff = Math.abs(yaws.get(i) - yaws.get(i-1));
            if (diff > 180) diff = 360 - diff; 
            diffs.add(diff);
        }
        double mean = diffs.stream().mapToDouble(Float::doubleValue).average().orElse(0);
        double variance = diffs.stream()
            .mapToDouble(d -> Math.pow(d - mean, 2))
            .average().orElse(0);
        return Math.sqrt(variance);
    }
    /** 获取玩家统计信息 */
    public String getPlayerStats(UUID playerId) {
        StringBuilder sb = new StringBuilder();
        sb.append("§6=== 统计信息 ===\n");
        sb.append(String.format("§e攻击次数: §f%d\n", getAttackCount(playerId)));
        sb.append(String.format("§ePing稳定性: §f%.1f §7(越小越稳定)\n", getPingStability(playerId)));
        sb.append(String.format("§e攻击成功率: §f%.1f%%\n", getHitRate(playerId) * 100));
        sb.append(String.format("§e朝向稳定性: §f%.1f §7(越小越可能锁定)\n", getYawStability(playerId)));
        return sb.toString();
    }
    /** 获取参与者名字映射 */
    public Map<UUID, String> getParticipantNames() {
        if (currentSession != null && currentSession.getParticipantNames() != null) {
            return currentSession.getParticipantNames();
        }
        return new HashMap<>();
    }
    /** 获取当前玩家快照 */
    public PlayerSnapshot getCurrentPlayerSnapshot(UUID playerId) {
        return playerSnapshots.get(playerId);
    }
    /** 判断回放是否运行 */
    public boolean isRunning() {
        return state == ReplayState.PLAYING || state == ReplayState.PAUSED;
    }
}