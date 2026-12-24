package com.limelight.nvstream;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class KeptConnectionTest {
    private static final long NEVER = 0;

    @Test
    public void picturesThatStoppedMeanALostConnection() {
        assertFalse(KeptConnection.isSilent(10_000, 9_900, NEVER, false));
        assertTrue(KeptConnection.isSilent(10_000, 9_400, NEVER, false));
    }

    @Test
    public void aRestingConnectionIsMeantToBeSilent() {
        assertFalse(KeptConnection.isSilent(170_000, 8_000, NEVER, true));
    }

    @Test
    public void afterARestThePcGetsAMomentToAnswer() {
        assertFalse("the last picture is from before the rest", KeptConnection.isSilent(100_040, 8_000, 100_000, false));
        assertTrue("no answer", KeptConnection.isSilent(100_501, 8_000, 100_000, false));
        assertFalse("it answered", KeptConnection.isSilent(100_501, 100_450, 100_000, false));
    }
}
