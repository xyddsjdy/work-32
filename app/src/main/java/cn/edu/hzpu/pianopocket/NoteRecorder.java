package cn.edu.hzpu.pianopocket;

import android.os.SystemClock;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 录制器：开始录制时取一次单调时间作为基准，之后所有按下 / 松开时间都是相对该基准的偏移。
 * 每个触点单独持有一个 NoteEvent，因此交叠的和弦可以被正确配对。
 */
public final class NoteRecorder {

    /** 可替换的单调时钟，便于在 JVM 单测里注入假时间。 */
    public interface Clock {
        long nowMs();
    }

    private final Clock clock;
    private final List<NoteEvent> events = new ArrayList<>();
    private final Map<Integer, NoteEvent> openByPointer = new HashMap<>();
    private boolean recording;
    private long baseMs;

    public NoteRecorder() {
        this(SystemClock::elapsedRealtime);
    }

    NoteRecorder(@NonNull Clock clock) {
        this.clock = clock;
    }

    public boolean isRecording() {
        return recording;
    }

    /** 从按下第一键之前的时刻开始计，返回录制时长。 */
    public long getElapsedMs() {
        return recording ? Math.max(0L, clock.nowMs() - baseMs) : 0L;
    }

    public int getEventCount() {
        return events.size();
    }

    public void start() {
        events.clear();
        openByPointer.clear();
        baseMs = clock.nowMs();
        recording = true;
    }

    /** 记录一次按下，并把这个事件挂到触点 id 上，等待同一个 id 松开。 */
    public void noteOn(@NonNull String note, int pointerId) {
        if (!recording) {
            return;
        }
        long now = relativeNow();
        NoteEvent previous = openByPointer.remove(pointerId);
        if (previous != null) {
            previous.close(now);
        }
        NoteEvent event = new NoteEvent(note, now);
        events.add(event);
        openByPointer.put(pointerId, event);
    }

    /** 记录一次松开，只结束该触点对应的那个事件。 */
    public void noteOff(int pointerId) {
        if (!recording) {
            return;
        }
        NoteEvent event = openByPointer.remove(pointerId);
        if (event != null) {
            event.close(relativeNow());
        }
    }

    /**
     * 结束录制：为仍按住的音补齐结束时间，返回按开始时间排序的快照。
     * 空录制返回空列表，调用方据此提示重试。
     */
    @NonNull
    public List<NoteEvent> finish() {
        if (!recording) {
            return Collections.emptyList();
        }
        long now = relativeNow();
        for (NoteEvent event : openByPointer.values()) {
            event.close(now);
        }
        openByPointer.clear();
        recording = false;
        List<NoteEvent> snapshot = new ArrayList<>(events);
        Collections.sort(snapshot,
                (left, right) -> Long.compare(left.getStartMs(), right.getStartMs()));
        return snapshot;
    }

    private long relativeNow() {
        return Math.max(0L, clock.nowMs() - baseMs);
    }
}
