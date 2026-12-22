package cn.edu.hzpu.pianopocket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** 录制器单测：相对时间基准、交叠音符配对、结束补时与空录制。 */
public class NoteRecorderTest {

    private final AtomicLong clock = new AtomicLong(1000L);

    private NoteRecorder newRecorder() {
        return new NoteRecorder(clock::get);
    }

    @Test
    public void recordsRelativeTimesAndPairsOverlappingNotes() {
        NoteRecorder recorder = newRecorder();
        recorder.start();

        clock.set(1100L);
        recorder.noteOn("C4", 0);
        clock.set(1120L);
        recorder.noteOn("E4", 1);
        clock.set(1180L);
        recorder.noteOn("G4", 2);
        clock.set(1300L);
        recorder.noteOff(1);
        clock.set(1400L);

        List<NoteEvent> events = recorder.finish();
        assertEquals(3, events.size());

        assertEquals("C4", events.get(0).getNote());
        assertEquals(100L, events.get(0).getStartMs());
        assertEquals(400L, events.get(0).getEndMs());

        assertEquals("E4", events.get(1).getNote());
        assertEquals(120L, events.get(1).getStartMs());
        assertEquals(300L, events.get(1).getEndMs());

        assertEquals("G4", events.get(2).getNote());
        assertEquals(180L, events.get(2).getStartMs());
        assertEquals(400L, events.get(2).getEndMs());
        assertFalse(recorder.isRecording());
    }

    @Test
    public void finishFillsEndTimeForHeldNotes() {
        NoteRecorder recorder = newRecorder();
        recorder.start();

        clock.set(1200L);
        recorder.noteOn("A4", 0);
        clock.set(1350L);
        recorder.noteOn("C5", 1);
        clock.set(1600L);
        List<NoteEvent> events = recorder.finish();

        assertEquals(2, events.size());
        assertEquals(200L, events.get(0).getStartMs());
        assertEquals(600L, events.get(0).getEndMs());
        assertEquals(350L, events.get(1).getStartMs());
        assertEquals(600L, events.get(1).getEndMs());
    }

    @Test
    public void emptyRecordingReturnsNoEvents() {
        NoteRecorder recorder = newRecorder();
        recorder.start();
        clock.set(2500L);
        assertTrue(recorder.finish().isEmpty());
        assertFalse(recorder.isRecording());
    }

    @Test
    public void pressingAgainOnSamePointerClosesPreviousEvent() {
        NoteRecorder recorder = newRecorder();
        recorder.start();

        clock.set(1100L);
        recorder.noteOn("C4", 0);
        clock.set(1250L);
        recorder.noteOn("D4", 0);
        clock.set(1400L);
        List<NoteEvent> events = recorder.finish();

        assertEquals(2, events.size());
        assertEquals("C4", events.get(0).getNote());
        assertEquals(100L, events.get(0).getStartMs());
        assertEquals(250L, events.get(0).getEndMs());
        assertEquals("D4", events.get(1).getNote());
        assertEquals(250L, events.get(1).getStartMs());
        assertEquals(400L, events.get(1).getEndMs());
    }
}
