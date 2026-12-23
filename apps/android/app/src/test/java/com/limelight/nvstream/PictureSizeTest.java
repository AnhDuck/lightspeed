package com.limelight.nvstream;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PictureSizeTest {
    private static String fit(int width, int height) {
        PictureSize size = PictureSize.fit(width, height, 2560, 1440);
        return size.width + "x" + size.height;
    }

    @Test
    public void smallerScreenIsNotEnlarged() {
        assertEquals("1920x1080", fit(1920, 1080));
        assertEquals("1366x768", fit(1366, 768));
    }

    @Test
    public void otherShapesShrinkToFitWithoutBars() {
        assertEquals("2560x1440", fit(2560, 1440));
        assertEquals("2560x1440", fit(3840, 2160));
        assertEquals("2560x1072", fit(3440, 1440));
        assertEquals("810x1440", fit(1080, 1920));
    }
}
