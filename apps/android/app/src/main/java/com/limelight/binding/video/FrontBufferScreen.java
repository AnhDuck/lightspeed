package com.limelight.binding.video;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.hardware.DataSpace;
import android.hardware.HardwareBuffer;
import android.hardware.SyncFence;
import android.hardware.display.DisplayManager;
import android.media.Image;
import android.media.ImageReader;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLES30;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.Choreographer;
import android.view.Display;
import android.view.PixelCopy;
import android.view.Surface;

import androidx.annotation.RequiresApi;

import com.limelight.LimeLog;
import com.limelight.utils.LaunchTimer;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.IntConsumer;

/**
 * Draws each picture into the buffer that is on the screen now (the front buffer), instead of queueing a new one for
 * Android to show one or two refreshes later. The price: fast movement can show a thin tear line.
 *
 * The decoder writes into an ImageReader. (A SurfaceTexture would do too, but those crash Android 17 when collected.)
 * One thread takes the newest picture the moment it is there and draws it over the whole window, which
 * EGL_KHR_mutable_render_buffer keeps to a single buffer.
 *
 * Drawing alone isn't enough: the screen only reads the buffer again when Android's compositor tells it to. So the
 * buffer is handed to the compositor after each picture, and once in every refresh without one. Then a picture is read
 * by whatever refresh comes next. EGL_ANDROID_front_buffer_auto_refresh is meant for this, but tells the screen that
 * nothing changed, and some phones then keep the old picture. It is used only where handing over doesn't work.
 *
 * Whatever goes wrong, {@link #gone} says so once the window is free for the decoder to draw on by itself.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
final class FrontBufferScreen {
    private static final String MUTABLE = "EGL_KHR_mutable_render_buffer";
    private static final String AUTO_REFRESH = "EGL_ANDROID_front_buffer_auto_refresh";
    private static final String PRIORITY = "EGL_IMG_context_priority";
    private static final String NO_WINDOW = "EGL_KHR_surfaceless_context";
    private static final int EGL_MUTABLE_RENDER_BUFFER_BIT = 0x1000;
    private static final int EGL_OPENGL_ES3_BIT = 0x40;
    private static final int EGL_FRONT_BUFFER_AUTO_REFRESH = 0x314C;
    private static final int EGL_CONTEXT_PRIORITY_LEVEL = 0x3100, EGL_CONTEXT_PRIORITY_HIGH = 0x3101;

    /** One on the screen, one the graphics chip may still read, and two that acquireLatestImage needs to choose from. */
    private static final int IMAGES = 4;
    private static final int BUFFERS_KNOWN = 32;
    private static final int CHECKS = 8;
    private static final int PICTURES = 8;
    private static final long REPORT_MS = 3000;
    /** Older than this it isn't what the PC shows now. Even a still picture comes again every 50 to 100 ms. */
    static final int LIVE_MS = 150;

    private static final String VERTEX = "attribute vec4 corner; varying vec2 at;\n"
            + "void main() { gl_Position = vec4(corner.xy, 0.0, 1.0); at = corner.zw; }";
    private static final String FRAGMENT = "#extension GL_OES_EGL_image_external : require\n"
            + "precision highp float; varying vec2 at; uniform samplerExternalOES picture;\n"
            + "void main() { gl_FragColor = vec4(texture2D(picture, at).rgb, 1.0); }";

    private final HandlerThread thread = new HandlerThread("Video - front buffer", Process.THREAD_PRIORITY_URGENT_DISPLAY);
    private final Handler handler;
    private final ImageReader reader;
    private final Surface readerSurface;
    private final DisplayManager displays;

    private volatile boolean stopping;
    private volatile boolean gone;
    private volatile boolean everShown;
    private volatile int drawn;
    private int drawnReported;      // of the thread that asks

    // All below belongs to the drawing thread
    private final EGLDisplay display;
    private final EGLConfig config;
    private final String extensions;
    private EGLContext context = EGL14.EGL_NO_CONTEXT;
    private EGLSurface surface = EGL14.EGL_NO_SURFACE;
    private Surface window;
    private Display screen;         // the one the window is on
    private boolean single;         // the window is down to one buffer
    private boolean autoRefresh;
    private boolean whole;          // a whole picture was drawn since then. The first one may be in another buffer
    private int unchecked;
    private long frameBefore;
    private int width, height, rotation;
    private int program;
    private final FloatBuffer corners = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final Map<Long, Long> images = new HashMap<>();     // the decoder uses the same few buffers again and again
    private Image shown;
    private long shownAt;
    private long shownImage;
    private long lastDraw;          // done when the graphics chip has finished with the picture shown
    private int dataSpace;
    private boolean handedOver;     // since the last refresh began
    private long drawnAt;
    private final long[] arrivals = new long[PICTURES];
    private int arrived;
    private long periodNs;          // of the screen
    private int held;

    private final long[] decodedPts = new long[16], decodedAt = new long[16];
    private int decodedCount;
    private final long[] times = new long[512];
    private int timed;
    private long reportedAt;
    private volatile boolean measuring;

    private final DisplayManager.DisplayListener turned = new DisplayManager.DisplayListener() {
        @Override
        public void onDisplayAdded(int id) {}

        @Override
        public void onDisplayRemoved(int id) {}

        @Override
        public void onDisplayChanged(int id) {
            if (screen != null && id == screen.getDisplayId()) {
                look();
                handler.postDelayed(FrontBufferScreen.this::look, 300);     // the display may know of a turn before the app's screen does
            }
        }
    };

    /** Whether the phone was turned. */
    private void look() {
        if (surface == EGL14.EGL_NO_SURFACE || screen == null) {
            return;
        }
        periodNs = (long) (1e9 / screen.getRefreshRate());
        // A single buffer keeps the direction it was made for, and turning it costs the compositor a pass of its own
        if (screen.getRotation() != rotation) {
            guarded(this::reopen);
        }
    }

    static boolean supported() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return false;
        }
        EGLDisplay display = startEgl();
        return display != null && has(EGL14.eglQueryString(display, EGL14.EGL_EXTENSIONS), MUTABLE) && chooseConfig(display) != null;
    }

    /** @return null if this phone can't, and the log says why */
    static FrontBufferScreen create(Context context, int width, int height) {
        String why;
        try {
            if (!supported()) {
                why = "not offered by this device";
            } else {
                System.loadLibrary("moonlight-core");
                if (load()) {
                    return new FrontBufferScreen(context, width, height);
                }
                why = "a graphics call is missing";
            }
        } catch (RuntimeException | UnsatisfiedLinkError e) {
            why = e.toString();
        }
        LimeLog.info("LSPERF screen path: ordinary (" + why + ")");
        return null;
    }

    private FrontBufferScreen(Context context, int width, int height) {
        display = startEgl();
        config = chooseConfig(display);
        extensions = EGL14.eglQueryString(display, EGL14.EGL_EXTENSIONS);
        displays = context.getApplicationContext().getSystemService(DisplayManager.class);
        reader = ImageReader.newInstance(width, height, ImageFormat.PRIVATE, IMAGES, HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE);
        readerSurface = reader.getSurface();
        this.width = width;
        this.height = height;
        thread.start();
        handler = new Handler(thread.getLooper());
        reader.setOnImageAvailableListener(r -> guarded(this::takeNewest), handler);
        handler.post(() -> guarded(this::prepare));
    }

    /** Where the decoder draws. */
    Surface getSurface() {
        return readerSurface;
    }

    /** The window is there. The newest picture goes up now, if there is one. */
    void show(Surface window, Display screen) {
        handler.post(() -> guarded(() -> {
            if (gone || stopping) {
                return;
            }
            this.window = window;
            this.screen = screen;
            everShown = false;
            if (shown != null && SystemClock.uptimeMillis() - shownAt > LIVE_MS) {
                shown.close();
                shown = null;
                GLES30.glDeleteSync(lastDraw);
                lastDraw = 0;
            }
            displays.registerDisplayListener(turned, handler);
            open();
        }));
    }

    /**
     * The window goes away, maybe only for a moment. The pictures go on, unseen, until the next {@link #show}.
     * @return false if it's no use to go on
     */
    boolean hide() {
        return letGo() && !gone;
    }

    /** Android allows nobody to draw once it has been told that the window may go, so this waits. */
    private boolean letGo() {
        CountDownLatch free = new CountDownLatch(1);
        boolean asked = handler.post(() -> {
            try {
                displays.unregisterDisplayListener(turned);
                closeWindow();
            } catch (RuntimeException e) {
                LimeLog.warning("Front buffer, while letting go: " + e);
            }
            window = null;
            screen = null;
            free.countDown();
        });
        try {
            return asked && free.await(500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** The picture on the screen, made as small as the bitmap. The answer is one of {@link PixelCopy}'s and comes on another thread. */
    void copy(Bitmap into, IntConsumer done) {
        boolean asked = handler.post(() -> {
            int result = PixelCopy.ERROR_SOURCE_NO_DATA;
            try {
                if (shown != null && single) {
                    copyShown(into);
                    result = PixelCopy.SUCCESS;
                }
            } catch (RuntimeException e) {
                LimeLog.warning("Front buffer, while copying: " + e);
            }
            done.accept(result);
        });
        if (!asked) {
            done.accept(PixelCopy.ERROR_SOURCE_NO_DATA);
        }
    }

    /** Call before giving a picture to {@link #getSurface}. Only for the times in the performance log. */
    void decoded(long presentationTimeUs) {
        if (measuring) {
            synchronized (decodedPts) {
                decodedPts[decodedCount % decodedPts.length] = presentationTimeUs;
                decodedAt[decodedCount++ % decodedPts.length] = System.nanoTime();
            }
        }
    }

    /** @return pictures drawn since the last call. One that a newer picture overtook isn't among them. */
    int drawnSince() {
        int now = drawn, more = now - drawnReported;
        drawnReported = now;
        return more;
    }

    /** The window is free again, and the decoder has to draw on it by itself from now on. */
    boolean gone() {
        return gone;
    }

    /** Nothing was ever shown, so the window is still black. */
    boolean leftBlack() {
        return !everShown;
    }

    /** Frees the window, with the last picture on it. {@link #gone} says when. */
    void leave(String why) {
        handler.post(() -> giveUp(why));
    }

    /** The window is about to go away. */
    void stopShowing() {
        stopping = true;
        letGo();
    }

    /** Only once the decoder is off {@link #getSurface}. Afterwards the window is free. */
    void close() {
        stopShowing();
        handler.post(() -> {
            if (shown != null) {
                shown.close();
                shown = null;
            }
            reader.close();
            forgetBuffers();
            if (context != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                EGL14.eglDestroyContext(display, context);
                context = EGL14.EGL_NO_CONTEXT;
            }
            EGL14.eglReleaseThread();       // not eglTerminate: Android draws the rest of the app with the same display
            thread.quitSafely();
        });
        try {
            thread.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // Everything below runs on the drawing thread

    private void guarded(Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            giveUp(e.toString());
        }
    }

    private void giveUp(String why) {
        if (gone || stopping) {
            return;
        }
        LimeLog.info("LSPERF screen path: back to ordinary (" + why + ")");
        try {
            closeWindow();
        } catch (RuntimeException e) {
            LimeLog.warning("Front buffer, while leaving: " + e);
        }
        gone = true;
    }

    /** What takes time and doesn't need the window. */
    private void prepare() {
        int[] urgent = {EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL_CONTEXT_PRIORITY_LEVEL, EGL_CONTEXT_PRIORITY_HIGH, EGL14.EGL_NONE};
        int[] plain = {EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE};
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, has(extensions, PRIORITY) ? urgent : plain, 0);
        if (context == null || context == EGL14.EGL_NO_CONTEXT) {
            context = EGL14.EGL_NO_CONTEXT;
            throw eglError("no context");
        }
        if (has(extensions, NO_WINDOW)
                && EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, context)) {
            makeProgram();
        }
        measuring = Log.isLoggable("LSPERF", Log.DEBUG);
        reportedAt = SystemClock.uptimeMillis();
    }

    private void makeProgram() {
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VERTEX));
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT));
        GLES20.glBindAttribLocation(program, 0, "corner");
        GLES20.glLinkProgram(program);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            throw new IllegalStateException("shader: " + GLES20.glGetProgramInfoLog(program));
        }
        GLES20.glUseProgram(program);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "picture"), 0);
        int[] texture = new int[1];
        GLES20.glGenTextures(1, texture, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture[0]);
        for (int filter : new int[]{GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER}) {
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, filter, GLES20.GL_LINEAR);
        }
        for (int edge : new int[]{GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T}) {
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, edge, GLES20.GL_CLAMP_TO_EDGE);
        }
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glDisable(GLES20.GL_DITHER);
        GLES20.glEnableVertexAttribArray(0);
    }

    private static int shader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        return shader;      // a mistake shows when linking
    }

    private void open() {
        // As large as the video, like the decoder's own buffers. Android scales it to the view
        if (shown != null) {
            width = shown.getCropRect().width();
            height = shown.getCropRect().height();
        }
        setSize(window, width, height);
        surface = EGL14.eglCreateWindowSurface(display, config, window, new int[]{EGL14.EGL_NONE}, 0);
        if (surface == null || surface == EGL14.EGL_NO_SURFACE) {
            surface = EGL14.EGL_NO_SURFACE;
            throw eglError("no window surface");
        }
        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
            throw eglError("window can't be drawn on");
        }
        EGL14.eglSwapInterval(display, 0);      // handing over never waits for a refresh
        if (program == 0) {
            makeProgram();
        }
        rotation = screen.getRotation();
        periodNs = (long) (1e9 / screen.getRefreshRate());
        GLES20.glViewport(0, 0, size(EGL14.EGL_WIDTH), size(EGL14.EGL_HEIGHT));
        single = false;
        dataSpace = DataSpace.DATASPACE_UNKNOWN;
        if (shown != null) {
            draw();
        }
    }

    private void reopen() {
        closeWindow();
        open();
    }

    /** The window may live on: it gets its other buffers back, with the last picture in the first one. */
    private void closeWindow() {
        if (surface == EGL14.EGL_NO_SURFACE) {
            return;
        }
        if (single && window.isValid()) {
            EGL14.eglSurfaceAttrib(display, surface, EGL_FRONT_BUFFER_AUTO_REFRESH, EGL14.EGL_FALSE);
            EGL14.eglSurfaceAttrib(display, surface, EGL14.EGL_RENDER_BUFFER, EGL14.EGL_BACK_BUFFER);
            EGL14.eglSwapInterval(display, 1);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            EGL14.eglSwapBuffers(display, surface);
            GLES20.glFinish();      // the picture may go back to the decoder right after this
        }
        single = false;
        boolean floating = has(extensions, NO_WINDOW);
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, floating ? context : EGL14.EGL_NO_CONTEXT);
        EGL14.eglDestroySurface(display, surface);
        surface = EGL14.EGL_NO_SURFACE;
    }

    /**
     * Wi-Fi delivers pictures unevenly, and one that is painted over before the screen has read it is lost. So each stays up for
     * one refresh. Only the first change after a still picture never waits: there is no movement yet to keep smooth.
     */
    private void letLastBeSeen() {
        long now = System.nanoTime(), eighthLast = arrivals[arrived % PICTURES];
        long last = arrivals[(arrived + PICTURES - 1) % PICTURES], beforeLast = arrivals[(arrived + PICTURES - 2) % PICTURES];
        arrivals[arrived++ % PICTURES] = now;
        // With as many pictures as refreshes, waiting would never end
        boolean spare = arrived > PICTURES && now - eighthLast > PICTURES * periodNs * 115 / 100;
        long left = drawnAt + periodNs - now;
        if (single && left > 0 && spare && last - beforeLast < OwnRefresh.STILL_NS) {
            held++;
            LockSupport.parkNanos(left);
        }
    }

    private void takeNewest() {
        letLastBeSeen();
        Image newest = reader.acquireLatestImage();
        if (newest == null) {
            return;
        }
        if (gone || stopping) {
            newest.close();
            return;
        }
        Image before = shown;
        long beforeDone = lastDraw;
        shown = newest;
        shownAt = SystemClock.uptimeMillis();
        shownImage = 0;
        lastDraw = 0;
        try {
            if (surface != EGL14.EGL_NO_SURFACE) {
                if (single && (newest.getCropRect().width() != width || newest.getCropRect().height() != height)) {
                    forgetBuffers();
                    reopen();
                } else {
                    draw();
                }
            }
        } finally {
            if (before != null) {
                // Normally long done. The decoder must not write into what is still being read
                if (beforeDone != 0) {
                    GLES30.glClientWaitSync(beforeDone, 0, 20_000_000);
                    GLES30.glDeleteSync(beforeDone);
                }
                before.close();
            }
        }
    }

    private void draw() {
        if (autoRefresh && !has(extensions, AUTO_REFRESH)) {
            throw new IllegalStateException("Android can't be told of new pictures");
        }
        useShown();
        if (!single) {
            EGL14.eglSurfaceAttrib(display, surface, EGL_FRONT_BUFFER_AUTO_REFRESH, autoRefresh ? EGL14.EGL_TRUE : EGL14.EGL_FALSE);
            if (!EGL14.eglSurfaceAttrib(display, surface, EGL14.EGL_RENDER_BUFFER, EGL14.EGL_SINGLE_BUFFER)) {
                throw eglError("window won't take a single buffer");
            }
        }
        // Nothing is cleared: the screen may be reading this very buffer
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        if (!single) {
            int error = GLES20.glGetError();
            if (error != 0) {
                throw new IllegalStateException("picture not drawn, GL error 0x" + Integer.toHexString(error));
            }
        }
        noteLastDraw();
        GLES20.glFlush();
        time(shown.getTimestamp() / 1000);
        if (!handOver()) {
            return;
        }
        drawn++;
        drawnAt = System.nanoTime();
        if (!single) {
            becameSingle();
            return;
        }
        whole = true;
        if (unchecked > 0) {
            check();
        }
    }

    private void copyShown(Bitmap into) {
        int wide = into.getWidth(), high = into.getHeight();
        ByteBuffer pixels = ByteBuffer.allocateDirect(wide * high * 4);
        int[] small = new int[2];
        GLES20.glGenRenderbuffers(1, small, 0);
        GLES20.glGenFramebuffers(1, small, 1);
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, small[0]);
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES30.GL_RGBA8, wide, high);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, small[1]);
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_RENDERBUFFER, small[0]);
        GLES20.glViewport(0, 0, wide, high);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glReadPixels(0, 0, wide, high, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, size(EGL14.EGL_WIDTH), size(EGL14.EGL_HEIGHT));
        GLES20.glDeleteFramebuffers(1, small, 1);
        GLES20.glDeleteRenderbuffers(1, small, 0);
        into.copyPixelsFromBuffer(pixels);      // upside down, which nobody minds
    }

    private void useShown() {
        try (SyncFence written = shown.getFence()) {
            if (written != null && written.isValid()) {
                written.await(Duration.ofMillis(50));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        Rect crop = shown.getCropRect();
        try (HardwareBuffer buffer = shown.getHardwareBuffer()) {
            if (buffer == null) {
                throw new IllegalStateException("picture without a buffer");
            }
            long id = buffer.getId();
            Long known = images.get(id);
            if (known == null) {
                if (images.size() >= BUFFERS_KNOWN) {
                    forgetBuffers();
                }
                known = imageOf(buffer);
                if (known == 0) {
                    throw eglError("picture can't be drawn");
                }
                images.put(id, known);
            }
            shownImage = known;
            float left = (float) crop.left / buffer.getWidth(), right = (float) crop.right / buffer.getWidth();
            float top = (float) crop.top / buffer.getHeight(), bottom = (float) crop.bottom / buffer.getHeight();
            corners.clear();
            corners.put(new float[]{-1, -1, left, bottom, 1, -1, right, bottom, -1, 1, left, top, 1, 1, right, top}).flip();
        }
        GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 0, corners);
        useImage(shownImage);
        int wanted = onScreen(shown.getDataSpace());
        if (wanted != dataSpace) {
            dataSpace = wanted;
            setDataSpace(window, wanted);
            LimeLog.info("Front buffer colours: " + Integer.toHexString(shown.getDataSpace()) + " shown as " + Integer.toHexString(wanted));
        }
    }

    /**
     * Reading the picture turns YUV into RGB of the full range and changes nothing else. So the window has the picture's own
     * primaries and brightness curve, and Android treats it as it treats the decoder's.
     */
    static int onScreen(int video) {
        int standard = DataSpace.getStandard(video), transfer = DataSpace.getTransfer(video);
        if (transfer == DataSpace.TRANSFER_ST2084 || transfer == DataSpace.TRANSFER_HLG) {
            throw new IllegalStateException("HDR");
        }
        if (standard == 0) {
            standard = DataSpace.STANDARD_BT709;
        }
        if (transfer == 0) {
            transfer = DataSpace.TRANSFER_SMPTE_170M;
        }
        return DataSpace.pack(standard, transfer, DataSpace.RANGE_FULL);
    }

    private void noteLastDraw() {
        if (lastDraw != 0) {
            GLES30.glDeleteSync(lastDraw);
        }
        lastDraw = GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
    }

    /**
     * To the compositor, so that the next refresh reads the buffer. With one buffer there is nothing to wait for.
     * @return false if the user has left. The rest of the app hears of it any moment
     */
    private boolean handOver() {
        handedOver = true;
        if (EGL14.eglSwapBuffers(display, surface)) {
            return true;
        }
        RuntimeException e = eglError("window lost");
        if (window.isValid()) {
            throw e;
        }
        closeWindow();
        return false;
    }

    private void becameSingle() {
        int[] now = new int[1];
        EGL14.eglQueryContext(display, context, EGL14.EGL_RENDER_BUFFER, now, 0);
        if (now[0] != EGL14.EGL_SINGLE_BUFFER) {
            throw new IllegalStateException("window kept its buffers");
        }
        single = true;
        whole = false;
        frameBefore = nextFrame(surface.getNativeHandle());
        if (!autoRefresh && frameBefore == 0) {
            autoRefresh = true;     // nobody can tell whether handing over works
            reopen();
            return;
        }
        unchecked = autoRefresh ? 0 : CHECKS;
        LimeLog.info("LSPERF screen path: front buffer, " + width + "x" + height + ", "
                + (autoRefresh ? "auto refresh" : "handed over every refresh"));
        if (!everShown) {
            everShown = true;
            // This first one went the ordinary way, which takes about two refreshes
            LaunchTimer.firstFrameShown(window, SystemClock.uptimeMillis() + (long) (2000 / Math.max(30, screen.getRefreshRate())));
        }
        if (!autoRefresh) {
            Choreographer.getInstance().removeFrameCallback(eachRefresh);
            Choreographer.getInstance().postFrameCallback(eachRefresh);
        }
    }

    /** A driver may leave the handing over out. Then the screen could stand still. */
    private void check() {
        if (nextFrame(surface.getNativeHandle()) != frameBefore) {
            unchecked = 0;
        } else if (--unchecked == 0) {
            LimeLog.info("Front buffer: Android didn't get " + CHECKS + " pictures, so it has to look by itself");
            autoRefresh = true;
            reopen();
        }
    }

    private final Choreographer.FrameCallback eachRefresh = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!single || autoRefresh || gone || stopping) {
                return;
            }
            Choreographer.getInstance().postFrameCallback(this);
            if (!handedOver) {
                guarded(FrontBufferScreen.this::repeat);
            }
            handedOver = false;
        }
    };

    /** The same picture once more. One corner of it is enough for the driver to have something to hand over. */
    private void repeat() {
        if (whole) {
            GLES20.glEnable(GLES20.GL_SCISSOR_TEST);
            GLES20.glScissor(0, 0, 16, 16);
        }
        whole = true;
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
        noteLastDraw();
        if (handOver() && unchecked > 0) {
            check();
        }
    }

    private void forgetBuffers() {
        for (long image : images.values()) {
            freeImage(image);
        }
        images.clear();
    }

    private void time(long presentationTimeUs) {
        long now = System.nanoTime(), nowMs = SystemClock.uptimeMillis();
        if (measuring) {
            synchronized (decodedPts) {
                for (int i = 0; i < decodedPts.length; i++) {
                    if (decodedAt[i] != 0 && decodedPts[i] == presentationTimeUs && timed < times.length) {
                        times[timed++] = now - decodedAt[i];
                        decodedAt[i] = 0;
                    }
                }
            }
        }
        if (nowMs - reportedAt >= REPORT_MS) {
            if (timed > 0) {
                Arrays.sort(times, 0, timed);
                LimeLog.info(String.format(Locale.ROOT, "LSPERF front buffer: decoded to drawn %.2f ms in the middle, %.2f at worst (n = %d), %d waited for the one before",
                        times[timed / 2] / 1e6, times[timed - 1] / 1e6, timed, held));
            }
            timed = held = 0;
            reportedAt = nowMs;
            measuring = Log.isLoggable("LSPERF", Log.DEBUG);
        }
    }

    private int size(int side) {
        int[] value = new int[1];
        EGL14.eglQuerySurface(display, surface, side, value, 0);
        return value[0];
    }

    private static EGLDisplay startEgl() {
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        return display != null && EGL14.eglInitialize(display, version, 0, version, 1) ? display : null;
    }

    private static EGLConfig chooseConfig(EGLDisplay display) {
        int[] wanted = {EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT | EGL_MUTABLE_RENDER_BUFFER_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE};
        EGLConfig[] found = new EGLConfig[64];
        int[] count = new int[1];
        if (!EGL14.eglChooseConfig(display, wanted, 0, found, 0, found.length, count, 0)) {
            return null;
        }
        int[] red = new int[1];
        for (int i = 0; i < count[0]; i++) {
            // "8" means at least 8, and those with more come first
            if (found[i] != null && EGL14.eglGetConfigAttrib(display, found[i], EGL14.EGL_RED_SIZE, red, 0) && red[0] == 8) {
                return found[i];
            }
        }
        return null;
    }

    private static boolean has(String extensions, String one) {
        return extensions != null && Arrays.asList(extensions.split(" ")).contains(one);
    }

    private static IllegalStateException eglError(String what) {
        return new IllegalStateException(what + ", EGL error 0x" + Integer.toHexString(EGL14.eglGetError()));
    }

    static native void askForWholePicture();

    private static native boolean load();
    private static native long imageOf(HardwareBuffer buffer);
    private static native void freeImage(long image);
    private static native void useImage(long image);
    private static native void setSize(Surface window, int width, int height);
    private static native void setDataSpace(Surface window, int dataSpace);
    private static native long nextFrame(long surface);
}
