package com.limelight.utils;

import android.graphics.Bitmap;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.Surface;

import androidx.annotation.RequiresApi;

import java.util.function.Supplier;

/**
 * Looks whether a new connection really shows something. A PC that can't see its own screen sends black pictures,
 * or none, and that must never be a black screen without a word. Stops at the first real picture. Use on the UI thread.
 */
@RequiresApi(Build.VERSION_CODES.N)
public final class BlankScreen {
    private static final int EVERY_MS = 500;
    private static final int PATIENCE = 3; // looks before saying anything

    public interface Listener {
        /** @param arrived whether there is a picture at all, though an empty one */
        void blank(boolean arrived);

        void picture();
    }

    /** Copies what the user sees, made small, as {@link PixelCopy#request} does. */
    public interface Copier {
        void copy(Surface from, Bitmap into, PixelCopy.OnPixelCopyFinishedListener done, Handler handler);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Bitmap sample = Bitmap.createBitmap(48, 27, Bitmap.Config.ARGB_8888);
    private final Supplier<Surface> surface;
    private final Copier copier;
    private final Listener listener;
    private int blanks;
    private boolean stopped;

    public BlankScreen(Supplier<Surface> surface, Copier copier, Listener listener) {
        this.surface = surface;
        this.copier = copier;
        this.listener = listener;
        handler.postDelayed(this::look, EVERY_MS);
    }

    public void stop() {
        stopped = true;
        handler.removeCallbacksAndMessages(null);
    }

    private void look() {
        Surface now = surface.get();
        if (now == null || !now.isValid()) {
            handler.postDelayed(this::look, EVERY_MS);
            return;
        }
        try {
            copier.copy(now, sample, this::looked, handler);
        } catch (IllegalArgumentException surfaceGone) {
            handler.postDelayed(this::look, EVERY_MS);
        }
    }

    private void looked(int result) {
        if (stopped) {
            return;
        }
        if (result == PixelCopy.SUCCESS && LaunchTimer.hasContent(sample)) {
            stop();
            listener.picture();
            return;
        }
        if (++blanks >= PATIENCE && (result == PixelCopy.SUCCESS || result == PixelCopy.ERROR_SOURCE_NO_DATA)) {
            listener.blank(result == PixelCopy.SUCCESS);
        }
        handler.postDelayed(this::look, EVERY_MS);
    }
}
