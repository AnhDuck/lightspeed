package com.limelight.nvstream.jni;

import static org.junit.Assert.assertEquals;

import com.limelight.nvstream.NvConnectionListener;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = ShadowMoonBridge.class)
public class ChangeListenerTest {
    // One monitor called "A", showing it, 1920 by 1080
    private static final byte[] MONITORS = {0, 1, 'A', (byte) 0xFF, (byte) 0x80, 0x07, 0x38, 0x04};

    private static NvConnectionListener writesTo(List<String> heard) {
        return (NvConnectionListener) Proxy.newProxyInstance(NvConnectionListener.class.getClassLoader(), new Class<?>[]{NvConnectionListener.class},
                (proxy, method, args) -> {
                    heard.add(method.getName() + Arrays.toString(args));
                    return null;
                });
    }

    @After
    public void nobodyListens() {
        MoonBridge.changeListener(null);
    }

    @Test
    public void theNextScreenHearsWhatThePcSaidBefore() {
        List<String> first = new ArrayList<>(), second = new ArrayList<>();
        List<String> once = Collections.singletonList("monitorsChanged[[A], 0, 1920, 1080]");

        MoonBridge.setupBridge(null, null, writesTo(first));
        MoonBridge.bridgeClMonitors(MONITORS);
        assertEquals(once, first);

        MoonBridge.changeListener(writesTo(second));
        assertEquals(once, second);
        assertEquals("the closed screen hears nothing more", once, first);
    }
}
