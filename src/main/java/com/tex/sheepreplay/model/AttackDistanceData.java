package com.tex.sheepreplay.model;
import java.util.UUID;
/** 攻击距离数据 */
public class AttackDistanceData {
    private UUID attackerUUID;      
    private UUID victimUUID;        
    private String attackerName;    
    private String victimName;      
    private int tick;               
    private long timestamp;         
    private double eyeDistance;         
    private double hitboxDistance;      
    private double footDistance;        
    private double reachDistance;       
    private double compensatedDistance; 
    private String weapon;          
    private boolean isSprinting;    
    private boolean isSneaking;     
    private int attackCount;        
    private int attackerPing;           
    private int victimPing;             
    private double attackerSpeed;       
    private double victimSpeed;         
    private double victimVelocityX;     
    private double victimVelocityY;     
    private double victimVelocityZ;     
    private int knockbackLevel;         
    private boolean victimHasWallBehind; 
    private double victimKnockbackResist; 
    private double attackerMoveDistance; 
    private int attackerMoveTicks;       
    private boolean suspectTeleport;     
    private boolean suspectFakeLag;      
    private float attackerYaw;           
    private float attackerPitch;         
    private double lookAngle;            
    private double yawChangeRate;        
    private double pitchChangeRate;      
    private boolean suspectAimbot;       
    private long lastAttackInterval;     
    private double recentHitRate;        
    private int consecutiveHits;         
    private boolean suspectAutoClick;    
    private double attackerYVelocity;    
    private double attackerYChange;      
    private boolean suspectFly;          
    private boolean suspectNoFall;       
    private boolean suspectInvalidMove;  
    private double directionConsistency; 
    /** 空构造方法 */
    public AttackDistanceData() {
    }
    /** 获取攻击者UUID */
    public UUID getAttackerUUID() {
        return attackerUUID;
    }
    /** 设置攻击者UUID */
    public void setAttackerUUID(UUID attackerUUID) {
        this.attackerUUID = attackerUUID;
    }
    /** 获取受害者UUID */
    public UUID getVictimUUID() {
        return victimUUID;
    }
    /** 设置受害者UUID */
    public void setVictimUUID(UUID victimUUID) {
        this.victimUUID = victimUUID;
    }
    /** 获取攻击者名称 */
    public String getAttackerName() {
        return attackerName;
    }
    /** 设置攻击者名称 */
    public void setAttackerName(String attackerName) {
        this.attackerName = attackerName;
    }
    /** 获取受害者名称 */
    public String getVictimName() {
        return victimName;
    }
    /** 设置受害者名称 */
    public void setVictimName(String victimName) {
        this.victimName = victimName;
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
    /** 获取眼睛距离 */
    public double getEyeDistance() {
        return eyeDistance;
    }
    /** 设置眼睛距离 */
    public void setEyeDistance(double eyeDistance) {
        this.eyeDistance = eyeDistance;
    }
    /** 获取碰撞箱距离 */
    public double getHitboxDistance() {
        return hitboxDistance;
    }
    /** 设置碰撞箱距离 */
    public void setHitboxDistance(double hitboxDistance) {
        this.hitboxDistance = hitboxDistance;
    }
    /** 获取脚部距离 */
    public double getFootDistance() {
        return footDistance;
    }
    /** 设置脚部距离 */
    public void setFootDistance(double footDistance) {
        this.footDistance = footDistance;
    }
    /** 获取实际触及距离 */
    public double getReachDistance() {
        return reachDistance;
    }
    /** 设置实际触及距离 */
    public void setReachDistance(double reachDistance) {
        this.reachDistance = reachDistance;
    }
    /** 获取武器名称 */
    public String getWeapon() {
        return weapon;
    }
    /** 设置武器名称 */
    public void setWeapon(String weapon) {
        this.weapon = weapon;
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
        String knockbackStr = knockbackLevel > 0 ? "§e" + knockbackLevel : "§70";
        String wallStr = victimHasWallBehind ? "§c有墙" : "§a无墙";
        String stateStr = "";
        stateStr += isSprinting ? "§a疾跑" : "§c步行";
        if (isSneaking) stateStr += " §e潜行";
        String moveStr = "";
        if (suspectTeleport || suspectFakeLag || suspectFly || suspectInvalidMove) {
            moveStr = " §7| §c异常: ";
            if (suspectTeleport) moveStr += "瞬移";
            if (suspectFakeLag) moveStr += " 假延迟";
            if (suspectFly) moveStr += " 飞行";
            if (suspectInvalidMove) moveStr += " 非法移动";
        }
        String aimStr = "";
        if (suspectAimbot || suspectAutoClick || lookAngle > 20) {
            aimStr = String.format(" §7| 瞄准: 角度§f%.1f°", lookAngle);
            if (suspectAimbot) aimStr += " §c自动瞄准";
            if (suspectAutoClick) aimStr += " §e自动点击";
        }
        String freqStr = "";
        if (lastAttackInterval > 0) {
            freqStr = String.format(" §7| 间隔§f%dms", lastAttackInterval);
        }
        String hitStr = "";
        if (recentHitRate > 0) {
            hitStr = String.format(" §7| 命中率§f%.0f%%", recentHitRate * 100);
            if (consecutiveHits > 3) {
                hitStr += String.format(" §e连击%d", consecutiveHits);
            }
        }
        String speedStr = "";
        if (attackerSpeed > 0.05) {
            speedStr = String.format(" §7| 速度§f%.2f", attackerSpeed);
        }
        String vertStr = "";
        if (Math.abs(attackerYVelocity) > 0.1 || suspectFly || suspectNoFall) {
            vertStr = String.format(" §7| Y速度§f%.2f", attackerYVelocity);
            if (suspectNoFall) vertStr += " §c无摔落";
        }
        String rotStr = "";
        if (yawChangeRate > 30 || pitchChangeRate > 20) {
            rotStr = String.format(" §7| 旋转 yaw§f%.0f°/s pitch§f%.0f°/s", yawChangeRate, pitchChangeRate);
        }
        String dirStr = "";
        if (Math.abs(directionConsistency) > 0.1) {
            dirStr = String.format(" §7| 方向一致性§f%.2f", directionConsistency);
        }
        return String.format(
            "§e[攻击记录] §b%s §7-> §c%s §7| 第§e#%d§7次\n" +
            "§7  距离: 眼睛§f%.3f §7| 碰撞箱§f%.3f §7| 延迟补偿§f%.3f §7| 脚部§f%.3f §7| 实际§f%.3f\n" +
            "§7  网络: Ping§f%dms §7| 武器§f%s §7| 击退%s §7| 身后%s §7| %s%s%s%s%s%s%s%s\n" +
            "§7  §l总评: %s%s",
            attackerName,
            victimName,
            attackCount,
            eyeDistance,
            hitboxDistance,
            compensatedDistance,
            footDistance,
            reachDistance,
            attackerPing,
            weapon != null ? weapon : "空手",
            knockbackStr,
            wallStr,
            stateStr,
            moveStr,
            aimStr,
            freqStr,
            hitStr,
            speedStr,
            vertStr,
            rotStr,
            dirStr,
            ratingColor,
            rating
        );
    }
    /** 获取评级结果 */
    public String getRating() {
        int suspicionScore = 0;
        StringBuilder reasons = new StringBuilder();
        if (hitboxDistance > 3.5) {
            suspicionScore += 3;
            reasons.append("距离过远");
        } else if (hitboxDistance > 3.0) {
            suspicionScore += 1;
            reasons.append("距离偏远");
        }
        if (compensatedDistance > 3.5) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("补偿后仍过远");
        }
        if (attackerPing > 300) {
            suspicionScore += 1;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("高Ping(" + attackerPing + "ms)");
        }
        if (eyeDistance > 0 && compensatedDistance > 0) {
            double ratio = eyeDistance / compensatedDistance;
            if (ratio > 1.5) {
                suspicionScore += 1;
                if (reasons.length() > 0) reasons.append(", ");
                reasons.append("补偿比异常");
            }
        }
        if (victimSpeed > 0.3 && compensatedDistance > 3.0) {
            suspicionScore += 1;
        }
        if (suspectTeleport) {
            suspicionScore += 3;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("疑似瞬移");
        }
        if (suspectFakeLag) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("疑似假延迟");
        }
        if (knockbackLevel >= 2 && hitboxDistance > 3.0 && !victimHasWallBehind) {
            suspicionScore += 1;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("高击退远距命中");
        }
        if (lookAngle > 45) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("视线偏离大(" + String.format("%.1f", lookAngle) + "°)");
        } else if (lookAngle > 30) {
            suspicionScore += 1;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("视线偏离");
        }
        if (suspectAimbot) {
            suspicionScore += 3;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("疑似自动瞄准");
        }
        if (suspectAutoClick) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("疑似自动点击");
        }
        if (suspectFly) {
            suspicionScore += 3;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("疑似飞行");
        }
        if (suspectInvalidMove) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("非法移动");
        }
        if (recentHitRate > 0.95 && consecutiveHits > 5) {
            suspicionScore += 1;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("命中率异常");
        }
        if (yawChangeRate > 90 || pitchChangeRate > 45) {
            suspicionScore += 2;
            if (reasons.length() > 0) reasons.append(", ");
            reasons.append("旋转异常");
        }
        if (suspicionScore >= 6) {
            return "§c异常§7(" + reasons + ")";
        } else if (suspicionScore >= 3) {
            return "§e可疑§7(" + reasons + ")";
        } else {
            return "§a正常";
        }
    }
    /** 获取最大距离 */
    public double getMaxDistance() {
        return Math.max(Math.max(eyeDistance, hitboxDistance), Math.max(footDistance, reachDistance));
    }
    /** 获取最小距离 */
    public double getMinDistance() {
        return Math.min(Math.min(eyeDistance, hitboxDistance), Math.min(footDistance, reachDistance));
    }
    /** 获取攻击次数 */
    public int getAttackCount() {
        return attackCount;
    }
    /** 设置攻击次数 */
    public void setAttackCount(int attackCount) {
        this.attackCount = attackCount;
    }
    /** 获取补偿后距离 */
    public double getCompensatedDistance() {
        return compensatedDistance;
    }
    /** 设置补偿后距离 */
    public void setCompensatedDistance(double compensatedDistance) {
        this.compensatedDistance = compensatedDistance;
    }
    /** 获取攻击者延迟 */
    public int getAttackerPing() {
        return attackerPing;
    }
    /** 设置攻击者延迟 */
    public void setAttackerPing(int attackerPing) {
        this.attackerPing = attackerPing;
    }
    /** 获取受害者延迟 */
    public int getVictimPing() {
        return victimPing;
    }
    /** 设置受害者延迟 */
    public void setVictimPing(int victimPing) {
        this.victimPing = victimPing;
    }
    /** 获取攻击者速度 */
    public double getAttackerSpeed() {
        return attackerSpeed;
    }
    /** 设置攻击者速度 */
    public void setAttackerSpeed(double attackerSpeed) {
        this.attackerSpeed = attackerSpeed;
    }
    /** 获取受害者速度 */
    public double getVictimSpeed() {
        return victimSpeed;
    }
    /** 设置受害者速度 */
    public void setVictimSpeed(double victimSpeed) {
        this.victimSpeed = victimSpeed;
    }
    /** 获取受害者X速度 */
    public double getVictimVelocityX() {
        return victimVelocityX;
    }
    /** 设置受害者X速度 */
    public void setVictimVelocityX(double victimVelocityX) {
        this.victimVelocityX = victimVelocityX;
    }
    /** 获取受害者Y速度 */
    public double getVictimVelocityY() {
        return victimVelocityY;
    }
    /** 设置受害者Y速度 */
    public void setVictimVelocityY(double victimVelocityY) {
        this.victimVelocityY = victimVelocityY;
    }
    /** 获取受害者Z速度 */
    public double getVictimVelocityZ() {
        return victimVelocityZ;
    }
    /** 设置受害者Z速度 */
    public void setVictimVelocityZ(double victimVelocityZ) {
        this.victimVelocityZ = victimVelocityZ;
    }
    /** 获取击退等级 */
    public int getKnockbackLevel() {
        return knockbackLevel;
    }
    /** 设置击退等级 */
    public void setKnockbackLevel(int knockbackLevel) {
        this.knockbackLevel = knockbackLevel;
    }
    /** 受害者身后是否有墙 */
    public boolean isVictimHasWallBehind() {
        return victimHasWallBehind;
    }
    /** 设置身后有墙状态 */
    public void setVictimHasWallBehind(boolean victimHasWallBehind) {
        this.victimHasWallBehind = victimHasWallBehind;
    }
    /** 获取受害者击退抗性 */
    public double getVictimKnockbackResist() {
        return victimKnockbackResist;
    }
    /** 设置受害者击退抗性 */
    public void setVictimKnockbackResist(double victimKnockbackResist) {
        this.victimKnockbackResist = victimKnockbackResist;
    }
    /** 获取攻击者移动距离 */
    public double getAttackerMoveDistance() {
        return attackerMoveDistance;
    }
    /** 设置攻击者移动距离 */
    public void setAttackerMoveDistance(double attackerMoveDistance) {
        this.attackerMoveDistance = attackerMoveDistance;
    }
    /** 获取攻击者移动tick数 */
    public int getAttackerMoveTicks() {
        return attackerMoveTicks;
    }
    /** 设置攻击者移动tick数 */
    public void setAttackerMoveTicks(int attackerMoveTicks) {
        this.attackerMoveTicks = attackerMoveTicks;
    }
    /** 是否疑似瞬移 */
    public boolean isSuspectTeleport() {
        return suspectTeleport;
    }
    /** 设置瞬移嫌疑 */
    public void setSuspectTeleport(boolean suspectTeleport) {
        this.suspectTeleport = suspectTeleport;
    }
    /** 是否疑似假延迟 */
    public boolean isSuspectFakeLag() {
        return suspectFakeLag;
    }
    /** 设置假延迟嫌疑 */
    public void setSuspectFakeLag(boolean suspectFakeLag) {
        this.suspectFakeLag = suspectFakeLag;
    }
    /** 获取攻击者偏航角 */
    public float getAttackerYaw() {
        return attackerYaw;
    }
    /** 设置攻击者偏航角 */
    public void setAttackerYaw(float attackerYaw) {
        this.attackerYaw = attackerYaw;
    }
    /** 获取攻击者俯仰角 */
    public float getAttackerPitch() {
        return attackerPitch;
    }
    /** 设置攻击者俯仰角 */
    public void setAttackerPitch(float attackerPitch) {
        this.attackerPitch = attackerPitch;
    }
    /** 获取视线角度 */
    public double getLookAngle() {
        return lookAngle;
    }
    /** 设置视线角度 */
    public void setLookAngle(double lookAngle) {
        this.lookAngle = lookAngle;
    }
    /** 获取偏航变化率 */
    public double getYawChangeRate() {
        return yawChangeRate;
    }
    /** 设置偏航变化率 */
    public void setYawChangeRate(double yawChangeRate) {
        this.yawChangeRate = yawChangeRate;
    }
    /** 获取俯仰变化率 */
    public double getPitchChangeRate() {
        return pitchChangeRate;
    }
    /** 设置俯仰变化率 */
    public void setPitchChangeRate(double pitchChangeRate) {
        this.pitchChangeRate = pitchChangeRate;
    }
    /** 是否疑似自动瞄准 */
    public boolean isSuspectAimbot() {
        return suspectAimbot;
    }
    /** 设置自动瞄准嫌疑 */
    public void setSuspectAimbot(boolean suspectAimbot) {
        this.suspectAimbot = suspectAimbot;
    }
    /** 获取上次攻击间隔 */
    public long getLastAttackInterval() {
        return lastAttackInterval;
    }
    /** 设置上次攻击间隔 */
    public void setLastAttackInterval(long lastAttackInterval) {
        this.lastAttackInterval = lastAttackInterval;
    }
    /** 获取近期命中率 */
    public double getRecentHitRate() {
        return recentHitRate;
    }
    /** 设置近期命中率 */
    public void setRecentHitRate(double recentHitRate) {
        this.recentHitRate = recentHitRate;
    }
    /** 获取连续命中次数 */
    public int getConsecutiveHits() {
        return consecutiveHits;
    }
    /** 设置连续命中次数 */
    public void setConsecutiveHits(int consecutiveHits) {
        this.consecutiveHits = consecutiveHits;
    }
    /** 是否疑似自动点击 */
    public boolean isSuspectAutoClick() {
        return suspectAutoClick;
    }
    /** 设置自动点击嫌疑 */
    public void setSuspectAutoClick(boolean suspectAutoClick) {
        this.suspectAutoClick = suspectAutoClick;
    }
    /** 获取攻击者Y速度 */
    public double getAttackerYVelocity() {
        return attackerYVelocity;
    }
    /** 设置攻击者Y速度 */
    public void setAttackerYVelocity(double attackerYVelocity) {
        this.attackerYVelocity = attackerYVelocity;
    }
    /** 获取攻击者Y位移 */
    public double getAttackerYChange() {
        return attackerYChange;
    }
    /** 设置攻击者Y位移 */
    public void setAttackerYChange(double attackerYChange) {
        this.attackerYChange = attackerYChange;
    }
    /** 是否疑似飞行 */
    public boolean isSuspectFly() {
        return suspectFly;
    }
    /** 设置飞行嫌疑 */
    public void setSuspectFly(boolean suspectFly) {
        this.suspectFly = suspectFly;
    }
    /** 是否疑似无摔落 */
    public boolean isSuspectNoFall() {
        return suspectNoFall;
    }
    /** 设置无摔落嫌疑 */
    public void setSuspectNoFall(boolean suspectNoFall) {
        this.suspectNoFall = suspectNoFall;
    }
    /** 是否疑似非法移动 */
    public boolean isSuspectInvalidMove() {
        return suspectInvalidMove;
    }
    /** 设置非法移动嫌疑 */
    public void setSuspectInvalidMove(boolean suspectInvalidMove) {
        this.suspectInvalidMove = suspectInvalidMove;
    }
    /** 获取方向一致性 */
    public double getDirectionConsistency() {
        return directionConsistency;
    }
    /** 设置方向一致性 */
    public void setDirectionConsistency(double directionConsistency) {
        this.directionConsistency = directionConsistency;
    }
}