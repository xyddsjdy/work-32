package cn.edu.hzpu.pianopocket;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 钢琴键盘视图：只负责画键、命中判定与多指状态跟踪，发声与录制通过 Listener 交给上层。
 * 每个触点（pointerId）单独记录当前音符，因此支持多指和弦、分别松键与滑奏。
 */
public class PianoView extends View {

    /** 琴键状态回调，全部在主线程。 */
    public interface Listener {
        void onKeyPressed(@NonNull String note, int pointerId);

        void onKeyReleased(@NonNull String note, int pointerId);

        /** 按到尚未加载完成的键。 */
        void onKeyUnavailable(@NonNull String note);
    }

    private static final int NOT_READY_ALPHA = 90;

    private final KeyboardGeometry geometry = new KeyboardGeometry();
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pressBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF drawRect = new RectF();

    private final Map<Integer, String> pointerNotes = new HashMap<>();
    private final Set<String> readyNotes = new HashSet<>();
    private final Set<String> playbackNotes = new HashSet<>();

    private final float density;
    private final float blackCornerRadius;
    private final float labelTextSize;
    private final float labelBottomMargin;
    private final int colorWhite;
    private final int colorWhitePressed;
    private final int colorWhitePlayback;
    private final int colorBlack;
    private final int colorBlackPressed;
    private final int colorBlackPlayback;
    private final int colorBorder;
    private final int colorLabel;
    private final int colorPrimary;

    @Nullable
    private Listener listener;

    public PianoView(Context context) {
        this(context, null);
    }

