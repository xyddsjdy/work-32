package cn.edu.hzpu.pianopocket;

import androidx.annotation.NonNull;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * 一个音符事件：音名 + 相对按下时间 + 相对松开时间（毫秒）。
 * 时间基准由 {@link NoteRecorder} 在开始录制时确定，同一份录音内所有事件共用。
 */
public final class NoteEvent {

    /** 尚未松开的结束时间标记。 */
    public static final long OPEN_END = -1L;

    private final String note;
    private final long startMs;
    private long endMs;

    public NoteEvent(@NonNull String note, long startMs) {
        this(note, startMs, OPEN_END);
    }

    public NoteEvent(@NonNull String note, long startMs, long endMs) {
        this.note = note;
        this.startMs = startMs;
        this.endMs = endMs;
    }

    @NonNull
    public String getNote() {
        return note;
    }

    public long getStartMs() {
        return startMs;
    }

    public long getEndMs() {
        return endMs;
    }

    public boolean isOpen() {
        return endMs == OPEN_END;
    }

    /** 补齐结束时间；已结束的事件不会被改短。 */
    public void close(long endMs) {
        if (isOpen() && endMs >= startMs) {
            this.endMs = endMs;
        }
    }

    public long getDurationMs() {
        return isOpen() ? 0L : endMs - startMs;
    }

    @NonNull
    public JSONObject toJson() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("note", note);
        json.put("startMs", startMs);
        json.put("endMs", endMs);
        return json;
    }

    @NonNull
    public static NoteEvent fromJson(@NonNull JSONObject json) throws JSONException {
        return new NoteEvent(json.getString("note"), json.getLong("startMs"), json.getLong("endMs"));
    }

    @NonNull
    @Override
    public String toString() {
        return note + "[" + startMs + "," + (isOpen() ? "open" : String.valueOf(endMs)) + "]";
    }
}
