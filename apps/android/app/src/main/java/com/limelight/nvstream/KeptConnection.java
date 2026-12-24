package com.limelight.nvstream;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.limelight.Game;
import com.limelight.LimeLog;
import com.limelight.binding.audio.AndroidAudioRenderer;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.utils.LaunchTimer;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/**
 * The connection of a stream screen that closed because the user went to another app. For a short while it goes on without
 * a screen and without sound, and the next stream screen takes it over instead of making a new one. After that short while
 * it rests: the PC sends nothing until the user is back, and then begins with a complete new picture.
 *
 * Only for exactly the same stream, and only while the PC still answers: in every other case it ends, and connecting goes
 * the usual way. Call from the main thread, unless a method says otherwise.
 */
public final class KeptConnection implements NvConnectionListener {
    /** All of this time the PC sends and the phone decodes, so it costs battery like an open stream with the screen off. And the user
     *  thinks the app is closed. A PC program that can't rest is let go then, before Android shows a notification after 10 s. */
    private static final int KEEP_MS = 8_000;
    /** With the rest. Android 14 and newer end a short service after 3 minutes, and other kinds need another permission. */
    private static final int KEEP_RESTING_MS = 170_000;
    /** Until a PC that was asked to rest must have stopped sending. */
    private static final int UNTIL_REST_MS = 1_000;
    /** LightSpeed repeats a still picture about every 50 ms, others every 100. After this long the connection may be dead. */
    private static final int SILENCE_MS = 500;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile KeptConnection waiting;

    public final NvConnection conn;
    public final MediaCodecDecoderRenderer decoder;
    public final AndroidAudioRenderer sound;

