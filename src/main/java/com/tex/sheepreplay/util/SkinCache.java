package com.tex.sheepreplay.util;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
/** 缓存玩家皮肤纹理数据 */
public class SkinCache {
    private final Map<UUID, String[]> cache = new ConcurrentHashMap<>();
    /** 后台线程批量预载皮肤数据 */
    public void preload(Collection<UUID> uuids) {
        if (uuids == null || uuids.isEmpty()) {
            return;
        }
        final List<UUID> toFetch = new ArrayList<>();
        for (UUID uuid : uuids) {
            if (uuid != null && !cache.containsKey(uuid)) {
                toFetch.add(uuid);
            }
        }
        if (toFetch.isEmpty()) {
            return;
        }
        Thread thread = new Thread(() -> {
            for (UUID uuid : toFetch) {
                try {
                    String[] skin = fetchFromMojang(uuid);
                    if (skin != null) {
                        cache.put(uuid, skin);
                    }
                } catch (Throwable ignored) {
                }
            }
        }, "SheepReplay-SkinPreload");
        thread.setDaemon(true);
        thread.start();
    }
    /** 从 Mojang 接口获取皮肤数据 */
    public String[] fetchFromMojang(UUID uuid) {
        HttpURLConnection conn = null;
        try {
            String id = uuid.toString().replace("-", "");
            URL url = new URL("https://sessionserver.mojang.com/session/minecraft/profile/" + id + "?unsigned=false");
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestProperty("User-Agent", "SheepReplay");
            if (conn.getResponseCode() != 200) {
                return null;
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            return parseSkin(sb.toString());
        } catch (Throwable t) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
    /** 解析 JSON 中的皮肤数据 */
    private String[] parseSkin(String json) {
        try {
            int texIdx = json.indexOf("\"name\":\"textures\"");
            if (texIdx < 0) {
                return null;
            }
            int valIdx = json.indexOf("\"value\":\"", texIdx);
            if (valIdx < 0) {
                return null;
            }
            int valStart = valIdx + "\"value\":\"".length();
            int valEnd = json.indexOf("\"", valStart);
            if (valEnd < 0) {
                return null;
            }
            String texture = json.substring(valStart, valEnd);
            String signature = "";
            int sigIdx = json.indexOf("\"signature\":\"", valEnd);
            if (sigIdx >= 0) {
                int sigStart = sigIdx + "\"signature\":\"".length();
                int sigEnd = json.indexOf("\"", sigStart);
                if (sigEnd > 0) {
                    signature = json.substring(sigStart, sigEnd);
                }
            }
            return new String[]{texture, signature};
        } catch (Throwable t) {
            return null;
        }
    }
    /** 从缓存获取玩家皮肤数据 */
    public String[] get(UUID uuid) {
        return uuid == null ? null : cache.get(uuid);
    }
    /** 判断缓存中是否含有该皮肤 */
    public boolean has(UUID uuid) {
        return uuid != null && cache.containsKey(uuid);
    }
}
