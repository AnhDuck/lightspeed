package com.limelight.profiles;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.XmlResourceParser;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.R;
import com.limelight.TestLogSuppressor;
import com.limelight.preferences.PreferenceConfiguration;

import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.Assert.assertEquals;

/**
 * Changes every setting on the settings screen, one at a time, and writes down what the app then does differently.
 * A setting that was lost, that no longer does anything or that got another default shows up as a changed line.
 * If a change is meant, copy build/every-setting.txt over src/test/resources/every-setting.txt.
 */
@Config(sdk = {33}, shadows = {com.limelight.shadows.ShadowMoonBridge.class, com.limelight.shadows.ShadowGameManager.class})
@RunWith(RobolectricTestRunner.class)
public class EverySettingTest {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";
    private final Context context = ApplicationProvider.getApplicationContext();
    private final SharedPreferences saved = PreferenceManager.getDefaultSharedPreferences(context);

    @BeforeClass
    public static void quiet() {
        TestLogSuppressor.install();
    }

    @Test
    public void everySettingStillDoesWhatItDid() throws Exception {
        ProfilesManager.instance = null;
        List<String> lines = new ArrayList<>();
        saved.edit().clear().commit();
        Map<String, String> before = read();
        before.forEach((name, value) -> lines.add("by itself: " + name + " = " + value));

        try (XmlResourceParser xml = context.getResources().getXml(R.xml.preferences)) {
            while (xml.next() != XmlResourceParser.END_DOCUMENT) {
                String key = xml.getEventType() == XmlResourceParser.START_TAG ? text(xml, "key") : null;
                if (key == null || xml.getName().endsWith("Category")) {
                    continue;
                }
                String kind = xml.getName().substring(xml.getName().lastIndexOf('.') + 1);
                lines.add(kind + " " + key + ", default " + text(xml, "defaultValue"));
                int choices = xml.getAttributeResourceValue(ANDROID, "entryValues", 0);
                if (kind.contains("CheckBox") || kind.contains("Checkbox") || kind.contains("Switch")) {
                    lines.add(tryOut(key, true, before));
                    lines.add(tryOut(key, false, before));
                } else if (choices != 0) {
                    for (String choice : context.getResources().getStringArray(choices)) {
                        lines.add(tryOut(key, choice, before));
                    }
                } else if (kind.contains("SeekBar")) {
                    lines.add(tryOut(key, 37, before));
                } else if (kind.contains("EditText")) {
                    lines.add(tryOut(key, "1234x567", before));
                    lines.add(tryOut(key, "47", before));
                }
            }
        }
        String now = String.join("\n", lines) + "\n";
        new File("build").mkdirs();     // a new checkout has only ever built into build-quick
        Files.write(new File("build/every-setting.txt").toPath(), now.getBytes(StandardCharsets.UTF_8));
        String expected = new String(Files.readAllBytes(new File("src/test/resources/every-setting.txt").toPath()), StandardCharsets.UTF_8);
        assertEquals("The settings changed. See the top of this test", expected.replace("\r", ""), now);
    }

    private String text(XmlResourceParser xml, String name) {
        int resource = xml.getAttributeResourceValue(ANDROID, name, 0);
        return resource != 0 ? String.valueOf(context.getResources().getText(resource)) : xml.getAttributeValue(ANDROID, name);
    }

    private String tryOut(String key, Object value, Map<String, String> before) throws Exception {
        SharedPreferences.Editor edit = saved.edit().clear();
        if (value instanceof Boolean) {
            edit.putBoolean(key, (Boolean) value);
        } else if (value instanceof Integer) {
            edit.putInt(key, (Integer) value);
        } else {
            edit.putString(key, (String) value);
        }
        edit.commit();
        StringBuilder line = new StringBuilder("    ").append(value).append(":");
        try {
            read().forEach((name, is) -> {
                if (!is.equals(before.get(name))) {
                    line.append(" ").append(name).append("=").append(is);
                }
            });
        } catch (RuntimeException e) {
            line.append(" fails with ").append(e.getClass().getSimpleName());
        }
        return line.toString();
    }

    /** Everything the app reads from its settings. Not the names of its private parts: those may change freely. */
    private Map<String, String> read() throws IllegalAccessException {
        PreferenceConfiguration config = PreferenceConfiguration.readPreferences(context);
        Map<String, String> found = new TreeMap<>();
        for (Field field : PreferenceConfiguration.class.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers()) && !Modifier.isStatic(field.getModifiers())) {
                Object value = field.get(config);
                found.put(field.getName(), value instanceof Object[] ? Arrays.toString((Object[]) value) : String.valueOf(value));
            }
        }
        return found;
    }
}
