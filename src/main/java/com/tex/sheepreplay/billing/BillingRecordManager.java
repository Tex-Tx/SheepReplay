package com.tex.sheepreplay.billing;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.util.Lang;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
/** 计费录制管理器 */
public class BillingRecordManager {
    private static final int MAX_DAILY_MINUTES = 720;
    private final SheepReplay plugin;
    private final BalanceManager balanceManager;
    private final DayCardManager dayCardManager;
    private final Map<UUID, BillingRecording> recordings;
    private final Map<UUID, Long> lastMovementTime;
    private final Map<UUID, BossBarDisplay> bossBars;
    /** 构造方法，初始化计费管理器 */
    public BillingRecordManager(SheepReplay plugin, BalanceManager balanceManager, DayCardManager dayCardManager) {
        this.plugin = plugin;
        this.balanceManager = balanceManager;
        this.dayCardManager = dayCardManager;
        this.recordings = new ConcurrentHashMap<>();
        this.lastMovementTime = new ConcurrentHashMap<>();
        this.bossBars = new ConcurrentHashMap<>();
    }
    /** 开始计费录制 */
    public boolean startRecording(Player player, Integer durationMinutes) {
        return startRecording(player, durationMinutes, false);
    }
    /** 开始计费录制，支持单人模式 */
    public boolean startRecording(Player player, Integer durationMinutes, boolean singlePlayerMode) {
        UUID uuid = player.getUniqueId();
        if (isRecording(uuid)) {
            player.sendMessage(Lang.t(player, "§c你已经在录制中！", "§cYou are already recording!"));
            return false;
        }
        if (plugin.getRecordingManager().isPlayerStopCooldown(uuid)) {
            player.sendMessage(Lang.t(player, "§c录制停止后需等待 §e10 §c秒才能再次开始！", "§cPlease wait §e10 §cseconds before starting again after stopping!"));
            return false;
        }
        if (plugin.getRecordingManager().isPlayerSaving(uuid)) {
            player.sendMessage(Lang.t(player, "§c上一次录制的保存仍在进行中，请稍候再试！", "§cPrevious recording is still being saved, please wait!"));
            return false;
        }
        boolean hasDayCard = dayCardManager != null && dayCardManager.hasValidDayCard(uuid);
        long dayCardExpireTime = hasDayCard ? dayCardManager.getDayCardExpireTime(uuid) : 0;
        int balance = balanceManager.getBalance(uuid);
        if (!hasDayCard && balance <= 0) {
            player.sendMessage(Lang.t(player, "§c你的余额不足，无法录制！", "§cYour balance is insufficient, cannot record!"));
            return false;
        }
        int todayRemaining = balanceManager.getTodayRemainingMinutes(uuid);
        if (todayRemaining <= 0) {
            player.sendMessage(Lang.t(player, "§c今日录制时长已用完（每日最多12小时）！", "§cDaily recording time used up (max 12 hours per day)!"));
            player.sendMessage(Lang.t(player, "§c请明天再试！", "§cPlease try again tomorrow!"));
            return false;
        }
        String replayName = plugin.getRecordingManager().generateUnifiedReplayName("billing", player.getWorld().getName());
        BillingRecording recording = new BillingRecording();
        recording.startTime = System.currentTimeMillis();
        recording.durationMinutes = durationMinutes;
        recording.singlePlayerMode = singlePlayerMode;
        recording.usingDayCard = hasDayCard;
        recording.dayCardExpireTime = dayCardExpireTime;
        recording.balanceStartTime = 0; 
        recording.lastReminded50 = false;
        recording.lastReminded25 = false;
        recording.lastReminded1 = false;
        recording.afkReminded = false;
        recording.dayCardExpiredNotified = false;
        recordings.put(uuid, recording);
        lastMovementTime.put(uuid, System.currentTimeMillis());
        BossBarDisplay bar = new BossBarDisplay(plugin, player);
        bar.update(Lang.t(player, "自定义录制中  -  " + formatDuration(0), "Custom recording  -  " + formatDuration(0)), 1.0);
        bossBars.put(uuid, bar);
        boolean accepted = plugin.getRecordingManager().startRecordingAsync(uuid, replayName, started -> {
            if (started) {
                if (hasDayCard) {
                    int remainingDays = dayCardManager.getRemainingDays(uuid);
                    player.sendMessage(Lang.t(player, "§a计费录制已开始！§b(天卡有效，剩余 §e" + remainingDays + " §b天)", "§aBilling recording started!§b(Day card active, §e" + remainingDays + " §bdays left)"));
                } else {
                    player.sendMessage(Lang.t(player, "§a计费录制已开始！", "§aBilling recording started!"));
                }
                if (singlePlayerMode) {
                    player.sendMessage(Lang.t(player, "§e§l当前为单人录制模式，只记录你自己的行为！", "§e§lSingle-player mode: only your own actions are recorded!"));
                }
            } else {
                rollbackRecording(uuid);
                player.sendMessage(Lang.t(player, "§c录制启动失败！", "§cFailed to start recording!"));
            }
        });
        if (!accepted) {
            rollbackRecording(uuid);
            player.sendMessage(Lang.t(player, "§c录制启动失败！", "§cFailed to start recording!"));
            return false;
        }
        player.sendMessage(Lang.t(player, "§a正在准备录制，请稍候…", "§aPreparing recording, please wait…"));
        startBalanceCheckTask(uuid);
        startAFKCheckTask(uuid);
        return true;
    }
    /** 回滚未成功启动的计费录制状态(余额/挂机检查任务检测到无记录后自行取消) */
    private void rollbackRecording(UUID uuid) {
        recordings.remove(uuid);
        BossBarDisplay bar = bossBars.remove(uuid);
        if (bar != null) {
            bar.remove();
        }
    }
    /** 停止录制并结算扣费 */
    public boolean stopRecording(Player player) {
        UUID uuid = player.getUniqueId();
        BillingRecording recording = recordings.remove(uuid);
        if (recording == null) {
            player.sendMessage(Lang.t(player, "§c你没有在录制！", "§cYou are not recording!"));
            return false;
        }
        BossBarDisplay bar = bossBars.remove(uuid);
        if (bar != null) {
            bar.remove();
        }
        plugin.getRecordingManager().stopRecording(uuid);
        long durationMs = System.currentTimeMillis() - recording.startTime;
        int minutesUsed = 0;
        boolean needDeductBalance = false;
        if (recording.usingDayCard) {
            if (recording.dayCardExpireTime > 0 && recording.dayCardExpireTime <= System.currentTimeMillis()) {
                long balanceDurationMs = System.currentTimeMillis() - recording.dayCardExpireTime;
                int secondsUsed = (int) (balanceDurationMs / 1000);
                minutesUsed = secondsUsed / 60;
                if (secondsUsed > 0 && minutesUsed == 0) {
                    minutesUsed = 1;
                }
                needDeductBalance = minutesUsed > 0;
            }
        } else {
            int secondsUsed = (int) (durationMs / 1000);
            minutesUsed = secondsUsed / 60;
            if (secondsUsed > 0 && minutesUsed == 0) {
                minutesUsed = 1;
            }
            needDeductBalance = minutesUsed > 0;
        }
        int actualMinutesUsed = (int) (durationMs / 60000);
        if (durationMs > 0 && actualMinutesUsed == 0) {
            actualMinutesUsed = 1;
        }
        balanceManager.addTodayRecordingMinutes(uuid, actualMinutesUsed);
        if (needDeductBalance && minutesUsed > 0) {
            boolean success = balanceManager.deductBalance(uuid, minutesUsed);
            if (success) {
                if (recording.usingDayCard) {
                    player.sendMessage(Lang.t(player, "§a录制结束！本次录制耗时 §e" + formatDuration(durationMs) + "§a", "§aRecording finished! Duration: §e" + formatDuration(durationMs) + "§a"));
                    player.sendMessage(Lang.t(player, "§e天卡在录制过程中过期，已切换为余额计费", "§eYour day card expired during recording, switched to balance billing"));
                    player.sendMessage(Lang.t(player, "§a扣费时段: §e" + formatDuration(System.currentTimeMillis() - recording.dayCardExpireTime) + "§a，已扣除 §e" + minutesUsed + " §a分钟余额", "§aBilling period: §e" + formatDuration(System.currentTimeMillis() - recording.dayCardExpireTime) + "§a, deducted §e" + minutesUsed + " §amin from balance"));
                } else {
                    player.sendMessage(Lang.t(player, "§a录制结束！本次录制耗时 §e" + formatDuration(durationMs) + "§a，已扣除 §e" + minutesUsed + " §a分钟余额", "§aRecording finished! Duration: §e" + formatDuration(durationMs) + "§a, deducted §e" + minutesUsed + " §amin from balance"));
                }
                player.sendMessage(Lang.t(player, "§a当前余额: §e" + balanceManager.getBalance(uuid) + " §a分钟", "§aCurrent balance: §e" + balanceManager.getBalance(uuid) + " §amin"));
            } else {
                player.sendMessage(Lang.t(player, "§c扣除余额失败！", "§cFailed to deduct balance!"));
            }
        } else if (recording.usingDayCard) {
            player.sendMessage(Lang.t(player, "§a录制结束！本次录制耗时 §e" + formatDuration(durationMs) + "§a", "§aRecording finished! Duration: §e" + formatDuration(durationMs) + "§a"));
            player.sendMessage(Lang.t(player, "§b本次录制使用天卡有效，未扣除余额", "§bDay card was active during recording, no balance deducted"));
            int remainingDays = dayCardManager.getRemainingDays(uuid);
            if (remainingDays > 0) {
                player.sendMessage(Lang.t(player, "§b天卡剩余: §e" + remainingDays + " §b天", "§bDay card remaining: §e" + remainingDays + " §bdays"));
            }
        } else {
            player.sendMessage(Lang.t(player, "§a录制结束！本次录制耗时 §e" + formatDuration(durationMs) + "§a", "§aRecording finished! Duration: §e" + formatDuration(durationMs) + "§a"));
        }
        int todayRemaining = balanceManager.getTodayRemainingMinutes(uuid);
        player.sendMessage(Lang.t(player, "§6今日剩余录制时长: §e" + formatMinutes(todayRemaining), "§6Remaining recording time today: §e" + formatMinutes(todayRemaining)));
        return true;
    }
    /** 玩家退出时停止录制并结算 */
    public void stopRecordingOnQuit(UUID uuid) {
        BillingRecording recording = recordings.remove(uuid);
        if (recording != null) {
            BossBarDisplay bar = bossBars.remove(uuid);
            if (bar != null) {
                bar.remove();
            }
            plugin.getRecordingManager().stopRecording(uuid);
            long durationMs = System.currentTimeMillis() - recording.startTime;
            int minutesUsed = 0;
            boolean needDeductBalance = false;
            if (recording.usingDayCard) {
                if (recording.dayCardExpireTime > 0 && recording.dayCardExpireTime <= System.currentTimeMillis()) {
                    long balanceDurationMs = System.currentTimeMillis() - recording.dayCardExpireTime;
                    int secondsUsed = (int) (balanceDurationMs / 1000);
                    minutesUsed = secondsUsed / 60;
                    if (secondsUsed > 0 && minutesUsed == 0) {
                        minutesUsed = 1;
                    }
                    needDeductBalance = minutesUsed > 0;
                }
            } else {
                int secondsUsed = (int) (durationMs / 1000);
                minutesUsed = secondsUsed / 60;
                if (secondsUsed > 0 && minutesUsed == 0) {
                    minutesUsed = 1;
                }
                needDeductBalance = minutesUsed > 0;
            }
            if (needDeductBalance && minutesUsed > 0) {
                balanceManager.deductBalance(uuid, minutesUsed);
            }
            int actualMinutesUsed = (int) (durationMs / 60000);
            if (durationMs > 0 && actualMinutesUsed == 0) {
                actualMinutesUsed = 1;
            }
            balanceManager.addTodayRecordingMinutes(uuid, actualMinutesUsed);
        }
    }
    /** 判断玩家是否在录制 */
    public boolean isRecording(UUID uuid) {
        return recordings.containsKey(uuid);
    }
    /** 判断是否单人录制模式 */
    public boolean isSinglePlayerMode(UUID uuid) {
        BillingRecording recording = recordings.get(uuid);
        return recording != null && recording.singlePlayerMode;
    }
    /** 判断是否使用天卡录制 */
    public boolean isUsingDayCard(UUID uuid) {
        BillingRecording recording = recordings.get(uuid);
        return recording != null && recording.usingDayCard;
    }
    /** 处理玩家移动事件 */
    public void onPlayerMove(Player player) {
        lastMovementTime.put(player.getUniqueId(), System.currentTimeMillis());
        BillingRecording recording = recordings.get(player.getUniqueId());
        if (recording != null) {
            recording.afkReminded = false;
        }
    }
    /** 启动余额定时检查任务 */
    private void startBalanceCheckTask(UUID uuid) {
        new BukkitRunnable() {
            /** 余额检查任务执行逻辑 */
            @Override
            public void run() {
                if (!recordings.containsKey(uuid)) {
                    this.cancel();
                    return;
                }
                Player player = Bukkit.getPlayer(uuid);
                if (player == null || !player.isOnline()) {
                    this.cancel();
                    return;
                }
                BillingRecording recording = recordings.get(uuid);
                long elapsedMs = System.currentTimeMillis() - recording.startTime;
                BossBarDisplay bar = bossBars.get(uuid);
                if (bar != null) {
                    String barTitle = Lang.t(player, "自定义录制中  -  " + formatDuration(elapsedMs),
                            "Custom recording  -  " + formatDuration(elapsedMs));
                    double barProgress = 1.0;
                    if (!recording.usingDayCard || recording.dayCardExpiredNotified) {
                        int balance = balanceManager.getBalance(uuid);
                        int cappedBalance = Math.min(balance, MAX_DAILY_MINUTES);
                        if (cappedBalance > 0) {
                            long balanceMs = (long) cappedBalance * 60000;
                            long balanceElapsedMs = recording.balanceStartTime > 0
                                    ? System.currentTimeMillis() - recording.balanceStartTime
                                    : elapsedMs;
                            barProgress = Math.max(0.0, Math.min(1.0, (balanceMs - balanceElapsedMs) / (double) balanceMs));
                        } else {
                            barProgress = 0.0;
                        }
                    }
                    bar.update(barTitle, barProgress);
                }
                int currentMinutes = (int) (elapsedMs / 60000);
                if (elapsedMs > 0 && currentMinutes == 0) {
                    currentMinutes = 1;
                }
                int todayRemaining = balanceManager.getTodayRemainingMinutes(uuid);
                if (todayRemaining <= 0) {
                    player.sendMessage(Lang.t(player, "§c今日录制时长已用完（每日最多12小时）！", "§cDaily recording time used up (max 12 hours per day)!"));
                    stopRecording(player);
                    this.cancel();
                    return;
                }
                if (recording.durationMinutes != null && elapsedMs >= (long) recording.durationMinutes * 60000) {
                    player.sendMessage(Lang.t(player, "§c录制时间已到，自动停止！", "§cRecording time is up, auto-stopped!"));
                    stopRecording(player);
                    this.cancel();
                    return;
                }
                if (recording.usingDayCard && recording.dayCardExpireTime > 0) {
                    if (System.currentTimeMillis() >= recording.dayCardExpireTime) {
                        if (!recording.dayCardExpiredNotified) {
                            recording.dayCardExpiredNotified = true;
                            recording.balanceStartTime = System.currentTimeMillis();
                            player.sendMessage(Lang.t(player, "§e§l您的天卡已过期！已自动切换为余额计费模式", "§e§lYour day card has expired! Switched to balance billing"));
                            player.sendMessage(Lang.t(player, "§e之前录制的时间不计算余额，只从现在开始计费", "§eTime recorded before expiry is free; billing starts from now"));
                            playUrgentSound(player);
                        }
                        int balance = balanceManager.getBalance(uuid);
                        if (balance <= 0) {
                            player.sendMessage(Lang.t(player, "§c余额不足，录制已停止！", "§cInsufficient balance, recording stopped!"));
                            stopRecording(player);
                            this.cancel();
                            return;
                        }
                    } else {
                        return;
                    }
                }
                if (!recording.usingDayCard || recording.dayCardExpiredNotified) {
                    int balance = balanceManager.getBalance(uuid);
                    long balanceMs = (long) balance * 60000;
                    long balanceElapsedMs = recording.balanceStartTime > 0
                            ? System.currentTimeMillis() - recording.balanceStartTime
                            : elapsedMs;
                    if (balanceElapsedMs >= balanceMs) {
                        player.sendMessage(Lang.t(player, "§c余额不足，录制已停止！", "§cInsufficient balance, recording stopped!"));
                        stopRecording(player);
                        this.cancel();
                        return;
                    }
                    long remainingMs = balanceMs - balanceElapsedMs;
                    if (remainingMs <= 60000 && remainingMs > 0 && !recording.lastReminded1) {
                        recording.lastReminded1 = true;
                        player.sendMessage(Lang.t(player, "§e余额不足1分钟，将于 " + remainingMs / 1000 + " 秒后停止录制！", "§eLess than 1 minute of balance left, recording stops in " + remainingMs / 1000 + " seconds!"));
                        playUrgentSound(player);
                    }
                    if (balance > 0) {
                        int remainingPercent = (int) (remainingMs * 100 / balanceMs);
                        if (remainingPercent <= 50 && !recording.lastReminded50) {
                            recording.lastReminded50 = true;
                            player.sendMessage(Lang.t(player, "§e余额已过半，当前余额: §6" + (remainingMs / 60000 + 1) + " §e分钟", "§eBalance half used, current balance: §6" + (remainingMs / 60000 + 1) + " §emin"));
                        } else if (remainingPercent <= 25 && !recording.lastReminded25) {
                            recording.lastReminded25 = true;
                            player.sendMessage(Lang.t(player, "§e余额剩余25%，当前余额: §6" + (remainingMs / 60000 + 1) + " §e分钟", "§e25% balance left, current balance: §6" + (remainingMs / 60000 + 1) + " §emin"));
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 20, 20);
    }
    /** 启动挂机检测任务 */
    private void startAFKCheckTask(UUID uuid) {
        new BukkitRunnable() {
            /** 挂机检测任务执行逻辑 */
            @Override
            public void run() {
                if (!recordings.containsKey(uuid)) {
                    this.cancel();
                    return;
                }
                Player player = Bukkit.getPlayer(uuid);
                if (player == null || !player.isOnline()) {
                    this.cancel();
                    return;
                }
                Long lastMove = lastMovementTime.get(uuid);
                if (lastMove == null) {
                    lastMove = System.currentTimeMillis();
                    lastMovementTime.put(uuid, lastMove);
                }
                long afkSeconds = (System.currentTimeMillis() - lastMove) / 1000;
                if (afkSeconds >= 900 && !recordings.get(uuid).afkReminded) {
                    recordings.get(uuid).afkReminded = true;
                    player.sendMessage(Lang.t(player, "§c你已停止移动超过15分钟！5分钟后将自动停止录制！", "§cYou haven't moved for over 15 minutes! Recording will auto-stop in 5 minutes!"));
                    playUrgentSound(player);
                }
                if (afkSeconds >= 1200) {
                    player.sendMessage(Lang.t(player, "§c挂机时间过长，录制已自动停止！", "§cAFK too long, recording auto-stopped!"));
                    stopRecording(player);
                    this.cancel();
                }
            }
        }.runTaskTimer(plugin, 20, 20);
    }
    /** 发送紧急余额不足警告 */
    private void sendUrgentWarning(Player player) {
        for (int i = 0; i < 5; i++) {
            final int finalI = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                player.sendMessage(Lang.t(player, "§c§l余额不足1分钟！即将停止录制！", "§c§lLess than 1 minute of balance! Recording will stop soon!"));
                playUrgentSound(player);
            }, i * 20);
        }
    }
    /** 播放紧急提示音 */
    private void playUrgentSound(Player player) {
        player.playSound(player.getLocation(), Sound.valueOf("NOTE_BASS"), 1.0f, 0.5f);
    }
    /** 格式化时长为分秒 */
    private String formatDuration(long ms) {
        long seconds = ms / 1000;
        long minutes = seconds / 60;
        seconds = seconds % 60;
        return minutes + "分" + seconds + "秒";
    }
    /** 格式化分钟数显示 */
    private String formatMinutes(int minutes) {
        if (minutes >= 60) {
            int hours = minutes / 60;
            int mins = minutes % 60;
            return hours + "小时" + (mins > 0 ? mins + "分钟" : "");
        }
        return minutes + "分钟";
    }
    /** 单次计费录制的数据类 */
    private static class BillingRecording {
        long startTime;
        Integer durationMinutes;
        boolean singlePlayerMode;
        boolean usingDayCard;
        long dayCardExpireTime;
        long balanceStartTime; 
        boolean lastReminded50;
        boolean lastReminded25;
        boolean lastReminded1;
        boolean afkReminded;
        boolean dayCardExpiredNotified;
    }
}