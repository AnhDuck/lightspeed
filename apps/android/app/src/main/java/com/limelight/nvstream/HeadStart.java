package com.limelight.nvstream;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.wifi.WifiManager;
import android.os.Build;

import com.limelight.Game;
import com.limelight.LimeLog;
import com.limelight.binding.PlatformBinding;
import com.limelight.binding.input.ControllerHandler;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.GoAhead;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.profiles.ProfilesManager;
import com.limelight.utils.LaunchTimer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import javax.crypto.SecretKey;

/**
 * Asks the PC for the desktop the moment the app is tapped, with exactly what was asked last time,
 * while the phone is still building the screen that will show it.
 *
 * The stream screen works out its own request as always. If it's the same one, the answer is
 * already here or on its way. After a change that would make it another request (a setting, the app,
 * a controller, metered data), there is no head start. Should it differ all the same, the head start is ignored, the
 * normal request is sent, and the PC drops the unused one by itself after a while.
 */
public final class HeadStart {
    private static final long USEFUL_FOR_NS = 5_000_000_000L;

    private static HeadStart current;

    private final String host;
    private final String program;
    private final String request;
    private final String setup;
    private final String fingerprint;
    private final String madeFrom;
    private final SecretKey key = NvConnection.generateRiAesKey();
    private final int keyId = NvConnection.generateRiKeyId();
    private final FutureTask<Boolean> ready;
    private final GoAhead goAhead;
    private WifiManager.WifiLock awake;
    private volatile long startedAt = System.nanoTime();
    private FutureTask<String> answer;

    private HeadStart(Context app, Intent stream, String host, String[] remembered) {
        this.host = host;
        this.program = program(stream);
        this.request = remembered[0];
        this.setup = remembered[1];
        this.fingerprint = remembered[2];
        this.madeFrom = remembered[3];
        this.ready = new FutureTask<>(() -> prepare(app, stream));
        this.goAhead = new GoAhead(ready);
    }

    /** Takes Android several ms, so it happens while connecting. @return whether the PC may be asked for the same as last time */
    private boolean prepare(Context app, Intent stream) {
        awake = keepWifiAwake(app);
        return madeFrom.equals(madeFrom(app, stream.getStringExtra(Game.EXTRA_APP_UUID), stream.getIntExtra(Game.EXTRA_APP_ID, 0),
                stream.getBooleanExtra(Game.EXTRA_VDISPLAY, false)));
    }

    /** Which of the PC's programs. */
    static String program(Intent stream) {
        return stream.getStringExtra(Game.EXTRA_APP_UUID) + "," + stream.getIntExtra(Game.EXTRA_APP_ID, 0) + "," +
                stream.getBooleanExtra(Game.EXTRA_VDISPLAY, false);
    }

    private void callItOff() {
        goAhead.callOff();
        RouterPush.end();
    }

    private void letWifiNap() {
        try {
            ready.get();
        } catch (ExecutionException | InterruptedException e) {
            LimeLog.warning("Head start: " + e);
        }
        if (awake != null) {
            awake.release(); // the stream screen holds its own by now
        }
    }

    /**
     * Connects to the PC without asking it for anything yet, for when a finger lands on it but may still scroll
     * away, or the app has only just started. Follow with begin() or callOff(), or it gives up by itself.
     */
    public static void connect(Context context, Intent stream) {
        Context app = context.getApplicationContext();
        if (KeptConnection.waitsFor(app, stream)) {
            return;
        }
        HeadStart it = open(app, stream);
        synchronized (HeadStart.class) {
            if (current != null) {
                current.callItOff();
            }
            current = it;
        }
    }

    /** The finger didn't mean this PC. */
    public static void callOff() {
        synchronized (HeadStart.class) {
            if (current != null && !current.goAhead.isDecided()) {
                current.callItOff();
                current = null;
            }
        }
    }

    /** @param stream what opens the stream screen */
    public static void begin(Context context, Intent stream) {
        Context app = context.getApplicationContext();
        if (KeptConnection.waitsFor(app, stream)) {
            return; // a new one would end it
        }
        String host = stream.getStringExtra(Game.EXTRA_HOST);
        synchronized (HeadStart.class) {
            if (current != null && !current.goAhead.isDecided() && current.host.equals(host) && current.program.equals(program(stream)) && !current.answer.isDone()) {
                current.startedAt = System.nanoTime();
                current.goAhead.send();
                RouterPush.begin(app, host, stream.getIntExtra(Game.EXTRA_HTTPS_PORT, 0));
                return;
            }
        }
        callOff();
        HeadStart it = open(app, stream);
        if (it == null) {
            return;
        }
        it.goAhead.send();
        synchronized (HeadStart.class) {
            current = it;
        }
    }

    private static HeadStart open(Context app, Intent stream) {
        String host = stream.getStringExtra(Game.EXTRA_HOST);
        String[] remembered = prefs(app).getString(name(app, host), "").split("\n", -1);
        if (remembered.length != 4) {
            return null;
        }
        HeadStart it = new HeadStart(app, stream, host, remembered);
        it.answer = new FutureTask<>(() -> {
            try {
                return it.ask(app, stream);
            } finally {
                it.letWifiNap();
            }
        });
        new Thread(it.ready, "Head start check").start();
        new Thread(it.answer, "Head start").start();
        RouterPush.begin(app, host, stream.getIntExtra(Game.EXTRA_HTTPS_PORT, 0));
        return it;
    }

