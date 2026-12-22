package cn.edu.hzpu.pianopocket;

import android.graphics.RectF;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一个八度（8 个白键 + 5 个黑键）的琴键布局与命中判定。
 * 只负责几何计算，不持有任何 View 或音频状态，便于单独推理与测试。
 */
public final class KeyboardGeometry {

    private static final String[] WHITE_NOTES = {"C4", "D4", "E4", "F4", "G4", "A4", "B4", "C5"};
    private static final String[] BLACK_NOTES = {"C#4", "D#4", "F#4", "G#4", "A#4"};
    /** 黑键压在第 i 个白键与第 i+1 个白键的接缝上。 */
    private static final int[] BLACK_SEAMS = {0, 1, 3, 4, 5};

    private static final float BLACK_WIDTH_RATIO = 0.62f;
    private static final float BLACK_HEIGHT_RATIO = 0.62f;

    /** 单个琴键：音名、黑白属性与屏幕矩形。 */
    public static final class Key {
        private final String note;
        private final boolean black;
        private final RectF bounds = new RectF();

        Key(String note, boolean black) {
            this.note = note;
            this.black = black;
        }

        @NonNull
        public String getNote() {
            return note;
        }

        public boolean isBlack() {
            return black;
        }

        @NonNull
        public RectF getBounds() {
            return bounds;
        }
    }

    private final List<Key> whiteKeys = new ArrayList<>(WHITE_NOTES.length);
    private final List<Key> blackKeys = new ArrayList<>(BLACK_NOTES.length);
    private final RectF keyboardBounds = new RectF();
    private int width;
    private int height;

    public KeyboardGeometry() {
        for (String note : WHITE_NOTES) {
            whiteKeys.add(new Key(note, false));
        }
        for (String note : BLACK_NOTES) {
            blackKeys.add(new Key(note, true));
        }
    }

    /** 按当前可用宽高重算所有琴键位置。 */
    public void layout(int width, int height) {
        this.width = width;
        this.height = height;
        keyboardBounds.set(0f, 0f, width, height);

        float whiteWidth = width / (float) WHITE_NOTES.length;
        for (int i = 0; i < whiteKeys.size(); i++) {
            Key key = whiteKeys.get(i);
            key.bounds.set(i * whiteWidth, 0f, (i + 1) * whiteWidth, height);
        }

        float blackWidth = whiteWidth * BLACK_WIDTH_RATIO;
        float blackHeight = height * BLACK_HEIGHT_RATIO;
        for (int i = 0; i < blackKeys.size(); i++) {
            float seamX = (BLACK_SEAMS[i] + 1) * whiteWidth;
            Key key = blackKeys.get(i);
            key.bounds.set(seamX - blackWidth / 2f, 0f, seamX + blackWidth / 2f, blackHeight);
        }
    }

    public boolean isLaidOut() {
        return width > 0 && height > 0;
    }

    public boolean contains(float x, float y) {
        return keyboardBounds.contains(x, y);
    }

    /**
     * 命中判定：黑键画在白键上层，因此重叠位置优先返回黑键；
     * 键盘范围外一律返回 null，不触发任何音。
     */
    @Nullable
    public String hitNote(float x, float y) {
        if (!keyboardBounds.contains(x, y)) {
            return null;
        }
        for (Key key : blackKeys) {
            if (key.bounds.contains(x, y)) {
                return key.note;
            }
        }
        for (Key key : whiteKeys) {
            if (key.bounds.contains(x, y)) {
                return key.note;
            }
        }
        return null;
    }

    @NonNull
    public List<Key> getWhiteKeys() {
        return Collections.unmodifiableList(whiteKeys);
    }

    @NonNull
    public List<Key> getBlackKeys() {
        return Collections.unmodifiableList(blackKeys);
    }
}
