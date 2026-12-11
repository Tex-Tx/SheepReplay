package com.tex.sheepreplay.api;

/**
 * SheepReplay 插件运行模式
 * <p>
 * RECORD - 录制模式（录制服务器上的对局，用于反作弊举报回放）
 * WATCH  - 观看模式（玩家进入回放世界观看已保存的回放）
 */
public enum SheepReplayMode {
    RECORD,
    WATCH
}
