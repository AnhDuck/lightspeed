package com.limelight.preferences;

import android.content.Context;
import android.content.SharedPreferences;

import com.limelight.profiles.ProfilesManager;

/**
 * LightSpeed looks and works like Artemis, which it was built from. Its own way of showing a PC is a choice in the settings:
 * straight to the desktop, a view that follows the active window, floating controls, a short list of settings.
 */
public final class ExperimentalInterface {
    public static final String KEY = "checkbox_experimental_interface";

    // What each interface starts with, besides the picture: setting, Artemis's, ours
    private static final Object[][] SWITCHES = {
            {"checkbox_auto_orientation", false, true},
            {"checkbox_auto_invert_video_resolution", true, false},
            {"checkbox_multi_touch_gestures", false, true},
            {"checkbox_smart_clipboard_sync", false, true},
            {"checkbox_smart_clipboard_sync_toast", true, false},
            {PreferenceConfiguration.FRONT_BUFFER, false, true},
    };

    private ExperimentalInterface() {}

    public static boolean isOn(Context context) {
        return ProfilesManager.getInstance().getOverlayingSharedPreferences(context).getBoolean(KEY, false);
    }

    /**
     * Changes the settings that still have the other interface's starting value. What the user chose stays.
     *
     * @param prefs      the settings, or the profile being edited
     * @param resolution what our interface starts with on this device
     * @param fps        the same
     */
    static void switchTo(SharedPreferences prefs, boolean on, String resolution, String fps) {
        SharedPreferences.Editor edit = prefs.edit().putBoolean(KEY, on);
        int from = on ? 1 : 2, to = on ? 2 : 1;
        for (Object[] setting : SWITCHES) {
            if (prefs.getBoolean((String) setting[0], (Boolean) setting[1]) == (Boolean) setting[from]) {
                edit.putBoolean((String) setting[0], (Boolean) setting[to]);
            }
        }

        String oldResolution = prefs.getString(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.DEFAULT_RESOLUTION);
        String oldFps = prefs.getString(PreferenceConfiguration.FPS_PREF_STRING, PreferenceConfiguration.DEFAULT_FPS);
        String newResolution = swap(oldResolution, PreferenceConfiguration.DEFAULT_RESOLUTION, resolution, on);
        String newFps = swap(oldFps, PreferenceConfiguration.DEFAULT_FPS, fps, on);
        edit.putString(PreferenceConfiguration.RESOLUTION_PREF_STRING, newResolution);
        edit.putString(PreferenceConfiguration.FPS_PREF_STRING, newFps);
        Object bitrate = prefs.getAll().get(PreferenceConfiguration.BITRATE_PREF_STRING); // a profile's numbers can be of any kind
        if (bitrate == null || ((Number) bitrate).intValue() == PreferenceConfiguration.getDefaultBitrate(oldResolution, oldFps)) {
            edit.putInt(PreferenceConfiguration.BITRATE_PREF_STRING, PreferenceConfiguration.getDefaultBitrate(newResolution, newFps));
        }
        edit.apply();
    }

    private static String swap(String now, String artemis, String ours, boolean on) {
        return now.equals(on ? artemis : ours) ? (on ? ours : artemis) : now;
    }
}
