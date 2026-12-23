package com.limelight.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class HomeNetworkTest {
    private final StringBuilder told = new StringBuilder();

    private HomeNetwork.State<String> state(boolean away) {
        return new HomeNetwork.State<>(away, new HomeNetwork.Listener() {
            @Override
            public void lost() {
                told.append("lost ");
            }

            @Override
            public void reachable() {
                told.append("reachable ");
            }
        });
    }

    @Test
    public void wifiDropsAndReturns() {
        HomeNetwork.State<String> state = state(true);
        state.up("wifi", true);
        state.down("wifi", true);
        assertEquals("lost ", told.toString());
        state.up("wifi again", true);
        state.up("another", true);
        assertEquals("lost reachable ", told.toString());
    }

    @Test
    public void leavingHomeMovesToMobileData() {
        HomeNetwork.State<String> state = state(true);
        state.up("wifi", true);
        state.down("wifi", true);
        state.up("mobile", false);
        assertEquals("lost reachable ", told.toString());
    }

    @Test
    public void mobileDataThatWasOnAllAlongIsUsedAtOnce() {
        HomeNetwork.State<String> state = state(true);
        state.up("mobile", false);
        state.up("wifi", true);
        state.down("wifi", true);
        assertEquals("lost reachable ", told.toString());
    }

    @Test
    public void mobileDataIsNoUseToAPcWithOnlyAHomeAddress() {
        HomeNetwork.State<String> state = state(false);
        state.up("mobile", false);
        state.up("wifi", true);
        state.down("wifi", true);
        assertEquals("lost ", told.toString());
        state.up("wifi", true);
        assertEquals("lost reachable ", told.toString());
    }

    @Test
    public void losingMobileDataOrOneOfTwoHomeNetworksChangesNothing() {
        HomeNetwork.State<String> state = state(true);
        state.up("wifi", true);
        state.up("cable", true);
        state.up("mobile", false);
        state.down("mobile", false);
        state.down("wifi", true);
        assertEquals("", told.toString());
    }
}
