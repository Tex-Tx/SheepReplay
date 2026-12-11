package com.tex.sheepreplay.packet;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.PlayerInfoData;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
/** 基于ProtocolLib的数据包服务实现 */
public class ProtocolLibPacketService implements PacketService {
    private final ProtocolManager protocolManager;
    private static final AtomicInteger entityIdCounter = new AtomicInteger(10000);
    /** 构造方法，获取协议管理器 */
    public ProtocolLibPacketService() {
        this.protocolManager = ProtocolLibrary.getProtocolManager();
    }
    /** 发送命名实体生成包 */
    @Override
    public void sendNamedEntitySpawn(Player player, UUID uuid, String name, double x, double y, double z, float yaw, float pitch) {
        PacketContainer packet = protocolManager.createPacket(com.comphenix.protocol.PacketType.Play.Server.NAMED_ENTITY_SPAWN);
        packet.getIntegers().write(0, createFakeEntityId());
        packet.getUUIDs().write(0, uuid);
        packet.getDoubles().write(0, x);
        packet.getDoubles().write(1, y);
        packet.getDoubles().write(2, z);
        packet.getBytes().write(0, (byte) (yaw * 256 / 360));
        packet.getBytes().write(1, (byte) (pitch * 256 / 360));
        packet.getIntegers().write(1, 0);
        try {
            protocolManager.sendServerPacket(player, packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 发送实体销毁包 */
    @Override
    public void sendEntityDestroy(Player player, int entityId) {
        PacketContainer packet = protocolManager.createPacket(com.comphenix.protocol.PacketType.Play.Server.ENTITY_DESTROY);
        packet.getIntegerArrays().write(0, new int[]{entityId});
        try {
            protocolManager.sendServerPacket(player, packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 发送实体传送包 */
    @Override
    public void sendEntityTeleport(Player player, int entityId, double x, double y, double z, float yaw, float pitch) {
        PacketContainer packet = protocolManager.createPacket(com.comphenix.protocol.PacketType.Play.Server.ENTITY_TELEPORT);
        packet.getIntegers().write(0, entityId);
        packet.getDoubles().write(0, x);
        packet.getDoubles().write(1, y);
        packet.getDoubles().write(2, z);
        packet.getBytes().write(0, (byte) (yaw * 256 / 360));
        packet.getBytes().write(1, (byte) (pitch * 256 / 360));
        packet.getBooleans().write(0, true);
        try {
            protocolManager.sendServerPacket(player, packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 发送实体装备包 */
    @Override
    public void sendEntityEquipment(Player player, int entityId, int slot, int itemId, int metadata, int amount) {
        PacketContainer packet = protocolManager.createPacket(com.comphenix.protocol.PacketType.Play.Server.ENTITY_EQUIPMENT);
        packet.getIntegers().write(0, entityId);
        if (isVersionAboveOrEqual("1_14")) {
            EnumWrappers.ItemSlot itemSlot = EnumWrappers.ItemSlot.values()[slot];
            packet.getItemSlots().write(0, itemSlot);
        } else {
            packet.getIntegers().write(1, slot);
        }
        Material material = Material.getMaterial(itemId);
        if (material == null || material == Material.AIR) {
            return;
        }
        ItemStack itemStack;
        if (isVersionAboveOrEqual("1_13")) {
            itemStack = new ItemStack(material, amount);
        } else {
            itemStack = new ItemStack(material, amount, (short) metadata);
        }
        packet.getItemModifier().write(0, itemStack);
        try {
            protocolManager.sendServerPacket(player, packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 发送实体头部旋转包 */
    @Override
    public void sendEntityHeadRotation(Player player, int entityId, float yaw) {
        PacketContainer packet = protocolManager.createPacket(com.comphenix.protocol.PacketType.Play.Server.ENTITY_HEAD_ROTATION);
        packet.getIntegers().write(0, entityId);
        packet.getBytes().write(0, (byte) (yaw * 256 / 360));
        try {
            protocolManager.sendServerPacket(player, packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 发送玩家信息添加包 */
    @Override
    public void sendPlayerInfoAdd(Player player, UUID uuid, String name) {
        PacketContainer packet = protocolManager.createPacket(com.comphenix.protocol.PacketType.Play.Server.PLAYER_INFO);
        packet.getPlayerInfoAction().write(0, EnumWrappers.PlayerInfoAction.ADD_PLAYER);
        WrappedGameProfile profile = new WrappedGameProfile(uuid, name);
        PlayerInfoData playerInfoData = new PlayerInfoData(
                profile,
                0,
                EnumWrappers.NativeGameMode.SURVIVAL,
                WrappedChatComponent.fromText(name)
        );
        packet.getPlayerInfoDataLists().write(0, Collections.singletonList(playerInfoData));
        try {
            protocolManager.sendServerPacket(player, packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 发送玩家信息移除包 */
    @Override
    public void sendPlayerInfoRemove(Player player, UUID uuid) {
        PacketContainer packet = protocolManager.createPacket(com.comphenix.protocol.PacketType.Play.Server.PLAYER_INFO);
        packet.getPlayerInfoAction().write(0, EnumWrappers.PlayerInfoAction.REMOVE_PLAYER);
        WrappedGameProfile profile = new WrappedGameProfile(uuid, "");
        PlayerInfoData playerInfoData = new PlayerInfoData(
                profile,
                0,
                EnumWrappers.NativeGameMode.SURVIVAL,
                null
        );
        packet.getPlayerInfoDataLists().write(0, Collections.singletonList(playerInfoData));
        try {
            protocolManager.sendServerPacket(player, packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 创建虚拟实体ID */
    @Override
    public int createFakeEntityId() {
        return entityIdCounter.getAndIncrement();
    }
    /** 返回true表示ProtocolLib可用 */
    @Override
    public boolean isProtocolLibAvailable() {
        return true;
    }
    /** 获取服务器版本号 */
    private String getVersion() {
        return org.bukkit.Bukkit.getServer().getClass().getPackage().getName().split("\\.")[3];
    }
    /** 判断服务器版本是否不低于目标 */
    private boolean isVersionAboveOrEqual(String targetVersion) {
        String current = getVersion().replace("v", "");
        String[] currentParts = current.split("_");
        String[] targetParts = targetVersion.split("_");
        int currentMajor = Integer.parseInt(currentParts[0]);
        int currentMinor = Integer.parseInt(currentParts[1]);
        int targetMajor = Integer.parseInt(targetParts[0]);
        int targetMinor = Integer.parseInt(targetParts[1]);
        if (currentMajor > targetMajor) return true;
        if (currentMajor < targetMajor) return false;
        return currentMinor >= targetMinor;
    }
}
