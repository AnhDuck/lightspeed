package com.limelight.utils;

import android.graphics.Bitmap;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.view.PixelCopy;
import android.view.Surface;

import com.limelight.LimeLog;

/**
 * Times one connection from the user's tap to the PC's desktop being on screen.
 * Every line is tagged LSPERF so tools/perf.py can read it back out of logcat.
 *
 * The PC sends a blank frame before it has captured anything, so "a frame was shown" is not
 * "the desktop is visible". During a speed test (adb shell setprop log.tag.LSPERF DEBUG) this looks
 * at the pixels on the surface and only stops the clock when there is something on it.
 */
public final class LaunchTimer {
    private static final int GIVE_UP_MS = 6000;

    private static volatile long startedAt;

    private LaunchTimer() {}

    /** @param uptimeMs when the user acted, on the {@link SystemClock#uptimeMillis()} clock */
    public static void start(String trigger, long uptimeMs) {
        startedAt = uptimeMs;
        mark(trigger);
    }

    public static void mark(String step) {
        markAt(step, SystemClock.uptimeMillis());
    }

    private static void markAt(String step, long uptimeMs) {
        long start = startedAt;
        if (start != 0) {
            LimeLog.info("LSPERF " + step + " +" + (uptimeMs - start) + "ms");
        }
    }

    /** The first decoded frame reached the screen. Waits for visible content, then stops the clock. */
    public static void firstFrameShown(Surface surface, long shownAtUptimeMs) {
        if (startedAt == 0) {
            return;
        }
        markAt("first frame (may be blank)", shownAtUptimeMs);
        if (!Log.isLoggable("LSPERF", Log.DEBUG) || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            startedAt = 0;
            return;
        }
        HandlerThread thread = new HandlerThread("LaunchTimer");
        thread.start();
        Handler handler = new Handler(thread.getLooper());
        handler.post(() -> lookForContent(surface, Bitmap.createBitmap(48, 27, Bitmap.Config.ARGB_8888), handler));
    }

    private static void lookForContent(Surface surface, Bitmap sample, Handler handler) {
        long asked = SystemClock.uptimeMillis();
        if (startedAt == 0 || !surface.isValid() || asked - startedAt > GIVE_UP_MS) {
            startedAt = 0;
            handler.getLooper().quit();
            return;
        }
        try {
            PixelCopy.request(surface, sample, result -> {
                if (result == PixelCopy.SUCCESS && hasContent(sample)) {
                    markAt("last check began", asked);
                    mark("first picture"); // counts the check itself, so never flattering
                    startedAt = 0;
                    handler.getLooper().quit();
                } else {
                    handler.postDelayed(() -> lookForContent(surface, sample, handler), 4);
                }
            }, handler);
        } catch (IllegalArgumentException surfaceGone) {
            startedAt = 0;
            handler.getLooper().quit();
        }
    }

    /** A blank frame is one flat colour; any real desktop has contrast somewhere. */
    static boolean hasContent(Bitmap sample) {
        int min = 255, max = 0;
        for (int y = 0; y < sample.getHeight(); y++) {
            for (int x = 0; x < sample.getWidth(); x++) {
                int green = (sample.getPixel(x, y) >> 8) & 0xFF;
                min = Math.min(min, green);
                max = Math.max(max, green);
            }
        }
        return max - min > 24;
    }
}
