package com.tex.sheepreplay.storage;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.ReplayMetadata;
import com.tex.sheepreplay.model.ReplaySession;
import java.io.File;
import java.util.List;
public interface StorageManager {
    void init(SheepReplay plugin);
    void saveReplay(ReplaySession session);
    /** 保存回放（录制期分块落盘的快速拼装保存，blockCount<=0 或分块缺失时回退全量序列化） */
    void saveReplay(ReplaySession session, File blockDir, int blockCount);
    ReplaySession loadReplay(String name);
    List<ReplayMetadata> listReplays();
    List<ReplayMetadata> listReplays(int page, int pageSize);
    int getReplayCount();
    long getCacheVersion();
    boolean deleteReplay(String name);
    boolean replayExists(String name);
    File getReplayFile(String name);
    void cleanupExpiredReplays(int retentionDays);
    void rebuildIndex();
    void scanReplays();
}