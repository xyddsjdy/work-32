package cn.edu.hzpu.pianopocket;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 回放请求票据：新请求让旧票据失效，取消后回调不能再起音。 */
public class PlaybackRequestGuardTest {

    @Test
    public void firstTokenIsValid() {
        PlaybackRequestGuard guard = new PlaybackRequestGuard();
        int token = guard.begin();
        assertTrue(guard.isValid(token));
    }

    @Test
    public void newRequestInvalidatesPreviousToken() {
        PlaybackRequestGuard guard = new PlaybackRequestGuard();
        int first = guard.begin();
        int second = guard.begin();
        assertFalse(guard.isValid(first));
        assertTrue(guard.isValid(second));
    }

    @Test
    public void invalidateCancelsPendingRequest() {
        PlaybackRequestGuard guard = new PlaybackRequestGuard();
        int token = guard.begin();
        guard.invalidate();
        assertFalse(guard.isValid(token));
    }

    @Test
    public void invalidateTwiceKeepsOldTokensInvalid() {
        PlaybackRequestGuard guard = new PlaybackRequestGuard();
        int token = guard.begin();
        guard.invalidate();
        guard.invalidate();
        assertFalse(guard.isValid(token));
        assertTrue(guard.isValid(guard.begin()));
    }
}
