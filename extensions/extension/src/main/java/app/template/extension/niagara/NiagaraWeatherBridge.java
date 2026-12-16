package app.template.extension.niagara;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import app.template.extension.bridge.BridgeConstants;
import app.template.extension.bridge.IWeatherBridge;

import java.lang.ref.WeakReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Niagara Launcher side of the weather bridge.
 *
 * Niagara's weather fetch is redirected to {@link #pull(Context)}, which binds to the patched
 * WeatherMaster over AIDL. That covers the manual pull when the agenda is tapped. When
 * WeatherMaster broadcasts that it has new data, {@link WeatherUpdateReceiver} calls
 * {@link #requestRefresh()}, which runs the same Niagara refresh, so the new data is pulled the
 * same way.
 */
@SuppressWarnings("unused")
public final class NiagaraWeatherBridge {

    private static final String TAG = "WeatherBridge";
    private static final long BIND_TIMEOUT_MS = 6_000L;
    /** A reused payload is dropped after this long, so a removed WeatherMaster stops showing old data. */
    private static final long REUSE_MAX_AGE_MS = 3L * 60L * 60L * 1000L;

    private static volatile WeakReference<Object> repository = new WeakReference<>(null);
    private static volatile String lastGood;
    private static volatile long lastGoodAt;

    private NiagaraWeatherBridge() {
    }

    /** Called at the end of the weather repository constructor. */
    public static void onRepositoryCreated(Object repo) {
        repository = new WeakReference<>(repo);
    }

    /**
     * Pulls the forecast from WeatherMaster. Returns null when none is available, which the
     * patched call site turns into Niagara's own "no weather data" error. Never throws.
     */
    public static String pull(Context context) {
        try {
            if (context == null) {
                return reuse();
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                // Service callbacks arrive on the main thread, so waiting here would deadlock.
                Log.w(TAG, "pull called on the main thread, reusing the last payload");
                return reuse();
            }
            Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
            for (String packageName : BridgeConstants.WEATHERMASTER_PACKAGES) {
                String json = pullFrom(app, packageName);
                if (json != null && !json.isEmpty()) {
                    Log.i(TAG, "pulled from " + packageName + ": " + describe(json));
                    lastGood = json;
                    lastGoodAt = System.currentTimeMillis();
                    return json;
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "pull failed", t);
        }
        return reuse();
    }

    private static String describe(String json) {
        try {
            org.json.JSONObject current = new org.json.JSONObject(json)
                .getJSONObject("forecast").getJSONObject("current");
            return "current dt=" + current.getLong("dt") + " temp=" + current.getDouble("temp");
        } catch (Exception e) {
            return json.length() + " bytes";
        }
    }

    private static String reuse() {
        String cached = lastGood;
        if (cached != null && System.currentTimeMillis() - lastGoodAt < REUSE_MAX_AGE_MS) {
            Log.w(TAG, "pull failed, reusing the last payload");
            return cached;
        }
        Log.w(TAG, "pull failed and nothing to reuse");
        return null;
    }

    private static String pullFrom(Context context, String packageName) {
        final CountDownLatch connected = new CountDownLatch(1);
        final IWeatherBridge[] holder = new IWeatherBridge[1];
        ServiceConnection connection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
                holder[0] = IWeatherBridge.Stub.asInterface(service);
                connected.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                holder[0] = null;
            }

            @Override
            public void onBindingDied(ComponentName name) {
                connected.countDown();
            }

            @Override
            public void onNullBinding(ComponentName name) {
                connected.countDown();
            }
        };

        Intent intent = new Intent(BridgeConstants.ACTION_BIND)
            .setClassName(packageName, BridgeConstants.SERVICE_CLASS);
        try {
            if (!context.bindService(intent, connection, Context.BIND_AUTO_CREATE)) {
                return null;
            }
            if (!connected.await(BIND_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                Log.w(TAG, "timed out binding to " + packageName);
                return null;
            }
            IWeatherBridge bridge = holder[0];
            return bridge == null ? null : bridge.getWeatherJson();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            Log.w(TAG, "could not read from " + packageName, e);
            return null;
        } finally {
            try {
                context.unbindService(connection);
            } catch (Exception ignored) {
                // Not bound.
            }
        }
    }

    /** Runs Niagara's refresh, which pulls through {@link #pull(Context)}. */
    public static void requestRefresh() {
        try {
            Object repo = repository.get();
            if (repo instanceof WeatherRepositoryBridge) {
                Log.i(TAG, "refresh requested");
                ((WeatherRepositoryBridge) repo).patch_refreshNow();
            } else {
                // Niagara has not created its weather repository in this process yet. It pulls
                // when it does, so there is nothing to refresh.
                Log.i(TAG, "weather repository not ready, refresh skipped");
            }
        } catch (Throwable t) {
            Log.e(TAG, "refresh request failed", t);
        }
    }
}
