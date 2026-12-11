package com.tex.sheepreplay.packet;
import org.bukkit.entity.Player;
import java.util.UUID;
/** 数据包发送服务接口 */
public interface PacketService {
    /** 发送命名实体生成包 */
    void sendNamedEntitySpawn(Player player, UUID uuid, String name, double x, double y, double z, float yaw, float pitch);
    /** 发送实体销毁包 */
    void sendEntityDestroy(Player player, int entityId);
    /** 发送实体传送包 */
    void sendEntityTeleport(Player player, int entityId, double x, double y, double z, float yaw, float pitch);
    /** 发送实体装备包 */
    void sendEntityEquipment(Player player, int entityId, int slot, int itemId, int metadata, int amount);
    /** 发送实体头部旋转包 */
    void sendEntityHeadRotation(Player player, int entityId, float yaw);
    /** 发送玩家信息添加包 */
    void sendPlayerInfoAdd(Player player, UUID uuid, String name);
    /** 发送玩家信息移除包 */
    void sendPlayerInfoRemove(Player player, UUID uuid);
    /** 创建虚拟实体ID */
    int createFakeEntityId();
    /** 判断ProtocolLib是否可用 */
    boolean isProtocolLibAvailable();
}
