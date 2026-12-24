package com.limelight.binding.video;

import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.view.Choreographer;

/**
 * Gives each picture a refresh of the screen to itself.
 *
 * Wi-Fi delivers pictures unevenly. When two reach the screen between the same two refreshes, Android only shows the
 * second: 5 to 8 of 60 a second at 90 Hz. Here the second one waits for the next refresh. All others are shown at once,
 * and so is the first change after a still picture: there is no movement yet to keep smooth.
 */
final class OwnRefresh {
    private static final int PICTURES = 8;
    /** Ready this shortly before the deadline, a picture may make that refresh or the one after: of 172 that were late on the
     *  Pixel 7, 163 were this close, and so were 48 that were not late. */
    private static final long TOO_CLOSE_NS = 1_500_000;

    /** The PC repeats a still picture every 50 ms, unless its settings ask for more. Films come every 33 or 42 ms. */
    static final long STILL_NS = 45_000_000;

    private final HandlerThread thread;
    private final Handler handler;

    /** When the screen shows something new, and until when a picture can still make it. */
    static final class Rhythm {
        final long shownNs, deadlineNs, periodNs;

        Rhythm(long shownNs, long deadlineNs, long periodNs) {
            this.shownNs = shownNs;
            this.deadlineNs = deadlineNs;
            this.periodNs = periodNs;
        }
    }

    private volatile Rhythm rhythm;
    private volatile long askedAt;

    private final long[] arrivals = new long[PICTURES];
    private int arrived;
    private long lastShownNs;   // at the latest

    OwnRefresh() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            thread = null;
            handler = null;
            return;
        }
        thread = new HandlerThread("Video - refreshes", Process.THREAD_PRIORITY_DISPLAY);
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    void stop() {
        if (thread != null) {
            thread.quit();
        }
    }

    /** @return when to show a picture that is ready now, or 0 for at once */
    long next(long nowNs) {
        if (handler == null) {
            return 0;
        }
        if (nowNs - askedAt > 100_000_000L) {   // the screen can change its speed, and clocks drift
            askedAt = nowNs;
            handler.post(this::listen);
        }
        return next(nowNs, rhythm);
    }

    long next(long nowNs, Rhythm r) {
        long eighthLast = arrivals[arrived % PICTURES];
        long last = arrivals[(arrived + PICTURES - 1) % PICTURES], beforeLast = arrivals[(arrived + PICTURES - 2) % PICTURES];
        arrivals[arrived++ % PICTURES] = nowNs;
        if (r == null || nowNs - r.deadlineNs > 1_000_000_000L) {
            return 0;
        }
        // The first refresh this picture can still make, if all goes well and if not
        long first = refreshAfter(nowNs, r), safe = refreshAfter(nowNs + TOO_CLOSE_NS, r);
        boolean taken = first - lastShownNs < r.periodNs / 2;
        // With as many pictures as refreshes, waiting would never end
        boolean spare = arrived > PICTURES && nowNs - eighthLast > PICTURES * r.periodNs * 115 / 100;
        // The one before was probably the still picture once more, and this is what a tap changed: it takes the other's place
        boolean lastWasStill = last - beforeLast > STILL_NS;
        if (!taken || !spare || lastWasStill) {
            lastShownNs = Math.max(safe, lastShownNs);
            return 0;
        }
        // Never more than two refreshes later: a fourth picture replaces the third
        lastShownNs = Math.min(lastShownNs, first + r.periodNs) + r.periodNs;
        return lastShownNs - r.periodNs / 4;
    }

    private static long refreshAfter(long readyNs, Rhythm r) {
        return r.shownNs + (Math.floorDiv(readyNs - r.deadlineNs, r.periodNs) + 1) * r.periodNs;
    }

    private void listen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Choreographer.getInstance().postVsyncCallback(data -> {
                Choreographer.FrameTimeline[] coming = data.getFrameTimelines();
                if (coming.length > 1) {
                    long period = coming[1].getExpectedPresentationTimeNanos() - coming[0].getExpectedPresentationTimeNanos();
                    if (period > 1_000_000) {
                        rhythm = new Rhythm(coming[0].getExpectedPresentationTimeNanos(), coming[0].getDeadlineNanos(), period);
                    }
                }
            });
        }
    }
}
