package com.tex.sheepreplay.integration;
import org.bukkit.World;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import com.tex.sheepreplay.SheepReplay;
import java.lang.reflect.Method;
import java.util.UUID;

public class BedwarsRelEventListener {
    private final SheepReplay plugin;
    public BedwarsRelEventListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    public void registerEventListeners() {
        PluginManager pm = plugin.getServer().getPluginManager();
        Plugin bedwarsPlugin = pm.getPlugin("BedwarsRel");
        if (bedwarsPlugin == null) {
            bedwarsPlugin = pm.getPlugin("BedWars1058");
        }
        if (bedwarsPlugin == null) {
            bedwarsPlugin = pm.getPlugin("BedWars");
        }
        if (bedwarsPlugin == null) {
            bedwarsPlugin = pm.getPlugin("BedwarsPRO");
        }
        if (bedwarsPlugin == null || !bedwarsPlugin.isEnabled()) {
            plugin.getLogger().warning("未找到或未启用Bedwars插件，无法注册事件监听");
            return;
        }
        ClassLoader classLoader = bedwarsPlugin.getClass().getClassLoader();
        String[] eventPackages = {
            "io.github.bedwarsrel.events",
            "io.jmmym.bedwarspro.events",
            "com.tomkeuper.bedwars.api.events.gameplay",
            "com.andrei1058.bedwars.api.events.gameplay",
            "com.andrei1058.bedwars.events",
            "de.marcely.bedwars.api.event.arena",
            "org.screamingsandals.bedwars.api.events"
        };
        String[] startEventNames = {
            "BedwarsGameStartedEvent",
            "BedwarsGameStartEvent",
            "GameStartEvent",
            "ArenaStartEvent"
        };
        String[] endEventNames = {
            "BedwarsGameOverEvent",
            "BedwarsGameEndEvent",
            "GameEndEvent",
            "ArenaStopEvent"
        };
        String[] bedDestroyEventNames = {
            "BedwarsBedDestroyEvent",
            "BedDestroyEvent",
            "ArenaBedDestroyEvent",
            "TeamBedDestroyEvent"
        };
        Class<?> gameStartedEventClass = null;
        Class<?> gameOverEventClass = null;
        Class<?> bedDestroyEventClass = null;
        for (String pkg : eventPackages) {
            for (String eventName : startEventNames) {
                try {
                    gameStartedEventClass = classLoader.loadClass(pkg + "." + eventName);
                    break;
                } catch (ClassNotFoundException ignored) {}
            }
            if (gameStartedEventClass != null) break;
        }
        for (String pkg : eventPackages) {
            for (String eventName : endEventNames) {
                try {
                    gameOverEventClass = classLoader.loadClass(pkg + "." + eventName);
                    break;
                } catch (ClassNotFoundException ignored) {}
            }
            if (gameOverEventClass != null) break;
        }
        for (String pkg : eventPackages) {
            for (String eventName : bedDestroyEventNames) {
                try {
                    bedDestroyEventClass = classLoader.loadClass(pkg + "." + eventName);
                    break;
                } catch (ClassNotFoundException ignored) {}
            }
            if (bedDestroyEventClass != null) break;
        }
        if (gameStartedEventClass == null && gameOverEventClass == null && bedDestroyEventClass == null) {
            plugin.getLogger().warning("无法找到任何 Bedwars 事件类");
            return;
        }
        if (gameStartedEventClass != null) {
            pm.registerEvent((Class<? extends org.bukkit.event.Event>) gameStartedEventClass, new Listener() {}, EventPriority.NORMAL,
                    new GameStartedExecutor(plugin), plugin);
        }
        if (gameOverEventClass != null) {
            pm.registerEvent((Class<? extends org.bukkit.event.Event>) gameOverEventClass, new Listener() {}, EventPriority.NORMAL,
                    new GameOverExecutor(plugin), plugin);
        }
        if (bedDestroyEventClass != null) {
            pm.registerEvent((Class<? extends org.bukkit.event.Event>) bedDestroyEventClass, new Listener() {}, EventPriority.NORMAL,
                    new BedDestroyExecutor(plugin), plugin);
            plugin.getLogger().info("已注册 Bedwars 床破坏事件监听");
        }
    }
    public static class GameStartedExecutor implements EventExecutor {
        private final SheepReplay plugin;
        public GameStartedExecutor(SheepReplay plugin) {
            this.plugin = plugin;
        }
        @Override
        public void execute(Listener listener, org.bukkit.event.Event event) {
            try {
                Object game = getGameFromEvent(event);
                if (game == null) {
                    plugin.getLogger().warning("无法从事件获取游戏对象");
                    return;
                }
                String gameName = getGameName(game);
                World gameWorld = getGameWorld(game);
                if (gameWorld != null && plugin.getRecordingManager() != null) {
                    if (!plugin.getRecordingManager().isRecording(gameWorld)) {
                        plugin.getRecordingManager().startRecording(gameWorld, true, gameName);
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().warning("自动录制启动失败: " + e.getMessage());
            }
        }
    }
    public static class GameOverExecutor implements EventExecutor {
        private final SheepReplay plugin;
        public GameOverExecutor(SheepReplay plugin) {
            this.plugin = plugin;
        }
        @Override
        public void execute(Listener listener, org.bukkit.event.Event event) {
            try {
                Object game = getGameFromEvent(event);
                World gameWorld = game != null ? getGameWorld(game) : null;
                if (plugin.getRecordingManager() != null) {
                    if (gameWorld != null) {
                        plugin.getRecordingManager().stopRecording(gameWorld.getName());
                    } else {
                        plugin.getRecordingManager().stopRecording();
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().warning("自动录制停止失败: " + e.getMessage());
            }
        }
    }
    public static class BedDestroyExecutor implements EventExecutor {
        private final SheepReplay plugin;
        public BedDestroyExecutor(SheepReplay plugin) {
            this.plugin = plugin;
        }
        @Override
        public void execute(Listener listener, org.bukkit.event.Event event) {
            try {
                org.bukkit.Location bedLocation = getBedLocationFromEvent(event);
                org.bukkit.entity.Player player = getPlayerFromEvent(event);
                if (bedLocation == null) {
                    return;
                }
                World gameWorld = bedLocation.getWorld();
                if (gameWorld == null || !plugin.getRecordingManager().isRecording(gameWorld)) {
                    return;
                }
                int blockId = bedLocation.getBlock().getTypeId();
                int metadata = bedLocation.getBlock().getData();
                UUID playerId = player != null ? player.getUniqueId() : null;
                String playerName = player != null ? player.getName() : "unknown";
                plugin.getRecordingManager().recordBedDestroy(bedLocation.getBlockX(), bedLocation.getBlockY(), 
                        bedLocation.getBlockZ(), blockId, metadata, playerId, playerName);
                plugin.getLogger().info("记录床破坏事件: " + bedLocation.getBlockX() + "," + bedLocation.getBlockY() + "," + bedLocation.getBlockZ());
            } catch (Exception e) {
                plugin.getLogger().warning("记录床破坏事件失败: " + e.getMessage());
            }
        }
    }
    private static Object getGameFromEvent(Object event) {
        String[] methodNames = {"getGame", "getArena", "getBedWars"};
        for (String methodName : methodNames) {
            try {
                Method method = event.getClass().getMethod(methodName);
                Object result = method.invoke(event);
                if (result != null) {
                    return result;
                }
            } catch (Exception ignored) {}
        }
        return null;
    }
    private static String getGameName(Object game) {
        String[] methodNames = {"getName", "getDisplayName", "getArenaName"};
        for (String methodName : methodNames) {
            try {
                Method method = game.getClass().getMethod(methodName);
                Object result = method.invoke(game);
                if (result instanceof String) {
                    return (String) result;
                }
            } catch (Exception ignored) {}
        }
        return "bedwars";
    }
    private static World getGameWorld(Object game) {
        try {
            Method getWorldMethod = game.getClass().getMethod("getWorld");
            Object result = getWorldMethod.invoke(game);
            if (result instanceof World) {
                return (World) result;
            }
        } catch (Exception ignored) {}
        String[] locationMethodNames = {"getSpawnLocation", "getLoc1", "getLocation", "getFirstLocation"};
        for (String methodName : locationMethodNames) {
            try {
                Method method = game.getClass().getMethod(methodName);
                Object loc = method.invoke(game);
                if (loc != null) {
                    try {
                        Method getWorldMethod = loc.getClass().getMethod("getWorld");
                        Object result = getWorldMethod.invoke(loc);
                        if (result instanceof World) {
                            return (World) result;
                        }
                    } catch (Exception ignored2) {}
                }
            } catch (Exception ignored) {}
        }
        try {
            Method getRegionMethod = game.getClass().getMethod("getRegion");
            Object region = getRegionMethod.invoke(game);
            if (region != null) {
                Method getWorldMethod = region.getClass().getMethod("getWorld");
                Object result = getWorldMethod.invoke(region);
                if (result instanceof World) {
                    return (World) result;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }
    private static org.bukkit.Location getBedLocationFromEvent(Object event) {
        String[] methodNames = {"getBed", "getBedLocation", "getLocation", "getBlock"};
        for (String methodName : methodNames) {
            try {
                Method method = event.getClass().getMethod(methodName);
                Object result = method.invoke(event);
                if (result instanceof org.bukkit.Location) {
                    return (org.bukkit.Location) result;
                } else if (result instanceof org.bukkit.block.Block) {
                    return ((org.bukkit.block.Block) result).getLocation();
                } else if (result != null) {
                    try {
                        Method getLocationMethod = result.getClass().getMethod("getLocation");
                        Object loc = getLocationMethod.invoke(result);
                        if (loc instanceof org.bukkit.Location) {
                            return (org.bukkit.Location) loc;
                        }
                    } catch (Exception ignored) {}
                }
            } catch (Exception ignored) {}
        }
        return null;
    }
    private static org.bukkit.entity.Player getPlayerFromEvent(Object event) {
        String[] methodNames = {"getPlayer", "getDestroyer", "getDamager"};
        for (String methodName : methodNames) {
            try {
                Method method = event.getClass().getMethod(methodName);
                Object result = method.invoke(event);
                if (result instanceof org.bukkit.entity.Player) {
                    return (org.bukkit.entity.Player) result;
                }
            } catch (Exception ignored) {}
        }
        return null;
    }
}
