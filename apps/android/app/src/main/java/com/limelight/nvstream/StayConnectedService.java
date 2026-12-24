package com.limelight.nvstream;

import android.annotation.TargetApi;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import com.limelight.LimeLog;
import com.limelight.R;

/**
 * Lets the app go on while a {@link KeptConnection} waits. Without it Android takes the network away 2 to 5 s after the
 * user left and stops the whole app after 10. Android 13 and newer show its notification only if the
 * user allowed notifications; then, and before 13, it shows from the second time within about two minutes, or after 10 s.
 * Android 14 and newer allow this kind of service for 3 minutes.
 */
@TargetApi(Build.VERSION_CODES.S)
public class StayConnectedService extends Service {
    private static final String CHANNEL = "stay_connected";
    private static final int NOTIFICATION = 7301;

    private static StayConnectedService running;
    private int lastStart;

    /** @return false if Android refuses */
    static boolean start(Context app) {
        try {
            app.startForegroundService(new Intent(app, StayConnectedService.class));
            return true;
        } catch (RuntimeException e) {
            LimeLog.warning("Android doesn't let the connection wait: " + e);
            return false;
        }
    }

    /** Android ends an app that calls off a service still coming up. So that one stays, and sees for itself in onStartCommand(). */
    static void stop() {
        if (running != null) {
            running.stopSelf(running.lastStart);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        running = this;
        lastStart = startId;
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, getString(R.string.stay_connected_channel), NotificationManager.IMPORTANCE_LOW));
        Notification notification = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_computer)
                .setContentTitle(getString(R.string.stay_connected))
                .setContentIntent(PendingIntent.getActivity(this, 0, getPackageManager().getLaunchIntentForPackage(getPackageName()),
                        PendingIntent.FLAG_IMMUTABLE))
                .build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE);
        } else {
            startForeground(NOTIFICATION, notification);
        }
        if (!KeptConnection.isWaiting()) {
            stopSelf(startId);
        }
        return START_NOT_STICKY;
    }

    /** The user closed the app for good. The PC should hear that before Android ends the process. */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        KeptConnection.end("the app was closed");
    }

    @Override
    public void onTimeout(int startId) {
        KeptConnection.end("Android's time limit");
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (running == this) {
            running = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
