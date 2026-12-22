package cn.edu.hzpu.pianopocket;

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
 * 资源按名字查表（{@link #rawResIdOf}）而不是运行时反射，缺失时返回 0 交给音源层报告加载失败。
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
    public static List<Entry> load(@NonNull Context context) throws IOException, JSONException {
        String json = AssetJson.read(context, ASSET_NAME);
        JSONArray array = new JSONArray(json);
        List<Entry> entries = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.getJSONObject(i);
            String note = item.getString("note");
            String rawName = item.getString("raw");
            int resId = rawResIdOf(rawName);
            if (resId == 0) {
                Log.e(TAG, "键位表配置的资源不存在：note=" + note + ", raw=" + rawName);
            }
            entries.add(new Entry(note, rawName, resId));
        }
        return entries;
    }

    /**
     * 音源资源名到 R.raw 常量的映射。13 个音源在编译期就写死，避免运行时按名字反射，
     * 也让“工程里确实带了这 13 个资源”可以直接在代码里核对。
     */
    static int rawResIdOf(@NonNull String rawName) {
        switch (rawName) {
            case "key_c4":
                return R.raw.key_c4;
            case "key_cs4":
                return R.raw.key_cs4;
            case "key_d4":
                return R.raw.key_d4;
            case "key_ds4":
                return R.raw.key_ds4;
            case "key_e4":
                return R.raw.key_e4;
            case "key_f4":
                return R.raw.key_f4;
            case "key_fs4":
                return R.raw.key_fs4;
            case "key_g4":
                return R.raw.key_g4;
            case "key_gs4":
                return R.raw.key_gs4;
            case "key_a4":
                return R.raw.key_a4;
            case "key_as4":
                return R.raw.key_as4;
            case "key_b4":
                return R.raw.key_b4;
            case "key_c5":
                return R.raw.key_c5;
            default:
                return 0;
        }
    }
}
