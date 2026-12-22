package cn.edu.hzpu.pianopocket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 在设备上验证键盘的多指行为：三指和弦、分别松键、滑奏、同键不重触发、滑出键盘与取消。
 * 直接构造 MotionEvent 派发给视图，结果通过 Listener 记录，断言精确的事件顺序。
 */
@RunWith(AndroidJUnit4.class)
public class PianoViewTouchTest {

    private static final int VIEW_WIDTH = 1080;
    private static final int VIEW_HEIGHT = 945;
    private static final int WHITE_WIDTH = VIEW_WIDTH / 8;
    private static final float WHITE_Y = VIEW_HEIGHT * 0.85f;
    private static final float BLACK_Y = VIEW_HEIGHT * 0.2f;
    private static final Set<String> ALL_NOTES = new HashSet<>(Arrays.asList(
            "C4", "C#4", "D4", "D#4", "E4", "F4", "F#4", "G4", "G#4", "A4", "A#4", "B4", "C5"));

    private final List<String> callbacks = new ArrayList<>();
    private PianoView pianoView;
    private long downTime;

    @Before
    public void setUp() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        pianoView = new PianoView(context);
        pianoView.setReadyNotes(ALL_NOTES);
        pianoView.setListener(new PianoView.Listener() {
            @Override
            public void onKeyPressed(String note, int pointerId) {
                callbacks.add("down:" + note + ":" + pointerId);
            }

            @Override
            public void onKeyReleased(String note, int pointerId) {
                callbacks.add("up:" + note + ":" + pointerId);
            }

            @Override
            public void onKeyUnavailable(String note) {
                callbacks.add("unavailable:" + note);
            }
        });
        pianoView.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        downTime = SystemClock.uptimeMillis();
    }

    @Test
    public void threeFingerChord_liftsOnlyTheReleasedPointer() {
        dispatch(MotionEvent.ACTION_DOWN, new int[]{0},
                new float[]{whiteCenterX(0)}, new float[]{WHITE_Y}, 10);
        dispatch(pointerAction(MotionEvent.ACTION_POINTER_DOWN, 1), new int[]{0, 1},
                new float[]{whiteCenterX(0), whiteCenterX(2)}, new float[]{WHITE_Y, WHITE_Y}, 20);
        dispatch(pointerAction(MotionEvent.ACTION_POINTER_DOWN, 2), new int[]{0, 1, 2},
                new float[]{whiteCenterX(0), whiteCenterX(2), whiteCenterX(4)},
                new float[]{WHITE_Y, WHITE_Y, WHITE_Y}, 30);

        assertEquals(Arrays.asList("down:C4:0", "down:E4:1", "down:G4:2"), callbacks);

        // 抬起中间一指：只有 E4 停止，另外两指保持按下。
        dispatch(pointerAction(MotionEvent.ACTION_POINTER_UP, 1), new int[]{0, 1, 2},
                new float[]{whiteCenterX(0), whiteCenterX(2), whiteCenterX(4)},
                new float[]{WHITE_Y, WHITE_Y, WHITE_Y}, 40);
        assertEquals(Arrays.asList("down:C4:0", "down:E4:1", "down:G4:2", "up:E4:1"), callbacks);

        dispatch(MotionEvent.ACTION_CANCEL, new int[]{0, 2},
                new float[]{whiteCenterX(0), whiteCenterX(4)}, new float[]{WHITE_Y, WHITE_Y}, 50);
        assertEquals(Arrays.asList("down:C4:0", "down:E4:1", "down:G4:2", "up:E4:1",
                "up:C4:0", "up:G4:2"), callbacks);
    }

    @Test
    public void slide_stopsPreviousNoteAndStartsNewOne() {
        dispatch(MotionEvent.ACTION_DOWN, new int[]{0},
                new float[]{whiteCenterX(0)}, new float[]{WHITE_Y}, 10);
        dispatch(MotionEvent.ACTION_MOVE, new int[]{0},
                new float[]{whiteCenterX(1)}, new float[]{WHITE_Y}, 20);
        assertEquals(Arrays.asList("down:C4:0", "up:C4:0", "down:D4:0"), callbacks);

        // 同一个键内小幅移动不重复触发。
        dispatch(MotionEvent.ACTION_MOVE, new int[]{0},
                new float[]{whiteCenterX(1) + 12f}, new float[]{WHITE_Y - 20f}, 30);
        assertEquals(3, callbacks.size());

        // 滑出键盘：结束该指的音，且不产生新音。
        dispatch(MotionEvent.ACTION_MOVE, new int[]{0},
                new float[]{whiteCenterX(1)}, new float[]{VIEW_HEIGHT + 60f}, 40);
        assertEquals(Arrays.asList("down:C4:0", "up:C4:0", "down:D4:0", "up:D4:0"), callbacks);
    }

    @Test
    public void blackKeyWinsOverlapAndOutsideKeyboardDoesNothing() {
        // 这个点同时落在白键 C4 与黑键 C#4 内，黑键优先。
        float overlapX = WHITE_WIDTH - 5f;
        dispatch(MotionEvent.ACTION_DOWN, new int[]{0},
                new float[]{overlapX}, new float[]{BLACK_Y}, 10);
        assertEquals(Collections.singletonList("down:C#4:0"), callbacks);

        dispatch(MotionEvent.ACTION_UP, new int[]{0},
                new float[]{overlapX}, new float[]{BLACK_Y}, 20);

        dispatch(MotionEvent.ACTION_DOWN, new int[]{0},
                new float[]{20f}, new float[]{VIEW_HEIGHT + 80f}, 30);
        dispatch(MotionEvent.ACTION_UP, new int[]{0},
                new float[]{20f}, new float[]{VIEW_HEIGHT + 80f}, 40);
        assertEquals(Arrays.asList("down:C#4:0", "up:C#4:0"), callbacks);
    }

    @Test
    public void keyNotLoadedDoesNotSound() {
        pianoView.setReadyNotes(Collections.singleton("C4"));
        dispatch(MotionEvent.ACTION_DOWN, new int[]{0},
                new float[]{whiteCenterX(2)}, new float[]{WHITE_Y}, 10);
        assertEquals(Collections.singletonList("unavailable:E4"), callbacks);
        assertTrue(pianoView.getPlaybackNotes().isEmpty());
    }

    private static float whiteCenterX(int index) {
        return index * WHITE_WIDTH + WHITE_WIDTH / 2f;
    }

    private static int pointerAction(int action, int pointerIndex) {
        return action | (pointerIndex << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
    }

    private void dispatch(int action, int[] pointerIds, float[] xs, float[] ys, long offsetMs) {
        MotionEvent.PointerProperties[] properties =
                new MotionEvent.PointerProperties[pointerIds.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[pointerIds.length];
        for (int i = 0; i < pointerIds.length; i++) {
            MotionEvent.PointerProperties property = new MotionEvent.PointerProperties();
            property.id = pointerIds[i];
            property.toolType = MotionEvent.TOOL_TYPE_FINGER;
            properties[i] = property;

            MotionEvent.PointerCoords coord = new MotionEvent.PointerCoords();
            coord.x = xs[i];
            coord.y = ys[i];
            coord.pressure = 1f;
            coord.size = 1f;
            coords[i] = coord;
        }
        MotionEvent event = MotionEvent.obtain(downTime, downTime + offsetMs, action,
                pointerIds.length, properties, coords, 0, 0, 1f, 1f, 0, 0, 0, 0);
        pianoView.dispatchTouchEvent(event);
        event.recycle();
    }
}
