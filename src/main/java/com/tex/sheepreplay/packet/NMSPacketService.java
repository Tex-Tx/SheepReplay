package com.tex.sheepreplay.packet;
import org.bukkit.entity.Player;
import com.tex.sheepreplay.util.NMSUtil;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
/** 基于NMS反射的数据包服务实现 */
public class NMSPacketService implements PacketService {
    private static final AtomicInteger entityIdCounter = new AtomicInteger(10000);
    /** 发送命名实体生成包 */
    @Override
    public void sendNamedEntitySpawn(Player player, UUID uuid, String name, double x, double y, double z, float yaw, float pitch) {
        Object fakePlayer = NMSUtil.createFakePlayer(uuid, name);
        if (fakePlayer != null) {
            NMSUtil.setPosition(fakePlayer, x, y, z);
            NMSUtil.setRotation(fakePlayer, yaw, pitch);
            Object packet = NMSUtil.createPacketPlayOutNamedEntitySpawn(fakePlayer);
            if (packet != null) {
                NMSUtil.sendPacket(player, packet);
            }
        }
    }
    /** 发送实体销毁包 */
    @Override
    public void sendEntityDestroy(Player player, int entityId) {
        Object packet = NMSUtil.createPacketPlayOutEntityDestroy(entityId);
        if (packet != null) {
            NMSUtil.sendPacket(player, packet);
        }
    }
    /** 发送实体传送包 */
    @Override
    public void sendEntityTeleport(Player player, int entityId, double x, double y, double z, float yaw, float pitch) {
        Object fakePlayer = NMSUtil.createFakePlayer(new UUID(0, entityId), "");
        if (fakePlayer != null) {
            NMSUtil.setPosition(fakePlayer, x, y, z);
            NMSUtil.setRotation(fakePlayer, yaw, pitch);
            Object packet = NMSUtil.createPacketPlayOutEntityTeleport(fakePlayer);
            if (packet != null) {
                NMSUtil.sendPacket(player, packet);
            }
        }
    }
    /** 发送实体装备包 */
    @Override
    public void sendEntityEquipment(Player player, int entityId, int slot, int itemId, int metadata, int amount) {
        Object itemStack = NMSUtil.createItemStack(itemId, amount, metadata);
        if (itemStack != null) {
            Object packet = NMSUtil.createPacketPlayOutEntityEquipment(entityId, slot, itemStack);
            if (packet != null) {
                NMSUtil.sendPacket(player, packet);
            }
        }
    }
    /** 发送实体头部旋转包 */
    @Override
    public void sendEntityHeadRotation(Player player, int entityId, float yaw) {
        Object fakePlayer = NMSUtil.createFakePlayer(new UUID(0, entityId), "");
        if (fakePlayer != null) {
            NMSUtil.setRotation(fakePlayer, yaw, 0);
            Object teleportPacket = NMSUtil.createPacketPlayOutEntityTeleport(fakePlayer);
            if (teleportPacket != null) {
                NMSUtil.sendPacket(player, teleportPacket);
            }
        }
    }
    /** 发送玩家信息添加包 */
    @Override
    public void sendPlayerInfoAdd(Player player, UUID uuid, String name) {
        Object fakePlayer = NMSUtil.createFakePlayer(uuid, name);
        if (fakePlayer != null) {
            Object packet = NMSUtil.createPacketPlayOutPlayerInfo(0, fakePlayer);
            if (packet != null) {
                NMSUtil.sendPacket(player, packet);
            }
        }
    }
    /** 发送玩家信息移除包 */
    @Override
    public void sendPlayerInfoRemove(Player player, UUID uuid) {
        Object fakePlayer = NMSUtil.createFakePlayer(uuid, "");
        if (fakePlayer != null) {
            Object packet = NMSUtil.createPacketPlayOutPlayerInfo(4, fakePlayer);
            if (packet != null) {
                NMSUtil.sendPacket(player, packet);
            }
        }
    }
    /** 创建虚拟实体ID */
    @Override
    public int createFakeEntityId() {
        return entityIdCounter.getAndIncrement();
    }
    /** 返回false表示未使用ProtocolLib */
    @Override
    public boolean isProtocolLibAvailable() {
        return false;
    }
}
