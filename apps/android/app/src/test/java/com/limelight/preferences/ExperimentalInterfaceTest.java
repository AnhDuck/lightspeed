package com.limelight.preferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ExperimentalInterfaceTest {
    private final Context context = ApplicationProvider.getApplicationContext();
    private SharedPreferences prefs;

    @Before
    public void freshInstallWithTheSettingsScreenOpened() {
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().clear().commit();
        PreferenceManager.setDefaultValues(context, R.xml.preferences, true);
    }

    // Read straight from the saved settings: PreferenceConfiguration needs the phone's own library
    private String picture() {
        return prefs.getString("list_resolution", null) + " at " + prefs.getString("list_fps", null);
    }

    @Test
    public void startsLikeArtemis() {
        assertFalse(ExperimentalInterface.isOn(context));
        assertEquals("1280x720 at 60", picture());
        assertFalse(prefs.getBoolean("checkbox_auto_orientation", true));
        assertTrue(prefs.getBoolean("checkbox_auto_invert_video_resolution", false));
        assertFalse(prefs.getBoolean("checkbox_multi_touch_gestures", true));
        assertFalse(prefs.getBoolean("checkbox_smart_clipboard_sync", true));
    }

    @Test
    public void onAndOffAgainLeavesNoTrace() {
        ExperimentalInterface.switchTo(prefs, true, "2560x1440", "120");
        assertTrue(ExperimentalInterface.isOn(context));
        assertEquals("2560x1440 at 120", picture());
        assertTrue(prefs.getBoolean("checkbox_auto_orientation", false));

        ExperimentalInterface.switchTo(prefs, false, "2560x1440", "120");
        startsLikeArtemis();
    }

    @Test
    public void whatTheUserChoseStays() {
        prefs.edit().putString("list_resolution", "1920x1080").putInt("seekbar_bitrate_kbps", 12345).commit();
        ExperimentalInterface.switchTo(prefs, true, "2560x1440", "120");
        assertEquals("1920x1080 at 120", picture());
        assertEquals(12345, prefs.getInt("seekbar_bitrate_kbps", 0));
    }

    @Test
    public void theUsualBitrateFollowsTheNewPicture() {
        prefs.edit().putInt("seekbar_bitrate_kbps", PreferenceConfiguration.getDefaultBitrate("1280x720", "60")).commit();
        ExperimentalInterface.switchTo(prefs, true, "2560x1440", "120");
        assertEquals(PreferenceConfiguration.getDefaultBitrate("2560x1440", "120"), prefs.getInt("seekbar_bitrate_kbps", 0));
    }

    @Test
    public void aNewProfileGetsItsOwnBitrate() {
        SharedPreferences profile = context.getSharedPreferences("profile", Context.MODE_PRIVATE);
        ExperimentalInterface.switchTo(profile, true, "2560x1440", "120");
        assertEquals(PreferenceConfiguration.getDefaultBitrate("2560x1440", "120"), profile.getInt("seekbar_bitrate_kbps", 0));
    }

    @Test
    public void aSmallerScreenGoesThereAndBackToo() {
        ExperimentalInterface.switchTo(prefs, true, "1920x1080", "90");
        assertEquals("1920x1080 at 90", picture());
        ExperimentalInterface.switchTo(prefs, false, "1920x1080", "90");
        startsLikeArtemis();
    }
}
