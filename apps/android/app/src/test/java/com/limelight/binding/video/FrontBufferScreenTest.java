package com.limelight.binding.video;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import android.hardware.DataSpace;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class FrontBufferScreenTest {
    private static int video(int standard, int range) {
        return DataSpace.pack(standard, DataSpace.TRANSFER_SMPTE_170M, range);
    }

    @Test
    public void keepsThePicturesColoursInFullRange() {
        for (int standard : new int[]{DataSpace.STANDARD_BT709, DataSpace.STANDARD_BT601_525, DataSpace.STANDARD_BT601_625}) {
            for (int range : new int[]{DataSpace.RANGE_LIMITED, DataSpace.RANGE_FULL}) {
                assertEquals(video(standard, DataSpace.RANGE_FULL), FrontBufferScreen.onScreen(video(standard, range)));
            }
        }
    }

    @Test
    public void whatTheDecoderDoesNotSayIsOrdinaryVideo() {
        assertEquals(video(DataSpace.STANDARD_BT709, DataSpace.RANGE_FULL), FrontBufferScreen.onScreen(DataSpace.DATASPACE_UNKNOWN));
    }

    @Test
    public void hdrGoesTheOrdinaryWay() {
        assertThrows(IllegalStateException.class, () -> FrontBufferScreen.onScreen(DataSpace.DATASPACE_BT2020_PQ));
    }
}
