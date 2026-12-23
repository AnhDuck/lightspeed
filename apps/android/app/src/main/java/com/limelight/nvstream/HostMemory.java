package com.limelight.nvstream;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.util.Arrays;

/**
 * What a paired PC told us last time, so the next connection can skip asking.
 *
 * Only facts about the PC's software are kept, never credentials. They are keyed by the PC's
 * pinned certificate, so re-pairing starts clean. A wrong answer costs one failed fast launch:
 * the caller then forgets it and asks the PC properly.
 */
final class HostMemory {
    final String appVersion;
    final String gfeVersion;
    final int codecModeSupport;

    HostMemory(String appVersion, String gfeVersion, int codecModeSupport) {
        this.appVersion = appVersion;
        this.gfeVersion = gfeVersion;
        this.codecModeSupport = codecModeSupport;
    }

    static HostMemory recall(Context context, X509Certificate cert) {
        String key = key(cert);
        if (key == null) {
            return null;
        }
        String[] saved = prefs(context).getString(key, "").split("\n", -1);
        if (saved.length != 3 || saved[0].isEmpty()) {
            return null;
        }
        try {
            return new HostMemory(saved[0], saved[1].isEmpty() ? null : saved[1], Integer.parseInt(saved[2]));
        } catch (NumberFormatException damaged) {
            return null;
        }
    }

    void remember(Context context, X509Certificate cert) {
        String key = key(cert);
        if (key != null) {
            prefs(context).edit().putString(key,
                    appVersion + "\n" + (gfeVersion == null ? "" : gfeVersion) + "\n" + codecModeSupport).apply();
        }
    }

    static void forget(Context context, X509Certificate cert) {
        String key = key(cert);
        if (key != null) {
            prefs(context).edit().remove(key).apply();
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("host_memory", Context.MODE_PRIVATE);
    }

    private static String key(X509Certificate cert) {
        try {
            return cert == null ? null : "host_" + Integer.toHexString(Arrays.hashCode(cert.getEncoded()));
        } catch (CertificateEncodingException e) {
            return null;
        }
    }
}
