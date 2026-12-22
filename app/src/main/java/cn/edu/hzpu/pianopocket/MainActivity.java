package cn.edu.hzpu.pianopocket;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 口袋钢琴主页面：把键盘、音源、录制、作品存取与回放串起来。
 * 界面只做状态展示，具体职责分别落在 {@link PianoView}、{@link PianoSoundBank}、
 * {@link NoteRecorder}、{@link WorkRepository} 与 {@link PlaybackController} 中。
 */
public class MainActivity extends AppCompatActivity implements PianoView.Listener,
        PianoSoundBank.Listener, PlaybackController.Listener {

    private static final String TAG = "PocketPiano";
    private static final long RECORD_TICK_MS = 200L;
    private static final String TIME_PATTERN = "MMdd-HHmmss";

    private PianoView pianoView;
    private TextView audioStatusView;
    private TextView statusView;
    private Button recordButton;
    private Spinner workSpinner;
    private RadioGroup speedGroup;

    private PianoSoundBank soundBank;
    private NoteRecorder recorder;
    private WorkRepository repository;
    private PlaybackController playback;

    private final Map<Integer, Integer> pointerStreams = new HashMap<>();
    private final List<String> workNames = new ArrayList<>();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    @Nullable
    private ArrayAdapter<String> workAdapter;

    private List<NoteEvent> lastTake = Collections.emptyList();
    private String currentPlayLabel = "";
    private boolean audioTableMissing;
    /**
     * 回放请求令牌：每次发起/取消回放都换一张票据。异步读盘（示例乐句或作品文件）
     * 返回时只有票据仍然有效才允许真正起音，避免切后台或停止后“补播”。
     */
    private final PlaybackRequestGuard playGuard = new PlaybackRequestGuard();
    /** 是否有一个已发起、还在读盘的播放请求（用于切后台时给出提示） */
    private boolean playbackPending;

    private static final String KEY_LAST_TAKE = "state_last_take";
    private static final String KEY_WAS_RECORDING = "state_was_recording";
    private static final String KEY_SELECTED_WORK = "state_selected_work";
    private static final String KEY_STATUS_TEXT = "state_status_text";
    private static final String TAKE_SEPARATOR = "\u0001";

    private final ExecutorService phraseExecutor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "sample-phrase-io");
        thread.setDaemon(true);
        return thread;
    });

    private final Runnable recordTick = new Runnable() {
        @Override
        public void run() {
            if (!recorder.isRecording()) {
                return;
            }
            setStatus(getString(R.string.status_recording, recorder.getEventCount(),
                    formatDuration(recorder.getElapsedMs())));
            uiHandler.postDelayed(this, RECORD_TICK_MS);
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        recorder = new NoteRecorder();
        repository = new WorkRepository(this);
        bindViews();
        createSoundBank();
        playback = new PlaybackController(soundBank, this);
        // 旋转/重建时按保存的名称重新选中作品，再恢复录制结果与状态文案
        refreshWorks(savedInstanceState == null
                ? null : savedInstanceState.getString(KEY_SELECTED_WORK));
        restoreRecordingState(savedInstanceState);
    }

    /** 把上一份界面状态里的录音结果与提示恢复回来，避免旋转后作品丢失。 */
    private void restoreRecordingState(@Nullable Bundle state) {
        if (state == null) {
            return;
        }
        ArrayList<String> encoded = state.getStringArrayList(KEY_LAST_TAKE);
        if (encoded != null && !encoded.isEmpty()) {
            List<NoteEvent> restored = new ArrayList<>(encoded.size());
            for (String raw : encoded) {
                NoteEvent event = decodeEvent(raw);
                if (event != null) {
                    restored.add(event);
                }
            }
            lastTake = restored;
        }
        if (state.getBoolean(KEY_WAS_RECORDING, false)) {
            setStatus(getString(R.string.status_rotated_kept, lastTake.size()));
            Log.i(TAG, "界面重建：录制已收尾并保留 " + lastTake.size() + " 个事件");
            return;
        }
        String status = state.getString(KEY_STATUS_TEXT);
        if (status != null) {
            setStatus(status);
        }
    }

    /**
     * 旋转前把“待保存的录音 + 选中作品 + 状态文案”存进 Bundle。
     * 正在录制时先按正常流程收尾（补齐 endMs、排序），保证重建后仍能保存这段演奏。
     */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        boolean wasRecording = recorder.isRecording();
        if (wasRecording) {
            uiHandler.removeCallbacks(recordTick);
            List<NoteEvent> take = recorder.finish();
            updateRecordButton();
            if (!take.isEmpty()) {
                lastTake = take;
                Log.i(TAG, "界面重建前结束录制：事件数=" + take.size());
            }
        }
        outState.putBoolean(KEY_WAS_RECORDING, wasRecording && !lastTake.isEmpty());
        outState.putStringArrayList(KEY_LAST_TAKE, encodeEvents(lastTake));
        outState.putString(KEY_SELECTED_WORK, getSelectedWorkName());
        outState.putString(KEY_STATUS_TEXT, statusView.getText().toString());
    }

    @NonNull
    private static ArrayList<String> encodeEvents(@NonNull List<NoteEvent> events) {
        ArrayList<String> encoded = new ArrayList<>(events.size());
        for (NoteEvent event : events) {
            encoded.add(event.getNote() + TAKE_SEPARATOR + event.getStartMs()
                    + TAKE_SEPARATOR + event.getEndMs());
        }
        return encoded;
    }

    @Nullable
    private static NoteEvent decodeEvent(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String[] parts = raw.split(TAKE_SEPARATOR, -1);
        if (parts.length != 3) {
            return null;
        }
        try {
            return new NoteEvent(parts[0], Long.parseLong(parts[1]), Long.parseLong(parts[2]));
        } catch (NumberFormatException error) {
            Log.w(TAG, "忽略无法解析的录音事件：" + raw, error);
            return null;
        }
    }

    private void bindViews() {
        pianoView = findViewById(R.id.piano_view);
        audioStatusView = findViewById(R.id.tv_audio_status);
        statusView = findViewById(R.id.tv_status);
        recordButton = findViewById(R.id.btn_record);
        workSpinner = findViewById(R.id.spinner_works);
        speedGroup = findViewById(R.id.rg_speed);

        pianoView.setListener(this);
        recordButton.setOnClickListener(view -> toggleRecording());
        findViewById(R.id.btn_save).setOnClickListener(view -> promptSaveTake());
        findViewById(R.id.btn_play).setOnClickListener(view -> startPlayback());
        findViewById(R.id.btn_stop).setOnClickListener(view -> stopPlaybackByUser());
        findViewById(R.id.btn_refresh).setOnClickListener(view -> refreshWorks(null));
        speedGroup.setOnCheckedChangeListener((group, checkedId) -> onSpeedChanged());

        workAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, workNames);
        workAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        workSpinner.setAdapter(workAdapter);

        updateRecordButton();
        setStatus(R.string.status_idle);
    }

    private void createSoundBank() {
        List<KeyTable.Entry> entries;
        try {
            entries = KeyTable.load(this);
        } catch (Exception error) {
            Log.e(TAG, "读取键位表失败", error);
            entries = Collections.emptyList();
            audioTableMissing = true;
            String message = getString(R.string.status_audio_missing, messageOf(error));
            setStatus(message);
            audioStatusView.setText(message);
        }
        soundBank = new PianoSoundBank(this, entries);
        soundBank.setListener(this);
    }

    // ---------------------------------------------------------------- 键盘与音源

    @Override
    public void onKeyPressed(@NonNull String note, int pointerId) {
        if (recorder.isRecording()) {
            recorder.noteOn(note, pointerId);
        }
        int streamId = soundBank.play(note);
        if (streamId != 0) {
            pointerStreams.put(pointerId, streamId);
        }
        Log.d(TAG, "按下：" + note + " 触点=" + pointerId + " stream=" + streamId);
    }

    @Override
    public void onKeyReleased(@NonNull String note, int pointerId) {
        Integer streamId = pointerStreams.remove(pointerId);
        if (streamId != null) {
            soundBank.stop(streamId);
        }
        if (recorder.isRecording()) {
            recorder.noteOff(pointerId);
        }
        Log.d(TAG, "松开：" + note + " 触点=" + pointerId + " stream="
                + (streamId == null ? "-" : streamId));
    }

    @Override
    public void onKeyUnavailable(@NonNull String note) {
        Toast.makeText(this, getString(R.string.key_not_ready, note), Toast.LENGTH_SHORT).show();
        Log.w(TAG, "键未就绪，忽略触摸：" + note);
    }

    @Override
    public void onReadinessChanged(int readyCount, int totalCount) {
        pianoView.setReadyNotes(soundBank.readyNotes());
        if (audioTableMissing) {
            return;
        }
        if (totalCount > 0 && readyCount >= totalCount) {
            audioStatusView.setText(getString(R.string.audio_ready, readyCount, totalCount));
        } else {
            audioStatusView.setText(getString(R.string.audio_loading, readyCount, totalCount));
        }
    }

    @Override
    public void onLoadFailed(@NonNull String note) {
        String message = getString(R.string.audio_load_failed, note);
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        Log.e(TAG, message);
    }

    // ---------------------------------------------------------------- 录制

    private void toggleRecording() {
        if (recorder.isRecording()) {
            finishRecording(false);
        } else {
            startRecording();
        }
    }

    private void startRecording() {
        if (playback.isPlaying()) {
            playback.stop();
        }
        recorder.start();
        updateRecordButton();
        uiHandler.removeCallbacks(recordTick);
        uiHandler.post(recordTick);
        Log.i(TAG, "开始录制，建立单调时间基准");
    }

    /** @param fromBackground 切后台触发的收尾，不再弹保存框 */
    private void finishRecording(boolean fromBackground) {
        if (!recorder.isRecording()) {
            return;
        }
        uiHandler.removeCallbacks(recordTick);
        List<NoteEvent> take = recorder.finish();
        updateRecordButton();

        if (take.isEmpty()) {
            setStatus(R.string.status_empty_record);
            Log.w(TAG, "结束录制：没有事件，保留上一次作品");
            return;
        }

        lastTake = take;
        long duration = maxEnd(take);
        int messageRes = fromBackground
                ? R.string.status_recording_background : R.string.status_recorded;
        setStatus(getString(messageRes, take.size(), formatDuration(duration)));
        Log.i(TAG, "结束录制：事件数=" + take.size() + "，时长=" + duration + "ms");

        if (!fromBackground) {
            promptSaveTake();
        }
    }

    private void updateRecordButton() {
        recordButton.setText(recorder.isRecording()
                ? R.string.btn_record_stop : R.string.btn_record_start);
    }

    // ---------------------------------------------------------------- 作品存取

    private void promptSaveTake() {
        if (lastTake.isEmpty()) {
            setStatus(R.string.status_no_take);
            return;
        }
        View content = getLayoutInflater().inflate(R.layout.dialog_save_work, null);
        EditText nameInput = content.findViewById(R.id.et_work_name);
        String defaultName = getString(R.string.default_work_name,
                new SimpleDateFormat(TIME_PATTERN, Locale.CHINA).format(new Date()));
        nameInput.setText(defaultName);
        nameInput.setSelection(defaultName.length());

        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_save_title)
                .setMessage(R.string.dialog_save_message)
                .setView(content)
                .setPositiveButton(R.string.dialog_ok,
                        (dialog, which) -> saveTake(nameInput.getText().toString()))
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void saveTake(@Nullable String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            setStatus(R.string.invalid_name_empty);
            return;
        }
        if (!isValidWorkName(name)) {
            setStatus(R.string.invalid_name_chars);
            return;
        }
        List<NoteEvent> take = new ArrayList<>(lastTake);
        repository.save(name, take,
                savedName -> {
                    setStatus(getString(R.string.status_saved, savedName));
                    refreshWorks(savedName);
                },
                error -> setStatus(getString(R.string.status_save_failed, messageOf(error))));
    }

    private static boolean isValidWorkName(@NonNull String name) {
        if (name.startsWith(".")) {
            return false;
        }
        String forbidden = "/\\:*?\"<>|";
        for (int i = 0; i < forbidden.length(); i++) {
            if (name.indexOf(forbidden.charAt(i)) >= 0) {
                return false;
            }
        }
        return true;
    }

    private void refreshWorks(@Nullable String selectName) {
        String keepName = selectName != null ? selectName : getSelectedWorkName();
        repository.listWorks(names -> {
            workNames.clear();
            workNames.add(getString(R.string.work_sample));
            workNames.addAll(names);
            if (workAdapter != null) {
                workAdapter.notifyDataSetChanged();
            }
            if (keepName != null) {
                int index = workNames.indexOf(keepName);
                if (index >= 0) {
                    workSpinner.setSelection(index);
                    return;
                }
            }
            if (!workNames.isEmpty()) {
                workSpinner.setSelection(0);
            }
        }, error -> setStatus(getString(R.string.status_load_failed, messageOf(error))));
    }

    @Nullable
    private String getSelectedWorkName() {
        int position = workSpinner.getSelectedItemPosition();
        if (position <= 0 || position >= workNames.size()) {
            return null;
        }
        return workNames.get(position);
    }

    // ---------------------------------------------------------------- 回放

    private void startPlayback() {
        if (recorder.isRecording()) {
            setStatus(R.string.status_need_stop_record);
            return;
        }
        int position = workSpinner.getSelectedItemPosition();
        int token = playGuard.begin();
        playbackPending = true;
        setStatus(R.string.status_loading);
        if (position <= 0) {
            loadSamplePhraseThenPlay(token);
            return;
        }
        String name = workNames.get(position);
        repository.load(name, events -> {
            if (!playGuard.isValid(token)) {
                Log.i(TAG, "放弃已过期的回放请求：" + name);
                return;
            }
            playEvents(events, name);
        }, error -> {
            if (!playGuard.isValid(token)) {
                return;
            }
            setStatus(getString(R.string.status_load_failed, messageOf(error)));
        });
    }

    private void loadSamplePhraseThenPlay(int token) {
        phraseExecutor.execute(() -> {
            try {
                List<NoteEvent> events = SamplePhrase.load(getApplicationContext());
                uiHandler.post(() -> {
                    if (!playGuard.isValid(token)) {
                        Log.i(TAG, "放弃已过期的回放请求：示例乐句");
                        return;
                    }
                    playEvents(events, getString(R.string.work_sample));
                });
            } catch (Exception error) {
                Log.e(TAG, "读取示例乐句失败", error);
                uiHandler.post(() -> {
                    if (!playGuard.isValid(token)) {
                        return;
                    }
                    setStatus(getString(R.string.status_load_failed, messageOf(error)));
                });
            }
        });
    }

    private void playEvents(@NonNull List<NoteEvent> events, @NonNull String label) {
        playbackPending = false;
        if (events.isEmpty()) {
            setStatus(R.string.status_empty_work);
            return;
        }
        currentPlayLabel = label;
        float speed = isHalfSpeed() ? 2f : 1f;
        playback.play(events, speed);
        setStatus(getString(R.string.status_playing, label, speedLabel()));
    }

    private void stopPlaybackByUser() {
        playGuard.invalidate();
        playbackPending = false;
        playback.stop();
        setStatus(R.string.status_stopped);
    }

    private void onSpeedChanged() {
        // 读盘阶段票据已被作废，若不清 pending，界面会一直停在「加载中」
        if (playbackPending || playback.isPlaying()) {
            playGuard.invalidate();
            playbackPending = false;
            playback.stop();
            setStatus(getString(R.string.status_speed_changed, speedLabel()));
        }
    }

    private boolean isHalfSpeed() {
        return speedGroup.getCheckedRadioButtonId() == R.id.rb_half;
    }

    @NonNull
    private String speedLabel() {
        return getString(isHalfSpeed() ? R.string.speed_half : R.string.speed_normal);
    }

    @Override
    public void onNotesChanged(@NonNull Set<String> litNotes) {
        pianoView.setPlaybackNotes(litNotes);
    }

    @Override
    public void onPlaybackFinished() {
        setStatus(getString(R.string.status_playback_done, currentPlayLabel));
    }

    // ---------------------------------------------------------------- 生命周期

    @Override
    protected void onStop() {
        super.onStop();
        // 先让在途的异步读盘请求失效，再停音：否则读盘回调回来仍会重新起音
        playGuard.invalidate();
        if (playbackPending) {
            playbackPending = false;
            setStatus(R.string.status_pending_cancelled);
            Log.i(TAG, "进入后台：取消尚未开始的回放请求");
        }
        playback.stop();
        if (recorder.isRecording()) {
            finishRecording(true);
        }
        pianoView.releaseAllPointers();
        soundBank.stopAll();
        pointerStreams.clear();
        Log.i(TAG, "进入后台：已停音、取消未执行的回放任务");
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        playback.stop();
        soundBank.release();
        repository.shutdown();
        phraseExecutor.shutdownNow();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- 工具方法

    private void setStatus(@StringRes int resId) {
        statusView.setText(resId);
    }

    private void setStatus(@NonNull CharSequence text) {
        statusView.setText(text);
    }

    @NonNull
    private static String formatDuration(long durationMs) {
        return String.format(Locale.CHINA, "%.1f 秒", durationMs / 1000f);
    }

    private static long maxEnd(@NonNull List<NoteEvent> events) {
        long max = 0L;
        for (NoteEvent event : events) {
            max = Math.max(max, event.getEndMs());
        }
        return max;
    }

    @NonNull
    private static String messageOf(@NonNull Exception error) {
        return TextUtils.isEmpty(error.getMessage())
                ? error.getClass().getSimpleName() : error.getMessage();
    }
}
