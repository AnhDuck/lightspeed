package com.limelight;

import android.app.ActivityManager;
import android.app.Application;
import android.content.Intent;
import android.widget.Toast;

import com.limelight.binding.video.EarlyCodec;
import com.limelight.nvstream.HeadStart;
import com.limelight.profiles.ProfilesManager;
import com.limelight.utils.LastDesktop;

public class ArtemisApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ProfilesManager profilesManager = ProfilesManager.getInstance();
        if (!profilesManager.load(this)) {
            Toast.makeText(this, R.string.profile_manager_failed_to_load, Toast.LENGTH_LONG).show();
        }
        connectEarly();
    }

    /** Android needs a while from here to the first screen. Nothing is asked of the PC before that screen says so. */
    private void connectEarly() {
        ActivityManager.RunningAppProcessInfo us = new ActivityManager.RunningAppProcessInfo();
        ActivityManager.getMyMemoryState(us);
        if (us.importance != ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) {
            return; // started for something in the background, not by a tap
        }
        Intent stream = LastDesktop.expected(this);
        if (stream != null) {
            HeadStart.connect(this, stream);
            EarlyCodec.make(this);
        }
    }
}