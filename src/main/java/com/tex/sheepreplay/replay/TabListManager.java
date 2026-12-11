package com.tex.sheepreplay.replay;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.PlayerInfoData;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import com.tex.sheepreplay.util.Lang;
import com.tex.sheepreplay.util.NMSUtil;
import com.tex.sheepreplay.util.VersionUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.SheepReplay;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
/** 管理回放玩家的TAB列表显示 */
public class TabListManager {
    public static final String SPECTATOR_TAB_PREFIX = "§7[观众] §r";
    /** 获取观众 TAB 前缀文本 */
    public static String getSpectatorTabPrefix(Player viewer) {
        return Lang.t(viewer, "§7[观众] §r", "§7[Viewer] §r");
    }
    private final SheepReplay plugin;
    private final Set<UUID> hiddenPlayers;
    /** 构造方法并初始化隐藏集合 */
    public TabListManager(SheepReplay plugin) {
        this.plugin = plugin;
        this.hiddenPlayers = new HashSet<>();
    }
    /** 应用回放模式的 TAB 列表显示 */
    public void applyReplayTab(Player viewer, Set<UUID> replayViewerIds) {
        UUID viewerId = viewer.getUniqueId();
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            UUID playerId = onlinePlayer.getUniqueId();
            if (playerId.equals(viewerId)) continue;
            if (replayViewerIds != null && replayViewerIds.contains(playerId)) continue;
            WrappedGameProfile profile = WrappedGameProfile.fromPlayer(onlinePlayer);
            sendRemovePlayerPacket(viewer, profile);
            hiddenPlayers.add(playerId);
        }
        String prefix = getSpectatorTabPrefix(viewer);
        WrappedGameProfile selfProfile = WrappedGameProfile.fromPlayer(viewer);
        sendAddPlayerPacket(viewer, selfProfile, viewer.getGameMode().getValue(),
                prefix + viewer.getName());
        if (replayViewerIds != null) {
            for (UUID viewerId2 : replayViewerIds) {
                if (viewerId2.equals(viewerId)) continue;
                Player otherViewer = Bukkit.getPlayer(viewerId2);
                if (otherViewer == null || !otherViewer.isOnline()) continue;
                sendAddPlayerPacket(viewer, WrappedGameProfile.fromPlayer(otherViewer),
                        otherViewer.getGameMode().getValue(), prefix + otherViewer.getName());
            }
        }
        plugin.getLogger().info("已应用回放tab列表，隐藏 " + hiddenPlayers.size() + " 个非观看者玩家");
    }
    /** 为观众隐藏其他所有玩家 */
    public void hideOtherPlayers(Player viewer) {
        applyReplayTab(viewer, new HashSet<UUID>());
    }
    /** 恢复观众可见所有玩家 TAB */
    public void showAllPlayers(Player viewer) {
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            UUID playerId = onlinePlayer.getUniqueId();
            if (playerId.equals(viewer.getUniqueId())) continue;
            WrappedGameProfile profile = WrappedGameProfile.fromPlayer(onlinePlayer);
            sendAddPlayerPacket(viewer, profile, onlinePlayer.getGameMode().getValue(), onlinePlayer.getName());
        }
        hiddenPlayers.clear();
        WrappedGameProfile self = WrappedGameProfile.fromPlayer(viewer);
        sendAddPlayerPacket(viewer, self, viewer.getGameMode().getValue(), viewer.getName());
        plugin.getLogger().info("已恢复所有玩家的TAB显示");
    }
    /** 将 NPC 添加到观众 TAB 列表 */
    public void addNPCToTab(Player viewer, WrappedGameProfile profile, int gameMode, String displayName) {
        sendAddPlayerPacket(viewer, profile, gameMode, displayName);
    }
    /** 从观众 TAB 列表移除 NPC */
    public void removeNPCFromTab(Player viewer, WrappedGameProfile profile) {
        sendRemovePlayerPacket(viewer, profile);
    }
    /** 更新 NPC 在 TAB 的显示名 */
    public void updateNPCDisplayName(Player viewer, WrappedGameProfile profile, String displayName) {
        sendUpdateDisplayNamePacket(viewer, profile, displayName);
    }
    /** 发送添加玩家 TAB 数据包 */
    private void sendAddPlayerPacket(Player viewer, WrappedGameProfile profile, int gameMode) {
        sendAddPlayerPacket(viewer, profile, gameMode, profile.getName());
    }
    /** 发送带显示名的添加数据包 */
    private void sendAddPlayerPacket(Player viewer, WrappedGameProfile profile, int gameMode, String displayName) {
        if (VersionUtil.is1_8()) {
            Object ep = NMSUtil.createFakePlayer(profile.getUUID(), profile.getName());
            if (ep != null) {
                Object packet = NMSUtil.createPacketPlayOutPlayerInfo(0, ep);
                if (packet != null) {
                    NMSUtil.sendPacket(viewer, packet);
                }
            }
            return;
        }
        PacketContainer packet = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
        packet.getModifier().writeDefaults();
        EnumWrappers.NativeGameMode nativeGameMode;
        if (gameMode < 0 || gameMode >= EnumWrappers.NativeGameMode.values().length) {
            nativeGameMode = EnumWrappers.NativeGameMode.SURVIVAL;
        } else {
            nativeGameMode = EnumWrappers.NativeGameMode.values()[gameMode];
        }
        PlayerInfoData data = new PlayerInfoData(profile, 1, nativeGameMode, 
                WrappedChatComponent.fromText(displayName));
        packet.getPlayerInfoDataLists().write(0, Collections.singletonList(data));
        packet.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.ADD_PLAYER);
        try {
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("发送PlayerInfo ADD_PLAYER包失败: " + e.getMessage());
        }
    }
    /** 发送移除玩家的 TAB 数据包 */
    private void sendRemovePlayerPacket(Player viewer, WrappedGameProfile profile) {
        if (VersionUtil.is1_8()) {
            Object ep = NMSUtil.createFakePlayer(profile.getUUID(), profile.getName());
            if (ep != null) {
                Object packet = NMSUtil.createPacketPlayOutPlayerInfo(4, ep);
                if (packet != null) {
                    NMSUtil.sendPacket(viewer, packet);
                }
            }
            return;
        }
        PacketContainer packet = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
        packet.getModifier().writeDefaults();
        PlayerInfoData data = new PlayerInfoData(profile, 1, EnumWrappers.NativeGameMode.SURVIVAL, 
                WrappedChatComponent.fromText(profile.getName()));
        packet.getPlayerInfoDataLists().write(0, Collections.singletonList(data));
        packet.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.REMOVE_PLAYER);
        try {
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("发送PlayerInfo REMOVE_PLAYER包失败: " + e.getMessage());
        }
    }
    /** 发送更新显示名的数据包 */
    private void sendUpdateDisplayNamePacket(Player viewer, WrappedGameProfile profile, String displayName) {
        PacketContainer packet = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
        packet.getModifier().writeDefaults();
        PlayerInfoData data = new PlayerInfoData(profile, 1, EnumWrappers.NativeGameMode.SURVIVAL,
                WrappedChatComponent.fromText(displayName));
        packet.getPlayerInfoDataLists().write(0, Collections.singletonList(data));
        packet.getEnumModifier(EnumWrappers.PlayerInfoAction.class, 0).write(0, EnumWrappers.PlayerInfoAction.UPDATE_DISPLAY_NAME);
        try {
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
        } catch (Exception e) {
            plugin.getLogger().warning("发送PlayerInfo UPDATE_DISPLAY_NAME包失败: " + e.getMessage());
        }
    }
    /** 对观众隐藏指定的玩家 */
    public void hidePlayerFromViewer(Player viewer, Player playerToHide) {
        WrappedGameProfile profile = WrappedGameProfile.fromPlayer(playerToHide);
        sendRemovePlayerPacket(viewer, profile);
        hiddenPlayers.add(playerToHide.getUniqueId());
    }
    /** 获取已隐藏玩家的编号集合 */
    public Set<UUID> getHiddenPlayers() {
        return Collections.unmodifiableSet(hiddenPlayers);
    }
}