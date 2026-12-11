package com.tex.sheepreplay.model;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
/** 记分板数据 */
public class ScoreboardData {
    private Map<String, Integer> teamScores;
    private Map<UUID, String> playerTeams;
    private Map<UUID, Integer> playerKills;
    private Map<UUID, Integer> playerDeaths;
    private Map<String, String> teamPrefixes;
    private Map<String, String> teamColors;
    /** 构造记分板数据 */
    public ScoreboardData() {
        this.teamScores = new HashMap<>();
        this.playerTeams = new HashMap<>();
        this.playerKills = new HashMap<>();
        this.playerDeaths = new HashMap<>();
        this.teamPrefixes = new HashMap<>();
        this.teamColors = new HashMap<>();
    }
    /** 获取队伍分数表 */
    public Map<String, Integer> getTeamScores() {
        return teamScores;
    }
    /** 设置队伍分数表 */
    public void setTeamScores(Map<String, Integer> teamScores) {
        this.teamScores = teamScores;
    }
    /** 获取玩家队伍表 */
    public Map<UUID, String> getPlayerTeams() {
        return playerTeams;
    }
    /** 设置玩家队伍表 */
    public void setPlayerTeams(Map<UUID, String> playerTeams) {
        this.playerTeams = playerTeams;
    }
    /** 获取玩家击杀表 */
    public Map<UUID, Integer> getPlayerKills() {
        return playerKills;
    }
    /** 设置玩家击杀表 */
    public void setPlayerKills(Map<UUID, Integer> playerKills) {
        this.playerKills = playerKills;
    }
    /** 获取玩家死亡表 */
    public Map<UUID, Integer> getPlayerDeaths() {
        return playerDeaths;
    }
    /** 设置玩家死亡表 */
    public void setPlayerDeaths(Map<UUID, Integer> playerDeaths) {
        this.playerDeaths = playerDeaths;
    }
    /** 获取队伍前缀表 */
    public Map<String, String> getTeamPrefixes() {
        return teamPrefixes;
    }
    /** 设置队伍前缀表 */
    public void setTeamPrefixes(Map<String, String> teamPrefixes) {
        this.teamPrefixes = teamPrefixes;
    }
    /** 获取队伍颜色表 */
    public Map<String, String> getTeamColors() {
        return teamColors;
    }
    /** 设置队伍颜色表 */
    public void setTeamColors(Map<String, String> teamColors) {
        this.teamColors = teamColors;
    }
    /** 添加队伍分数 */
    public void addTeamScore(String teamName, int score) {
        teamScores.put(teamName, score);
    }
    /** 添加玩家队伍映射 */
    public void addPlayerTeam(UUID playerId, String team) {
        playerTeams.put(playerId, team);
    }
    /** 玩家击杀数加一 */
    public void addPlayerKill(UUID playerId) {
        playerKills.put(playerId, playerKills.getOrDefault(playerId, 0) + 1);
    }
    /** 玩家死亡数加一 */
    public void addPlayerDeath(UUID playerId) {
        playerDeaths.put(playerId, playerDeaths.getOrDefault(playerId, 0) + 1);
    }
    /** 添加队伍前缀 */
    public void addTeamPrefix(String teamName, String prefix) {
        teamPrefixes.put(teamName, prefix);
    }
    /** 添加队伍颜色 */
    public void addTeamColor(String teamName, String color) {
        teamColors.put(teamName, color);
    }
}