package com.tex.sheepreplay.model;
import java.util.UUID;
/** 方块放置数据 */
public class BlockPlaceData {
    private UUID playerUUID;       
    private String playerName;     
    private int tick;              
    private long timestamp;        
    private String blockType;      
    private int blockX;            
    private int blockY;            
    private int blockZ;            
    private double playerX;        
    private double playerY;        
    private double playerZ;        
    private float playerYaw;       
    private float playerPitch;     
    private boolean isSprinting;   
    private boolean isSneaking;    
    private boolean isFlying;      
    private double fallDistance;   
    private double speed;          
    private int placeCount;        
    private double avgPlaceSpeed;  
    private boolean isOnEdge;      
    private double distanceToLast; 
    private int placeIndex;        
    private double lookAngle;          
    private boolean isBackwardPlace;   
    private double yawChangeRate;      
    private long clickInterval;        
    private double clicksPerSecond;    
    private int consecutivePlaces;     
    private boolean isInAir;           
    private double airTime;            
    private boolean noFallDamage;      
    private double distanceToPlayer;   
    private double verticalOffset;     
    private boolean isPerfectPlacement; 
    private boolean suspectScaffold;  
    private boolean suspectAimbot;    
    private boolean suspectImpossible; 
    private boolean suspectAutoClick; 
    private boolean suspectFly;       
    /** 空构造方法 */
    public BlockPlaceData() {
    }
    /** 获取调试字符串 */
    public String toDebugString() {
        String rating = getRating();
        String ratingColor;
        if (rating.contains("正常")) {
            ratingColor = "§a";
        } else if (rating.contains("可疑")) {
            ratingColor = "§e";
        } else {
            ratingColor = "§c";
        }
        String stateStr = "";
        stateStr += isOnEdge ? "§c边缘" : "§a安全";
        if (isSprinting) stateStr += " §a疾跑";
        if (isSneaking) stateStr += " §e潜行";
        if (isFlying) stateStr += " §b飞行";
        String anomalyStr = "";
        if (suspectScaffold || suspectAimbot || suspectImpossible || suspectAutoClick || suspectFly) {
            anomalyStr = " §7| §c异常: ";
            if (suspectScaffold) anomalyStr += "自动搭路";
            if (suspectAimbot) anomalyStr += " 自动瞄准";
            if (suspectImpossible) anomalyStr += " 不可能操作";
            if (suspectAutoClick) anomalyStr += " 自动点击";
            if (suspectFly) anomalyStr += " 飞行";
        }
        String airStr = "";
        if (isInAir) {
            airStr = String.format(" §7| §c空中(%.1fs)", airTime / 1000.0);
            if (noFallDamage) airStr += " §c无摔落";
        }
        String backStr = isBackwardPlace ? " §7| §e背向放置" : "";
        String freqStr = "";
        if (clicksPerSecond > 0) {
            freqStr = String.format(" §7| 点击§f%.1f/秒", clicksPerSecond);
            if (clickInterval > 0) {
                freqStr += String.format(" §7间隔%dms", clickInterval);
            }
        }
        String consStr = "";
        if (consecutivePlaces > 2) {
            consStr = String.format(" §7| 连续§e%d次", consecutivePlaces);
        }
        String angleStr = "";
        if (lookAngle > 15) {
            angleStr = String.format(" §7| 视线角度§f%.1f°", lookAngle);
        }
        String perfStr = isPerfectPlacement ? " §7| §a完美放置" : "";
        String distStr = "";
        if (distanceToPlayer > 0) {
            distStr = String.format(" §7| 距玩家§f%.2f", distanceToPlayer);
        }
        String vertStr = "";
        if (Math.abs(verticalOffset) > 0.5) {
            vertStr = String.format(" §7| Y偏移§f%.1f", verticalOffset);
        }
        String fallStr = "";
        if (fallDistance > 1.0) {
            fallStr = String.format(" §7| 摔落§f%.1f格", fallDistance);
        }
        String avgStr = "";
        if (avgPlaceSpeed > 0) {
            avgStr = String.format(" §7| 平均§f%.1f格/秒", avgPlaceSpeed);
        }
        return String.format(
            "§e[放置记录] §b%s §7| 第§e#%d§7次\n" +
            "§7  方块: §f%s §7| 位置: §f%d,%d,%d §7| 玩家位置: §f%.1f,%.1f,%.1f\n" +
            "§7  状态: %s%s%s%s%s%s%s%s%s%s%s%s%s\n" +
            "§7  §l总评: %s%s",
            playerName,
            placeIndex,
            blockType,
            blockX, blockY, blockZ,
            playerX, playerY, playerZ,
            stateStr,
            anomalyStr,
            airStr,
            backStr,
            freqStr,
            consStr,
            angleStr,
            perfStr,
            distStr,
            vertStr,
            fallStr,
            avgStr,
            ratingColor,
            rating
        );
    }
    /** 获取评级结果 */
    public String getRating() {
        int suspicionScore = 0;
        StringBuilder reasons = new StringBuilder();
        if (isOnEdge && isSprinting && speed > 0.2) {
            suspicionScore += 2;
            reasons.append("边缘疾跑放置");
        }
        if (avgPlaceSpeed > 5.0) { 
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("放置过快(" + String.format("%.1f", avgPlaceSpeed) + "/秒)");
        } else if (avgPlaceSpeed > 3.0) {
            suspicionScore += 1;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("放置较快");
        }
        if (suspectAimbot) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("朝向异常");
        }
        if (suspectImpossible) {
            suspicionScore += 3;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("不可能操作");
        }
        if (suspectScaffold) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("自动搭路特征");
        }
        if (isBackwardPlace) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("背向放置");
        }
        if (isInAir && !isFlying && fallDistance > 2.0) {
            suspicionScore += 1;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("空中放置");
        }
        if (suspectFly) {
            suspicionScore += 3;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("疑似飞行");
        }
        if (suspectAutoClick) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("疑似自动点击");
        }
        if (isPerfectPlacement && avgPlaceSpeed > 3.0) {
            suspicionScore += 1;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("过于精准");
        }
        if (lookAngle > 60) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("视线偏离大(" + String.format("%.1f", lookAngle) + "°)");
        }
        if (clicksPerSecond > 8) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("点击过快(" + String.format("%.1f", clicksPerSecond) + "/秒)");
        }
        if (suspicionScore >= 5) {
            return "§c异常§7(" + reasons + ")";
        } else if (suspicionScore >= 2) {
            return "§e可疑§7(" + reasons + ")";
        } else {
            return "§a正常";
        }
    }
    /** 获取玩家UUID */
    public UUID getPlayerUUID() {
        return playerUUID;
    }
    /** 设置玩家UUID */
    public void setPlayerUUID(UUID playerUUID) {
        this.playerUUID = playerUUID;
    }
    /** 获取玩家名称 */
    public String getPlayerName() {
        return playerName;
    }
    /** 设置玩家名称 */
    public void setPlayerName(String playerName) {
        this.playerName = playerName;
    }
    /** 获取tick值 */
    public int getTick() {
        return tick;
    }
    /** 设置tick值 */
    public void setTick(int tick) {
        this.tick = tick;
    }
    /** 获取时间戳 */
    public long getTimestamp() {
        return timestamp;
    }
    /** 设置时间戳 */
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
    /** 获取方块类型 */
    public String getBlockType() {
        return blockType;
    }
    /** 设置方块类型 */
    public void setBlockType(String blockType) {
        this.blockType = blockType;
    }
    /** 获取方块X坐标 */
    public int getBlockX() {
        return blockX;
    }
    /** 设置方块X坐标 */
    public void setBlockX(int blockX) {
        this.blockX = blockX;
    }
    /** 获取方块Y坐标 */
    public int getBlockY() {
        return blockY;
    }
    /** 设置方块Y坐标 */
    public void setBlockY(int blockY) {
        this.blockY = blockY;
    }
    /** 获取方块Z坐标 */
    public int getBlockZ() {
        return blockZ;
    }
    /** 设置方块Z坐标 */
    public void setBlockZ(int blockZ) {
        this.blockZ = blockZ;
    }
    /** 获取玩家X坐标 */
    public double getPlayerX() {
        return playerX;
    }
    /** 设置玩家X坐标 */
    public void setPlayerX(double playerX) {
        this.playerX = playerX;
    }
    /** 获取玩家Y坐标 */
    public double getPlayerY() {
        return playerY;
    }
    /** 设置玩家Y坐标 */
    public void setPlayerY(double playerY) {
        this.playerY = playerY;
    }
    /** 获取玩家Z坐标 */
    public double getPlayerZ() {
        return playerZ;
    }
    /** 设置玩家Z坐标 */
    public void setPlayerZ(double playerZ) {
        this.playerZ = playerZ;
    }
    /** 获取玩家偏航角 */
    public float getPlayerYaw() {
        return playerYaw;
    }
    /** 设置玩家偏航角 */
    public void setPlayerYaw(float playerYaw) {
        this.playerYaw = playerYaw;
    }
    /** 获取玩家俯仰角 */
    public float getPlayerPitch() {
        return playerPitch;
    }
    /** 设置玩家俯仰角 */
    public void setPlayerPitch(float playerPitch) {
        this.playerPitch = playerPitch;
    }
    /** 是否疾跑状态 */
    public boolean isSprinting() {
        return isSprinting;
    }
    /** 设置疾跑状态 */
    public void setSprinting(boolean sprinting) {
        isSprinting = sprinting;
    }
    /** 是否潜行状态 */
    public boolean isSneaking() {
        return isSneaking;
    }
    /** 设置潜行状态 */
    public void setSneaking(boolean sneaking) {
        isSneaking = sneaking;
    }
    /** 是否飞行状态 */
    public boolean isFlying() {
        return isFlying;
    }
    /** 设置飞行状态 */
    public void setFlying(boolean flying) {
        isFlying = flying;
    }
    /** 获取摔落距离 */
    public double getFallDistance() {
        return fallDistance;
    }
    /** 设置摔落距离 */
    public void setFallDistance(double fallDistance) {
        this.fallDistance = fallDistance;
    }
    /** 获取移动速度 */
    public double getSpeed() {
        return speed;
    }
    /** 设置移动速度 */
    public void setSpeed(double speed) {
        this.speed = speed;
    }
    /** 获取放置次数 */
    public int getPlaceCount() {
        return placeCount;
    }
    /** 设置放置次数 */
    public void setPlaceCount(int placeCount) {
        this.placeCount = placeCount;
    }
    /** 获取平均放置速度 */
    public double getAvgPlaceSpeed() {
        return avgPlaceSpeed;
    }
    /** 设置平均放置速度 */
    public void setAvgPlaceSpeed(double avgPlaceSpeed) {
        this.avgPlaceSpeed = avgPlaceSpeed;
    }
    /** 是否处于边缘 */
    public boolean isOnEdge() {
        return isOnEdge;
    }
    /** 设置边缘状态 */
    public void setOnEdge(boolean onEdge) {
        isOnEdge = onEdge;
    }
    /** 获取距上次距离 */
    public double getDistanceToLast() {
        return distanceToLast;
    }
    /** 设置距上次距离 */
    public void setDistanceToLast(double distanceToLast) {
        this.distanceToLast = distanceToLast;
    }
    /** 获取放置序号 */
    public int getPlaceIndex() {
        return placeIndex;
    }
    /** 设置放置序号 */
    public void setPlaceIndex(int placeIndex) {
        this.placeIndex = placeIndex;
    }
    /** 是否疑似自动搭路 */
    public boolean isSuspectScaffold() {
        return suspectScaffold;
    }
    /** 设置自动搭路嫌疑 */
    public void setSuspectScaffold(boolean suspectScaffold) {
        this.suspectScaffold = suspectScaffold;
    }
    /** 是否疑似自动瞄准 */
    public boolean isSuspectAimbot() {
        return suspectAimbot;
    }
    /** 设置自动瞄准嫌疑 */
    public void setSuspectAimbot(boolean suspectAimbot) {
        this.suspectAimbot = suspectAimbot;
    }
    /** 是否疑似不可能操作 */
    public boolean isSuspectImpossible() {
        return suspectImpossible;
    }
    /** 设置不可能操作嫌疑 */
    public void setSuspectImpossible(boolean suspectImpossible) {
        this.suspectImpossible = suspectImpossible;
    }
    /** 获取视线角度 */
    public double getLookAngle() {
        return lookAngle;
    }
    /** 设置视线角度 */
    public void setLookAngle(double lookAngle) {
        this.lookAngle = lookAngle;
    }
    /** 是否背向放置 */
    public boolean isBackwardPlace() {
        return isBackwardPlace;
    }
    /** 设置背向放置状态 */
    public void setBackwardPlace(boolean backwardPlace) {
        isBackwardPlace = backwardPlace;
    }
    /** 获取偏航变化率 */
    public double getYawChangeRate() {
        return yawChangeRate;
    }
    /** 设置偏航变化率 */
    public void setYawChangeRate(double yawChangeRate) {
        this.yawChangeRate = yawChangeRate;
    }
    /** 获取点击间隔 */
    public long getClickInterval() {
        return clickInterval;
    }
    /** 设置点击间隔 */
    public void setClickInterval(long clickInterval) {
        this.clickInterval = clickInterval;
    }
    /** 获取每秒点击数 */
    public double getClicksPerSecond() {
        return clicksPerSecond;
    }
    /** 设置每秒点击数 */
    public void setClicksPerSecond(double clicksPerSecond) {
        this.clicksPerSecond = clicksPerSecond;
    }
    /** 获取连续放置次数 */
    public int getConsecutivePlaces() {
        return consecutivePlaces;
    }
    /** 设置连续放置次数 */
    public void setConsecutivePlaces(int consecutivePlaces) {
        this.consecutivePlaces = consecutivePlaces;
    }
    /** 是否在空中 */
    public boolean isInAir() {
        return isInAir;
    }
    /** 设置空中状态 */
    public void setInAir(boolean inAir) {
        isInAir = inAir;
    }
    /** 获取滞空时间 */
    public double getAirTime() {
        return airTime;
    }
    /** 设置滞空时间 */
    public void setAirTime(double airTime) {
        this.airTime = airTime;
    }
    /** 是否无摔落伤害 */
    public boolean isNoFallDamage() {
        return noFallDamage;
    }
    /** 设置无摔落伤害 */
    public void setNoFallDamage(boolean noFallDamage) {
        this.noFallDamage = noFallDamage;
    }
    /** 获取与玩家距离 */
    public double getDistanceToPlayer() {
        return distanceToPlayer;
    }
    /** 设置与玩家距离 */
    public void setDistanceToPlayer(double distanceToPlayer) {
        this.distanceToPlayer = distanceToPlayer;
    }
    /** 获取垂直偏移 */
    public double getVerticalOffset() {
        return verticalOffset;
    }
    /** 设置垂直偏移 */
    public void setVerticalOffset(double verticalOffset) {
        this.verticalOffset = verticalOffset;
    }
    /** 是否完美放置 */
    public boolean isPerfectPlacement() {
        return isPerfectPlacement;
    }
    /** 设置完美放置状态 */
    public void setPerfectPlacement(boolean perfectPlacement) {
        isPerfectPlacement = perfectPlacement;
    }
    /** 是否疑似自动点击 */
    public boolean isSuspectAutoClick() {
        return suspectAutoClick;
    }
    /** 设置自动点击嫌疑 */
    public void setSuspectAutoClick(boolean suspectAutoClick) {
        this.suspectAutoClick = suspectAutoClick;
    }
    /** 是否疑似飞行 */
    public boolean isSuspectFly() {
        return suspectFly;
    }
    /** 设置飞行嫌疑 */
    public void setSuspectFly(boolean suspectFly) {
        this.suspectFly = suspectFly;
    }
}