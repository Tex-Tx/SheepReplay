package com.tex.sheepreplay.integration;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
public class BedwarsRelProvider implements GameProvider {
    private final Plugin bedwarsRelPlugin;
    private Object gameManager;
    private Object currentGame;
    public BedwarsRelProvider(Plugin bedwarsRelPlugin) {
        this.bedwarsRelPlugin = bedwarsRelPlugin;
        initGameManager();
    }
    private void initGameManager() {
        try {
            Method getGameManagerMethod = bedwarsRelPlugin.getClass().getMethod("getGameManager");
            this.gameManager = getGameManagerMethod.invoke(bedwarsRelPlugin);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    private Object getCurrentGame() {
        if (gameManager == null) {
            return null;
        }
        try {
            Method getGamesMethod = gameManager.getClass().getMethod("getGames");
            List<?> games = (List<?>) getGamesMethod.invoke(gameManager);
            for (Object game : games) {
                try {
                    Method getStateMethod = game.getClass().getMethod("getState");
                    Object state = getStateMethod.invoke(game);
                    if (state != null) {
                        String stateName = state.toString();
                        if ("PLAYING".equalsIgnoreCase(stateName) || "RUNNING".equalsIgnoreCase(stateName)) {
                            return game;
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            if (!games.isEmpty()) {
                return games.get(0);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }
    @Override
    public String getGameName() {
        Object game = getCurrentGame();
        if (game == null) {
            return null;
        }
        try {
            Method getNameMethod = game.getClass().getMethod("getName");
            return (String) getNameMethod.invoke(game);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    @Override
    public World getGameWorld() {
        Object game = getCurrentGame();
        if (game == null) {
            return null;
        }
        try {
            Method getLoc1Method = game.getClass().getMethod("getLoc1");
            Object loc1 = getLoc1Method.invoke(game);
            if (loc1 != null) {
                Method getWorldMethod = loc1.getClass().getMethod("getWorld");
                return (World) getWorldMethod.invoke(loc1);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        try {
            Method getRegionMethod = game.getClass().getMethod("getRegion");
            Object region = getRegionMethod.invoke(game);
            if (region != null) {
                Method getWorldMethod = region.getClass().getMethod("getWorld");
                return (World) getWorldMethod.invoke(region);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }
    @Override
    @SuppressWarnings("unchecked")
    public List<Player> getPlayers() {
        Object game = getCurrentGame();
        if (game == null) {
            return new ArrayList<>(org.bukkit.Bukkit.getOnlinePlayers());
        }
        try {
            Method getPlayersMethod = game.getClass().getMethod("getPlayers");
            List<Player> players = (List<Player>) getPlayersMethod.invoke(game);
            return new ArrayList<>(players);
        } catch (Exception e) {
            e.printStackTrace();
            return new ArrayList<>(org.bukkit.Bukkit.getOnlinePlayers());
        }
    }
    @Override
    public boolean isGameActive() {
        Object game = getCurrentGame();
        if (game == null) {
            return false;
        }
        try {
            Method getStateMethod = game.getClass().getMethod("getState");
            Object state = getStateMethod.invoke(game);
            if (state != null) {
                String stateName = state.toString();
                return "PLAYING".equalsIgnoreCase(stateName) || "RUNNING".equalsIgnoreCase(stateName);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }
}