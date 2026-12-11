package com.tex.sheepreplay.editing;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.util.AnvilGUI;
import com.tex.sheepreplay.util.Lang;
import java.io.File;
public class RemarkManager {
    private final SheepReplay plugin;
    private final File file;
    private final YamlConfiguration config;
    public RemarkManager(SheepReplay plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "remarks.yml");
        this.config = YamlConfiguration.loadConfiguration(file);
    }
    public void saveRemark(String replayName, String remark) {
        if (replayName == null) {
            return;
        }
        if (remark == null || remark.trim().isEmpty()) {
            config.set(replayName, null);
        } else {
            config.set(replayName, remark.trim());
        }
        save();
    }
    public String getRemark(String replayName) {
        if (replayName == null) {
            return null;
        }
        String v = config.getString(replayName, null);
        if (v == null || v.trim().isEmpty()) {
            return null;
        }
        return v.trim();
    }
    private void save() {
        try {
            config.save(file);
        } catch (Exception e) {
            plugin.getLogger().warning("保存备注失败: " + e.getMessage());
        }
    }
    public void openModifyRemarkGUI(Player player, String replayName) {
        if (replayName == null) {
            player.sendMessage(Lang.t(player, "§c无法修改该回放的备注", "§cCannot modify the note of this replay"));
            return;
        }
        String current = getRemark(replayName);
        String hint;
        if (current == null || current.isEmpty()) {
            hint = Lang.t(player, "备注(1-10字): ", "Note(1-10): ");
        } else {
            hint = Lang.t(player, "当前: §e" + current + "§r，输入新备注(1-10字): ",
                    "Current: §e" + current + "§r, new note (1-10): ");
        }
        AnvilGUI gui = AnvilGUI.open(plugin, player, hint, text -> {
            String remark = cleanRemark(text, hint);
            if (remark == null || remark.isEmpty()) {
                player.sendMessage(Lang.t(player, "§c已取消修改备注", "§cNote change cancelled"));
                return;
            }
            if (remark.length() > 10) {
                player.sendMessage(Lang.t(player, "§c备注过长(限1-10字)", "§cNote too long (max 10)"));
                return;
            }
            saveRemark(replayName, remark);
            player.sendMessage(Lang.t(player, "§a备注已更新: §e" + remark, "§aNote updated: §e" + remark));
        });
        if (gui == null) {
            player.sendMessage(Lang.t(player, "§c备注修改失败(铁砧不可用)", "§cFailed to modify note (anvil unavailable)"));
        }
    }
    private String cleanRemark(String text, String hint) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        String cleanText = org.bukkit.ChatColor.stripColor(t);
        if (hint != null && !hint.isEmpty()) {
            String cleanHint = org.bukkit.ChatColor.stripColor(hint);
            if (cleanText.startsWith(cleanHint)) {
                cleanText = cleanText.substring(cleanHint.length());
            }
        }
        String remark = cleanText.trim();
        return remark.isEmpty() ? null : remark;
    }
    public void reload() {
        try {
            config.load(file);
        } catch (Exception e) {
            plugin.getLogger().warning("加载备注失败: " + e.getMessage());
        }
    }
}