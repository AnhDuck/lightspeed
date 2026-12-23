package com.limelight.utils;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import com.limelight.Game;
import com.limelight.nvstream.FocusView;
import com.limelight.preferences.PreferenceConfiguration;

/**
 * Decides which part of the PC's screen fills the phone's screen, and moves the picture there.
 *
 * It frames the active window by itself and keeps the pointer in view. A pinch overrides the zoom
 * until another window becomes active; pinching all the way out keeps the whole screen showing
 * until the user pinches in again.
 */
public class WindowFollower extends PanZoomHandler {
    private static final float MAX_ZOOM = 10.0f;
    // Framing a small dialog shouldn't blow it up to fill the phone
    private static final float MAX_AUTO_ZOOM = 2.5f;
    // How much wider than the phone a framed window may be before black bars are the lesser evil
    private static final float MAX_OVERFLOW = 1.7f;
    // The pointer pushes the view along when it gets this close to an edge
    private static final float EDGE = 0.12f;
    private static final float GLIDE_MS = 70f;
    private static final int PINCH_DP = 24, SCROLL_DP = 14, TAP_DP = 8;
    private static final int TAP_MS = 300;

    private final Game game;
    private final View picture;
    private final View phone;
    private final boolean alignTop;
    private final boolean follow;
    private final PreferenceConfiguration prefs; // touch mode can change while streaming
    private final float density;

    private FocusView focus = FocusView.WHOLE_PICTURE;
    private boolean heardFromPc;
    private boolean userZoomed, userWantsWholeScreen;

    // Where the picture is, and where it is gliding to: zoom, and its top-left corner on the phone
    private float zoom = 1, x, y;
    private float toZoom = 1, toX, toY;
    private boolean placed;
    private long lastFrame;
    private boolean gliding;

    // How much of the phone's bottom is under the keyboard, and what to keep above it
    private int covered;
    private float interestX = 0.5f, interestY = 0.5f;

    // TWO_RESTING: touching the picture directly, two fingers are down but haven't moved. One finger
    // is the PC's and two are the phone's, so the PC never hears of these.
    private enum Fingers { UNDECIDED, TWO_RESTING, PINCH, NOT_A_PINCH }
    private Fingers fingers = Fingers.UNDECIDED;
    private float startSpan, startMidX, startMidY, lastSpan, lastMidX, lastMidY;
    private int trackedFingers;
    private boolean touching;
    private long secondFingerAt;

