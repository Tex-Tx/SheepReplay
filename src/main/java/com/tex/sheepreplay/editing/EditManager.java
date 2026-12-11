package com.tex.sheepreplay.editing;
import com.tex.sheepreplay.model.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.gui.GuiTracker;
import com.tex.sheepreplay.replay.ReplayInstance;
import com.tex.sheepreplay.util.AnvilGUI;
import com.tex.sheepreplay.util.Lang;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
public class EditManager implements Listener {
    private final SheepReplay plugin;
    private final EditTempStorage tempStorage;
    private final Map<UUID, EditSession> sessions = new HashMap<>();
    private final Map<UUID, ReplayInstance> editInstances = new HashMap<>();
    private final Map<UUID, ReplayInstance> originalInstances = new HashMap<>();
    private final Map<UUID, BukkitTask> notifierTasks = new HashMap<>();
    public static final int EXIT_DISCARD = 0;
    public static final int EXIT_SAVE = 1;
    public EditManager(SheepReplay plugin) {
        this.plugin = plugin;
        this.tempStorage = new EditTempStorage(plugin.getStorageDir());
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    public EditTempStorage getTempStorage() {
        return tempStorage;
    }
    public boolean isEditing(Player player) {
        return player != null && isEditing(player.getUniqueId());
    }
    public boolean isEditing(UUID playerId) {
        return sessions.containsKey(playerId);
    }
    public EditSession getSession(UUID playerId) {
        return sessions.get(playerId);
    }
    public ReplayInstance getEditInstance(UUID playerId) {
        return editInstances.get(playerId);
    }
    public ReplayInstance getOriginalInstance(UUID playerId) {
        return originalInstances.get(playerId);
    }
    public boolean canEdit(Player player, ReplayInstance instance) {
        if (instance == null) {
            return false;
        }
        if (instance.isHost(player)) {
            return true;
        }
        ReplaySession session = instance.getCurrentSession();
        if (session == null) {
            return false;
        }
        if (session.getMetadata() != null && session.getMetadata().isParticipant(player.getUniqueId())) {
            return true;
        }
        return session.getParticipantNames() != null && session.getParticipantNames().containsKey(player.getUniqueId());
    }
    public void enterEdit(Player player, ReplayInstance original) {
        if (isEditing(player)) {
            player.sendMessage(Lang.t(player, "§c你已在编辑回放中!", "§cYou are already editing a replay!"));
            return;
        }
        if (original == null || !original.isViewer(player)) {
            player.sendMessage(Lang.t(player, "§c你不在该回放中，无法编辑!", "§cYou are not in this replay, cannot edit!"));
            return;
        }
        if (!canEdit(player, original)) {
            player.sendMessage(Lang.t(player, "§c只有回放归属者或参与录制的玩家才能编辑!",
                    "§cOnly the replay owner or participating players can edit!"));
            return;
        }
        ReplaySession source = original.getCurrentSession();
        if (source == null) {
            player.sendMessage(Lang.t(player, "§c回放数据无效，无法编辑!", "§cReplay data is invalid, cannot edit!"));
            return;
        }
        boolean alreadyEdited = (source.getMetadata() != null && source.getMetadata().isEdited())
                || source.getName().startsWith("Edit_");
        if (alreadyEdited) {
            player.sendMessage(Lang.t(player, "§c编辑后的回放不能二次编辑!", "§cEdited replays cannot be edited again!"));
            return;
        }
        UUID pid = player.getUniqueId();
        String sourceName = source.getName();
        EditSession session = new EditSession(pid, sourceName, source);
        sessions.put(pid, session);
        originalInstances.put(pid, original);
        try {
            String editWorldName = generateEditWorldName(original.getWorldName(), pid);
            String sourceWorldPath = source.getWorldSnapshot() != null ? source.getWorldSnapshot().getWorldPath() : null;
            String mapName = source.getMetadata() != null ? source.getMetadata().getMapName() : null;
            World editWorld = plugin.getWorldManager().createReplayWorld(editWorldName, sourceWorldPath, mapName);
            if (editWorld == null) {
                cleanupMaps(pid);
                player.sendMessage(Lang.t(player, "§c创建编辑世界失败!", "§cFailed to create edit world!"));
                return;
            }
            ReplayInstance editInstance = new ReplayInstance(plugin, editWorldName);
            editInstance.setReplayWorld(editWorld);
            plugin.getReplayManager().registerEditInstance(editInstance);
            if (!editInstance.startReplay(source)) {
                plugin.getReplayManager().destroyEditInstance(editInstance);
                cleanupMaps(pid);
                player.sendMessage(Lang.t(player, "§c编辑回放启动失败，数据损坏!", "§cFailed to start edit replay, data corrupted!"));
                return;
            }
            editInstance.setScoreboardEditMode(true);
            editInstance.setEditSegments(session.getSegments());
            editInstances.put(pid, editInstance);
            Location spawn = findSpawn(source, editWorld, player.getUniqueId());
            player.teleport(spawn);
            player.setAllowFlight(true);
            player.setFlying(true);
            editInstance.addViewer(player);
            plugin.getReplayManager().setPlayerToEditInstance(pid, editWorldName);
            editInstance.applyInitialFrame();
            plugin.getReplayControls().giveEditingControlItems(player);
            original.removeViewerSilently(player);
            final ReplayInstance fEdit = editInstance;
            fEdit.setScoreboardEditMode(true);
            fEdit.refreshScoreboardForViewer(player);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (isEditing(pid) && player.isOnline()) {
                    fEdit.refreshScoreboardForViewer(player);
                }
            }, 20L);
            startNotifier(pid, original, player);
            player.sendMessage(Lang.t(player, "§a已进入回放编辑模式!", "§aEntered replay edit mode!"));
            player.sendMessage(Lang.t(player, "§7使用右侧<裁剪>/<编辑片段>道具进行剪辑", "§7Use the Crop/Edit Segments items to cut"));
        } catch (Throwable t) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "进入编辑失败", t);
            ReplayInstance ins = editInstances.remove(pid);
            if (ins != null) {
                plugin.getReplayManager().destroyEditInstance(ins);
            }
            cleanupMaps(pid);
            player.sendMessage(Lang.t(player, "§c进入编辑失败!", "§cFailed to enter edit mode!"));
        }
    }
    private void startNotifier(UUID pid, ReplayInstance original, Player editor) {
        BukkitTask old = notifierTasks.remove(pid);
        if (old != null) {
            old.cancel();
        }
        BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            ReplayInstance orig = originalInstances.get(pid);
            if (orig == null) {
                return;
            }
            for (Player viewer : orig.getViewers().values()) {
                if (viewer.isOnline() && !viewer.getUniqueId().equals(pid)) {
                    viewer.sendTitle(Lang.t(viewer, "§e编辑者正在编辑回放...", "§eEditor is editing the replay..."),
                            Lang.t(viewer, "§7等待编辑完成后继续观看", "§7Waiting for the editor to finish"), 0, 60, 0);
                }
            }
        }, 0L, 60L);
        notifierTasks.put(pid, task);
    }
    private void stopNotifier(UUID pid) {
        BukkitTask task = notifierTasks.remove(pid);
        if (task != null) {
            task.cancel();
        }
    }
    public void exitEdit(Player player, boolean save, String remark) {
        UUID pid = player.getUniqueId();
        EditSession session = sessions.get(pid);
        ReplayInstance editInstance = editInstances.get(pid);
        ReplayInstance original = originalInstances.get(pid);
        if (!save || session == null) {
            returnToNormal(player, editInstance, original, pid);
            return;
        }
        final EditSession fSession = session;
        final ReplayInstance fEdit = editInstance;
        final ReplayInstance fOriginal = original;
        final String fCreatorName = player.getName();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean saved = false;
            String savedName = "Edit_" + fSession.getSourceReplayName();
            try {
                ReplaySession regenerated = fSession.regenerate();
                if (regenerated == null || regenerated.getTotalTicks() <= 0) {
                    saved = false;
                } else {
                    ReplaySession out = buildEditedReplay(fSession, regenerated, fCreatorName);
                    plugin.getStorageManager().saveReplay(out);
                    if (remark != null && !remark.isEmpty()) {
                        plugin.getRemarkManager().saveRemark(out.getName(), remark);
                    }
                    savedName = out.getName();
                    saved = true;
                }
            } catch (Throwable t) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "保存编辑回放失败", t);
            }
            final boolean fsaved = saved;
            final String fSavedName = savedName;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                player.sendMessage(fsaved
                        ? Lang.t(player, "§a已保存编辑后回放: §e" + fSavedName, "§aEdited replay saved: §e" + fSavedName)
                        : Lang.t(player, "§c保存编辑回放失败!", "§cFailed to save edited replay!"));
                returnToNormal(player, fEdit, fOriginal, pid);
            });
        });
    }
    private ReplaySession buildEditedReplay(EditSession session, ReplaySession regenerated, String creatorName) {
        String baseName = session.getSourceReplayName();
        String newName = "Edit_" + baseName;
        ReplaySession out = new ReplaySession(newName, regenerated.getCreatorId());
        out.setTickDataList(regenerated.getTickDataList());
        out.setWorldSnapshot(regenerated.getWorldSnapshot());
        out.setParticipantNames(regenerated.getParticipantNames());
        out.setStartTime(regenerated.getStartTime());
        out.setEndTime(regenerated.getEndTime());
        ReplayMetadata md = regenerated.getMetadata();
        ReplayMetadata mdOut = new ReplayMetadata(newName, md != null ? md.getCreatorId() : regenerated.getCreatorId(),
                md != null ? md.getCreatorName() : creatorName);
        if (md != null) {
            mdOut.setStartTime(md.getStartTime());
            mdOut.setEndTime(md.getEndTime());
            mdOut.setWorldName(md.getWorldName());
            mdOut.setGameMode(md.getGameMode());
            mdOut.setMapName(md.getMapName());
            mdOut.setParticipantCount(md.getParticipantCount());
            mdOut.setParticipantIds(md.getParticipantIds());
            mdOut.setDisplayName(md.getDisplayName());
            mdOut.setModeName(md.getModeName());
            mdOut.setNormalEnd(md.isNormalEnd());
            mdOut.setSourceReplayName(baseName);
        } else {
            mdOut.setSourceReplayName(baseName);
        }
        mdOut.setEdited(true);
        mdOut.setEditSegments(new java.util.ArrayList<>(session.getSegments()));
        mdOut.setTickCount(out.getTotalTicks());
        out.setMetadata(mdOut);
        return out;
    }
    private void returnToNormal(Player player, ReplayInstance editInstance, ReplayInstance original, UUID pid) {
        stopNotifier(pid);
        if (editInstance != null) {
            editInstance.removeViewer(player);
            plugin.getReplayManager().destroyEditInstance(editInstance);
        }
        cleanupMaps(pid);
        if (original != null && original.getReplayWorld() != null) {
            plugin.getReplayManager().restorePlayerInstance(pid, original.getWorldName());
            if (player.isOnline()) {
                player.teleport(original.getReplayWorld().getSpawnLocation());
                player.setAllowFlight(true);
                player.setFlying(true);
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    if (!player.isOnline() || !plugin.getReplayManager().isReplaying(player)) {
                        if (player.isOnline()) {
                            plugin.getReplayControls().exitReplay(player);
                        }
                        return;
                    }
                    if (!original.isViewer(player)) {
                        original.addViewer(player);
                    }
                    original.giveControlItems(player);
                    original.respawnNPCsForViewer(player);
                    original.applyInitialFrame();
                    original.teleportViewerToNPC(player);
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                        if (player.isOnline() && original.isViewer(player)) {
                            original.refreshScoreboardForViewer(player);
                        }
                    }, 5L);
                }, 3L);
            }
            for (Player viewer : original.getViewers().values()) {
                if (viewer.isOnline()) {
                    viewer.resetTitle();
                    viewer.sendMessage(Lang.t(viewer, "§a编辑者已返回", "§aThe editor has returned"));
                }
            }
        } else {
            plugin.getReplayManager().restorePlayerInstance(pid, null);
            if (player.isOnline()) {
                player.closeInventory();
                player.getInventory().clear();
                player.setAllowFlight(false);
                player.setFlying(false);
                World lobby = Bukkit.getWorld(plugin.getPluginConfig().getReturnWorld());
                if (lobby == null && !Bukkit.getWorlds().isEmpty()) {
                    lobby = Bukkit.getWorlds().get(0);
                }
                if (lobby != null) {
                    player.teleport(lobby.getSpawnLocation());
                }
                player.sendMessage(Lang.t(player, "§a已退出编辑（原回放已结束）",
                        "§aExited editing (original replay ended)"));
            }
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!isEditing(player)) {
            return;
        }
        UUID pid = player.getUniqueId();
        stopNotifier(pid);
        ReplayInstance editInstance = editInstances.remove(pid);
        ReplayInstance original = originalInstances.get(pid);
        if (original != null) {
            for (Player viewer : new java.util.ArrayList<>(original.getViewers().values())) {
                if (viewer.isOnline()) {
                    try {
                        plugin.getReplayControls().exitReplay(viewer);
                    } catch (Exception ignored) {
                    }
                } else {
                    original.removeViewerSilently(viewer);
                }
            }
        }
        if (editInstance != null) {
            plugin.getReplayManager().destroyEditInstance(editInstance);
        }
        plugin.getReplayManager().restorePlayerInstance(pid, null);
        cleanupMaps(pid);
        tempStorage.deleteTemp(pid);
    }
    private void cleanupMaps(UUID pid) {
        sessions.remove(pid);
        editInstances.remove(pid);
        originalInstances.remove(pid);
    }
    public void openSaveChoice(Player player) {
        if (!isEditing(player)) {
            player.closeInventory();
            return;
        }
        Inventory inv = Bukkit.createInventory(null, 9, Lang.t(player, "§6保存编辑", "§6Save Editing"));
        ItemStack saveItem = new ItemStack(Material.EMERALD);
        ItemMeta saveMeta = saveItem.getItemMeta();
        saveMeta.setDisplayName(Lang.t(player, "§a保存并退出", "§aSave & Exit"));
        saveMeta.setLore(Arrays.asList(
                Lang.t(player, "§7将编辑后的回放保存到回放目录", "§7Save edited replay to replay directory"),
                Lang.t(player, "§7文件名为 §eEdit_§7 前缀", "§7File named with §eEdit_§7 prefix")));
        saveItem.setItemMeta(saveMeta);
        inv.setItem(0, saveItem);
        ItemStack discardItem = new ItemStack(Material.BARRIER);
        ItemMeta discardMeta = discardItem.getItemMeta();
        discardMeta.setDisplayName(Lang.t(player, "§c不保存退出", "§cDiscard & Exit"));
        discardMeta.setLore(Arrays.asList(
                Lang.t(player, "§7放弃本次编辑，恢复原回放", "§7Discard edits and restore original replay")));
        discardItem.setItemMeta(discardMeta);
        inv.setItem(4, discardItem);
        ItemStack backItem = new ItemStack(Material.WOOD_DOOR);
        ItemMeta backMeta = backItem.getItemMeta();
        backMeta.setDisplayName(Lang.t(player, "§e返回编辑", "§eBack to Editing"));
        backMeta.setLore(Arrays.asList(
                Lang.t(player, "§7返回编辑模式", "§7Back to edit mode")));
        backItem.setItemMeta(backMeta);
        inv.setItem(8, backItem);
        GuiTracker.open(player, GuiTracker.EDIT_SAVE_CHOICE);
        player.openInventory(inv);
    }
    @EventHandler
    public void onSaveChoiceClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (!GuiTracker.is(player, GuiTracker.EDIT_SAVE_CHOICE)) {
            return;
        }
        String title = event.getView().getTitle();
        if (!Lang.t(player, "§6保存编辑", "§6Save Editing").equals(title)) {
            return;
        }
        event.setCancelled(true);
        switch (event.getSlot()) {
            case 8: 
                player.closeInventory();
                GuiTracker.clear(player);
                ReplayInstance editInstance = editInstances.get(player.getUniqueId());
                if (editInstance != null && player.isOnline()) {
                    plugin.getReplayControls().giveEditingControlItems(player);
                }
                break;
            case 0: { 
                player.closeInventory();
                GuiTracker.clear(player);
                openSaveRemarkInput(player);
                break;
            }
            case 4: 
                player.closeInventory();
                GuiTracker.clear(player);
                exitEdit(player, false, null);
                break;
            default:
                break;
        }
    }
    private void openSaveRemarkInput(Player player) {
        boolean en = Lang.isEnglish(player);
        String hint = en ? "Note(1-10): " : "备注(1-10字): ";
        AnvilGUI gui = AnvilGUI.open(plugin, player, hint,
                text -> {
                    String remark = stripRemarkPrefix(text, hint);
                    if (remark == null || remark.isEmpty()) {
                        exitEdit(player, true, null);
                    } else if (remark.length() > 10) {
                        player.sendMessage(Lang.t(player, "§c备注过长(限1-10字)，已按无备注保存",
                                "§cNote too long (max 10), saved without note"));
                        exitEdit(player, true, null);
                    } else {
                        exitEdit(player, true, remark);
                    }
                });
        if (gui == null) {
            exitEdit(player, true, null);
        }
    }
    private String stripRemarkPrefix(String text, String hint) {
        if (text == null) {
            return null;
        }
        String cleanText = org.bukkit.ChatColor.stripColor(text.trim());
        if (hint != null && !hint.isEmpty()) {
            String cleanHint = org.bukkit.ChatColor.stripColor(hint);
            if (cleanText.startsWith(cleanHint)) {
                cleanText = cleanText.substring(cleanHint.length());
            }
        }
        String remark = cleanText.trim();
        return remark.isEmpty() ? null : remark;
    }
    public boolean cut(Player player, ReplayInstance editInstance) {
        UUID pid = player.getUniqueId();
        EditSession session = sessions.get(pid);
        if (session == null) {
            return false;
        }
        int tick = Math.max(0, editInstance.getCurrentTick());
        if (tick <= 0 || tick >= session.getTotalTicks()) {
            player.sendMessage(Lang.t(player, "§c裁剪位置无效（请先开始播放）!",
                    "§cInvalid cut position (start playing first)!"));
            return false;
        }
        boolean ok = session.cut(tick);
        if (ok) {
            editInstance.setEditSegments(session.getSegments());
            player.sendMessage(Lang.t(player, "§a已在当前时间裁剪，共 " + session.getSegmentCount() + " 个片段",
                    "§aCut at current time, now " + session.getSegmentCount() + " segment(s)"));
        } else {
            player.sendMessage(Lang.t(player, "§c无法裁剪（片段需至少1秒，或已达片段边界/超过10片上限）",
                    "§cCannot cut (segment needs >=1s, or at boundary/exceeds 10 segments)"));
        }
        return ok;
    }
    private String generateEditWorldName(String baseWorldName, UUID pid) {
        String safe = (baseWorldName == null ? "replay" : baseWorldName).replaceAll("[^a-zA-Z0-9_-]", "_");
        String worldName = "edit_" + safe + "_" + (pid.toString().substring(0, 8));
        int counter = 2;
        while (Bukkit.getWorld(worldName) != null || plugin.getReplayManager().getInstances().containsKey(worldName)) {
            worldName = "edit_" + safe + "_" + (pid.toString().substring(0, 8)) + "_" + counter;
            counter++;
        }
        return worldName;
    }
    private Location findSpawn(ReplaySession session, World world, UUID editorId) {
        for (int i = 0; i < session.getTotalTicks(); i++) {
            TickData td = session.getTickData(i);
            if (td == null) {
                continue;
            }
            for (PlayerSnapshot snap : td.getPlayerSnapshots()) {
                if (snap.getPlayerId().equals(editorId)) {
                    return new Location(world, snap.getX(), snap.getY(), snap.getZ(), snap.getYaw(), snap.getPitch());
                }
            }
            if (!td.getPlayerSnapshots().isEmpty()) {
                PlayerSnapshot snap = td.getPlayerSnapshots().get(0);
                return new Location(world, snap.getX(), snap.getY(), snap.getZ(), snap.getYaw(), snap.getPitch());
            }
        }
        return new Location(world, 0, 100, 0);
    }
    public void setSegmentSpeeds(UUID pid, java.util.List<Double> speeds) {
        EditSession session = sessions.get(pid);
        if (session == null) {
            return;
        }
        for (int i = 0; i < session.getSegmentCount() && i < speeds.size(); i++) {
            session.setSegmentSpeed(i, speeds.get(i));
        }
        ReplayInstance editInstance = editInstances.get(pid);
        if (editInstance != null) {
            editInstance.setEditSegments(session.getSegments());
        }
    }
    public void setSegmentSpeed(UUID pid, int index, double speed) {
        EditSession session = sessions.get(pid);
        if (session == null) {
            return;
        }
        session.setSegmentSpeed(index, speed);
        ReplayInstance editInstance = editInstances.get(pid);
        if (editInstance != null) {
            editInstance.setEditSegments(session.getSegments());
        }
    }
    public void reorderSegments(UUID pid, java.util.List<Integer> newOrder) {
        EditSession session = sessions.get(pid);
        if (session == null || newOrder == null) {
            return;
        }
        session.reorder(newOrder);
        syncEditSegments(pid, session);
    }
    public void reorderSegmentsByLabels(UUID pid, java.util.List<Integer> labelOrder) {
        EditSession session = sessions.get(pid);
        if (session == null) {
            return;
        }
        if (session.reorderByLabels(labelOrder)) {
            syncEditSegments(pid, session);
        }
    }
    public void swapSegments(UUID pid, int i, int j) {
        EditSession session = sessions.get(pid);
        if (session == null) {
            return;
        }
        if (session.swapSegments(i, j)) {
            syncEditSegments(pid, session);
        }
    }
    public boolean undoEdit(UUID pid) {
        EditSession session = sessions.get(pid);
        if (session == null) {
            return false;
        }
        if (!session.undo()) {
            return false;
        }
        syncEditSegments(pid, session);
        return true;
    }
    private void syncEditSegments(UUID pid, EditSession session) {
        ReplayInstance editInstance = editInstances.get(pid);
        if (editInstance != null) {
            editInstance.setEditSegments(session.getSegments());
        }
    }
    public void deleteSegment(UUID pid, int index) {
        EditSession session = sessions.get(pid);
        if (session == null || !session.deleteSegment(index)) {
            return;
        }
        ReplayInstance editInstance = editInstances.get(pid);
        if (editInstance != null) {
            editInstance.setEditSegments(session.getSegments());
        }
    }
    public boolean applyUpdate(Player player) {
        UUID pid = player.getUniqueId();
        EditSession session = sessions.get(pid);
        ReplayInstance editInstance = editInstances.get(pid);
        if (session == null || editInstance == null) {
            return false;
        }
        final EditSession fSession = session;
        final ReplayInstance fEdit = editInstance;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            ReplaySession regenerated = null;
            boolean ok = false;
            try {
                regenerated = fSession.regenerate();
                if (regenerated != null && regenerated.getTotalTicks() > 0) {
                    tempStorage.saveTemp(regenerated, pid);
                    ok = true;
                }
            } catch (Throwable t) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "更新编辑回放失败", t);
                ok = false;
            }
            if (!ok || regenerated == null) {
                final boolean fOk = ok;
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) {
                        player.sendMessage(Lang.t(player, "§c更新失败，片段无效!", "§cUpdate failed, segments invalid!"));
                    }
                });
                return;
            }
            final ReplaySession fRegen = regenerated;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!player.isOnline() || !isEditing(pid)) {
                    return;
                }
                EditSession cur = sessions.get(pid);
                if (cur == null) {
                    return;
                }
                fEdit.setEditSegments(cur.getSegments());
                fEdit.reloadSessionForEdit(fRegen, player);
                player.sendMessage(Lang.t(player, "§a已按片段顺序更新回放并重载，可试看!",
                        "§aReplay updated by segment order and reloaded, preview now!"));
            });
        });
        return true;
    }
}