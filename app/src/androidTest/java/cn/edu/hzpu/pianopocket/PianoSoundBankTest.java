package cn.edu.hzpu.pianopocket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** 在设备上验证 13 个音源确实异步加载完成，并能同时保留三个独立发声。 */
@RunWith(AndroidJUnit4.class)
public class PianoSoundBankTest {

    @Test
    public void samplesBecomeReadyAndThreeVoicesOverlap() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        List<KeyTable.Entry> entries = KeyTable.load(context);
        assertEquals(13, entries.size());

        final PianoSoundBank[] holder = new PianoSoundBank[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(
                () -> holder[0] = new PianoSoundBank(context, entries));
        PianoSoundBank soundBank = holder[0];

        CountDownLatch readyLatch = new CountDownLatch(1);
        AtomicInteger readyCount = new AtomicInteger();
        soundBank.setListener(new PianoSoundBank.Listener() {
            @Override
            public void onReadinessChanged(int ready, int total) {
                readyCount.set(ready);
                if (total > 0 && ready >= total) {
                    readyLatch.countDown();
                }
            }

            @Override
            public void onLoadFailed(String note) {
                throw new AssertionError("音源加载失败：" + note);
            }
        });

        assertTrue("13 个音源应在 10 秒内全部就绪",
                readyLatch.await(10, TimeUnit.SECONDS));
        assertEquals(13, readyCount.get());
        assertTrue(soundBank.isReady("C4"));
        assertTrue(soundBank.isReady("C5"));

        int c4 = soundBank.play("C4");
        int e4 = soundBank.play("E4");
        int g4 = soundBank.play("G4");
        assertTrue(c4 > 0 && e4 > 0 && g4 > 0);
        assertEquals(3, new HashSet<>(Arrays.asList(c4, e4, g4)).size());
        assertEquals(3, soundBank.getActiveStreamCount());

        // 只停中间一个，另外两个仍在发声。
        soundBank.stop(e4);
        assertEquals(2, soundBank.getActiveStreamCount());

        soundBank.stopAll();
        assertEquals(0, soundBank.getActiveStreamCount());
        soundBank.release();
    }
}