    private final Context app;
    private final String pc;
    private final String picture;
    private final String madeFrom;
    private final boolean mayRest;
    private final long since = SystemClock.uptimeMillis();
    private Runnable next;          // the one step that is planned
    private boolean resting;
    private long wokenAt;           // when the rest ended, or 0
    private FutureTask<String> madeFromNow;
    private Integer endedWith;      // guarded by this
    private boolean taken;          // guarded by this
    private Game screen;            // guarded by this, set once it has heard everything so far

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            end("the phone was locked");
        }
    };

    private KeptConnection(Context app, NvConnection conn, MediaCodecDecoderRenderer decoder, AndroidAudioRenderer sound,
                           Intent stream, String picture, String madeFrom, boolean mayRest) {
        this.app = app;
        this.conn = conn;
        this.decoder = decoder;
        this.sound = sound;
        this.pc = pc(stream);
        this.picture = picture;
        this.madeFrom = madeFrom;
        this.mayRest = mayRest;
    }

    private static String pc(Intent stream) {
        return stream.getStringExtra(Game.EXTRA_HOST) + "," + stream.getIntExtra(Game.EXTRA_PORT, 0) + "," + HeadStart.program(stream);
    }

    /** Everything in the settings and around the phone that the stream was made from. Takes Android several ms. */
    public static String madeFrom(Context context, Intent stream) {
        return HeadStart.madeFrom(context, stream.getStringExtra(Game.EXTRA_APP_UUID), stream.getIntExtra(Game.EXTRA_APP_ID, 0),
                stream.getBooleanExtra(Game.EXTRA_VDISPLAY, false));
    }

    /**
     * Call while the stream screen is closing, once the decoder is off it.
     *
     * @param picture  the size and rate asked for
     * @param madeFrom from {@link #madeFrom} when the stream began
     * @param mayRest  whether to wait for minutes, not seconds
     * @return false if Android doesn't let the app go on, and the connection must end now
     */
    public static boolean keep(Context app, NvConnection conn, MediaCodecDecoderRenderer decoder, AndroidAudioRenderer sound,
                               Intent stream, String picture, String madeFrom, boolean mayRest) {
        if (!conn.getServerAddress().address.equals(stream.getStringExtra(Game.EXTRA_HOST))) {
            return false; // it answered somewhere else, and the next screen would look here
        }
        end("another one takes its place");
        KeptConnection it = new KeptConnection(app, conn, decoder, sound, stream, picture, madeFrom, mayRest);
        waiting = it;
        if (!StayConnectedService.start(app)) {
            waiting = null;
            return false;
        }
        sound.setQuiet(true);
        MoonBridge.changeListener(it);
        conn.forgetScreen();
        it.in(KEEP_MS, it::rest);
        app.registerReceiver(it.screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        LimeLog.info("LSPERF connection kept for up to " + (mayRest ? KEEP_RESTING_MS : KEEP_MS) + " ms");
        return true;
    }

    /** Instead of whatever was planned before. */
    private void in(long ms, Runnable step) {
        MAIN.removeCallbacks(next);
        next = step;
        MAIN.postDelayed(step, ms);
    }

    private void timeIsUp() {
        end("nobody came back");
    }

    private void rest() {
        if (!mayRest) {
            timeIsUp();
            return;
        }
        LimeLog.info("LSPERF kept connection rests");
        resting = true;
        MoonBridge.sendRest(true);
        in(UNTIL_REST_MS, () -> {
            if (SystemClock.uptimeMillis() - decoder.getLastPictureAt() <= SILENCE_MS) {
                end("nobody came back, and this PC goes on sending");
            } else {
                in(since + KEEP_RESTING_MS - SystemClock.uptimeMillis(), this::timeIsUp);
            }
        });
    }

    private void wake() {
        resting = false;
        wokenAt = SystemClock.uptimeMillis();
        MoonBridge.sendRest(false);
        MAIN.postDelayed(this::checkAnswer, SILENCE_MS);
    }

    /** While it rested nobody could see that the PC was gone. Whoever has the connection now shouldn't wait for it. */
    private void checkAnswer() {
        synchronized (this) {
            if (decoder.getLastPictureAt() >= wokenAt || waiting != this && !taken || screen != null && screen.isFinishing()) {
                return;
            }
        }
        LimeLog.info("LSPERF kept connection: no picture after the rest");
        MoonBridge.networkIsGone();     // or saying goodbye would hold up the new connection for 2 s
        connectionTerminated(MoonBridge.ML_ERROR_NO_VIDEO_TRAFFIC);     // the screen connects again by itself
    }

    static boolean isWaiting() {
        return waiting != null;
    }

    /**
     * Whether a connection waits for this stream, so the PC must not be asked for a new one. Ends one that can't be used,
     * which would be in the way.
     */
    static boolean waitsFor(Context app, Intent stream) {
        KeptConnection it = usable(stream);
        if (it == null) {
            return false;
        }
        it.in(2000, it::timeIsUp); // the screen that wants it comes in a moment, and mustn't find it just gone
        if (it.resting) {
            it.wake();
        }
        it.madeFromNow = new FutureTask<>(() -> madeFrom(app, stream));
        new Thread(it.madeFromNow, "Kept connection check").start();
        return true;
    }

    private static KeptConnection usable(Intent stream) {
        KeptConnection it = waiting;
        if (it == null) {
            return null;
        }
        if (!it.pc.equals(pc(stream))) {
            end("another PC or program is wanted");
            return null;
        }
        if (it.isSilent() || it.decoder.isBroken()) {
            MoonBridge.networkIsGone();     // or saying goodbye would hold up the new connection for 2 s
            end("no pictures any more");
            return null;
        }
        return it;
    }

    private boolean isSilent() {
        return isSilent(SystemClock.uptimeMillis(), decoder.getLastPictureAt(), wokenAt, resting);
    }

    static boolean isSilent(long now, long lastPictureAt, long wokenAt, boolean resting) {
        return !resting && now - Math.max(lastPictureAt, wokenAt) > SILENCE_MS;
    }

    /** @return the connection that waits for this stream, now the caller's to end, or null. Then none is waiting any more. */
    public static KeptConnection take(Context context, Intent stream, String picture) {
        KeptConnection it = usable(stream);
        if (it == null || it.madeFromNow == null && !waitsFor(context.getApplicationContext(), stream)) {
            return null;
        }
        String now = null;
        try {
            now = it.madeFromNow.get();
        } catch (ExecutionException | InterruptedException e) {
            LimeLog.warning("Kept connection: " + e);
        }
        if (!it.madeFrom.equals(now) || !it.picture.equals(picture)) {
            end("a setting changed");
            return null;
        }
        synchronized (it) {
            if (it.endedWith != null) {
                return null;
            }
            it.taken = true;
        }
        it.stopWaiting();
        StayConnectedService.stop();
        LaunchTimer.mark("took the connection kept for " + (SystemClock.uptimeMillis() - it.since) + " ms");
        return it;
    }

    /** From here on the screen hears from the PC, and learns what it missed. */
    public void handTo(Game screen) {
        sound.setQuiet(false);
        new Thread(() -> {
            MoonBridge.changeListener(screen);
            screen.connectionStarted();
            Integer ended;
            synchronized (this) {
                ended = endedWith;
                this.screen = screen;
            }
            if (ended != null) {
                screen.connectionTerminated(ended);
            }
        }, "Kept connection").start();
    }

    private void stopWaiting() {
        waiting = null;
        MAIN.removeCallbacks(next);
        app.unregisterReceiver(screenOff);
    }

    static void end(String why) {
        KeptConnection it = waiting;
        if (it == null) {
            return;
        }
        LimeLog.info("LSPERF kept connection ends after " + (SystemClock.uptimeMillis() - it.since) + " ms: " + why);
        it.stopWaiting();
        new Thread(() -> {
            it.conn.stop();
            MAIN.post(() -> {       // not before the PC has heard it
                if (waiting == null) {
                    StayConnectedService.stop();
                }
            });
        }, "End kept connection").start();
    }

    // What the PC says meanwhile, on other threads. MoonBridge remembers what the next screen needs of it.

    @Override
    public void connectionTerminated(int errorCode) {
        Game heardAll;
        boolean gone;
        synchronized (this) {
            endedWith = errorCode;
            heardAll = screen;
            gone = taken;
        }
        if (gone) {
            if (heardAll != null) {     // else handTo() passes it on
                heardAll.connectionTerminated(errorCode);
            }
            return;
        }
        MAIN.post(() -> {
            if (waiting == this) {
                end("the connection was lost, " + errorCode);
            }
        });
    }

    @Override
    public void setHdrMode(boolean enabled, byte[] hdrMetadata) {
        decoder.setHdrMode(enabled, hdrMetadata);
    }

    @Override public void stageStarting(String stage) {}
    @Override public void wakingPc() {}
    @Override public void stageComplete(String stage) {}
    @Override public boolean stageFailed(String stage, int portFlags, int errorCode) { return false; }
    @Override public void connectionStarted() {}
    @Override public void connectionStatusUpdate(int connectionStatus) {}
    @Override public void displayMessage(String message) {}
    @Override public void displayTransientMessage(String message) {}
    @Override public void rumble(short controllerNumber, short lowFreqMotor, short highFreqMotor) {}
    @Override public void rumbleTriggers(short controllerNumber, short leftTrigger, short rightTrigger) {}
    @Override public void setMotionEventState(short controllerNumber, byte motionType, short reportRateHz) {}
    @Override public void setControllerLED(short controllerNumber, byte r, byte g, byte b) {}
    @Override public void focusViewChanged(FocusView view) {}
    @Override public void monitorsChanged(List<String> names, int showing, int width, int height) {}
}
