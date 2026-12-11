package com.tex.sheepreplay.replay;
import com.tex.sheepreplay.model.GameInfo;
import com.tex.sheepreplay.model.ReplayMetadata;
import com.tex.sheepreplay.util.MiniCode;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.*;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.util.Lang;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
/** 管理回放观众的计分板显示 */
public class ScoreboardManager {
    private final SheepReplay plugin;
    private ReplaySession currentSession;
    private final Map<UUID, Scoreboard> playerScoreboards;
    private final Map<UUID, Map<UUID, Integer>> playerKills;
    private final Map<UUID, Map<UUID, Integer>> playerDeaths;
    private final Map<UUID, Map<UUID, String>> playerTeams;
    private final Map<UUID, Map<String, String>> teamPrefixes;
    private final Map<UUID, Map<String, ChatColor>> teamColors;
    private final Map<UUID, String> lastScoreboardContent;
    private final Map<UUID, Long> lastUpdateTimes;
    private static final long UPDATE_INTERVAL_MS = 100;
    private final java.util.Set<String> viewerNames = new java.util.HashSet<>();
    private static final String OBJECTIVE_NAME = "replay";
    private volatile boolean editMode;
    private static final String SPECTATOR_TEAM_NAME = "!hyt_spec";
    private static final String SPECTATOR_TEAM_DISPLAY_NAME = "[观众]";
    public static final String SPECTATOR_TEAM_PREFIX = "§7[观众] ";
    /** 获取观众队伍前缀文本 */
    public static String getSpectatorTeamPrefix(Player viewer) {
        return Lang.t(viewer, "§7[观众] ", "§7[Viewer] ");
    }
    /** 构造方法并初始化各数据映射 */
    public ScoreboardManager(SheepReplay plugin) {
        this.plugin = plugin;
        this.currentSession = null;
        this.playerScoreboards = new ConcurrentHashMap<>();
        this.playerKills = new ConcurrentHashMap<>();
        this.playerDeaths = new ConcurrentHashMap<>();
        this.playerTeams = new ConcurrentHashMap<>();
        this.teamPrefixes = new ConcurrentHashMap<>();
        this.teamColors = new ConcurrentHashMap<>();
        this.lastScoreboardContent = new ConcurrentHashMap<>();
        this.lastUpdateTimes = new ConcurrentHashMap<>();
    }
    /** 设置当前回放会话数据 */
    public void setCurrentSession(ReplaySession session) {
        this.currentSession = session;
    }
    /** 获取计分板标题文本 */
    private String title(Player viewer) {
        if (editMode) {
            return Lang.t(viewer, "§e§l回放系统§c§l编辑模式", "§e§lReplay§c§l Editing");
        }
        return Lang.t(viewer, "§e§l回放系统", "§e§lReplay");
    }
    /** 设置编辑模式并刷新显示 */
    public void setEditMode(boolean editMode) {
        this.editMode = editMode;
        for (Map.Entry<UUID, Scoreboard> entry : playerScoreboards.entrySet()) {
            Player owner = Bukkit.getPlayer(entry.getKey());
            if (owner != null && owner.isOnline()) {
                Objective objective = entry.getValue().getObjective(OBJECTIVE_NAME);
                if (objective != null) {
                    objective.setDisplayName(title(owner));
                }
            }
        }
        lastScoreboardContent.clear();
        lastUpdateTimes.clear();
        for (Map.Entry<UUID, Scoreboard> entry : playerScoreboards.entrySet()) {
            Player owner = Bukkit.getPlayer(entry.getKey());
            if (owner != null && owner.isOnline()) {
                updateScoreboard(owner);
            }
        }
    }
    /** 判断是否处于编辑模式 */
    public boolean isEditMode() {
        return editMode;
    }
    /** 为观众创建回放计分板 */
    public void createScoreboard(Player viewer, ReplaySession session) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = scoreboard.registerNewObjective(OBJECTIVE_NAME, "dummy");
        objective.setDisplayName(title(viewer));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        Team spectatorTeam = scoreboard.registerNewTeam(SPECTATOR_TEAM_NAME);
        spectatorTeam.setPrefix(getSpectatorTeamPrefix(viewer));
        for (String name : viewerNames) {
            forceEntryToTeam(scoreboard, spectatorTeam, name);
        }
        forceEntryToTeam(scoreboard, spectatorTeam, viewer.getName());
        playerScoreboards.put(viewer.getUniqueId(), scoreboard);
        playerKills.put(viewer.getUniqueId(), new HashMap<>());
        playerDeaths.put(viewer.getUniqueId(), new HashMap<>());
        playerTeams.put(viewer.getUniqueId(), new HashMap<>());
        teamPrefixes.put(viewer.getUniqueId(), new HashMap<>());
        teamColors.put(viewer.getUniqueId(), new HashMap<>());
        for (Map.Entry<UUID, String> entry : session.getParticipantNames().entrySet()) {
            playerKills.get(viewer.getUniqueId()).put(entry.getKey(), 0);
            playerDeaths.get(viewer.getUniqueId()).put(entry.getKey(), 0);
            playerTeams.get(viewer.getUniqueId()).put(entry.getKey(), "§7无");
        }
        lastScoreboardContent.remove(viewer.getUniqueId());
        lastUpdateTimes.remove(viewer.getUniqueId());
        updateScoreboard(viewer);
        viewer.setScoreboard(scoreboard);
    }
    /** 同步所有观众到观众队伍 */
    public void syncViewerTeam(java.util.Set<String> names) {
        viewerNames.clear();
        viewerNames.addAll(names);
        for (Map.Entry<UUID, Scoreboard> entry : playerScoreboards.entrySet()) {
            Scoreboard sb = entry.getValue();
            Team team = sb.getTeam(SPECTATOR_TEAM_NAME);
            Player owner = Bukkit.getPlayer(entry.getKey());
            if (team == null) {
                team = sb.registerNewTeam(SPECTATOR_TEAM_NAME);
            }
            if (owner != null && owner.isOnline()) {
                team.setPrefix(getSpectatorTeamPrefix(owner));
            } else {
                team.setPrefix(SPECTATOR_TEAM_PREFIX);
            }
            String ownerName = owner != null ? owner.getName() : null;
            for (String existing : new java.util.ArrayList<>(team.getEntries())) {
                if (!viewerNames.contains(existing) && (ownerName == null || !ownerName.equals(existing))) {
                    team.removeEntry(existing);
                }
            }
            for (String name : viewerNames) {
                forceEntryToTeam(sb, team, name);
            }
            if (owner != null && owner.isOnline()) {
                forceEntryToTeam(sb, team, owner.getName());
            }
        }
    }
    /** 强制将条目移入指定队伍 */
    private void forceEntryToTeam(Scoreboard scoreboard, Team targetTeam, String entry) {
        if (entry == null || entry.isEmpty()) {
            return;
        }
        for (Team t : scoreboard.getTeams()) {
            if (t == targetTeam) {
                continue;
            }
            if (t.hasEntry(entry)) {
                try {
                    t.removeEntry(entry);
                } catch (Exception ignored) {
                }
            }
        }
        if (!targetTeam.hasEntry(entry)) {
            try {
                targetTeam.addEntry(entry);
            } catch (Exception ignored) {
            }
        }
    }
    /** 显示回放加载中的计分板 */
    public static void showLoadingScoreboard(Player viewer, String footer) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = scoreboard.registerNewObjective(OBJECTIVE_NAME, "dummy");
        objective.setDisplayName(Lang.t(viewer, "§e回放系统", "§eReplay"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        boolean en = Lang.isEnglish(viewer);
        String loadingText = en ? "§eLoading replay..." : "§e正在加载回放...";
        objective.getScore("§r").setScore(4);
        objective.getScore(loadingText).setScore(3);
        objective.getScore("§0").setScore(2);
        if (footer != null && !footer.isEmpty()) {
            objective.getScore(footer).setScore(1);
        }
        viewer.setScoreboard(scoreboard);
    }
    /** 移除加载计分板并恢复默认 */
    public static void removeLoadingScoreboard(Player viewer) {
        Scoreboard mainScoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        viewer.setScoreboard(mainScoreboard);
    }
    /** 刷新观众计分板的显示内容 */
    public void updateScoreboard(Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        Scoreboard scoreboard = playerScoreboards.get(viewerId);
        if (scoreboard == null) {
            return;
        }
        Objective objective = scoreboard.getObjective(OBJECTIVE_NAME);
        if (objective == null) {
            return;
        }
        objective.setDisplayName(title(viewer));
        long now = System.currentTimeMillis();
        Long lastUpdate = lastUpdateTimes.get(viewerId);
        if (lastUpdate != null && now - lastUpdate < UPDATE_INTERVAL_MS) {
            return;
        }
        StringBuilder contentBuilder = new StringBuilder();
        int line = 15;
        Map<String, Integer> entriesToSet = new HashMap<>();
        String todayStr = new java.text.SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date());
        entriesToSet.put("§7" + todayStr + "§8  replay", line--);
        if (currentSession != null && currentSession.getMetadata() != null) {
            ReplayMetadata metadata = currentSession.getMetadata();
            boolean en = viewer != null && Lang.isEnglish(viewer);
            String mini = MiniCode.generateFromMetadata(metadata);
            entriesToSet.put(en ? "§7From " + mini : "§7从" + mini + "进行回放", line--);
            String replayDate = new java.text.SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date(metadata.getStartTime()));
            entriesToSet.put(en ? "§fDate: §a" + replayDate : "§f日期: §a" + replayDate, line--);
            String replayTime = new java.text.SimpleDateFormat("HH:mm").format(new java.util.Date(metadata.getStartTime()));
            entriesToSet.put(en ? "§fTime: §a" + replayTime + " (UTC+8)" : "§f时间: §a" + replayTime + " (UTC+8)", line--);
            entriesToSet.put("§r", line--);
            String gameName;
            if (plugin.getGlobalGameConfig() != null) {
                GameInfo gameInfo = plugin.getGlobalGameConfig().getGameInfo(metadata);
                if (gameInfo != null) {
                    gameName = en ? gameInfo.getEnglishName() : gameInfo.getDisplayName();
                } else {
                    gameName = metadata.getDisplayName();
                }
            } else {
                gameName = metadata.getDisplayName();
            }
            if (gameName == null || gameName.isEmpty()) {
                gameName = metadata.getName();
            }
            if (gameName == null || gameName.isEmpty()) {
                gameName = en ? "Unknown" : "未知";
            }
            entriesToSet.put(en ? "§fGame: §a" + gameName : "§f游戏: §a" + gameName, line--);
            String modeName = metadata.getModeName();
            String kitName = metadata.getKitName();
            String modeDisplay;
            if (kitName != null && !kitName.isEmpty()) {
                if (modeName != null && !modeName.isEmpty()) {
                    modeDisplay = kitName + "[" + modeName + "]";
                } else {
                    modeDisplay = kitName;
                }
            } else if (modeName != null && !modeName.isEmpty()) {
                modeDisplay = "[" + modeName + "]";
            } else {
                modeDisplay = "-";
            }
            entriesToSet.put(en ? "§fMode: §a" + modeDisplay : "§f模式: §a" + modeDisplay, line--);
            String versus = metadata.getVersusName();
            if (versus != null && !versus.isEmpty() && versus.contains(" vs ")) {
                String formattedDuel = formatVersusLine(versus);
                entriesToSet.put(en ? "§fDuel: " + formattedDuel : "§f对决: " + formattedDuel, line--);
            }
            entriesToSet.put("§0", line--);
            String mapName = metadata.getMapName();
            if (mapName == null || mapName.isEmpty()) {
                mapName = metadata.getWorldName();
            }
            if (mapName == null || mapName.isEmpty()) {
                mapName = en ? "Unknown" : "未知";
            }
            entriesToSet.put(en ? "§fMap: §a" + mapName : "§f地图: §a" + mapName, line--);
        } else {
            boolean fallbackEn = viewer != null && Lang.isEnglish(viewer);
            entriesToSet.put(fallbackEn ? "§7From replay" : "§7从replay进行回放", line--);
        }
        String endText = plugin.getPluginConfig() != null ? plugin.getPluginConfig().getScoreboardFooter() : "";
        if (endText != null && !endText.isEmpty()) {
            int maxWidth = 0;
            for (String key : entriesToSet.keySet()) {
                maxWidth = Math.max(maxWidth, displayWidth(key));
            }
            int pad = Math.max(0, (maxWidth - displayWidth(endText)) / 2);
            char[] padSpaces = new char[pad];
            java.util.Arrays.fill(padSpaces, ' ');
            entriesToSet.put(new String(padSpaces) + endText, line--);
        }
        for (Map.Entry<String, Integer> entry : entriesToSet.entrySet()) {
            contentBuilder.append(entry.getKey()).append(":").append(entry.getValue()).append(";");
        }
        String newContent = contentBuilder.toString();
        String oldContent = lastScoreboardContent.get(viewerId);
        if (newContent.equals(oldContent)) {
            return;
        }
        for (String entry : scoreboard.getEntries()) {
            scoreboard.resetScores(entry);
        }
        for (Map.Entry<String, Integer> entry : entriesToSet.entrySet()) {
            objective.getScore(entry.getKey()).setScore(entry.getValue());
        }
        lastScoreboardContent.put(viewerId, newContent);
        lastUpdateTimes.put(viewerId, now);
    }
    /** 强制刷新观众计分板 */
    public void forceRefresh(Player viewer) {
        if (viewer == null || !viewer.isOnline()) {
            return;
        }
        UUID viewerId = viewer.getUniqueId();
        lastScoreboardContent.remove(viewerId);
        lastUpdateTimes.remove(viewerId);
        Scoreboard scoreboard = playerScoreboards.get(viewerId);
        if (scoreboard == null) {
            if (currentSession == null) {
                return;
            }
            createScoreboard(viewer, currentSession);
            return;
        }
        updateScoreboard(viewer);
        viewer.setScoreboard(scoreboard);
    }
    /** 按观众语言刷新计分板文本 */
    public void refreshLanguage(Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        Scoreboard scoreboard = playerScoreboards.get(viewerId);
        if (scoreboard == null) {
            return;
        }
        Objective objective = scoreboard.getObjective(OBJECTIVE_NAME);
        if (objective != null) {
            objective.setDisplayName(title(viewer));
        }
        Team spectatorTeam = scoreboard.getTeam(SPECTATOR_TEAM_NAME);
        if (spectatorTeam != null) {
            spectatorTeam.setPrefix(getSpectatorTeamPrefix(viewer));
        }
        lastScoreboardContent.remove(viewerId);
        lastUpdateTimes.remove(viewerId);
        updateScoreboard(viewer);
    }
    /** 更新玩家的击杀死亡统计 */
    public void updatePlayerStats(Player viewer, UUID playerId, int kills, int deaths) {
        UUID viewerId = viewer.getUniqueId();
        playerKills.computeIfAbsent(viewerId, k -> new HashMap<>()).put(playerId, kills);
        playerDeaths.computeIfAbsent(viewerId, k -> new HashMap<>()).put(playerId, deaths);
        updateScoreboard(viewer);
    }
    /** 更新玩家所属的队伍名称 */
    public void updatePlayerTeam(Player viewer, UUID playerId, String team) {
        UUID viewerId = viewer.getUniqueId();
        playerTeams.computeIfAbsent(viewerId, k -> new HashMap<>()).put(playerId, team);
        updateScoreboard(viewer);
    }
    /** 更新玩家队伍及前缀颜色 */
    public void updatePlayerTeam(Player viewer, UUID playerId, String team, String prefix, ChatColor color) {
        UUID viewerId = viewer.getUniqueId();
        playerTeams.computeIfAbsent(viewerId, k -> new HashMap<>()).put(playerId, team);
        teamPrefixes.computeIfAbsent(viewerId, k -> new HashMap<>()).put(team, prefix);
        teamColors.computeIfAbsent(viewerId, k -> new HashMap<>()).put(team, color);
        updateScoreboard(viewer);
        String playerName = "Unknown";
        if (currentSession != null && currentSession.getParticipantNames() != null) {
            playerName = currentSession.getParticipantNames().getOrDefault(playerId, "Unknown");
        }
        String entryName = NPCManager.buildGameProfileName(playerName);
        String teamName = team;
        if (teamName.length() > 16) {
            teamName = teamName.substring(0, 16);
        }
        String teamPrefix = prefix;
        if (teamPrefix != null && teamPrefix.length() > 16) {
            teamPrefix = teamPrefix.substring(0, 16);
        }
        Scoreboard scoreboard = playerScoreboards.get(viewerId);
        if (scoreboard != null) {
            Team npcTeam = scoreboard.getTeam(teamName);
            if (npcTeam == null) {
                npcTeam = scoreboard.registerNewTeam(teamName);
            }
            npcTeam.setPrefix(teamPrefix);
            npcTeam.setColor(color);
            forceEntryToTeam(scoreboard, npcTeam, entryName);
        }
    }
    /** 为玩家增加一次击杀数 */
    public void addKill(Player viewer, UUID playerId) {
        UUID viewerId = viewer.getUniqueId();
        int currentKills = playerKills.computeIfAbsent(viewerId, k -> new HashMap<>()).getOrDefault(playerId, 0);
        playerKills.get(viewerId).put(playerId, currentKills + 1);
        updateScoreboard(viewer);
    }
    /** 为玩家增加一次死亡数 */
    public void addDeath(Player viewer, UUID playerId) {
        UUID viewerId = viewer.getUniqueId();
        int currentDeaths = playerDeaths.computeIfAbsent(viewerId, k -> new HashMap<>()).getOrDefault(playerId, 0);
        playerDeaths.get(viewerId).put(playerId, currentDeaths + 1);
        updateScoreboard(viewer);
    }
    /** 移除观众计分板并恢复默认 */
    public void removeScoreboard(Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        viewerNames.remove(viewer.getName());
        playerScoreboards.remove(viewerId);
        playerKills.remove(viewerId);
        playerDeaths.remove(viewerId);
        playerTeams.remove(viewerId);
        teamPrefixes.remove(viewerId);
        teamColors.remove(viewerId);
        Scoreboard mainScoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        viewer.setScoreboard(mainScoreboard);
    }
    /** 重置观众计分板的统计数据 */
    public void resetScoreboard(Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        playerKills.put(viewerId, new HashMap<>());
        playerDeaths.put(viewerId, new HashMap<>());
        playerTeams.put(viewerId, new HashMap<>());
        teamPrefixes.put(viewerId, new HashMap<>());
        teamColors.put(viewerId, new HashMap<>());
        if (currentSession != null) {
            for (Map.Entry<UUID, String> entry : currentSession.getParticipantNames().entrySet()) {
                playerKills.get(viewerId).put(entry.getKey(), 0);
                playerDeaths.get(viewerId).put(entry.getKey(), 0);
                playerTeams.get(viewerId).put(entry.getKey(), "§7无");
            }
        }
        updateScoreboard(viewer);
    }
    /** 清理所有观众的计分板数据 */
    public void cleanup() {
        for (UUID viewerId : playerScoreboards.keySet()) {
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer != null && viewer.isOnline()) {
                removeScoreboard(viewer);
            }
        }
        playerScoreboards.clear();
        playerKills.clear();
        playerDeaths.clear();
        playerTeams.clear();
        teamPrefixes.clear();
        teamColors.clear();
    }
    /** 格式化玩家统计的显示行 */
    private String formatPlayerLine(String playerName, String teamPrefix, ChatColor teamColor, int kills, int deaths) {
        String displayPrefix = teamPrefix != null && !teamPrefix.isEmpty() ? teamPrefix : "";
        String entry = String.format("%s%s%s §8| §c%d §8| §e%d",
                teamColor.toString(), displayPrefix, playerName,
                kills, deaths);
        if (entry.length() > 40) {
            entry = entry.substring(0, 40);
        }
        return entry;
    }
    /** 计算文本的显示像素宽度 */
    private static int displayWidth(String text) {
        String clean = text.replaceAll("§.", "");
        int width = 0;
        for (int i = 0; i < clean.length(); i++) {
            width += clean.charAt(i) > 0x7F ? 2 : 1;
        }
        return width;
    }
    /** 格式化对决显示行（绿红交替） */
    private String formatVersusLine(String displayName) {
        if (displayName == null || !displayName.contains(" vs ")) {
            return displayName;
        }
        String[] names = displayName.split(" vs ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            if (names[i] == null || names[i].trim().isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("§7 vs ");
            }
            sb.append(i % 2 == 0 ? "§a" : "§c").append(names[i].trim());
        }
        return sb.length() > 0 ? sb.toString() : displayName;
    }
    /** 判断观众是否已有计分板 */
    public boolean hasScoreboard(Player viewer) {
        return playerScoreboards.containsKey(viewer.getUniqueId());
    }
    /** 将玩家加入主计分板观众队 */
    public void addPlayerToSpectatorTeam(Player player) {
        Team mainTeam = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(SPECTATOR_TEAM_NAME);
        if (mainTeam == null) {
            mainTeam = Bukkit.getScoreboardManager().getMainScoreboard().registerNewTeam(SPECTATOR_TEAM_NAME);
            mainTeam.setDisplayName(SPECTATOR_TEAM_DISPLAY_NAME);
            mainTeam.setPrefix(SPECTATOR_TEAM_PREFIX);
            mainTeam.setAllowFriendlyFire(false);
            mainTeam.setCanSeeFriendlyInvisibles(false);
        }
        if (!mainTeam.hasPlayer(player)) {
            mainTeam.addPlayer(player);
        }
    }
    /** 将玩家移出主计分板观众队 */
    public void removePlayerFromSpectatorTeam(Player player) {
        Team team = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(SPECTATOR_TEAM_NAME);
        if (team != null && team.hasPlayer(player)) {
            team.removePlayer(player);
        }
    }
}