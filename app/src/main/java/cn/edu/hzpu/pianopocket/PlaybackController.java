package cn.edu.hzpu.pianopocket;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 回放调度：按事件相对起点在主线程 postDelayed，分别调度起音与停音。
 * 半速只把时间轴乘以 2，播放速率仍为 1.0，因此音高不变。
 */
public final class PlaybackController {

    /** 回放状态回调，全部在主线程。 */
    public interface Listener {
        /** 当前应当点亮的键，用于琴键同步亮灭。 */
        void onNotesChanged(@NonNull Set<String> litNotes);

        void onPlaybackFinished();
    }

    private static final String TAG = "PocketPiano";
    /** 事件没有结束时间时，按音源 2 秒自然衰减处理。 */
    private static final long DEFAULT_TAIL_MS = 2000L;
    private static final long MIN_DURATION_MS = 60L;
    private static final long FINISH_MARGIN_MS = 80L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final PianoSoundBank soundBank;
    private final Listener listener;
    private final Map<Integer, Integer> streamByEventIndex = new HashMap<>();
    private final Map<String, Integer> litCounts = new HashMap<>();
    private boolean playing;

    public PlaybackController(@NonNull PianoSoundBank soundBank, @NonNull Listener listener) {
        this.soundBank = soundBank;
        this.listener = listener;
    }

    public boolean isPlaying() {
        return playing;
    }

    /**
     * 从头开始播放一段事件。
     *
     * @param speed 1.0 为原速，2.0 为半速（时间偏移放大两倍）
     */
    public void play(@NonNull List<NoteEvent> events, float speed) {
        stop();
        if (events.isEmpty()) {
            return;
        }
        List<NoteEvent> ordered = new ArrayList<>(events);
        Collections.sort(ordered, Comparator.comparingLong(NoteEvent::getStartMs));

        playing = true;
        long finishAt = 0L;
        for (int i = 0; i < ordered.size(); i++) {
            NoteEvent event = ordered.get(i);
            int index = i;
            long startAt = scale(event.getStartMs(), speed);
            long endAt = scale(resolveEndMs(event), speed);
            handler.postDelayed(() -> startEvent(index, event.getNote()), startAt);
            handler.postDelayed(() -> stopEvent(index, event.getNote()), endAt);
            finishAt = Math.max(finishAt, endAt);
            Log.d(TAG, "调度回放：" + event.getNote() + " 起=" + startAt + "ms 止=" + endAt
                    + "ms 倍率=" + speed);
        }
        handler.postDelayed(this::finish, finishAt + FINISH_MARGIN_MS);
        listener.onNotesChanged(Collections.emptySet());
        Log.i(TAG, "开始回放：事件数=" + ordered.size() + "，半速=" + (speed > 1f));
    }

    /** 立即停音、取消所有待触发事件并清空亮键。 */
    public void stop() {
        handler.removeCallbacksAndMessages(null);
        for (Integer streamId : new ArrayList<>(streamByEventIndex.values())) {
            soundBank.stop(streamId);
        }
        streamByEventIndex.clear();
        boolean wasLit = !litCounts.isEmpty();
        litCounts.clear();
        if (playing || wasLit) {
            Log.i(TAG, "回放停止：已停音并取消待触发事件");
        }
        playing = false;
        listener.onNotesChanged(Collections.emptySet());
    }

    private void startEvent(int index, @NonNull String note) {
        int streamId = soundBank.play(note);
        if (streamId != 0) {
            streamByEventIndex.put(index, streamId);
        }
        int count = litCounts.getOrDefault(note, 0) + 1;
        litCounts.put(note, count);
        listener.onNotesChanged(new HashSet<>(litCounts.keySet()));
        Log.d(TAG, "回放起音：" + note + " stream=" + streamId);
    }

    private void stopEvent(int index, @NonNull String note) {
        Integer streamId = streamByEventIndex.remove(index);
        if (streamId != null) {
            soundBank.stop(streamId);
        }
        Integer count = litCounts.get(note);
        if (count == null || count <= 1) {
            litCounts.remove(note);
        } else {
            litCounts.put(note, count - 1);
        }
        listener.onNotesChanged(new HashSet<>(litCounts.keySet()));
        Log.d(TAG, "回放停音：" + note);
    }

    private void finish() {
        playing = false;
        litCounts.clear();
        listener.onNotesChanged(Collections.emptySet());
        listener.onPlaybackFinished();
        Log.i(TAG, "回放结束");
    }

    private static long resolveEndMs(@NonNull NoteEvent event) {
        long start = event.getStartMs();
        long end = event.isOpen() ? start + DEFAULT_TAIL_MS : event.getEndMs();
        return end <= start ? start + MIN_DURATION_MS : end;
    }

    private static long scale(long timeMs, float speed) {
        return Math.max(0L, Math.round(timeMs * speed));
    }
}
