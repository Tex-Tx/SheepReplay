package com.tex.sheepreplay.util;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;
/** NMS 反射工具类，跨版本兼容 */
public class NMSUtil {
    private static String version;
    private static Class<?> craftPlayerClass;
    private static Class<?> nmsPlayerClass;
    private static Class<?> playerConnectionClass;
    private static Class<?> packetClass;
    private static Method getHandleMethod;
    private static Method sendPacketMethod;
    static {
        try {
            version = Bukkit.getServer().getClass().getPackage().getName().split("\\.")[3];
            craftPlayerClass = Class.forName("org.bukkit.craftbukkit." + version + ".entity.CraftPlayer");
            nmsPlayerClass = Class.forName("net.minecraft.server." + version + ".EntityPlayer");
            playerConnectionClass = Class.forName("net.minecraft.server." + version + ".PlayerConnection");
            packetClass = Class.forName("net.minecraft.server." + version + ".Packet");
            getHandleMethod = craftPlayerClass.getMethod("getHandle");
            Field playerConnectionField = nmsPlayerClass.getField("playerConnection");
            sendPacketMethod = playerConnectionClass.getMethod("sendPacket", packetClass);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 获取当前服务器的 NMS 版本 */
    public static String getVersion() {
        return version;
    }
    /** 按名称加载 NMS 类 */
    public static Class<?> getNMSClass(String className) throws ClassNotFoundException {
        return Class.forName("net.minecraft.server." + version + "." + className);
    }
    /** 按名称加载 CraftBukkit 类 */
    public static Class<?> getCraftBukkitClass(String className) throws ClassNotFoundException {
        return Class.forName("org.bukkit.craftbukkit." + version + "." + className);
    }
    /** 获取玩家的 NMS 实体对象 */
    public static Object getNMSPlayer(Player player) {
        try {
            return getHandleMethod.invoke(player);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    /** 向玩家发送 NMS 数据包 */
    public static void sendPacket(Player player, Object packet) {
        try {
            Object nmsPlayer = getNMSPlayer(player);
            if (nmsPlayer == null) return;
            Field playerConnectionField = nmsPlayerClass.getField("playerConnection");
            Object playerConnection = playerConnectionField.get(nmsPlayer);
            sendPacketMethod.invoke(playerConnection, packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 创建 NPC 用的 NMS 假玩家对象 */
    public static Object createFakePlayer(UUID uuid, String name) {
        try {
            Class<?> entityPlayerClass = getNMSClass("EntityPlayer");
            Class<?> worldServerClass = getNMSClass("WorldServer");
            Class<?> minecraftServerClass = getNMSClass("MinecraftServer");
            Class<?> playerInteractManagerClass = getNMSClass("PlayerInteractManager");
            Class<?> gameProfileClass = Class.forName("com.mojang.authlib.GameProfile");
            Method getServerMethod = minecraftServerClass.getMethod("getServer");
            Object minecraftServer = getServerMethod.invoke(null);
            Object worldServer = Bukkit.getWorlds().get(0).getClass().getMethod("getHandle").invoke(Bukkit.getWorlds().get(0));
            Object playerInteractManager = playerInteractManagerClass.getConstructor(worldServerClass).newInstance(worldServer);
            Object gameProfile = gameProfileClass.getConstructor(UUID.class, String.class).newInstance(uuid, name);
            Object entityPlayer = entityPlayerClass.getConstructor(
                    minecraftServerClass, worldServerClass,
                    gameProfileClass, playerInteractManagerClass
            ).newInstance(minecraftServer, worldServer, gameProfile, playerInteractManager);
            return entityPlayer;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    /** 创建带 UUID 的游戏档案 */
    public static Object createGameProfile(UUID uuid, String name) {
        try {
            Class<?> gameProfileClass = Class.forName("com.mojang.authlib.GameProfile");
            return gameProfileClass.getConstructor(UUID.class, String.class).newInstance(uuid, name);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    /** 为头颅物品应用玩家皮肤 */
    public static boolean applyPlayerSkin(org.bukkit.inventory.ItemStack item, Player player) {
        try {
            if (!(item.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta)) {
                return false;
            }
            org.bukkit.inventory.meta.SkullMeta meta = (org.bukkit.inventory.meta.SkullMeta) item.getItemMeta();
            try {
                Method setOwningPlayer = meta.getClass().getMethod("setOwningPlayer", org.bukkit.OfflinePlayer.class);
                setOwningPlayer.invoke(meta, player);
                item.setItemMeta(meta);
                return true;
            } catch (Throwable noApi) {
            }
            Object profile = player.getClass().getMethod("getProfile").invoke(player);
            if (profile != null) {
                Method setProfile = meta.getClass().getMethod("setProfile", profile.getClass());
                setProfile.invoke(meta, profile);
                item.setItemMeta(meta);
                return true;
            }
        } catch (Throwable t) {
        }
        return false;
    }
    /** 按快照数据应用头颅皮肤 */
    public static boolean applySnapshotSkin(org.bukkit.inventory.ItemStack item, UUID playerId, String playerName,
                                            String skinTexture, String skinSignature) {
        try {
            if (!(item.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta)) {
                return false;
            }
            org.bukkit.inventory.meta.SkullMeta meta = (org.bukkit.inventory.meta.SkullMeta) item.getItemMeta();
            if (VersionUtil.getMinorVersion() >= 18) {
                try {
                    Class<?> playerProfileClass = Class.forName("org.bukkit.profile.PlayerProfile");
                    Method createProfile = Bukkit.class.getMethod("createProfile", UUID.class, String.class);
                    Object profile = createProfile.invoke(null, playerId, playerName);
                    if (skinTexture != null && !skinTexture.isEmpty()) {
                        String skinUrl = decodeTextureUrl(skinTexture);
                        if (skinUrl != null) {
                            Object textures = playerProfileClass.getMethod("getTextures").invoke(profile);
                            textures.getClass().getMethod("setSkin", java.net.URL.class)
                                    .invoke(textures, new java.net.URL(skinUrl));
                        }
                    }
                    Method setOwnerProfile = meta.getClass().getMethod("setOwnerProfile", playerProfileClass);
                    setOwnerProfile.invoke(meta, profile);
                    item.setItemMeta(meta);
                    return true;
                } catch (Throwable t) {
                }
            }
            if (VersionUtil.getMinorVersion() >= 13) {
                try {
                    Object profile = createAuthlibProfile(playerId, playerName, skinTexture, skinSignature);
                    if (profile != null) {
                        Class<?> craftProfileClass = Class.forName("org.bukkit.craftbukkit." + version + ".profile.CraftPlayerProfile");
                        Object craftProfile = craftProfileClass.getConstructor(Class.forName("com.mojang.authlib.GameProfile"))
                                .newInstance(profile);
                        Method setPlayerProfile = meta.getClass().getMethod("setPlayerProfile", craftProfileClass);
                        setPlayerProfile.invoke(meta, craftProfile);
                        item.setItemMeta(meta);
                        return true;
                    }
                } catch (Throwable t) {
                }
            }
            if (!setSkullProfileDirect(meta, playerId, playerName, skinTexture, skinSignature)) {
                logSkinFailure("applySnapshotSkin: 未能写入头颅profile字段", null);
                return false;
            }
            item.setItemMeta(meta);
            return true;
        } catch (Throwable t) {
            logSkinFailure("applySnapshotSkin异常", t);
        }
        return false;
    }
    /** 为头颅应用自定义皮肤纹理 */
    public static boolean applyCustomSkullTexture(org.bukkit.inventory.ItemStack item, String base64Texture) {
        try {
            if (!(item.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta)) {
                return false;
            }
            org.bukkit.inventory.meta.SkullMeta meta = (org.bukkit.inventory.meta.SkullMeta) item.getItemMeta();
            Class<?> metaClass = meta.getClass();
            for (Field f : metaClass.getDeclaredFields()) {
                Class<?> type = f.getType();
                Object value = adaptSkullProfileValue(type, base64Texture);
                if (value != null) {
                    f.setAccessible(true);
                    f.set(meta, value);
                    item.setItemMeta(meta);
                    return true;
                }
            }
            Object gameProfile = createAuthlibProfile(deterministicUuid(base64Texture), "head", base64Texture, "");
            if (gameProfile != null) {
                for (Method m : metaClass.getDeclaredMethods()) {
                    if (m.getName().equals("setProfile") && m.getParameterCount() == 1
                            && m.getParameterTypes()[0].isAssignableFrom(gameProfile.getClass())) {
                        m.setAccessible(true);
                        m.invoke(meta, gameProfile);
                        item.setItemMeta(meta);
                        return true;
                    }
                }
            }
            logSkinFailure("未找到可用的头颅 profile 写入位置", null);
        } catch (Throwable t) {
            logSkinFailure("applyCustomSkullTexture失败", t);
        }
        return false;
    }
    /** 按字段类型适配皮肤值 */
    private static Object adaptSkullProfileValue(Class<?> fieldType, String base64Texture) {
        return adaptSkullProfileValue(fieldType, deterministicUuid(base64Texture), "head", base64Texture, "");
    }
    /** 按字段类型构造皮肤档案对象 */
    private static Object adaptSkullProfileValue(Class<?> fieldType, UUID playerId, String playerName,
                                                 String skinTexture, String skinSignature) {
        String name = fieldType.getName();
        if ("com.mojang.authlib.GameProfile".equals(name)) {
            return createAuthlibProfile(playerId, playerName, skinTexture, skinSignature);
        }
        if ("org.bukkit.profile.PlayerProfile".equals(name)) {
            try {
                UUID id = playerId != null ? playerId : java.util.UUID.randomUUID();
                Object profile = Bukkit.class.getMethod("createProfile", UUID.class, String.class)
                        .invoke(null, id, playerName == null ? "" : playerName);
                String url = decodeTextureUrl(skinTexture);
                if (url != null) {
                    Object textures = profile.getClass().getMethod("getTextures").invoke(profile);
                    textures.getClass().getMethod("setSkin", java.net.URL.class)
                            .invoke(textures, new java.net.URL(url));
                }
                return profile;
            } catch (Throwable t) {
                logSkinFailure("构造 PlayerProfile 头颅失败", t);
            }
        }
        return null;
    }
    /** 直接反射写入头颅档案字段 */
    private static boolean setSkullProfileDirect(org.bukkit.inventory.meta.SkullMeta meta, UUID playerId,
                                                String playerName, String skinTexture, String skinSignature) {
        try {
            Class<?> metaClass = meta.getClass();
            Object signedProfile = createAuthlibProfile(playerId, playerName, skinTexture, skinSignature);
            if (signedProfile != null) {
                for (Method m : metaClass.getDeclaredMethods()) {
                    if (m.getName().equals("setProfile") && m.getParameterCount() == 1
                            && m.getParameterTypes()[0].isAssignableFrom(signedProfile.getClass())) {
                        m.setAccessible(true);
                        m.invoke(meta, signedProfile);
                        return true;
                    }
                }
            }
            for (Field f : metaClass.getDeclaredFields()) {
                Object value = adaptSkullProfileValue(f.getType(), playerId, playerName, skinTexture, skinSignature);
                if (value != null) {
                    f.setAccessible(true);
                    f.set(meta, value);
                    return true;
                }
            }
        } catch (Throwable t) {
            logSkinFailure("setSkullProfileDirect失败", t);
        }
        return false;
    }
    /** 记录皮肤应用的失败日志 */
    private static void logSkinFailure(String context, Throwable t) {
        try {
            if (t != null) {
                Bukkit.getLogger().warning("[SheepReplay] " + context + ": " + t);
            } else {
                Bukkit.getLogger().warning("[SheepReplay] " + context);
            }
        } catch (Throwable ignored) {
        }
    }
    /** 由纹理生成确定的 UUID */
    private static UUID deterministicUuid(String base64Texture) {
        return UUID.nameUUIDFromBytes(base64Texture.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    /** 创建带皮肤属性的认证档案 */
    private static Object createAuthlibProfile(UUID playerId, String playerName, String skinTexture, String skinSignature) {
        try {
            Class<?> gameProfileClass = Class.forName("com.mojang.authlib.GameProfile");
            Object profile = gameProfileClass.getConstructor(UUID.class, String.class).newInstance(playerId, playerName);
            if (skinTexture != null && !skinTexture.isEmpty()) {
                Class<?> propertyClass = Class.forName("com.mojang.authlib.properties.Property");
                Object property = propertyClass.getConstructor(String.class, String.class, String.class)
                        .newInstance("textures", skinTexture, skinSignature == null ? "" : skinSignature);
                Object properties = gameProfileClass.getMethod("getProperties").invoke(profile);
                insertProperty(properties, "textures", property);
            }
            return profile;
        } catch (Throwable t) {
            logSkinFailure("createAuthlibProfile失败", t);
            return null;
        }
    }
    /** 向档案属性表插入键值 */
    private static void insertProperty(Object properties, String name, Object value) {
        try {
            if (properties == null) {
                return;
            }
            for (Method m : properties.getClass().getMethods()) {
                if (m.getName().equals("put") && m.getParameterCount() == 2) {
                    m.invoke(properties, name, value);
                    return;
                }
            }
        } catch (Throwable t) {
            logSkinFailure("设置GameProfile属性失败", t);
        }
    }
    /** 解码 Base64 纹理为皮肤地址 */
    private static String decodeTextureUrl(String base64Texture) {
        try {
            byte[] decoded = java.util.Base64.getDecoder().decode(base64Texture);
            String json = new String(decoded, java.nio.charset.StandardCharsets.UTF_8);
            int idx = json.indexOf("\"url\":\"");
            if (idx < 0) return null;
            int start = idx + "\"url\":\"".length();
            int end = json.indexOf("\"", start);
            if (end < 0) return null;
            return json.substring(start, end);
        } catch (Throwable t) {
            return null;
        }
    }
    /** 构造生成玩家实体的数据包 */
    public static Object createPacketPlayOutNamedEntitySpawn(Object entityPlayer) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutNamedEntitySpawn");
            return packetClass.getConstructor(getNMSClass("EntityPlayer")).newInstance(entityPlayer);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    /** 构造移除实体的数据包 */
    public static Object createPacketPlayOutEntityDestroy(int entityId) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutEntityDestroy");
            return packetClass.getConstructor(int[].class).newInstance(new int[]{entityId});
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    /** 构造实体传送的数据包 */
    public static Object createPacketPlayOutEntityTeleport(Object entity) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutEntityTeleport");
            return packetClass.getConstructor(getNMSClass("Entity")).newInstance(entity);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    /** 构造实体装备更新的数据包 */
    public static Object createPacketPlayOutEntityEquipment(int entityId, int slot, Object itemStack) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutEntityEquipment");
            if (isVersionAboveOrEqual("1_14")) {
                Class<?> enumItemSlotClass = getNMSClass("EnumItemSlot");
                Object slotEnum = enumItemSlotClass.getEnumConstants()[slot];
                return packetClass.getConstructor(int.class, enumItemSlotClass, getNMSClass("ItemStack")).newInstance(entityId, slotEnum, itemStack);
            } else {
                return packetClass.getConstructor(int.class, int.class, getNMSClass("ItemStack")).newInstance(entityId, slot, itemStack);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    /** 构造玩家信息更新的数据包 */
    public static Object createPacketPlayOutPlayerInfo(int action, Object... players) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutPlayerInfo");
            Class<?> enumPlayerInfoActionClass = getNMSClass("EnumPlayerInfoAction");
            Object[] actions = enumPlayerInfoActionClass.getEnumConstants();
            if (isVersionAboveOrEqual("1_19")) {
                java.lang.reflect.Constructor<?> constructor = packetClass.getConstructor(
                        java.util.Set.class, java.util.List.class
                );
                java.util.Set<Object> actionSet = new java.util.HashSet<>();
                actionSet.add(actions[action]);
                java.util.List<Object> playerList = java.util.Arrays.asList(players);
                return constructor.newInstance(actionSet, playerList);
            } else if (isVersionAboveOrEqual("1_9")) {
                java.lang.reflect.Constructor<?> constructor = packetClass.getConstructor(
                        enumPlayerInfoActionClass, java.lang.Iterable.class
                );
                return constructor.newInstance(actions[action], java.util.Arrays.asList(players));
            } else {
                Class<?> entityPlayerClass = getNMSClass("EntityPlayer");
                Class<?> arrayClass = java.lang.reflect.Array.newInstance(entityPlayerClass, 0).getClass();
                java.lang.reflect.Constructor<?> constructor = packetClass.getConstructor(
                        enumPlayerInfoActionClass, arrayClass
                );
                return constructor.newInstance(actions[action], players);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    /** 构造指定物品的 NMS 物品栈 */
    public static Object createItemStack(int itemId, int amount, int metadata) {
        try {
            Class<?> itemStackClass = getNMSClass("ItemStack");
            Class<?> itemClass = getNMSClass("Item");
            Class<?> itemsClass = getNMSClass("Items");
            Method getByIdMethod = itemClass.getMethod("getById", int.class);
            Object item = getByIdMethod.invoke(null, itemId);
            if (isVersionAboveOrEqual("1_13")) {
                return itemStackClass.getConstructor(itemClass, int.class).newInstance(item, amount);
            } else {
                return itemStackClass.getConstructor(itemClass, int.class, int.class).newInstance(item, amount, metadata);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    /** 将 Bukkit ItemStack 转成 NMS ItemStack（CraftItemStack.asNMSCopy），保留 NBT（如药水颜色）。
     *  1.9+ 药水的类型/颜色在 NBT 而非 damage，必须用 asNMSCopy 带过来，不能只按 damage 构造水瓶。 */
    public static Object toNmsItemStack(org.bukkit.inventory.ItemStack item) {
        try {
            Class<?> craftItemStackClass = getCraftBukkitClass("inventory.CraftItemStack");
            Method asNmsCopy = craftItemStackClass.getMethod("asNMSCopy", org.bukkit.inventory.ItemStack.class);
            return asNmsCopy.invoke(null, item);
        } catch (Exception e) {
            return null;
        }
    }
    /** 获取实体的网络编号 */
    public static int getEntityId(Object entity) {
        try {
            Method getIdMethod = entity.getClass().getMethod("getId");
            return (int) getIdMethod.invoke(entity);
        } catch (Exception e) {
            e.printStackTrace();
            return -1;
        }
    }
    /** 设置实体的三维坐标位置 */
    public static void setPosition(Object entity, double x, double y, double z) {
        try {
            Method setPositionMethod = entity.getClass().getMethod("setPosition", double.class, double.class, double.class);
            setPositionMethod.invoke(entity, x, y, z);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 设置实体的朝向角度 */
    public static void setRotation(Object entity, float yaw, float pitch) {
        try {
            Method setRotationMethod = entity.getClass().getMethod("setRotation", float.class, float.class);
            setRotationMethod.invoke(entity, yaw, pitch);
        } catch (NoSuchMethodException e) {
            try {
                Field yawField = entity.getClass().getField("yaw");
                Field pitchField = entity.getClass().getField("pitch");
                yawField.setFloat(entity, yaw);
                pitchField.setFloat(entity, pitch);
            } catch (Exception ignored) {
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /** 判断版本是否不低于目标版本 */
    public static boolean isVersionAboveOrEqual(String targetVersion) {
        String current = version.replace("v", "");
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
    public static Object createPacketPlayOutWorldParticles(String particleName, float x, float y, float z,
            float offsetX, float offsetY, float offsetZ, float speed, int count, boolean longDistance, int... data) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutWorldParticles");
            Class<?> enumParticleClass = getNMSClass("EnumParticle");
            Object matchedEnum = null;
            String matchedName = null;
            String upperName = particleName.toUpperCase();
            if (upperName.startsWith("ICONCRACK") || upperName.startsWith("ITEM_CRACK")) {
                upperName = "ITEM_CRACK";
            } else if (upperName.startsWith("BLOCKCRACK") || upperName.startsWith("BLOCK_CRACK")) {
                upperName = "BLOCK_CRACK";
            } else if (upperName.startsWith("BLOCKDUST") || upperName.startsWith("BLOCK_DUST")) {
                upperName = "BLOCK_DUST";
            }
            try {
                for (Object ec : enumParticleClass.getEnumConstants()) {
                    if (((Enum<?>) ec).name().equalsIgnoreCase(upperName)) {
                        matchedEnum = ec;
                        matchedName = ((Enum<?>) ec).name();
                        break;
                    }
                }
            } catch (Exception ignored) {
            }
            if (matchedEnum == null) {
                Object[] enumConstants = enumParticleClass.getEnumConstants();
                for (Object ec : enumConstants) {
                    String enumName = null;
                    try {
                        Method bMethod = enumParticleClass.getMethod("b");
                        bMethod.setAccessible(true);
                        enumName = (String) bMethod.invoke(ec);
                    } catch (Exception e) {
                        try {
                            Field nameField = enumParticleClass.getDeclaredField("b");
                            nameField.setAccessible(true);
                            enumName = (String) nameField.get(ec);
                        } catch (Exception ignored) {
                        }
                    }
                    if (enumName != null && (particleName.equals(enumName) || particleName.startsWith(enumName))) {
                        matchedEnum = ec;
                        matchedName = enumName;
                        break;
                    }
                }
            }
            if (matchedEnum == null) {
                System.out.println("[NMSUtil] PacketPlayOutWorldParticles 找不到 EnumParticle: " + particleName);
                return null;
            }
            Object packet = packetClass.getConstructor(enumParticleClass, boolean.class, 
                    float.class, float.class, float.class, 
                    float.class, float.class, float.class, 
                    float.class, int.class, int[].class)
                    .newInstance(matchedEnum, longDistance, x, y, z, 
                            offsetX, offsetY, offsetZ, speed, count, data);
            return packet;
        } catch (Exception e) {
            System.out.println("[NMSUtil] PacketPlayOutWorldParticles 构造失败: " + particleName + " - " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }
    public static Object createPacketPlayOutWorldEvent(int effectId, int x, int y, int z, int data, boolean global) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutWorldEvent");
            Class<?> blockPositionClass = getNMSClass("BlockPosition");
            Object blockPos = blockPositionClass.getConstructor(int.class, int.class, int.class)
                    .newInstance(x, y, z);
            Object packet = packetClass.getConstructor(int.class, blockPositionClass, int.class, boolean.class)
                    .newInstance(effectId, blockPos, data, global);
            return packet;
        } catch (Exception e) {
            System.out.println("[NMSUtil] PacketPlayOutWorldEvent 构造失败: " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }
    public static Object createPacketPlayOutEntityEffect(int entityId, int effectId, int duration,
            int amplifier, boolean ambient, boolean particles) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutEntityEffect");
            Class<?> mobEffectClass = getNMSClass("MobEffect");
            Object mobEffect = mobEffectClass.getConstructor(int.class, int.class, int.class, boolean.class, boolean.class)
                    .newInstance(effectId, duration, amplifier, ambient, particles);
            Object packet = packetClass.getConstructor(int.class, mobEffectClass)
                    .newInstance(entityId, mobEffect);
            return packet;
        } catch (Exception e) {
            System.out.println("[NMSUtil] PacketPlayOutEntityEffect 构造失败: " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }
    public static Object createPacketPlayOutRemoveEntityEffect(int entityId, int effectId) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutRemoveEntityEffect");
            Class<?> mobEffectListClass = getNMSClass("MobEffectList");
            java.lang.reflect.Field byIdField = mobEffectListClass.getField("byId");
            Object[] byId = (Object[]) byIdField.get(null);
            if (effectId < 0 || effectId >= byId.length || byId[effectId] == null) {
                return null;
            }
            Object packet = packetClass.getConstructor(int.class, mobEffectListClass)
                    .newInstance(entityId, byId[effectId]);
            return packet;
        } catch (Exception e) {
            System.out.println("[NMSUtil] PacketPlayOutRemoveEntityEffect 构造失败: " + e.getMessage());
            return null;
        }
    }
    public static Object createPacketPlayOutBlockAction(int x, int y, int z, int action, int param) {
        return createPacketPlayOutBlockAction(x, y, z, 54, action, param);
    }
    public static Object createPacketPlayOutBlockAction(int x, int y, int z, int blockId, int action, int param) {
        try {
            Class<?> packetClass = getNMSClass("PacketPlayOutBlockAction");
            Class<?> blockPositionClass = getNMSClass("BlockPosition");
            Class<?> blockClass = getNMSClass("Block");
            Object blockPos = blockPositionClass.getConstructor(int.class, int.class, int.class)
                    .newInstance(x, y, z);
            if (blockId <= 0) {
                blockId = 54; 
            }
            Object nmsBlock = null;
            try {
                Method getByIdMethod = blockClass.getMethod("getById", int.class);
                nmsBlock = getByIdMethod.invoke(null, blockId);
            } catch (Exception ignored) {
            }
            if (nmsBlock == null) {
                Class<?> blocksClass = getNMSClass("Blocks");
                String[] fieldCandidates;
                if (blockId == 146) {
                    fieldCandidates = new String[]{"TRAPPED_CHEST", "trapped_chest"};
                } else if (blockId == 130) {
                    fieldCandidates = new String[]{"ENDER_CHEST", "ender_chest"};
                } else {
                    fieldCandidates = new String[]{"CHEST", "chest"};
                }
                for (String fieldName : fieldCandidates) {
                    try {
                        Field f = blocksClass.getField(fieldName);
                        nmsBlock = f.get(null);
                        if (nmsBlock != null) break;
                    } catch (Exception ignored) {
                    }
                }
            }
            if (nmsBlock == null) {
                System.out.println("[NMSUtil] 无法获取 Block 实例: blockId=" + blockId);
                return null;
            }
            Object packet = packetClass.getConstructor(blockPositionClass, blockClass, int.class, int.class)
                    .newInstance(blockPos, nmsBlock, action, param);
            return packet;
        } catch (Exception e) {
            System.out.println("[NMSUtil] PacketPlayOutBlockAction 构造失败: " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }
}