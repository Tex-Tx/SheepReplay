package com.tex.sheepreplay.replay;
import org.bukkit.scheduler.BukkitRunnable;

/** 回放tick任务 */
public class ReplayTickTask extends BukkitRunnable {
    private final ReplayEngine engine;
    /** 构造tick任务 */
    public ReplayTickTask(ReplayEngine engine) {
        this.engine = engine;
    }
    /** 执行tick推进 */
    @Override
    public void run() {
        try {
            engine.advanceTick();
        } catch (Exception e) {
            e.printStackTrace();
            engine.stopReplay();
        }
    }
}