    private String ask(Context app, Intent stream) throws Exception {
        X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(stream.getByteArrayExtra(Game.EXTRA_SERVER_CERT)));
        NvHTTP http = new NvHTTP(
                new ComputerDetails.AddressTuple(host, stream.getIntExtra(Game.EXTRA_PORT, NvHTTP.DEFAULT_HTTP_PORT)),
                stream.getIntExtra(Game.EXTRA_HTTPS_PORT, 0), stream.getStringExtra(Game.EXTRA_UNIQUEID),
                cert, PlatformBinding.getCryptoProvider(app));
        http.askOnlyWhen(goAhead);
        String reply = http.sendLaunch("launch", request + "&lsSame=" + fingerprint, key, keyId);
        LaunchTimer.mark("PC answered early");
        return reply;
    }

    /** Between packets the Wi-Fi chip naps, which adds up to 40 ms to each round trip. */
    private static WifiManager.WifiLock keepWifiAwake(Context app) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null;
        }
        try {
            WifiManager.WifiLock lock = ((WifiManager) app.getSystemService(Context.WIFI_SERVICE))
                    .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "LightSpeed connecting");
            lock.acquire();
            return lock;
        } catch (SecurityException e) {
            return null; // some Samsung phones refuse; see Game
        }
    }

    /**
     * The PC's answer to this request if it was already asked, with its key put in the context, or
     * null to ask now. Can be used once.
     */
    public static String take(ConnectionContext context, String request) throws IOException {
        HeadStart it;
        synchronized (HeadStart.class) {
            it = current;
            current = null;
        }
        if (it != null && !it.goAhead.isDecided()) {
            it.callItOff(); // connected early, but this stream was opened some other way
            return null;
        }
        if (it == null || !it.host.equals(context.serverAddress.address) || !it.request.equals(request) || !it.setup.equals(setup(context)) ||
                System.nanoTime() - it.startedAt > USEFUL_FOR_NS) {
            return null;
        }
        try {
            String reply = it.answer.get();
            context.riKey = it.key;
            context.riKeyId = it.keyId;
            context.startedWith = it.fingerprint; // unless the answer says otherwise
            return reply;
        } catch (ExecutionException e) {
            LimeLog.warning("Head start failed: " + e.getCause());
            if (e.getCause() instanceof java.net.SocketException || e.getCause() instanceof java.net.SocketTimeoutException) {
                throw (IOException) e.getCause(); // the PC is away; asking again would only take as long again
            }
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** Call when the stream has started. */
    static void remember(Context app, ConnectionContext context, String fingerprint) {
        SharedPreferences prefs = prefs(app);
        String name = name(app, context.serverAddress.address);
        StreamConfiguration config = context.streamConfig;
        String now = context.launchRequest + "\n" + setup(context) + "\n" + fingerprint + "\n" +
                madeFrom(app, config.getApp().getAppUUID(), config.getApp().getAppId(), config.getVirtualDisplay());
        if (!now.equals(prefs.getString(name, null))) {
            prefs.edit().putString(name, now).apply();
        }
    }

    static void forget(Context app, String host) {
        prefs(app).edit().remove(name(app, host)).apply();
    }

    /** What the stream depends on besides the launch request. The same setup always gives the same fingerprint. */
    private static String setup(ConnectionContext c) {
        StreamConfiguration s = c.streamConfig;
        return s.getRefreshRate() + "," + s.getBitrate() + "," + c.negotiatedPacketSize + "," + c.negotiatedRemoteStreaming + "," +
                s.getSupportedVideoFormats() + "," + s.getClientRefreshRateX100() + "," + s.getColorSpace() + "," + s.getColorRange() + "," +
                c.videoCapabilities + "," + c.serverCodecModeSupport + "," + c.serverAppVersion;
    }

    /** What the stream screen makes the launch request from. The PC and the phone's direction are in {@link #name}. */
    static String madeFrom(Context context, String appUuid, int appId, boolean virtualDisplay) {
        Map<String, Object> settings = new TreeMap<>(ProfilesManager.getInstance().getOverlayingSharedPreferences(context).getAll());
        // Saved while streaming, and nothing the PC is told
        settings.keySet().removeAll(Arrays.asList("mouse_mode_list", "performance_log",
                "number_zoom_scale", "number_pan_offset_x", "number_pan_offset_y",
                "number_zoom_scale_following", "number_pan_offset_x_following", "number_pan_offset_y_following"));
        ConnectivityManager connections = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        return appUuid + "," + appId + "," + virtualDisplay + "," + ControllerHandler.getAttachedControllerMask(context) + "," +
                connections.isActiveNetworkMetered() + "," + settings.toString().hashCode(); // a map's own hash misses two switches flipped together
    }

    // The picture can be a different shape upright and sideways
    private static String name(Context context, String host) {
        boolean upright = context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        return host + (upright ? " upright" : " sideways");
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("last_request", Context.MODE_PRIVATE);
    }
}
