package com.tex.sheepreplay.model;
import java.util.UUID;
/** 玩家逐tick快照数据 */
public class PlayerSnapshot {
    private UUID playerId;
    private String playerName;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private float headYaw;
    private int health;
    private int maxHealth;
    private int hunger;
    private float saturation;
    private float exhaustion;
    private int armorPoints;
    private int experienceLevel;
    private float experienceProgress;
    private int heldItemSlot;
    private int[] armor;
    private int[] armorMetadata;
    private int heldItemId;
    private int heldItemMetadata;
    private int heldItemAmount;
    private boolean isOnGround;
    private boolean isSprinting;
    private boolean isSneaking;
    private boolean isFlying;
    private boolean isSwinging;
    private boolean isDamaged;
    private boolean isSpectator;
    private boolean isUsingItem;
    private boolean isOnFire;
    private int arrowCount;
    private int kills;
    private int deaths;
    private String skinTexture;
    private String skinSignature;
    private java.util.Map<String, String[]> profileProperties;
    private java.util.List<PotionEffectData> potionEffects;
    private java.util.List<InventoryItemData> inventory;
    private UUID vehicleId;           
    private String vehicleType;       
    private int vehicleEntityId;      
    private double vehicleX;          
    private double vehicleY;
    private double vehicleZ;
    private float vehicleYaw;
    private float vehiclePitch;
    /** 玩家所在录制世界名(多世界连续录制时用于回放端跨世界跟随) */
    private String worldName;
    /** 空构造方法 */
    public PlayerSnapshot() {
        this.armor = new int[4];
        this.armorMetadata = new int[4];
        this.potionEffects = new java.util.ArrayList<>();
        this.inventory = new java.util.ArrayList<>();
    }
    /** 构造玩家快照 */
    public PlayerSnapshot(UUID playerId, String playerName) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.armor = new int[4];
        this.armorMetadata = new int[4];
        this.potionEffects = new java.util.ArrayList<>();
        this.inventory = new java.util.ArrayList<>();
    }
    /** 获取背包物品列表 */
    public java.util.List<InventoryItemData> getInventory() {
        return inventory;
    }
    /** 设置背包物品列表 */
    public void setInventory(java.util.List<InventoryItemData> inventory) {
        this.inventory = inventory;
    }
    /** 获取指定槽位物品 */
    public InventoryItemData getInventoryItem(int slot) {
        if (slot < 0 || slot >= inventory.size()) {
            return null;
        }
        return inventory.get(slot);
    }
    /** 设置指定槽位物品 */
    public void setInventoryItem(int slot, InventoryItemData item) {
        while (inventory.size() <= slot) {
            inventory.add(null);
        }
        inventory.set(slot, item);
    }
    /** 获取载具ID */
    public UUID getVehicleId() {
        return vehicleId;
    }
    /** 设置载具ID */
    public void setVehicleId(UUID vehicleId) {
        this.vehicleId = vehicleId;
    }
    /** 获取玩家所在录制世界名 */
    public String getWorldName() {
        return worldName;
    }
    /** 设置玩家所在录制世界名 */
    public void setWorldName(String worldName) {
        this.worldName = worldName;
    }
    /** 获取载具类型 */
    public String getVehicleType() {
        return vehicleType;
    }
    /** 设置载具类型 */
    public void setVehicleType(String vehicleType) {
        this.vehicleType = vehicleType;
    }
    /** 获取载具实体ID */
    public int getVehicleEntityId() {
        return vehicleEntityId;
    }
    /** 设置载具实体ID */
    public void setVehicleEntityId(int vehicleEntityId) {
        this.vehicleEntityId = vehicleEntityId;
    }
    /** 获取载具X坐标 */
    public double getVehicleX() {
        return vehicleX;
    }
    /** 设置载具X坐标 */
    public void setVehicleX(double vehicleX) {
        this.vehicleX = vehicleX;
    }
    /** 获取载具Y坐标 */
    public double getVehicleY() {
        return vehicleY;
    }
    /** 设置载具Y坐标 */
    public void setVehicleY(double vehicleY) {
        this.vehicleY = vehicleY;
    }
    /** 获取载具Z坐标 */
    public double getVehicleZ() {
        return vehicleZ;
    }
    /** 设置载具Z坐标 */
    public void setVehicleZ(double vehicleZ) {
        this.vehicleZ = vehicleZ;
    }
    /** 获取载具偏航角 */
    public float getVehicleYaw() {
        return vehicleYaw;
    }
    /** 设置载具偏航角 */
    public void setVehicleYaw(float vehicleYaw) {
        this.vehicleYaw = vehicleYaw;
    }
    /** 获取载具俯仰角 */
    public float getVehiclePitch() {
        return vehiclePitch;
    }
    /** 设置载具俯仰角 */
    public void setVehiclePitch(float vehiclePitch) {
        this.vehiclePitch = vehiclePitch;
    }
    /** 是否在载具中 */
    public boolean isInVehicle() {
        return vehicleId != null && vehicleType != null;
    }
    /** 获取玩家ID */
    public UUID getPlayerId() {
        return playerId;
    }
    /** 设置玩家ID */
    public void setPlayerId(UUID playerId) {
        this.playerId = playerId;
    }
    /** 获取玩家名称 */
    public String getPlayerName() {
        return playerName;
    }
    /** 设置玩家名称 */
    public void setPlayerName(String playerName) {
        this.playerName = playerName;
    }
    /** 获取X坐标 */
    public double getX() {
        return x;
    }
    /** 设置X坐标 */
    public void setX(double x) {
        this.x = x;
    }
    /** 获取Y坐标 */
    public double getY() {
        return y;
    }
    /** 设置Y坐标 */
    public void setY(double y) {
        this.y = y;
    }
    /** 获取Z坐标 */
    public double getZ() {
        return z;
    }
    /** 设置Z坐标 */
    public void setZ(double z) {
        this.z = z;
    }
    /** 获取偏航角 */
    public float getYaw() {
        return yaw;
    }
    /** 设置偏航角 */
    public void setYaw(float yaw) {
        this.yaw = yaw;
    }
    /** 获取俯仰角 */
    public float getPitch() {
        return pitch;
    }
    /** 设置俯仰角 */
    public void setPitch(float pitch) {
        this.pitch = pitch;
    }
    /** 获取头部偏航角 */
    public float getHeadYaw() {
        return headYaw;
    }
    /** 设置头部偏航角 */
    public void setHeadYaw(float headYaw) {
        this.headYaw = headYaw;
    }
    /** 获取生命值 */
    public int getHealth() {
        return health;
    }
    /** 设置生命值 */
    public void setHealth(int health) {
        this.health = health;
    }
    /** 获取最大生命值 */
    public int getMaxHealth() {
        return maxHealth;
    }
    /** 设置最大生命值 */
    public void setMaxHealth(int maxHealth) {
        this.maxHealth = maxHealth;
    }
    /** 获取饥饿值 */
    public int getHunger() {
        return hunger;
    }
    /** 设置饥饿值 */
    public void setHunger(int hunger) {
        this.hunger = hunger;
    }
    /** 获取饱和度 */
    public float getSaturation() {
        return saturation;
    }
    /** 设置饱和度 */
    public void setSaturation(float saturation) {
        this.saturation = saturation;
    }
    /** 获取消耗度 */
    public float getExhaustion() {
        return exhaustion;
    }
    /** 设置消耗度 */
    public void setExhaustion(float exhaustion) {
        this.exhaustion = exhaustion;
    }
    /** 获取护甲点数 */
    public int getArmorPoints() {
        return armorPoints;
    }
    /** 设置护甲点数 */
    public void setArmorPoints(int armorPoints) {
        this.armorPoints = armorPoints;
    }
    /** 获取经验等级 */
    public int getExperienceLevel() {
        return experienceLevel;
    }
    /** 设置经验等级 */
    public void setExperienceLevel(int experienceLevel) {
        this.experienceLevel = experienceLevel;
    }
    /** 获取经验进度 */
    public float getExperienceProgress() {
        return experienceProgress;
    }
    /** 设置经验进度 */
    public void setExperienceProgress(float experienceProgress) {
        this.experienceProgress = experienceProgress;
    }
    /** 获取手持物品槽位 */
    public int getHeldItemSlot() {
        return heldItemSlot;
    }
    /** 设置手持物品槽位 */
    public void setHeldItemSlot(int heldItemSlot) {
        this.heldItemSlot = heldItemSlot;
    }
    /** 获取护甲ID数组 */
    public int[] getArmor() {
        return armor;
    }
    /** 设置护甲ID数组 */
    public void setArmor(int[] armor) {
        this.armor = armor;
    }
    /** 获取护甲元数据数组 */
    public int[] getArmorMetadata() {
        return armorMetadata;
    }
    /** 设置护甲元数据数组 */
    public void setArmorMetadata(int[] armorMetadata) {
        this.armorMetadata = armorMetadata;
    }
    /** 获取手持物品ID */
    public int getHeldItemId() {
        return heldItemId;
    }
    /** 设置手持物品ID */
    public void setHeldItemId(int heldItemId) {
        this.heldItemId = heldItemId;
    }
    /** 获取手持物品元数据 */
    public int getHeldItemMetadata() {
        return heldItemMetadata;
    }
    /** 设置手持物品元数据 */
    public void setHeldItemMetadata(int heldItemMetadata) {
        this.heldItemMetadata = heldItemMetadata;
    }
    /** 获取手持物品数量 */
    public int getHeldItemAmount() {
        return heldItemAmount;
    }
    /** 设置手持物品数量 */
    public void setHeldItemAmount(int heldItemAmount) {
        this.heldItemAmount = heldItemAmount;
    }
    /** 是否在地面 */
    public boolean isOnGround() {
        return isOnGround;
    }
    /** 设置在地面状态 */
    public void setOnGround(boolean onGround) {
        isOnGround = onGround;
    }
    /** 是否疾跑中 */
    public boolean isSprinting() {
        return isSprinting;
    }
    /** 设置疾跑状态 */
    public void setSprinting(boolean sprinting) {
        isSprinting = sprinting;
    }
    /** 是否潜行中 */
    public boolean isSneaking() {
        return isSneaking;
    }
    /** 设置潜行状态 */
    public void setSneaking(boolean sneaking) {
        isSneaking = sneaking;
    }
    /** 是否飞行中 */
    public boolean isFlying() {
        return isFlying;
    }
    /** 设置飞行状态 */
    public void setFlying(boolean flying) {
        isFlying = flying;
    }
    /** 是否挥动中 */
    public boolean isSwinging() {
        return isSwinging;
    }
    /** 设置挥动状态 */
    public void setSwinging(boolean swinging) {
        isSwinging = swinging;
    }
    /** 是否受伤中 */
    public boolean isDamaged() {
        return isDamaged;
    }
    /** 设置受伤状态 */
    public void setDamaged(boolean damaged) {
        isDamaged = damaged;
    }
    /** 是否旁观者 */
    public boolean isSpectator() {
        return isSpectator;
    }
    /** 设置旁观者状态 */
    public void setSpectator(boolean spectator) {
        isSpectator = spectator;
    }
    /** 是否使用物品中 */
    public boolean isUsingItem() {
        return isUsingItem;
    }
    /** 设置使用物品状态 */
    public void setUsingItem(boolean usingItem) {
        isUsingItem = usingItem;
    }
    /** 是否处于着火(火焰)状态 */
    public boolean isOnFire() {
        return isOnFire;
    }
    /** 设置着火状态 */
    public void setOnFire(boolean onFire) {
        isOnFire = onFire;
    }
    /** 获取箭矢数量 */
    public int getArrowCount() {
        return arrowCount;
    }
    /** 设置箭矢数量 */
    public void setArrowCount(int arrowCount) {
        this.arrowCount = arrowCount;
    }
    /** 获取击杀数 */
    public int getKills() {
        return kills;
    }
    /** 设置击杀数 */
    public void setKills(int kills) {
        this.kills = kills;
    }
    /** 获取死亡数 */
    public int getDeaths() {
        return deaths;
    }
    /** 设置死亡数 */
    public void setDeaths(int deaths) {
        this.deaths = deaths;
    }
    /** 获取皮肤材质 */
    public String getSkinTexture() {
        return skinTexture;
    }
    /** 设置皮肤材质 */
    public void setSkinTexture(String skinTexture) {
        this.skinTexture = skinTexture;
    }
    /** 获取皮肤签名 */
    public String getSkinSignature() {
        return skinSignature;
    }
    /** 设置皮肤签名 */
    public void setSkinSignature(String skinSignature) {
        this.skinSignature = skinSignature;
    }
    /** 获取档案属性 */
    public java.util.Map<String, String[]> getProfileProperties() {
        return profileProperties;
    }
    /** 设置档案属性 */
    public void setProfileProperties(java.util.Map<String, String[]> profileProperties) {
        this.profileProperties = profileProperties;
    }
    /** 获取药水效果列表 */
    public java.util.List<PotionEffectData> getPotionEffects() {
        return potionEffects;
    }
    /** 设置药水效果列表 */
    public void setPotionEffects(java.util.List<PotionEffectData> potionEffects) {
        this.potionEffects = potionEffects;
    }
    /** 比较快照是否相同 */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PlayerSnapshot that = (PlayerSnapshot) o;
        if (Double.compare(that.x, x) != 0) return false;
        if (Double.compare(that.y, y) != 0) return false;
        if (Double.compare(that.z, z) != 0) return false;
        if (Float.compare(that.yaw, yaw) != 0) return false;
        if (Float.compare(that.pitch, pitch) != 0) return false;
        if (Float.compare(that.headYaw, headYaw) != 0) return false;
        if (health != that.health) return false;
        if (maxHealth != that.maxHealth) return false;
        if (hunger != that.hunger) return false;
        if (Float.compare(that.saturation, saturation) != 0) return false;
        if (Float.compare(that.exhaustion, exhaustion) != 0) return false;
        if (armorPoints != that.armorPoints) return false;
        if (experienceLevel != that.experienceLevel) return false;
        if (Float.compare(that.experienceProgress, experienceProgress) != 0) return false;
        if (heldItemSlot != that.heldItemSlot) return false;
        if (heldItemId != that.heldItemId) return false;
        if (heldItemMetadata != that.heldItemMetadata) return false;
        if (heldItemAmount != that.heldItemAmount) return false;
        if (isOnGround != that.isOnGround) return false;
        if (isSprinting != that.isSprinting) return false;
        if (isSneaking != that.isSneaking) return false;
        if (isFlying != that.isFlying) return false;
        if (kills != that.kills) return false;
        if (deaths != that.deaths) return false;
        if (playerId != null ? !playerId.equals(that.playerId) : that.playerId != null) return false;
        if (playerName != null ? !playerName.equals(that.playerName) : that.playerName != null) return false;
        for (int i = 0; i < 4; i++) {
            if (armor[i] != that.armor[i] || armorMetadata[i] != that.armorMetadata[i]) return false;
        }
        return true;
    }
    /** 计算哈希值 */
    @Override
    public int hashCode() {
        int result;
        long temp;
        result = playerId != null ? playerId.hashCode() : 0;
        result = 31 * result + (playerName != null ? playerName.hashCode() : 0);
        temp = Double.doubleToLongBits(x);
        result = 31 * result + (int) (temp ^ (temp >>> 32));
        temp = Double.doubleToLongBits(y);
        result = 31 * result + (int) (temp ^ (temp >>> 32));
        temp = Double.doubleToLongBits(z);
        result = 31 * result + (int) (temp ^ (temp >>> 32));
        result = 31 * result + Float.floatToIntBits(yaw);
        result = 31 * result + Float.floatToIntBits(pitch);
        result = 31 * result + Float.floatToIntBits(headYaw);
        result = 31 * result + health;
        result = 31 * result + maxHealth;
        result = 31 * result + hunger;
        result = 31 * result + Float.floatToIntBits(saturation);
        result = 31 * result + Float.floatToIntBits(exhaustion);
        result = 31 * result + armorPoints;
        result = 31 * result + experienceLevel;
        result = 31 * result + Float.floatToIntBits(experienceProgress);
        result = 31 * result + heldItemSlot;
        for (int i = 0; i < 4; i++) {
            result = 31 * result + armor[i];
            result = 31 * result + armorMetadata[i];
        }
        result = 31 * result + heldItemId;
        result = 31 * result + heldItemMetadata;
        result = 31 * result + heldItemAmount;
        result = 31 * result + (isOnGround ? 1 : 0);
        result = 31 * result + (isSprinting ? 1 : 0);
        result = 31 * result + (isSneaking ? 1 : 0);
        result = 31 * result + (isFlying ? 1 : 0);
        result = 31 * result + kills;
        result = 31 * result + deaths;
        return result;
    }
}