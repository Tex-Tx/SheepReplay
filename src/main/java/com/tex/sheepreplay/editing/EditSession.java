package com.tex.sheepreplay.editing;
import com.tex.sheepreplay.model.EditSegment;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.model.TickData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
public class EditSession {
    private final UUID playerId;
    private final String sourceReplayName;
    private ReplaySession currentSession;
    private final List<EditSegment> segments;
    private int labelCounter;
    private static final int MAX_UNDO = 20;
    private static final int MIN_SEGMENT_TICKS = 20;
    private final java.util.Deque<int[]> undoCounter = new java.util.ArrayDeque<>();
    private final java.util.Deque<List<EditSegment>> undoSegments = new java.util.ArrayDeque<>();
    public EditSession(UUID playerId, String sourceReplayName, ReplaySession initial) {
        this.playerId = playerId;
        this.sourceReplayName = sourceReplayName;
        this.currentSession = initial;
        this.segments = new ArrayList<>();
        this.labelCounter = 1;
        if (initial != null && initial.getTotalTicks() > 0) {
            this.segments.add(new EditSegment(0, initial.getTotalTicks() - 1, 1.0, labelCounter));
        }
    }
    public UUID getPlayerId() {
        return playerId;
    }
    public String getSourceReplayName() {
        return sourceReplayName;
    }
    public ReplaySession getCurrentSession() {
        return currentSession;
    }
    public List<EditSegment> getSegments() {
        return segments;
    }
    public int getSegmentCount() {
        return segments.size();
    }
    public int getTotalTicks() {
        return currentSession != null ? currentSession.getTotalTicks() : 0;
    }
    public boolean cut(int tick) {
        if (segments.size() >= 10) {
            return false;
        }
        int clamped = Math.max(0, Math.min(getTotalTicks() - 1, tick));
        for (int i = 0; i < segments.size(); i++) {
            EditSegment seg = segments.get(i);
            if (seg.contains(clamped) && seg.getStartTick() < clamped && clamped < seg.getEndTick()) {
                int leftLen = clamped - seg.getStartTick() + 1;
                int rightLen = seg.getEndTick() - clamped;
                if (leftLen < MIN_SEGMENT_TICKS || rightLen < MIN_SEGMENT_TICKS) {
                    return false;
                }
                pushUndo();
                double spd = seg.getSpeed();
                EditSegment a = new EditSegment(seg.getStartTick(), clamped, spd, seg.getLabel());
                EditSegment b = new EditSegment(clamped + 1, seg.getEndTick(), spd, ++labelCounter);
                segments.set(i, a);
                segments.add(i + 1, b);
                return true;
            }
        }
        return false;
    }
    public boolean deleteSegment(int index) {
        if (index < 0 || index >= segments.size() || segments.size() <= 1) {
            return false;
        }
        pushUndo();
        segments.remove(index);
        return true;
    }
    public void setSegmentSpeed(int index, double speed) {
        if (index >= 0 && index < segments.size()) {
            pushUndo();
            segments.get(index).setSpeed(speed);
        }
    }
    public void reorder(List<Integer> newOrder) {
        if (newOrder == null || newOrder.isEmpty()) {
            return;
        }
        List<EditSegment> src = new ArrayList<>(segments);
        List<EditSegment> out = new ArrayList<>();
        for (int idx : newOrder) {
            if (idx >= 0 && idx < src.size() && !out.contains(src.get(idx))) {
                out.add(src.get(idx));
            }
        }
        if (out.isEmpty()) {
            return;
        }
        pushUndo();
        segments.clear();
        segments.addAll(out);
    }
    public boolean reorderByLabels(List<Integer> labelOrder) {
        if (labelOrder == null || labelOrder.isEmpty() || labelOrder.size() != segments.size()) {
            return false;
        }
        Map<Integer, EditSegment> byLabel = new java.util.HashMap<>();
        for (EditSegment s : segments) {
            byLabel.put(s.getLabel(), s);
        }
        List<EditSegment> out = new ArrayList<>();
        for (int label : labelOrder) {
            EditSegment s = byLabel.remove(label);
            if (s == null) {
                return false; 
            }
            out.add(s);
        }
        pushUndo();
        segments.clear();
        segments.addAll(out);
        return true;
    }
    public boolean canUndo() {
        return !undoSegments.isEmpty();
    }
    public boolean swapSegments(int i, int j) {
        if (i < 0 || i >= segments.size() || j < 0 || j >= segments.size() || i == j) {
            return false;
        }
        pushUndo();
        java.util.Collections.swap(segments, i, j);
        return true;
    }
    public boolean undo() {
        if (undoSegments.isEmpty()) {
            return false;
        }
        List<EditSegment> snapshot = undoSegments.pop();
        int[] cnt = undoCounter.pop();
        segments.clear();
        for (EditSegment s : snapshot) {
            segments.add(s.copy());
        }
        labelCounter = cnt[0];
        return true;
    }
    private void pushUndo() {
        List<EditSegment> snapshot = new ArrayList<>();
        for (EditSegment s : segments) {
            snapshot.add(s.copy());
        }
        undoSegments.push(snapshot);
        undoCounter.push(new int[]{labelCounter});
        if (undoSegments.size() > MAX_UNDO) {
            undoSegments.removeLast();
            undoCounter.removeLast();
        }
    }
    public ReplaySession regenerate() {
        if (currentSession == null || segments.isEmpty()) {
            return currentSession;
        }
        List<TickData> newTicks = new ArrayList<>();
        for (EditSegment seg : segments) {
            int start = Math.max(0, seg.getStartTick());
            int end = Math.min(currentSession.getTotalTicks() - 1, seg.getEndTick());
            for (int t = start; t <= end; t++) {
                TickData td = currentSession.getTickData(t);
                if (td != null) {
                    newTicks.add(td);
                }
            }
        }
        if (newTicks.isEmpty()) {
            return currentSession;
        }
        ReplaySession result = new ReplaySession(currentSession.getName(), currentSession.getCreatorId());
        result.setTickDataList(newTicks);
        if (currentSession.getWorldSnapshot() != null) {
            result.setWorldSnapshot(currentSession.getWorldSnapshot());
        }
        if (currentSession.getMetadata() != null) {
            result.setMetadata(currentSession.getMetadata());
        }
        if (currentSession.getParticipantNames() != null) {
            result.setParticipantNames(currentSession.getParticipantNames());
        }
        result.setStartTime(currentSession.getStartTime());
        result.setEndTime(currentSession.getEndTime());
        List<EditSegment> newSegs = new ArrayList<>();
        int cursor = 0;
        for (EditSegment seg : segments) {
            int len = seg.durationTicks();
            double spd = seg.getSpeed();
            EditSegment ns = new EditSegment(cursor, cursor + len - 1, spd, seg.getLabel());
            newSegs.add(ns);
            cursor += len;
        }
        this.segments.clear();
        this.segments.addAll(newSegs);
        this.currentSession = result;
        return result;
    }
    public void close() {
    }
}