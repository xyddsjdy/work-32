package cn.edu.hzpu.pianopocket;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 音频层：把 13 个 WAV 交给 SoundPool 异步加载，只有加载完成回调成功后才把键标记为可弹。
 * 每次发声返回独立的 streamId，便于逐指停音。
 */
public final class PianoSoundBank {

    private static final String TAG = "PocketPiano";
    private static final int MAX_STREAMS = 16;
    private static final float DEFAULT_VOLUME = 1f;
    private static final float DEFAULT_RATE = 1f;

    /** 加载进度与失败通知，回调在主线程。 */
    public interface Listener {
        void onReadinessChanged(int readyCount, int totalCount);

        void onLoadFailed(@NonNull String note);
    }

    private final SoundPool soundPool;
    private final Set<String> failedNotes = new HashSet<>();
    private final Map<String, Integer> soundIdByNote = new HashMap<>();
    private final Map<Integer, String> noteBySoundId = new HashMap<>();
    private final Set<Integer> readySoundIds = new HashSet<>();
    private final Set<Integer> activeStreamIds = new HashSet<>();
    private final int totalCount;
    private Listener listener;
    private boolean released;

    public PianoSoundBank(@NonNull Context context, @NonNull List<KeyTable.Entry> keyEntries) {
        this.totalCount = keyEntries.size();
        this.soundPool = new SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                .build();
        // 先挂回调再加载，避免漏掉任何一次加载结果。
        soundPool.setOnLoadCompleteListener((pool, sampleId, status) ->
                onSampleLoaded(sampleId, status));

        for (KeyTable.Entry entry : keyEntries) {
            if (entry.getRawResId() == 0) {
                Log.e(TAG, "缺少音源资源，键不可弹：" + entry.getNote());
                dispatchLoadFailed(entry.getNote());
                continue;
            }
            int soundId = soundPool.load(context, entry.getRawResId(), 1);
            if (soundId == 0) {
                Log.e(TAG, "SoundPool.load 返回 0：" + entry.getNote());
                dispatchLoadFailed(entry.getNote());
                continue;
            }
            soundIdByNote.put(entry.getNote(), soundId);
            noteBySoundId.put(soundId, entry.getNote());
        }
    }

    /** 挂上监听后立刻补发一次当前进度，避免加载早于监听而丢状态。 */
    public void setListener(@NonNull Listener listener) {
        this.listener = listener;
        for (String note : new ArrayList<>(failedNotes)) {
            listener.onLoadFailed(note);
        }
        notifyReadiness();
    }

    private void dispatchLoadFailed(@NonNull String note) {
        failedNotes.add(note);
        if (listener != null) {
            listener.onLoadFailed(note);
        }
    }

    /** 加载结果回调：status == 0 才算真正可播放，load() 的返回值不参与判断。 */
    private void onSampleLoaded(int sampleId, int status) {
        String note = noteBySoundId.get(sampleId);
        if (note == null) {
            return;
        }
        if (status == 0) {
            readySoundIds.add(sampleId);
            Log.i(TAG, "音源就绪：" + note + " (soundId=" + sampleId + ")");
        } else {
            Log.e(TAG, "音源加载失败：" + note + " status=" + status);
            dispatchLoadFailed(note);
        }
        notifyReadiness();
    }

    private void notifyReadiness() {
        if (listener != null) {
            listener.onReadinessChanged(getReadyCount(), totalCount);
        }
    }

    public int getTotalCount() {
        return totalCount;
    }

    public int getReadyCount() {
        return readySoundIds.size();
    }

    public boolean isReady(@NonNull String note) {
        Integer soundId = soundIdByNote.get(note);
        return soundId != null && readySoundIds.contains(soundId);
    }

    /** 当前已就绪的音名快照，用于界面开放对应琴键。 */
    @NonNull
    public Set<String> readyNotes() {
        Set<String> notes = new HashSet<>();
        for (Integer soundId : readySoundIds) {
            String note = noteBySoundId.get(soundId);
            if (note != null) {
                notes.add(note);
            }
        }
        return notes;
    }

    /**
     * 播放一个音，返回独立 streamId；音源未就绪或已释放时返回 0。
     * rate 固定 1.0，半速回放只拉长时间轴，不改变音高。
     */
    public int play(@NonNull String note) {
        if (released) {
            return 0;
        }
        Integer soundId = soundIdByNote.get(note);
        if (soundId == null || !readySoundIds.contains(soundId)) {
            Log.w(TAG, "音源未就绪，跳过发声：" + note);
            return 0;
        }
        int streamId = soundPool.play(soundId, DEFAULT_VOLUME, DEFAULT_VOLUME, 1, 0, DEFAULT_RATE);
        if (streamId != 0) {
            activeStreamIds.add(streamId);
        }
        return streamId;
    }

    /** 当前仍在发声的 stream 数量，用于诊断与测试多指重叠。 */
    public int getActiveStreamCount() {
        return activeStreamIds.size();
    }

    /** 只停指定 stream，其它手指的声音不受影响。 */
    public void stop(int streamId) {
        if (released || streamId == 0) {
            return;
        }
        soundPool.stop(streamId);
        activeStreamIds.remove(streamId);
    }

    /** 停止当前所有发声，用于切后台或整体停止。 */
    public void stopAll() {
        if (released) {
            return;
        }
        for (Integer streamId : new ArrayList<>(activeStreamIds)) {
            soundPool.stop(streamId);
        }
        activeStreamIds.clear();
    }

    public void release() {
        if (released) {
            return;
        }
        released = true;
        stopAll();
        soundPool.release();
        readySoundIds.clear();
        soundIdByNote.clear();
        noteBySoundId.clear();
        Log.i(TAG, "SoundPool 已释放");
    }
}
