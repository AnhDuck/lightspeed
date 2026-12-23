package com.limelight.binding.audio;

import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import com.limelight.LimeLog;

/**
 * Sound numbers for tools/sound.py, which turns them on with "adb shell setprop log.tag.LSPERF DEBUG"
 * before connecting. Off, it costs nothing.
 */
class SoundTest {
    private static final int LOUD = 2000, QUIET = 200;

    private final AudioTrack track;
    private final int channels;
    private final AudioTimestamp stamp = new AudioTimestamp();
    private long framesWritten, secondStarted, lastSound, beepStarts = -1;
    private int packets, skipped, emptied, softest = Integer.MAX_VALUE, loudest;

    static SoundTest ifOn(AudioTrack track, int channels) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && Log.isLoggable("LSPERF", Log.DEBUG)
                ? new SoundTest(track, channels) : null;
    }

    private SoundTest(AudioTrack track, int channels) {
        this.track = track;
        this.channels = channels;
        secondStarted = lastSound = SystemClock.uptimeMillis();
    }

    void skipped() {
        skipped++;
    }

    void played(short[] sound) {
        long now = SystemClock.uptimeMillis();
        framesWritten += sound.length / channels;
        int peak = 0;
        for (short s : sound) {
            peak = Math.max(peak, Math.abs(s));
        }
        packets++;
        softest = Math.min(softest, peak);
        loudest = Math.max(loudest, peak);

        if (peak > LOUD) {
            if (now - lastSound > 100) {
                beepStarts = framesWritten - sound.length / channels;
            }
        }
        if (peak > QUIET) {
            lastSound = now;
        }

        // Only once it has come out is it certain when: a speaker that had run dry takes a while to start
        if (beepStarts >= 0 && track.getTimestamp(stamp) && stamp.framePosition >= beepStarts) {
            LimeLog.info("LSSOUND heard=" + (stamp.nanoTime / 1000000 - (stamp.framePosition - beepStarts) * 1000 / track.getSampleRate()));
            beepStarts = -1;
        }

        if (now - secondStarted >= 1000) {
            int total = track.getUnderrunCount();
            LimeLog.info("LSSOUND packets=" + packets + " skipped=" + skipped + " gaps=" + (total - emptied)
                    + " softest=" + softest + " loudest=" + loudest + " waiting=" + waitingMs() + " buffer=" + track.getBufferSizeInFrames() + " queued=" + com.limelight.nvstream.jni.MoonBridge.getPendingAudioDuration());
            emptied = total;
            packets = skipped = loudest = 0;
            softest = Integer.MAX_VALUE;
            secondStarted = now;
        }
    }

    /** How long from now until the last sound written comes out of the speaker. */
    private long waitingMs() {
        if (!track.getTimestamp(stamp)) {
            return 0;
        }
        long playedSince = (System.nanoTime() - stamp.nanoTime) / 1000 * track.getSampleRate() / 1000000;
        return (framesWritten - stamp.framePosition - playedSince) * 1000 / track.getSampleRate();
    }
}
