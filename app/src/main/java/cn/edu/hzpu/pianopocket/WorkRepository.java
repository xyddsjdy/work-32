package cn.edu.hzpu.pianopocket;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.Log;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 作品存取：每段作品存成 filesDir/works/&lt;名称&gt;.json。
 * 所有磁盘读写都排在同一条单线程队列上，写入用 AtomicFile 保证掉电不产生半截文件。
 */
public final class WorkRepository {

    private static final String TAG = "PocketPiano";
    private static final String DIRECTORY_NAME = "works";
    private static final String FILE_SUFFIX = ".json";
    private static final int FORMAT_VERSION = 1;
    private static final int IO_BUFFER_SIZE = 4096;

    /** 成功回调，已切回主线程。 */
    public interface Callback<T> {
        void onSuccess(@NonNull T value);
    }

    /** 失败回调，已切回主线程。 */
    public interface ErrorCallback {
        void onError(@NonNull Exception error);
    }

    private final File directory;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    /** 页面销毁后置为 true，之后所有回调一律丢弃。 */
    private volatile boolean closed;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "work-repository-io");
        thread.setDaemon(true);
        return thread;
    });

    public WorkRepository(@NonNull Context context) {
        this.directory = new File(context.getFilesDir(), DIRECTORY_NAME);
    }

    /** 列出全部作品名称（不含扩展名），按中文习惯排序。 */
    public void listWorks(@NonNull Callback<List<String>> callback,
                          @NonNull ErrorCallback errorCallback) {
        ioExecutor.execute(() -> {
            try {
                List<String> names = new ArrayList<>();
                File[] files = directory.listFiles(
                        (dir, fileName) -> fileName.endsWith(FILE_SUFFIX));
                if (files != null) {
                    for (File file : files) {
                        String fileName = file.getName();
                        names.add(fileName.substring(0,
                                fileName.length() - FILE_SUFFIX.length()));
                    }
                }
                Collator collator = Collator.getInstance(Locale.CHINA);
                Collections.sort(names, collator);
                post(() -> callback.onSuccess(names));
            } catch (Exception error) {
                Log.e(TAG, "列出作品失败", error);
                post(() -> errorCallback.onError(error));
            }
        });
    }

    /** 以名称保存一段演奏；同名作品被覆盖。 */
    public void save(@NonNull String name, @NonNull List<NoteEvent> events,
                     @NonNull Callback<String> callback,
                     @NonNull ErrorCallback errorCallback) {
        List<NoteEvent> snapshot = new ArrayList<>(events);
        ioExecutor.execute(() -> {
            try {
                if (!directory.exists() && !directory.mkdirs()) {
                    throw new IOException("无法创建作品目录：" + directory);
                }
                JSONObject root = new JSONObject();
                root.put("version", FORMAT_VERSION);
                root.put("name", name);
                root.put("savedAt", System.currentTimeMillis());
                JSONArray array = new JSONArray();
                for (NoteEvent event : snapshot) {
                    array.put(event.toJson());
                }
                root.put("events", array);

                File target = new File(directory, fileNameOf(name));
                writeAtomically(target, root.toString());
                Log.i(TAG, "作品已保存：" + name + "，事件数=" + snapshot.size());
                post(() -> callback.onSuccess(name));
            } catch (Exception error) {
                Log.e(TAG, "保存作品失败：" + name, error);
                post(() -> errorCallback.onError(error));
            }
        });
    }

    /** 按名称读回完整演奏事件。 */
    public void load(@NonNull String name,
                     @NonNull Callback<List<NoteEvent>> callback,
                     @NonNull ErrorCallback errorCallback) {
        ioExecutor.execute(() -> {
            try {
                File source = new File(directory, fileNameOf(name));
                JSONObject root = new JSONObject(readAtomically(source));
                JSONArray array = root.optJSONArray("events");
                List<NoteEvent> events = new ArrayList<>();
                if (array != null) {
                    for (int i = 0; i < array.length(); i++) {
                        events.add(NoteEvent.fromJson(array.getJSONObject(i)));
                    }
                }
                Collections.sort(events,
                        (left, right) -> Long.compare(left.getStartMs(), right.getStartMs()));
                Log.i(TAG, "作品已读取：" + name + "，事件数=" + events.size());
                post(() -> callback.onSuccess(events));
            } catch (Exception error) {
                Log.e(TAG, "读取作品失败：" + name, error);
                post(() -> errorCallback.onError(error));
            }
        });
    }

    @NonNull
    private static String fileNameOf(@NonNull String name) {
        return name + FILE_SUFFIX;
    }

    private static void writeAtomically(@NonNull File target, @NonNull String content)
            throws IOException {
        AtomicFile atomicFile = new AtomicFile(target);
        FileOutputStream output = null;
        try {
            output = atomicFile.startWrite();
            output.write(content.getBytes(StandardCharsets.UTF_8));
            atomicFile.finishWrite(output);
        } catch (IOException error) {
            if (output != null) {
                atomicFile.failWrite(output);
            }
            throw error;
        }
    }

    @NonNull
    private static String readAtomically(@NonNull File source) throws IOException {
        AtomicFile atomicFile = new AtomicFile(source);
        try (InputStream input = atomicFile.openRead()) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[IO_BUFFER_SIZE];
            int read;
            while ((read = input.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
            return buffer.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** 页面销毁时调用：先标记失效，再中断排队中的 IO。 */
    public void shutdown() {
        closed = true;
        ioExecutor.shutdownNow();
    }

    /**
     * 页面销毁后仓库即失效：已在读盘的线程可能刚好跑完，此时直接丢弃回调，
     * 不再触碰旧页面的视图与适配器。
     */
    private void post(@NonNull Runnable action) {
        if (closed) {
            Log.i(TAG, "仓库已关闭，丢弃过期回调");
            return;
        }
        boolean posted = mainHandler.post(() -> {
            if (closed) {
                Log.i(TAG, "仓库已关闭，丢弃过期回调");
                return;
            }
            action.run();
        });
        if (!posted) {
            Log.w(TAG, "主线程已退出，回调丢弃");
        }
    }

}
