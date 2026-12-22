package cn.edu.hzpu.pianopocket;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 读取附件自测乐句 assets/phrase.json。 */
public final class SamplePhrase {

    private static final String TAG = "PocketPiano";
    public static final String ASSET_NAME = "phrase.json";

    private SamplePhrase() {
    }

    @NonNull
    public static List<NoteEvent> load(@NonNull Context context) throws IOException, JSONException {
        JSONArray array = new JSONArray(AssetJson.read(context, ASSET_NAME));
        List<NoteEvent> events = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) {
            events.add(NoteEvent.fromJson(array.getJSONObject(i)));
        }
        Log.i(TAG, "载入示例乐句，事件数=" + events.size());
        return events;
    }
}