    /**
     * @param picture the view showing the stream
     * @param phone   the full-screen view that contains it
     */
    public WindowFollower(Context context, Game game, View picture, View phone, PreferenceConfiguration prefs) {
        super(context, game, picture, phone, prefs);
        this.game = game;
        this.picture = picture;
        this.phone = phone;
        this.alignTop = prefs.alignDisplayTopCenter;
        this.follow = prefs.followFocus;
        this.prefs = prefs;
        this.density = context.getResources().getDisplayMetrics().density;

        // Everything gets easier with 0,0 as the pivot point
        picture.setPivotX(0);
        picture.setPivotY(0);
        View.OnLayoutChangeListener resized = (v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) {
                v.post(this::handleSurfaceChange);
            }
        };
        picture.addOnLayoutChangeListener(resized);
        phone.addOnLayoutChangeListener(resized);
    }

    /** The PC reported where its active window and pointer are. */
    public void onFocusView(FocusView now) {
        FocusView before = focus;
        focus = now;
        if (!follow || isPinching()) {
            return;
        }
        if (!heardFromPc) {
            heardFromPc = true;
            frameWindow();
            jump();
        } else if (!now.sameWindow(before)) {
            if (now.windowId != before.windowId) {
                userZoomed = false;
            }
            frameWindow();
            glide();
        } else if (now.pointerHere && (now.pointerX != before.pointerX || now.pointerY != before.pointerY)) {
            // When touching the picture itself, moving it would drag it out from under the finger
            interestX = now.pointerX;
            interestY = now.pointerY;
            if (prefs.touchscreenTrackpad || !touching) {
                keepPointerInView(prefs.touchscreenTrackpad ? EDGE : 0);
                glide();
            }
        }
    }

    /** The phone rotated, entered picture-in-picture, or the stream changed shape. */
    @Override
    public void handleSurfaceChange() {
        if (picture.getWidth() == 0 || phone.getWidth() == 0) {
            return;
        }
        if (placed && !heardFromPc) {
            toZoom = Math.max(zoom, wholeScreenZoom());
            stayOnScreen();
        } else {
            frameWindow();
        }
        jump();
    }

    private float wholeScreenZoom() {
        return Math.min(phone.getWidth() / (focus.screen.width * picture.getWidth()),
                phone.getHeight() / (focus.screen.height * picture.getHeight()));
    }

    private void frameWindow() {
        if (picture.getWidth() == 0 || phone.getWidth() == 0 || focus.window.width <= 0 || focus.window.height <= 0) {
            return;
        }
        float phoneW = phone.getWidth(), phoneH = phone.getHeight();
        float windowW = focus.window.width * picture.getWidth(), windowH = focus.window.height * picture.getHeight();
        float whole = wholeScreenZoom();

        if (userWantsWholeScreen || !heardFromPc) {
            toZoom = whole;
        } else if (!userZoomed) {
            float fit = Math.min(phoneW / windowW, phoneH / windowH);
            // Held sideways, a window that is wider than the phone fills the height instead of leaving
            // black bars. Held upright, cutting off lines of text would be worse than the bars.
            boolean tooWide = phoneW / windowW < phoneH / windowH;
            if (phoneW > phoneH && tooWide) {
                fit = Math.min(phoneH / windowH, fit * MAX_OVERFLOW);
            }
            toZoom = Math.max(whole, Math.min(fit, whole * MAX_AUTO_ZOOM));
        }

        boolean pointerInWindow = focus.pointerHere &&
                focus.pointerX >= focus.window.left && focus.pointerX <= focus.window.left + focus.window.width &&
                focus.pointerY >= focus.window.top && focus.pointerY <= focus.window.top + focus.window.height;
        float centerX = focus.window.left + focus.window.width / 2, centerY = focus.window.top + focus.window.height / 2;
        if (pointerInWindow && windowW * toZoom > phoneW * 1.01f) {
            centerX = focus.pointerX;
        }
        if (pointerInWindow && windowH * toZoom > phoneH * 1.01f) {
            centerY = focus.pointerY;
        }
        toX = phoneW / 2 - centerX * picture.getWidth() * toZoom;
        toY = phoneH / 2 - centerY * picture.getHeight() * toZoom;
        stayOnScreen();
    }

    /**
     * The keyboard or text box covers the bottom of the phone. The picture keeps its size and slides
     * up just far enough to keep what the user last touched, or the pointer, in sight.
     */
    public void setCovered(int pixels) {
        if (pixels == covered || picture.getHeight() == 0) {
            covered = pixels;
            return;
        }
        covered = pixels;
        if (covered > 0) {
            float free = phone.getHeight() - covered;
            float at = toY + interestY * picture.getHeight() * toZoom;
            if (at > free * 0.8f) {
                toY -= at - free * 0.6f;
            }
        }
        stayOnScreen();
        glide();
    }

    private void interestAt(float phoneX, float phoneY) {
        if (picture.getWidth() > 0 && zoom > 0) {
            interestX = (phoneX - x) / (picture.getWidth() * zoom);
            interestY = (phoneY - y) / (picture.getHeight() * zoom);
        }
    }

    private void keepPointerInView(float edge) {
        float phoneW = phone.getWidth(), phoneH = phone.getHeight() - covered;
        float px = toX + focus.pointerX * picture.getWidth() * toZoom, py = toY + focus.pointerY * picture.getHeight() * toZoom;
        toX += Math.max(0, phoneW * edge - px) - Math.max(0, px - phoneW * (1 - edge));
        toY += Math.max(0, phoneH * edge - py) - Math.max(0, py - phoneH * (1 - edge));
        stayOnScreen();
    }

    /** Never show space beyond the PC's screen on a side where the screen is big enough to fill it. */
    private void stayOnScreen() {
        toX = within(toX, focus.screen.left * picture.getWidth() * toZoom, focus.screen.width * picture.getWidth() * toZoom,
                phone.getWidth(), false);
        float top = focus.screen.top * picture.getHeight() * toZoom, height = focus.screen.height * picture.getHeight() * toZoom;
        float whenUncovered = within(toY, top, height, phone.getHeight(), alignTop);
        // With the keyboard up, the picture's bottom edge may rise as far as the keyboard's top
        toY = covered == 0 ? whenUncovered :
                Math.min(whenUncovered, Math.max(toY, Math.min(whenUncovered, phone.getHeight() - covered - top - height)));
    }

    private static float within(float at, float screenStart, float screenSize, float phoneSize, boolean atStart) {
        if (screenSize <= phoneSize) {
            return (atStart ? 0 : (phoneSize - screenSize) / 2) - screenStart;
        }
        return Math.max(phoneSize - screenSize - screenStart, Math.min(at, -screenStart));
    }

    private void glide() {
        if (!gliding) {
            gliding = true;
            lastFrame = SystemClock.uptimeMillis();
            picture.postOnAnimation(this::nextFrame);
        }
    }

    private void nextFrame() {
        if (!gliding) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        float step = 1 - (float) Math.exp(-(now - lastFrame) / GLIDE_MS);
        lastFrame = now;
        zoom += (toZoom - zoom) * step;
        x += (toX - x) * step;
        y += (toY - y) * step;
        if (Math.abs(toX - x) < 0.5f && Math.abs(toY - y) < 0.5f && Math.abs(toZoom - zoom) < 0.001f) {
            jump();
            return;
        }
        place();
        picture.postOnAnimation(this::nextFrame);
    }

    private void jump() {
        gliding = false;
        zoom = toZoom;
        x = toX;
        y = toY;
        place();
        game.updatePipAutoEnter();
    }

    private void place() {
        placed = true;
        picture.setScaleX(zoom);
        picture.setScaleY(zoom);
        picture.setX(x);
        picture.setY(y);
    }

    /** False when the PC doesn't say where its windows are, or the user turned that off. */
    public boolean canFollow() {
        return follow && heardFromPc;
    }

    public boolean isShowingWholeScreen() {
        return userWantsWholeScreen;
    }

    public void toggleWholeScreen() {
        userWantsWholeScreen = !userWantsWholeScreen;
        userZoomed = false;
        frameWindow();
        glide();
    }

    public boolean isPinching() {
        return fingers == Fingers.PINCH || fingers == Fingers.TWO_RESTING;
    }

    /** Three or more fingers are down: a shortcut on the phone, never something for the PC. */
    public boolean isShortcut() {
        return fingers == Fingers.NOT_A_PINCH && !prefs.touchscreenTrackpad;
    }

    /**
     * Watches for two fingers moving the picture among ordinary touches.
     * @return true when these fingers belong to the phone, so nothing should be sent to the PC
     */
    public boolean handlePinch(MotionEvent event) {
        int action = event.getActionMasked();
        touching = action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL;
        if (action == MotionEvent.ACTION_DOWN) {
            fingers = Fingers.UNDECIDED;
            trackedFingers = 1;
            if (!prefs.touchscreenTrackpad) {
                interestAt(event.getX(), event.getY());
            }
            return false;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean was = fingers == Fingers.PINCH;
            fingers = Fingers.UNDECIDED;
            return was;
        }
        if (action != MotionEvent.ACTION_MOVE) {
            trackedFingers = 0; // fingers changed; measure afresh on the next move
            if (!prefs.touchscreenTrackpad) {
                if (action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() == 2 && fingers == Fingers.UNDECIDED) {
                    fingers = Fingers.TWO_RESTING;
                    secondFingerAt = event.getEventTime();
                    return true;
                }
                if (fingers == Fingers.TWO_RESTING) {
                    if (action == MotionEvent.ACTION_POINTER_DOWN) {
                        fingers = Fingers.NOT_A_PINCH;
                        return false;
                    }
                    fingers = Fingers.PINCH; // whatever the last finger does now, it isn't meant for the PC
                    if (event.getEventTime() - secondFingerAt < TAP_MS) {
                        game.rightClickAt(interestX, interestY);
                    }
                }
            }
            if (event.getPointerCount() > 2 && fingers == Fingers.UNDECIDED) {
                fingers = Fingers.NOT_A_PINCH;
            }
            return isPinching();
        }
        if (event.getPointerCount() == 2 && fingers != Fingers.NOT_A_PINCH) {
            float span = (float) Math.hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1));
            float midX = (event.getX(0) + event.getX(1)) / 2, midY = (event.getY(0) + event.getY(1)) / 2;
            if (trackedFingers != 2) {
                trackedFingers = 2;
                startSpan = lastSpan = span;
                startMidX = lastMidX = midX;
                startMidY = lastMidY = midY;
            }
            if (fingers == Fingers.UNDECIDED || fingers == Fingers.TWO_RESTING) {
                float spread = Math.abs(span - startSpan), moved = (float) Math.hypot(midX - startMidX, midY - startMidY);
                boolean pinching = fingers == Fingers.TWO_RESTING ? Math.max(spread, moved) > TAP_DP * density :
                        spread > PINCH_DP * density && spread > 1.5f * moved;
                if (pinching) {
                    fingers = Fingers.PINCH;
                    toZoom = zoom;
                    toX = x;
                    toY = y;
                } else if (fingers == Fingers.UNDECIDED && moved > SCROLL_DP * density) {
                    fingers = Fingers.NOT_A_PINCH;
                }
            }
            if (fingers == Fingers.PINCH && lastSpan > 0) {
                zoomBy(span / lastSpan, midX, midY, midX - lastMidX, midY - lastMidY);
            }
            lastSpan = span;
            lastMidX = midX;
            lastMidY = midY;
        }
        return isPinching();
    }

    private void zoomBy(float factor, float aroundX, float aroundY, float dx, float dy) {
        float whole = wholeScreenZoom();
        float next = Math.max(whole, Math.min(toZoom * factor, whole * MAX_ZOOM));
        toX = aroundX + (toX - aroundX) / toZoom * next + dx;
        toY = aroundY + (toY - aroundY) / toZoom * next + dy;
        toZoom = next;
        userWantsWholeScreen = next < whole * 1.03f;
        userZoomed = !userWantsWholeScreen;
        stayOnScreen();
        jump();
    }

    /** Pan and zoom mode: one finger drags the picture, two pinch it, and nothing reaches the PC. */
    @Override
    public void handleTouchEvent(MotionEvent event) {
        if (handlePinch(event) || event.getActionMasked() == MotionEvent.ACTION_DOWN || event.getPointerCount() > 1) {
            lastMidX = event.getX();
            lastMidY = event.getY();
        } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            userZoomed = true;
            toX += event.getX() - lastMidX;
            toY += event.getY() - lastMidY;
            lastMidX = event.getX();
            lastMidY = event.getY();
            stayOnScreen();
            jump();
        }
    }

    @Override
    public void setInitialZoomAndPan(float scale, float offsetX, float offsetY) {
        toZoom = scale;
        toX = offsetX;
        toY = offsetY;
        userZoomed = scale > 1;
        jump();
    }

    @Override
    public float getScaleFactor() { return zoom; }
    @Override
    public float getChildX() { return x; }
    @Override
    public float getChildY() { return y; }
}
