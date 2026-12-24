package com.limelight.binding.video;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecList;
import android.os.Build;
import android.os.SystemClock;

import com.limelight.LimeLog;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/**
 * Makes the decoder the last connection used while Android is still starting the app. The first one takes about 30 ms,
 * mostly for loading Android's own libraries, and the list of decoders takes 15 more.
 */
public final class EarlyCodec {
    private static final String PREFS = "early_codec";
    private static final String NAME = "name";
    private static final int KEEP_MS = 3000;

    private static FutureTask<MediaCodec> made;
    private static String madeName;

    private EarlyCodec() {}

    public static void make(Context app) {
        String name = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(NAME, null);
        if (name == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        new Thread(() -> {
            try {
                new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
            } catch (RuntimeException e) {
                LimeLog.warning("Early decoder list: " + e);    // whoever needs it asks again
            }
        }, "Decoder list").start();
        FutureTask<MediaCodec> task = new FutureTask<>(() -> MediaCodec.createByCodecName(name));
        synchronized (EarlyCodec.class) {
            made = task;
            madeName = name;
        }
        new Thread(() -> {
            task.run();
            SystemClock.sleep(KEEP_MS);
            MediaCodec unused = take(name);
            if (unused != null) {
                unused.release();
            }
        }, "Early codec").start();
    }

    /** @return the decoder of this name, not configured yet, or null if there is none. Once only; the caller releases it. */
    static MediaCodec take(String name) {
        FutureTask<MediaCodec> task;
        boolean wanted;
        synchronized (EarlyCodec.class) {
            if (made == null) {
                return null;
            }
            task = made;
            made = null;
            wanted = madeName.equals(name);
        }
        try {
            MediaCodec codec = task.get();
            if (wanted) {
                return codec;
            }
            codec.release();    // some phones have only one
        } catch (ExecutionException e) {
            LimeLog.warning("Early codec: " + e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            synchronized (EarlyCodec.class) {
                made = task;    // for the thread that made it to release
            }
        }
        return null;
    }

    static void remember(Context context, String name) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(NAME, name).apply();
    }
}
