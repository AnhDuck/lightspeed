package com.limelight.utils;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Base64;

import com.limelight.Game;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.preferences.ExperimentalInterface;
import com.limelight.profiles.ProfilesManager;

/**
 * The desktops that connected successfully, so opening the app (the last one) or tapping a PC can go
 * straight there without first loading the PC list and app list.
 */
public final class LastDesktop {
    public static final String OPEN_ON_LAUNCH = "checkbox_open_last_desktop";

    private static final String[] TEXT = {Game.EXTRA_HOST, Game.EXTRA_APP_NAME, Game.EXTRA_APP_UUID,
            Game.EXTRA_HOST_HOME, Game.EXTRA_HOST_AWAY, Game.EXTRA_UNIQUEID, Game.EXTRA_PC_UUID, Game.EXTRA_PC_NAME, Game.EXTRA_PC_MAC};
    private static final String[] NUMBERS = {Game.EXTRA_PORT, Game.EXTRA_HTTPS_PORT, Game.EXTRA_APP_ID};
    private static final String[] SWITCHES = {Game.EXTRA_APP_HDR, Game.EXTRA_VDISPLAY};
    private static final String OPENING = "opening";

    /** Call when a stream has connected. */
    public static void remember(Context context, Intent stream) {
        SharedPreferences.Editor last = prefs(context).edit().clear();
        save(stream, last, "");
        last.apply();
        String computer = stream.getStringExtra(Game.EXTRA_PC_UUID);
        if (computer != null) {
            SharedPreferences.Editor each = eachPc(context).edit();
            save(stream, each, computer + " ");
            each.apply();
        }
    }

    private static void save(Intent stream, SharedPreferences.Editor edit, String prefix) {
        for (String key : TEXT) {
            edit.putString(prefix + key, stream.getStringExtra(key));
        }
        for (String key : NUMBERS) {
            edit.putInt(prefix + key, stream.getIntExtra(key, 0));
        }
        for (String key : SWITCHES) {
            edit.putBoolean(prefix + key, stream.getBooleanExtra(key, false));
        }
        byte[] cert = stream.getByteArrayExtra(Game.EXTRA_SERVER_CERT);
        if (cert != null) {
            edit.putString(prefix + Game.EXTRA_SERVER_CERT, Base64.encodeToString(cert, Base64.NO_WRAP));
        }
    }

    /**
     * The stream to open for a tap on the app icon, or null to show the PC list. If the app died
     * while opening last time, shows the list once so a crash can't lock the user out of settings.
     * After a game too: it must not start again by itself.
     */
    public static Intent forAppLaunch(Context context) {
        Intent stream = expected(context);
        if (stream != null) {
            prefs(context).edit().putBoolean(OPENING, true).apply();
        } else if (isWanted(context) && prefs(context).getBoolean(OPENING, false)) {
            settled(context);
        }
        return stream;
    }

    /** What {@link #forAppLaunch} would open now, without opening it. */
    public static Intent expected(Context context) {
        SharedPreferences saved = prefs(context);
        if (!isWanted(context) || saved.getBoolean(OPENING, false)) {
            return null;
        }
        Intent stream = load(context, saved, "");
        if (stream == null || !isDesktop(stream)) {
            return null;
        }
        HomeOrAway.choose(context, stream);
        return stream;
    }

    private static boolean isWanted(Context context) {
        return ExperimentalInterface.isOn(context)
                && ProfilesManager.getInstance().getOverlayingSharedPreferences(context).getBoolean(OPEN_ON_LAUNCH, true);
    }

    /** Whether this stream may open without a tap on it. A game must not: it could have ended meanwhile, and would start again. */
    public static boolean opensByItself(Context context, Intent stream) {
        return isWanted(context) && isDesktop(stream);
    }

    /** The stream to open for a tap on this PC, or null if it has never connected. */
    public static Intent forComputer(Context context, ComputerDetails computer) {
        if (!ExperimentalInterface.isOn(context)) {
            return null; // the list of apps comes first
        }
        Intent stream = load(context, eachPc(context), computer.uuid + " ");
        if (stream == null) {
            stream = load(context, prefs(context), "");
        }
        if (stream == null || computer.activeAddress == null || !computer.uuid.equals(stream.getStringExtra(Game.EXTRA_PC_UUID))) {
            return null;
        }
        // What is running, or else the desktop: a game played last time must not start again by itself
        boolean wanted = computer.runningGameId != 0 ? computer.runningGameId == stream.getIntExtra(Game.EXTRA_APP_ID, 0)
                : isDesktop(stream);
        if (!wanted) {
            return null;
        }
        stream.putExtra(Game.EXTRA_HOST, computer.activeAddress.address);
        stream.putExtra(Game.EXTRA_PORT, computer.activeAddress.port);
        stream.putExtra(Game.EXTRA_HTTPS_PORT, computer.httpsPort);
        HomeOrAway.note(stream, computer);
        return stream;
    }

    private static boolean isDesktop(Intent stream) {
        return "Desktop".equalsIgnoreCase(stream.getStringExtra(Game.EXTRA_APP_NAME));
    }

    /** The attempt from {@link #forAppLaunch} ended without crashing. */
    public static void settled(Context context) {
        prefs(context).edit().remove(OPENING).apply();
    }

    public static void forget(Context context, String computerUuid) {
        SharedPreferences.Editor each = eachPc(context).edit();
        for (String key : eachPc(context).getAll().keySet()) {
            if (key.startsWith(computerUuid + " ")) {
                each.remove(key);
            }
        }
        each.apply();
        if (computerUuid.equals(prefs(context).getString(Game.EXTRA_PC_UUID, null))) {
            prefs(context).edit().clear().apply();
        }
    }

    private static Intent load(Context context, SharedPreferences saved, String prefix) {
        String cert = saved.getString(prefix + Game.EXTRA_SERVER_CERT, null);
        if (cert == null) {
            return null;
        }
        Intent stream = new Intent(context, Game.class);
        for (String key : TEXT) {
            stream.putExtra(key, saved.getString(prefix + key, null));
        }
        for (String key : NUMBERS) {
            stream.putExtra(key, saved.getInt(prefix + key, 0));
        }
        for (String key : SWITCHES) {
            stream.putExtra(key, saved.getBoolean(prefix + key, false));
        }
        return stream.putExtra(Game.EXTRA_SERVER_CERT, Base64.decode(cert, Base64.NO_WRAP));
    }

    /** Every PC's own desktop, each key starting with the PC's id. */
    private static SharedPreferences eachPc(Context context) {
        return context.getSharedPreferences("desktop_of_each_pc", Context.MODE_PRIVATE);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("last_desktop", Context.MODE_PRIVATE);
    }
}
