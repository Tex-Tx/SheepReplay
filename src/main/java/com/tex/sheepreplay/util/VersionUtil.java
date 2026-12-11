package com.tex.sheepreplay.util;
import org.bukkit.Bukkit;
/** 服务器版本判断工具类 */
public class VersionUtil {
    private static String nmsVersion;
    private static int minorVersion;
    static {
        nmsVersion = Bukkit.getServer().getClass().getPackage().getName().split("\\.")[3];
        try {
            minorVersion = Integer.parseInt(nmsVersion.split("_")[1]);
        } catch (Exception e) {
            minorVersion = 8;
        }
    }
    /** 判断服务器是否为 1.8 版本 */
    public static boolean is1_8() {
        return nmsVersion.startsWith("v1_8");
    }
    /** 判断服务器是否高于 1.8 版本 */
    public static boolean is1_9Plus() {
        return !is1_8();
    }
    /** 判断服务器是否为 1.13 及以上 */
    public static boolean is1_13OrAbove() {
        return minorVersion >= 13;
    }
    /** 获取服务器是否高于 1.16 版本 */
    public static boolean isAbove1_16() {
        return minorVersion > 16;
    }
    /** 获取服务器的次版本号 */
    public static int getMinorVersion() {
        return minorVersion;
    }
    /** 获取 NMS 版本字符串 */
    public static String getNMSVersion() {
        return nmsVersion;
    }
    /** 按名称加载 NMS 类 */
    public static Class<?> getNMSClass(String className) throws ClassNotFoundException {
        return Class.forName("net.minecraft.server." + nmsVersion + "." + className);
    }
    /** 按名称加载 CraftBukkit 类 */
    public static Class<?> getCraftClass(String className) throws ClassNotFoundException {
        return Class.forName("org.bukkit.craftbukkit." + nmsVersion + "." + className);
    }
    private static int skinFlagsIndex = Integer.MIN_VALUE;
    /** 获取皮肤标志的数据索引 */
    public static int getSkinFlagsIndex() {
        if (skinFlagsIndex != Integer.MIN_VALUE) {
            return skinFlagsIndex;
        }
        if (is1_8()) {
            skinFlagsIndex = 10;
            return skinFlagsIndex;
        }
        try {
            Class<?> entityHuman = getNMSClass("EntityHuman");
            Class<?> dwObjectClass = getNMSClass("DataWatcherObject");
            Class<?> serializerClass = getNMSClass("DataWatcherSerializer");
            Class<?> registryClass = getNMSClass("DataWatcherRegistry");
            Object byteSerializer = null;
            for (java.lang.reflect.Field field : registryClass.getDeclaredFields()) {
                if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                if (!serializerClass.isAssignableFrom(field.getType())) continue;
                field.setAccessible(true);
                Object value = field.get(null);
                if (value != null && value.getClass().getName().contains("Byte")) {
                    byteSerializer = value;
                    break;
                }
            }
            if (byteSerializer == null) {
                byteSerializer = registryClass.getField("a").get(null);
            }
            java.lang.reflect.Field indexField = null;
            java.lang.reflect.Field serializerField = null;
            for (java.lang.reflect.Field field : dwObjectClass.getDeclaredFields()) {
                if (field.getType() == int.class) {
                    indexField = field;
                } else if (serializerClass.isAssignableFrom(field.getType())) {
                    serializerField = field;
                }
            }
            indexField.setAccessible(true);
            serializerField.setAccessible(true);
            for (java.lang.reflect.Field field : entityHuman.getDeclaredFields()) {
                if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                if (!dwObjectClass.isAssignableFrom(field.getType())) continue;
                field.setAccessible(true);
                Object obj = field.get(null);
                if (obj == null) continue;
                Object serializer = serializerField.get(obj);
                if (serializer == byteSerializer) {
                    skinFlagsIndex = indexField.getInt(obj);
                    return skinFlagsIndex;
                }
            }
        } catch (Exception e) {
        }
        skinFlagsIndex = 13; 
        return skinFlagsIndex;
    }
}