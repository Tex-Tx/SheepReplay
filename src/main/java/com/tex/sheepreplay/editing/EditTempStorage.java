package com.tex.sheepreplay.editing;
import com.tex.sheepreplay.serialization.SerializationUtil;
import com.tex.sheepreplay.model.EditSegment;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.model.TickData;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
public class EditTempStorage {
    private final File tempDir;
    public EditTempStorage(File storageDir) {
        this.tempDir = new File(storageDir, "editing_temp");
        if (!tempDir.exists()) {
            tempDir.mkdirs();
        }
    }
    public File getTempDir() {
        return tempDir;
    }
    public String tempName(java.util.UUID playerId) {
        return "editing_" + playerId;
    }
    public File tempFile(java.util.UUID playerId) {
        return new File(tempDir, tempName(playerId) + ".sheep");
    }
    public void saveTemp(ReplaySession session, java.util.UUID playerId) {
        try {
            SerializationUtil.serialize(session,
                    tempFile(playerId).getAbsolutePath());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    public ReplaySession loadTemp(java.util.UUID playerId) {
        File f = tempFile(playerId);
        if (!f.exists()) {
            return null;
        }
        try {
            return SerializationUtil.deserialize(f.getAbsolutePath());
        } catch (Exception e) {
            return null;
        }
    }
    public void deleteTemp(java.util.UUID playerId) {
        File f = tempFile(playerId);
        if (f.exists()) {
            f.delete();
        }
    }
    public ReplaySession generateFromSegments(ReplaySession base, List<EditSegment> segments) {
        if (base == null || segments == null || segments.isEmpty()) {
            return base;
        }
        List<EditSegment> ordered = new ArrayList<>(segments);
        ordered.sort((a, b) -> Integer.compare(a.getStartTick(), b.getStartTick()));
        List<TickData> newTicks = new ArrayList<>();
        for (EditSegment seg : ordered) {
            int start = Math.max(0, seg.getStartTick());
            int end = Math.min(base.getTotalTicks() - 1, seg.getEndTick());
            for (int t = start; t <= end; t++) {
                TickData td = base.getTickData(t);
                if (td != null) {
                    newTicks.add(td);
                }
            }
        }
        if (newTicks.isEmpty()) {
            return base;
        }
        ReplaySession result = new ReplaySession(base.getName(), base.getCreatorId());
        result.setTickDataList(newTicks);
        if (base.getWorldSnapshot() != null) {
            result.setWorldSnapshot(base.getWorldSnapshot());
        }
        if (base.getMetadata() != null) {
            result.setMetadata(base.getMetadata());
        }
        if (base.getParticipantNames() != null) {
            result.setParticipantNames(base.getParticipantNames());
        }
        result.setStartTime(base.getStartTime());
        result.setEndTime(base.getEndTime());
        return result;
    }
}