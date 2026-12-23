package com.limelight.nvstream;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;

/**
 * How big a picture to ask a PC for: its own screen, shrunk if needed to fit the size chosen in
 * settings, never enlarged. Enlarging costs the PC and the phone time and makes text softer, and
 * asking for another shape sends black bars.
 *
 * The PC says how big its screen is once connected, so this is about the screen it showed first
 * last time. If that was another one, the PC fits its picture into this size with bars.
 */
public final class PictureSize {
    public final int width, height;

    PictureSize(int width, int height) {
        this.width = width;
        this.height = height;
    }

    static PictureSize fit(int screenWidth, int screenHeight, int mostWidth, int mostHeight) {
        double shrink = Math.min(1, Math.min((double) mostWidth / screenWidth, (double) mostHeight / screenHeight));
        return new PictureSize(even(screenWidth * shrink), even(screenHeight * shrink));
    }

    // Video formats store colour for pairs of pixels
    private static int even(double pixels) {
        return Math.max(2, 2 * (int) Math.round(pixels / 2));
    }

    /** @param pc the PC's certificate, so a PC paired again starts clean */
    public static PictureSize forPc(Context context, byte[] pc, int mostWidth, int mostHeight) {
        String[] screen = prefs(context).getString(key(pc), "").split("x");
        return screen.length == 2
                ? fit(Integer.parseInt(screen[0]), Integer.parseInt(screen[1]), mostWidth, mostHeight)
                : new PictureSize(mostWidth, mostHeight);
    }

    public static void remember(Context context, byte[] pc, int screenWidth, int screenHeight) {
        String screen = screenWidth + "x" + screenHeight;
        if (!screen.equals(prefs(context).getString(key(pc), null))) {
            prefs(context).edit().putString(key(pc), screen).apply();
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("pc_screens", Context.MODE_PRIVATE);
    }

    private static String key(byte[] pc) {
        return Integer.toHexString(Arrays.hashCode(pc));
    }
}
