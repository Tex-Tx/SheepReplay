package com.tex.sheepreplay.replay;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import com.comphenix.protocol.wrappers.WrappedSignedProperty;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
/** 从 Mojang 接口获取玩家皮肤数据 */
public class SkinFetcher {
    private static final String UUID_API = "https://api.mojang.com/users/profiles/minecraft/%s";
    private static final String PROFILE_API =
            "https://sessionserver.mojang.com/session/minecraft/profile/%s?unsigned=false";
    private static final Pattern UUID_PATTERN = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F]{32})\"");
    private static final Pattern TEXTURES_VALUE_PATTERN =
            Pattern.compile("\"name\"\\s*:\\s*\"textures\"\\s*,\\s*\"value\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern SIGNATURE_PATTERN =
            Pattern.compile("\"signature\"\\s*:\\s*\"([^\"]+)\"");
    private static final Map<String, String[]> cache = new ConcurrentHashMap<>();
    /** 私有构造方法防止实例化 */
    private SkinFetcher() {
    }
    /** 从在线玩家获取皮肤数据 */
    public static String[] fetchSkinFromOnline(String playerName) {
        try {
            Player player = Bukkit.getPlayerExact(playerName);
            if (player == null) {
                return null;
            }
            WrappedGameProfile profile = WrappedGameProfile.fromPlayer(player);
            for (WrappedSignedProperty property : profile.getProperties().get("textures")) {
                if (property.getValue() != null && !property.getValue().isEmpty()) {
                    return new String[]{property.getValue(), property.getSignature()};
                }
            }
        } catch (Exception e) {
        }
        return null;
    }
    /** 异步获取玩家皮肤并缓存 */
    public static CompletableFuture<String[]> fetchSkin(String playerName) {
        String[] cached = cache.get(playerName);
        if (cached != null) {
            return CompletableFuture.completedFuture(cached);
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                String uuid = fetchUuid(playerName);
                if (uuid == null) {
                    return null;
                }
                String profileJson = httpGet(String.format(PROFILE_API, uuid));
                if (profileJson == null) {
                    return null;
                }
                Matcher valueMatcher = TEXTURES_VALUE_PATTERN.matcher(profileJson);
                if (!valueMatcher.find()) {
                    return null;
                }
                String value = valueMatcher.group(1);
                String signature = null;
                Matcher sigMatcher = SIGNATURE_PATTERN.matcher(profileJson);
                if (sigMatcher.find()) {
                    signature = sigMatcher.group(1);
                }
                String[] result = new String[]{value, signature};
                cache.put(playerName, result);
                return result;
            } catch (Exception e) {
                return null;
            }
        });
    }
    /** 通过玩家名查询其 UUID */
    private static String fetchUuid(String playerName) throws Exception {
        String json = httpGet(String.format(UUID_API, playerName));
        if (json == null) {
            return null;
        }
        Matcher matcher = UUID_PATTERN.matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }
    /** 发送 HTTP GET 请求并返回内容 */
    private static String httpGet(String urlString) throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(urlString);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(3000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", "SheepReplay/3.0");
            if (connection.getResponseCode() != 200) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
            }
            return sb.toString();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
