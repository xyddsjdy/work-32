package cn.edu.hzpu.pianopocket;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 读取 assets/keys.json 键位表，把音名映射到 res/raw 中的音源资源。
 * 资源缺失时保留条目并把 rawResId 置 0，交给音源层报告加载失败。
 */
public final class KeyTable {

    private static final String TAG = "PocketPiano";
    public static final String ASSET_NAME = "keys.json";

    /** 键位表的一行：音名、资源名、解析到的资源 id。 */
    public static final class Entry {
        private final String note;
        private final String rawName;
        private final int rawResId;

        Entry(@NonNull String note, @NonNull String rawName, int rawResId) {
            this.note = note;
            this.rawName = rawName;
            this.rawResId = rawResId;
        }

        @NonNull
        public String getNote() {
            return note;
        }

        @NonNull
        public String getRawName() {
            return rawName;
        }

        public int getRawResId() {
            return rawResId;
        }
    }

    private KeyTable() {
    }

    @NonNull
    @SuppressLint("DiscouragedApi") // 音源名来自 assets/keys.json，这里必须按名字查资源
    public static List<Entry> load(@NonNull Context context) throws IOException, JSONException {
        String json = AssetJson.read(context, ASSET_NAME);
        JSONArray array = new JSONArray(json);
        List<Entry> entries = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.getJSONObject(i);
            String note = item.getString("note");
            String rawName = item.getString("raw");
            int resId = context.getResources()
                    .getIdentifier(rawName, "raw", context.getPackageName());
            if (resId == 0) {
                Log.e(TAG, "键位表配置的资源不存在：note=" + note + ", raw=" + rawName);
            }
            entries.add(new Entry(note, rawName, resId));
        }
        return entries;
    }
}
