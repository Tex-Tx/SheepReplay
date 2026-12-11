package com.tex.sheepreplay.gui;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.tex.sheepreplay.util.NMSUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.ReplayMetadata;
import com.tex.sheepreplay.replay.ReplayInstance;
import com.tex.sheepreplay.util.Lang;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
public class ShareReplayGUI implements Listener {
    private static final String INVITE_TITLE = "§6选择邀请玩家";
    private final SheepReplay plugin;
    private final java.util.Map<UUID, UUID> inviteTargetMap = new java.util.HashMap<>(); 
    private final java.util.Map<UUID, Integer> invitePages = new java.util.HashMap<>(); 
    public ShareReplayGUI(SheepReplay plugin) {
        this.plugin = plugin;
    }
    public void openSharePlayerSelect(Player player, String replayName) {
        openSharePlayerSelect(player, replayName, false);
    }
    public void openSharePlayerSelect(Player player, String replayName, boolean fromMore) {
        sendShareMessage(player, replayName);
    }
    public void sendShareMessage(Player player, String replayName) {
        player.closeInventory();
        GuiTracker.clear(player);
        String command = "/hytrgui play " + replayName;
        boolean en = Lang.isEnglish(player);
        String safeCommand = command.replace("\\", "\\\\").replace("\"", "\\\"");
        String jsonMessage = "{\"text\":\"\",\"extra\":[" +
                "{\"text\":\"" + (en ? "Click here to show the share command in chat" : "点击这里将分享的命令呈现在聊天框中") + "\",\"color\":\"gold\",\"bold\":true," +
                "\"clickEvent\":{\"action\":\"suggest_command\",\"value\":\"" + safeCommand + "\"}," +
                "\"hoverEvent\":{\"action\":\"show_text\",\"value\":{\"text\":\"" + (en ? "Click to fill the command in chat" : "点击以在聊天框中显示命令") + "\",\"color\":\"white\"}}}" +
                "]}";
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.CHAT);
            packet.getModifier().writeDefaults();
            WrappedChatComponent component = WrappedChatComponent.fromJson(jsonMessage);
            packet.getChatComponents().write(0, component);
            ProtocolLibrary.getProtocolManager().sendServerPacket(player, packet);
        } catch (Exception e) {
            player.sendMessage((en ? "§6§lClick here §7- type in chat: §e" : "§6§l点击这里 §7- 聊天框输入: §e") + command);
        }
    }
    private String getDisplayName(String replayName) {
        for (ReplayMetadata metadata : plugin.getStorageManager().listReplays()) {
            if (metadata.getName().equals(replayName) && metadata.getDisplayName() != null
                    && !metadata.getDisplayName().isEmpty()) {
                return metadata.getDisplayName();
            }
        }
        return replayName;
    }
    public void openInvitePlayerSelect(Player host, ReplayInstance instance) {
        openInvitePlayerSelect(host, instance, invitePages.getOrDefault(host.getUniqueId(), 0));
    }
    private void openInvitePlayerSelect(Player host, ReplayInstance instance, int page) {
        List<Player> onlinePlayers = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getUniqueId().equals(host.getUniqueId())) {
                onlinePlayers.add(p);
            }
        }
        int totalPages = Math.max(1, (onlinePlayers.size() + 8) / 9);
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        invitePages.put(host.getUniqueId(), page);
        Inventory inv = Bukkit.createInventory(null, 27, INVITE_TITLE);
        int start = page * 9;
        int end = Math.min(onlinePlayers.size(), start + 9);
        int slot = 9;
        for (int i = start; i < end; i++) {
            Player target = onlinePlayers.get(i);
            ItemStack skull = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
            SkullMeta meta = (SkullMeta) skull.getItemMeta();
            meta.setDisplayName("§e" + target.getName());
            meta.setLore(Arrays.asList(Lang.t(host, "§7点击邀请该玩家加入回放", "§7Click to invite this player")));
            skull.setItemMeta(meta);
            if (!NMSUtil.applyPlayerSkin(skull, target)) {
                SkullMeta meta2 = (SkullMeta) skull.getItemMeta();
                meta2.setOwner(target.getName());
                skull.setItemMeta(meta2);
            }
            inv.setItem(slot++, skull);
        }
        if (page > 0) {
            inv.setItem(18, createNavItem(Lang.t(host, "§a上一页", "§aPrevious"), Lang.t(host, "§7点击查看上一页", "§7Click for previous page")));
        }
        inv.setItem(22, createNavItem(Lang.t(host, "§c返回", "§cBack"), Lang.t(host, "§7点击返回回放菜单", "§7Click to return to replay menu")));
        if (page < totalPages - 1) {
            inv.setItem(26, createNavItem(Lang.t(host, "§a下一页", "§aNext"), Lang.t(host, "§7点击查看下一页", "§7Click for next page")));
        }
        GuiTracker.open(host, GuiTracker.SHARE);
        host.openInventory(inv);
    }
    private ItemStack createNavItem(String name, String lore) {
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }
    @EventHandler
    public void onInviteClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player host = (Player) event.getWhoClicked();
        if (!GuiTracker.is(host, GuiTracker.SHARE)) return;
        if (!event.getView().getTitle().equals(INVITE_TITLE)) return;
        event.setCancelled(true);
        ItemStack item = event.getCurrentItem();
        if (item == null || item.getType() == Material.AIR) return;
        int slot = event.getSlot();
        if (slot == 18) {
            int page = invitePages.getOrDefault(host.getUniqueId(), 0);
            openInvitePlayerSelect(host, plugin.getReplayManager().getInstanceForPlayer(host), page - 1);
            return;
        }
        if (slot == 22) { 
            host.closeInventory();
            GuiTracker.clear(host);
            ReplayInstance instance = plugin.getReplayManager().getInstanceForPlayer(host);
            if (instance != null) {
                plugin.getReplayMoreGUI().open(host, instance);
            }
            return;
        }
        if (slot == 26) {
            int page = invitePages.getOrDefault(host.getUniqueId(), 0);
            openInvitePlayerSelect(host, plugin.getReplayManager().getInstanceForPlayer(host), page + 1);
            return;
        }
        if (!(item.getItemMeta() instanceof SkullMeta)) return;
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        if (meta.getOwner() == null) return;
        String targetName = meta.getOwner();
        Player target = Bukkit.getPlayer(targetName);
        if (target == null) {
            host.sendMessage("§c该玩家已离线");
            host.closeInventory();
            return;
        }
        host.closeInventory();
        GuiTracker.clear(host);
        sendInviteMessage(host, target);
    }
    private void sendInviteMessage(Player host, Player target) {
        boolean en = Lang.isEnglish(target);
        String hostName = host.getName();
        String jsonMessage = "{\"text\":\"\",\"extra\":[" +
                "{\"text\":\"[SheepReplay] \",\"color\":\"gold\"}," +
                "{\"text\":\"" + hostName + "\",\"color\":\"yellow\"}," +
                "{\"text\":\"" + (en ? " invites you to watch a replay! " : " 邀请你观看回放! ") + "\"}," +
                "{\"text\":\"" + (en ? "[Accept]" : "[接受]") + "\",\"color\":\"green\",\"bold\":true," +
                "\"clickEvent\":{\"action\":\"run_command\",\"value\":\"/replay accept " + hostName + "\"}," +
                "\"hoverEvent\":{\"action\":\"show_text\",\"value\":\"" + (en ? "Click to accept" : "点击接受邀请") + "\"}}," +
                "{\"text\":\" \"}," +
                "{\"text\":\"" + (en ? "[Decline]" : "[拒绝]") + "\",\"color\":\"red\",\"bold\":true," +
                "\"clickEvent\":{\"action\":\"run_command\",\"value\":\"/replay decline " + hostName + "\"}," +
                "\"hoverEvent\":{\"action\":\"show_text\",\"value\":\"" + (en ? "Click to decline" : "点击拒绝邀请") + "\"}}" +
                "]}";
        try {
            PacketContainer packet = new PacketContainer(PacketType.Play.Server.CHAT);
            packet.getModifier().writeDefaults();
            WrappedChatComponent component = WrappedChatComponent.fromJson(jsonMessage);
            packet.getChatComponents().write(0, component);
            ProtocolLibrary.getProtocolManager().sendServerPacket(target, packet);
        } catch (Exception e) {
            target.sendMessage("§6[SheepReplay] §e" + hostName + "§7 邀请你观看回放!");
            target.sendMessage("§a输入 /replay accept " + hostName + " 接受");
        }
        inviteTargetMap.put(target.getUniqueId(), host.getUniqueId());
        host.sendMessage(Lang.t(host, "§a已向 " + target.getName() + " 发送邀请!", "§aSent invite to " + target.getName() + "!"));
    }
    public void acceptInvite(Player player) {
        UUID hostId = inviteTargetMap.remove(player.getUniqueId());
        if (hostId == null) {
            player.sendMessage(Lang.t(player, "§c你没有待处理的邀请", "§cYou have no pending invites"));
            return;
        }
        Player host = Bukkit.getPlayer(hostId);
        if (host == null) {
            player.sendMessage(Lang.t(player, "§c邀请者已离线", "§cThe inviter is offline"));
            return;
        }
        plugin.getReplayManager().joinReplay(player, host);
    }
    public void declineInvite(Player player) {
        UUID hostId = inviteTargetMap.remove(player.getUniqueId());
        if (hostId == null) {
            player.sendMessage(Lang.t(player, "§c你没有待处理的邀请", "§cYou have no pending invites"));
            return;
        }
        player.sendMessage(Lang.t(player, "§c已拒绝邀请", "§cInvite declined"));
    }
}
