package com.limelight.nvstream;

/**
 * Where the PC's active window and pointer are on the streamed picture, from 0 to 1 across it.
 * The PC sends one whenever something moves. Layout matches view_t in the host's follow_focus.h.
 */
public final class FocusView {
    public static final class Area {
        public final float left, top, width, height;

        public Area(float left, float top, float width, float height) {
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
        }
    }

    /** Used until a PC says otherwise: the whole picture. */
    public static final FocusView WHOLE_PICTURE =
            new FocusView(new Area(0, 0, 1, 1), new Area(0, 0, 1, 1), 0, 0, false, 0);

    /** The monitor, without the black bars the PC adds when its shape differs from the stream's */
    public final Area screen;
    /** The active window, or the whole monitor when there is none */
    public final Area window;
    public final float pointerX, pointerY;
    /** False while the pointer is on another monitor */
    public final boolean pointerHere;
    public final int windowId;

    private FocusView(Area screen, Area window, float pointerX, float pointerY, boolean pointerHere, int windowId) {
        this.screen = screen;
        this.window = window;
        this.pointerX = pointerX;
        this.pointerY = pointerY;
        this.pointerHere = pointerHere;
        this.windowId = windowId;
    }

    /** @param v the message's fields in order, positions as 0 to 65535 */
    public static FocusView fromMessage(int[] v) {
        final float full = 65535f;
        return new FocusView(new Area(v[0] / full, v[1] / full, v[2] / full, v[3] / full),
                new Area(v[4] / full, v[5] / full, v[6] / full, v[7] / full),
                v[8] / full, v[9] / full, v[10] != 0, v[11]);
    }

    public boolean sameWindow(FocusView other) {
        return windowId == other.windowId && same(window, other.window) && same(screen, other.screen);
    }

    private static boolean same(Area a, Area b) {
        return a.left == b.left && a.top == b.top && a.width == b.width && a.height == b.height;
    }
}
