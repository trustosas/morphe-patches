package app.template.extension.weathermaster;

import app.template.extension.bridge.BridgeLog;
import android.content.Context;
import android.content.Intent;


import app.template.extension.bridge.BridgeConstants;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * WeatherMaster side of the weather bridge. The patched app calls
 * {@link #onWeatherUpdated(Context, Object)} after every refresh of the default location
 * (background worker and in-app). The payload is stored, and Niagara Launcher is told with an
 * explicit broadcast so it can pull the data over AIDL ({@link WeatherBridgeService}).
 */
@SuppressWarnings("unused")
public final class WeatherMasterBridge {

    private static final String TAG = "WeatherBridge";
    private static final String PAYLOAD_FILE = "weather_bridge_payload.json";
    /** A suspend function can be re-entered when it resumes, so drop calls that arrive back to back. */
    private static final long DEBOUNCE_MS = 2_000L;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "weather-bridge");
        thread.setDaemon(true);
        return thread;
    });

    private static volatile String latest;
    private static volatile long lastBroadcastAt;

    private WeatherMasterBridge() {
    }

    /** Called by the patched app. Never throws and never blocks the caller. */
    public static void onWeatherUpdated(Context context, Object weather) {
        BridgeLog.init(context);
        if (context == null || weather == null) {
            BridgeLog.log("hook called with " + (context == null ? "no context" : "no weather"));
            return;
        }
        BridgeLog.log("weather hook fired");
        final Context app = context.getApplicationContext() != null
            ? context.getApplicationContext() : context;
        try {
            EXECUTOR.execute(() -> publish(app, weather));
        } catch (Throwable t) {
            BridgeLog.log("could not schedule publish", t);
        }
    }

    private static void publish(Context context, Object weather) {
        try {
            long now = System.currentTimeMillis();
            if (now - lastBroadcastAt < DEBOUNCE_MS) {
                BridgeLog.log("skipped duplicate call");
                return;
            }
            String json = WeatherPayloadBuilder.build(context, weather);
            if (json == null) {
                BridgeLog.log("weather has no usable data, nothing published");
                return;
            }
            latest = json;
            writeFile(context, json);
            lastBroadcastAt = now;

            Intent intent = new Intent(BridgeConstants.ACTION_WEATHER_UPDATED)
                .setPackage(BridgeConstants.NIAGARA_PACKAGE)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            context.sendBroadcast(intent);
            BridgeLog.log("published " + describe(json) + ", broadcast sent");
        } catch (Throwable t) {
            BridgeLog.log("publish failed", t);
        }
    }

    /** TEMPORARY diagnostics: what is in the payload. */
    public static String describe(String json) {
        try {
            org.json.JSONObject root = new org.json.JSONObject(json);
            org.json.JSONObject current = root.getJSONObject("forecast").getJSONObject("current");
            org.json.JSONArray hourly = root.getJSONObject("forecast").getJSONArray("hourly");
            StringBuilder sb = new StringBuilder("current dt=").append(current.getLong("dt"))
                .append(" temp=").append(current.getDouble("temp")).append(" hourly=[");
            for (int i = 0; i < hourly.length() && i < 3; i++) {
                sb.append(hourly.getJSONObject(i).getLong("dt")).append(':')
                    .append(hourly.getJSONObject(i).getDouble("temp")).append(' ');
            }
            return sb.append("] now=").append(System.currentTimeMillis() / 1000L).toString();
        } catch (Exception e) {
            return json.length() + " bytes";
        }
    }

    /** Latest payload for the AIDL service, or null before the first refresh. */
    static String readPayload(Context context) {
        String cached = latest;
        if (cached != null) {
            return cached;
        }
        try {
            File file = new File(context.getFilesDir(), PAYLOAD_FILE);
            if (!file.isFile()) {
                return null;
            }
            try (FileInputStream in = new FileInputStream(file)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                }
                latest = out.toString(StandardCharsets.UTF_8.name());
                return latest;
            }
        } catch (Throwable t) {
            BridgeLog.log("could not read stored payload", t);
            return null;
        }
    }

    private static void writeFile(Context context, String json) throws Exception {
        File target = new File(context.getFilesDir(), PAYLOAD_FILE);
        File temp = new File(context.getFilesDir(), PAYLOAD_FILE + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(json.getBytes(StandardCharsets.UTF_8));
        }
        if (!temp.renameTo(target)) {
            throw new java.io.IOException("rename failed");
        }
    }
}