    public PianoView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        blackCornerRadius = 4f * density;
        labelTextSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f,
                getResources().getDisplayMetrics());
        labelBottomMargin = 10f * density;

        colorWhite = ContextCompat.getColor(context, R.color.white_key);
        colorWhitePressed = ContextCompat.getColor(context, R.color.white_key_pressed);
        colorWhitePlayback = ContextCompat.getColor(context, R.color.white_key_playback);
        colorBlack = ContextCompat.getColor(context, R.color.black_key);
        colorBlackPressed = ContextCompat.getColor(context, R.color.black_key_pressed);
        colorBlackPlayback = ContextCompat.getColor(context, R.color.black_key_playback);
        colorBorder = ContextCompat.getColor(context, R.color.key_border);
        colorLabel = ContextCompat.getColor(context, R.color.key_label);
        colorPrimary = ContextCompat.getColor(context, R.color.primary);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.2f * density);
        borderPaint.setColor(colorBorder);

        pressBorderPaint.setStyle(Paint.Style.STROKE);
        pressBorderPaint.setStrokeWidth(2.5f * density);
        pressBorderPaint.setColor(colorPrimary);

        labelPaint.setColor(colorLabel);
        labelPaint.setTextSize(labelTextSize);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        setFocusable(true);
        setClickable(true);
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    /** 只开放已经异步加载完成的键。 */
    public void setReadyNotes(@NonNull Collection<String> notes) {
        readyNotes.clear();
        readyNotes.addAll(notes);
        invalidate();
    }

    /** 回放时同步点亮 / 熄灭的键。 */
    public void setPlaybackNotes(@NonNull Collection<String> notes) {
        playbackNotes.clear();
        playbackNotes.addAll(notes);
        invalidate();
    }

    @NonNull
    public Set<String> getPlaybackNotes() {
        return Collections.unmodifiableSet(playbackNotes);
    }

    /** 清空所有触点并结束其发声，用于切后台或触摸取消。 */
    public void releaseAllPointers() {
        if (pointerNotes.isEmpty()) {
            return;
        }
        for (Map.Entry<Integer, String> entry : new HashMap<>(pointerNotes).entrySet()) {
            String note = entry.getValue();
            if (note != null && listener != null) {
                listener.onKeyReleased(note, entry.getKey());
            }
        }
        pointerNotes.clear();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        geometry.layout(width, height);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (!geometry.isLaidOut()) {
            return;
        }
        for (KeyboardGeometry.Key key : geometry.getWhiteKeys()) {
            drawKey(canvas, key, false);
        }
        for (KeyboardGeometry.Key key : geometry.getBlackKeys()) {
            drawKey(canvas, key, true);
        }
    }

    private void drawKey(@NonNull Canvas canvas, @NonNull KeyboardGeometry.Key key, boolean black) {
        String note = key.getNote();
        boolean pressed = pointerNotes.containsValue(note);
        boolean playing = playbackNotes.contains(note);
        boolean ready = readyNotes.contains(note);

        int color;
        if (pressed) {
            color = black ? colorBlackPressed : colorWhitePressed;
        } else if (playing) {
            color = black ? colorBlackPlayback : colorWhitePlayback;
        } else {
            color = black ? colorBlack : colorWhite;
        }

        drawRect.set(key.getBounds());

        fillPaint.setColor(color);
        fillPaint.setAlpha(ready ? 255 : NOT_READY_ALPHA);

        if (black) {
            canvas.drawRoundRect(drawRect, blackCornerRadius, blackCornerRadius, fillPaint);
            canvas.drawRoundRect(drawRect, blackCornerRadius, blackCornerRadius, borderPaint);
        } else {
            canvas.drawRect(drawRect, fillPaint);
            canvas.drawRect(drawRect, borderPaint);
        }

        if (pressed) {
            if (black) {
                canvas.drawRoundRect(drawRect, blackCornerRadius, blackCornerRadius,
                        pressBorderPaint);
            } else {
                canvas.drawRect(drawRect, pressBorderPaint);
            }
        }

        if (!black) {
            labelPaint.setAlpha(ready ? 255 : 120);
            float centerX = drawRect.centerX();
            float baseline = drawRect.bottom - labelBottomMargin;
            canvas.drawText(note, centerX, baseline, labelPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                requestParentDisallowIntercept(true);
                pressPointer(event, event.getActionIndex());
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                pressPointer(event, event.getActionIndex());
                return true;
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    movePointer(event.getPointerId(i), event.getX(i), event.getY(i));
                }
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                releasePointer(event.getPointerId(event.getActionIndex()));
                return true;
            case MotionEvent.ACTION_UP:
                releasePointer(event.getPointerId(event.getActionIndex()));
                requestParentDisallowIntercept(false);
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                releaseAllPointers();
                requestParentDisallowIntercept(false);
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void pressPointer(MotionEvent event, int pointerIndex) {
        int pointerId = event.getPointerId(pointerIndex);
        String note = geometry.hitNote(event.getX(pointerIndex), event.getY(pointerIndex));
        if (note == null) {
            // 琴键外按下不发声，但仍跟踪该触点，滑入键盘后可正常起音。
            pointerNotes.put(pointerId, null);
            return;
        }
        if (!readyNotes.contains(note)) {
            pointerNotes.put(pointerId, null);
            if (listener != null) {
                listener.onKeyUnavailable(note);
            }
            return;
        }
        startNote(pointerId, note);
    }

    private void movePointer(int pointerId, float x, float y) {
        if (!pointerNotes.containsKey(pointerId)) {
            return;
        }
        String previous = pointerNotes.get(pointerId);
        String current = geometry.hitNote(x, y);
        if (Objects.equals(previous, current)) {
            // 同一个键内的小幅移动不重复触发。
            return;
        }
        if (previous != null && listener != null) {
            listener.onKeyReleased(previous, pointerId);
        }
        if (current != null && readyNotes.contains(current)) {
            startNote(pointerId, current);
        } else {
            // 滑出键盘或滑到尚未就绪的键：这一指的声音已停，且不重新起音。
            pointerNotes.put(pointerId, null);
            invalidate();
        }
    }

    private void startNote(int pointerId, @NonNull String note) {
        pointerNotes.put(pointerId, note);
        if (listener != null) {
            listener.onKeyPressed(note, pointerId);
        }
        invalidate();
    }

    private void releasePointer(int pointerId) {
        String note = pointerNotes.remove(pointerId);
        if (note != null && listener != null) {
            listener.onKeyReleased(note, pointerId);
        }
        invalidate();
    }

    private void requestParentDisallowIntercept(boolean disallow) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(disallow);
        }
    }
}
