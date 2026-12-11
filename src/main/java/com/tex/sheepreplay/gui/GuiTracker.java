package com.tex.sheepreplay.gui;
import org.bukkit.entity.Player;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class GuiTracker {
    public static final String REPLAY_LIST = "replay_list";
    public static final String SHARE = "share";
    public static final String MORE_MAIN = "more_main";
    public static final String MORE_SETTINGS = "more_settings";
    public static final String PLAYER_LIST = "player_list";
    public static final String EDIT_SEGMENTS = "edit_segments";
    public static final String EDIT_SEGMENT_ACTION = "edit_segment_action";
    public static final String EDIT_SAVE_CHOICE = "edit_save_choice";
    public static final String EDIT_RIGHT_CLICK = "edit_right_click";
    public static final String INVENTORY_VIEW = "inventory_view";
    private static final Map<UUID, String> current = new ConcurrentHashMap<>();
    public static void open(Player player, String key) {
        if (player == null) {
            return;
        }
        current.put(player.getUniqueId(), key);
    }
    public static String get(Player player) {
        if (player == null) {
            return null;
        }
        return current.get(player.getUniqueId());
    }
    public static boolean is(Player player, String key) {
        return key != null && key.equals(get(player));
    }
    public static boolean isAny(Player player, String... keys) {
        String cur = get(player);
        if (cur == null) {
            return false;
        }
        for (String key : keys) {
            if (key.equals(cur)) {
                return true;
            }
        }
        return false;
    }
    public static void clear(Player player) {
        if (player != null) {
            current.remove(player.getUniqueId());
        }
    }
}
