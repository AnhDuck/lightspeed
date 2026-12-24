package com.limelight.binding.video;

import static org.junit.Assert.assertEquals;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32) // no real screen to listen to: the rhythm comes from the test
public class OwnRefreshTest {
    private static final long MS = 1_000_000;
    /** A refresh every 10 ms, for pictures that are ready 5 ms before it. */
    private static final OwnRefresh.Rhythm TEN = new OwnRefresh.Rhythm(1005 * MS, 1000 * MS, 10 * MS);

    private final OwnRefresh refresh = new OwnRefresh();
    private long now = 885 * MS;

    @Before
    public void sixtyASecondForAWhile() {
        for (int i = 0; i < 12; i++, now += 17 * MS) {
            assertEquals("one at a time is never held up", 0, refresh.next(now, TEN));
        }
        now = 1101 * MS;
    }

    @Test
    public void secondInTheSameRefreshWaitsForTheNext() {
        assertEquals(0, refresh.next(now, TEN));            // shown at 1115
        assertEquals(1125 * MS - 5 * MS / 2, refresh.next(now + 3 * MS, TEN));
        assertEquals("and so on, until there is room", 1135 * MS - 5 * MS / 2, refresh.next(now + 12 * MS, TEN));
        assertEquals(0, refresh.next(now + 39 * MS, TEN));
    }

    @Test
    public void fourthReplacesTheThird() {
        assertEquals(0, refresh.next(now, TEN));            // shown at 1115
        assertEquals(1125 * MS - 5 * MS / 2, refresh.next(now + MS, TEN));
        assertEquals(1135 * MS - 5 * MS / 2, refresh.next(now + 2 * MS, TEN));
        assertEquals(1135 * MS - 5 * MS / 2, refresh.next(now + 3 * MS, TEN));
    }

    @Test
    public void oneReadyTooCloseToTheDeadlineTakesTheRefreshAfter() {
        assertEquals("shown at once all the same", 0, refresh.next(now + 8 * MS, TEN));     // 1 ms before 1110: shown at 1125
        assertEquals(1135 * MS - 5 * MS / 2, refresh.next(now + 17 * MS, TEN));             // could make 1125 too
    }

    @Test
    public void oneThatMayStillShareTheRefreshBeforeItWaits() {
        assertEquals(0, refresh.next(now, TEN));                                            // shown at 1115
        assertEquals(1125 * MS - 5 * MS / 2, refresh.next(now + 8 * MS, TEN));              // 1 ms before 1110: 1115 or 1125
    }

    @Test
    public void nothingWaitsWhenEveryRefreshHasAPicture() {
        for (int i = 0; i < 40; i++) {
            long at = refresh.next(now + i * 10 * MS + (i % 2) * 8 * MS, TEN);
            if (i > 8) {
                assertEquals(0, at);
            }
        }
    }

    @Test
    public void firstChangeAfterAStillPictureTakesItsPlace() {
        now += 60 * MS;
        assertEquals("the still picture once more", 0, refresh.next(now, TEN));             // shown at 1175
        assertEquals("what the tap changed", 0, refresh.next(now + 3 * MS, TEN));           // at 1175 instead
        assertEquals("from here on it moves", 1185 * MS - 5 * MS / 2, refresh.next(now + 5 * MS, TEN));
    }

    @Test
    public void nothingWaitsWithoutTheScreensRhythm() {
        assertEquals(0, refresh.next(now, null));
        assertEquals(0, refresh.next(now, null));
    }
}
