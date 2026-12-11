package com.tex.sheepreplay.util;
import com.tex.sheepreplay.GlobalGameConfig;
import com.tex.sheepreplay.model.ReplayMetadata;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
/** 生成游戏与地图的迷你识别码 */
public class MiniCode {
    private static final String CHARSET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int CODE_LENGTH = 4;
    /** 根据游戏码和地图名生成识别码 */
    public static String generate(String gameCode, String mapName) {
        String input = (gameCode == null ? "" : gameCode) + "|" + (mapName == null ? "" : mapName);
        byte[] digest;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            digest = input.getBytes(StandardCharsets.UTF_8);
        }
        StringBuilder sb = new StringBuilder("mini");
        for (int i = 0; i < CODE_LENGTH; i++) {
            int b = digest[i] & 0xFF;
            sb.append(CHARSET.charAt(b % CHARSET.length()));
        }
        return sb.toString();
    }
    /** 从回放元数据生成识别码 */
    public static String generateFromMetadata(ReplayMetadata metadata) {
        if (metadata == null) {
            return "mini0000";
        }
        String gameCode = GlobalGameConfig.resolveGameCode(metadata);
        String mapName = metadata.getMapName();
        if (mapName == null || mapName.isEmpty()) {
            mapName = metadata.getWorldName();
        }
        return generate(gameCode, mapName);
    }
}
