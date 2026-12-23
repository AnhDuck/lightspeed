package com.limelight.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HomeOrAwayTest {
    private static boolean same(String a, String b, int prefix) {
        return HomeOrAway.sameNetwork(HomeOrAway.parse(a), HomeOrAway.parse(b), prefix);
    }

    @Test
    public void homeNetwork() {
        assertTrue(same("192.168.1.20", "192.168.1.30", 24));
        assertFalse(same("192.168.2.20", "192.168.1.30", 24));
        assertTrue(same("10.0.3.7", "10.0.200.1", 16));
        assertFalse(same("10.0.3.7", "10.1.200.1", 16));
        assertFalse("a mobile network's own address", same("10.133.7.2", "192.168.1.30", 32));
        assertTrue("high numbers are negative in Java", same("200.1.2.1", "200.1.2.2", 30));
    }

    @Test
    public void tailscaleRange() {
        assertTrue(HomeOrAway.isTailscale("100.100.20.30"));
        assertTrue(HomeOrAway.isTailscale("100.64.0.1"));
        assertTrue(HomeOrAway.isTailscale("100.127.255.254"));
        assertFalse(HomeOrAway.isTailscale("100.128.0.1"));
        assertFalse(HomeOrAway.isTailscale("100.63.255.255"));
        assertFalse(HomeOrAway.isTailscale("192.168.1.1"));
        assertFalse(HomeOrAway.isTailscale(null));
    }

    @Test
    public void notAnAddress() {
        for (String text : new String[] {null, "", "laptop", "1.2.3", "1.2.3.4.5", "1.2.3.256", "fe80::1", "1.2.3.x", "-1.2.3.4"}) {
            assertEquals(text, 0, HomeOrAway.parse(text));
        }
    }
}
