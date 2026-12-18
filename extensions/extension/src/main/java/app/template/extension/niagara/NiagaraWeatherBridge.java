package app.template.extension.niagara;

import app.template.extension.bridge.BridgeLog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;


import app.template.extension.bridge.BridgeConstants;
import app.template.extension.bridge.IWeatherBridge;
import app.template.extension.weathermaster.WeatherMasterBridge;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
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
    private static final long BIND_TIMEOUT_MS = 15_000L;
    /** A reused payload is dropped after this long, so a removed WeatherMaster stops showing old data. */
    private static final long REUSE_MAX_AGE_MS = 3L * 60L * 60L * 1000L;

    private static final long REFRESH_AGAIN_DELAY_MS = 1_500L;
    private static final AtomicBoolean pulling = new AtomicBoolean();
    private static final ExecutorService BACKGROUND = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "weather-bridge-pull");
        thread.setDaemon(true);
        return thread;
    });

    // Strong on purpose: a weak reference had been cleared by the time the broadcast arrived.
    // Niagara keeps one weather repository for the life of the process, so nothing is leaked.
    private static volatile Object repository;
    private static volatile String lastGood;
    private static volatile long lastGoodAt;

    private NiagaraWeatherBridge() {
    }

    /** Called at the end of the weather repository constructor. */
    public static void onRepositoryCreated(Object repo) {
        if (repo == repository) {
            return;
        }
        repository = repo;
        BridgeLog.log("weather repository registered: "
            + (repo == null ? "null" : repo.getClass().getName())
            + ", implements bridge=" + (repo instanceof WeatherRepositoryBridge));
    }

    /**
     * Pulls the forecast from WeatherMaster. Returns null when none is available, which the
     * patched call site turns into Niagara's own "no weather data" error. Never throws.
     *
     * Niagara's fetch is a suspending call and can run on the main thread, where waiting for
     * the service would deadlock (its callbacks arrive on the main thread). There the last
     * payload is returned at once, the pull runs in the background, and Niagara is asked to
     * refresh again when it brings something new.
     */
    public static String pull(Context context) {
        BridgeLog.init(context);
        try {
            if (context == null) {
                return reuse();
            }
            Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
            if (Looper.myLooper() == Looper.getMainLooper()) {
                BridgeLog.log("fetch hook ran on the main thread");
                pullInBackground(app);
                return reuse();
            }
            BridgeLog.log("fetch hook ran off the main thread");
            String json = pullBlocking(app);
            if (json != null) {
                return json;
            }
        } catch (Throwable t) {
            BridgeLog.log("pull failed", t);
        }
        return reuse();
    }

    private static String pullBlocking(Context app) {
        for (String packageName : BridgeConstants.WEATHERMASTER_PACKAGES) {
            String json = pullFrom(app, packageName);
            BridgeLog.log("pull from " + packageName + ": "
                + (json == null ? "nothing" : WeatherMasterBridge.describe(json)));
            if (json != null && !json.isEmpty()) {
                lastGood = json;
                lastGoodAt = System.currentTimeMillis();
                return json;
            }
        }
        return null;
    }

    private static void pullInBackground(final Context app) {
        if (!pulling.compareAndSet(false, true)) {
            return;
        }
        BACKGROUND.execute(() -> {
            try {
                String before = lastGood;
                String after = pullBlocking(app);
                if (after != null && !after.equals(before)) {
                    // Give the refresh that is running now time to finish, it blocks another one.
                    new Handler(Looper.getMainLooper())
                        .postDelayed(NiagaraWeatherBridge::requestRefresh, REFRESH_AGAIN_DELAY_MS);
                }
            } catch (Throwable t) {
                BridgeLog.log("background pull failed", t);
            } finally {
                pulling.set(false);
            }
        });
    }

    /** TEMPORARY diagnostics: the "now" state Niagara computed, read by shape, not by name. */
    private static String describeNow(Object repo) {
        try {
            for (java.lang.reflect.Field field : repo.getClass().getDeclaredFields()) {
                java.lang.reflect.Field[] inner = field.getType().getDeclaredFields();
                int longs = 0, strings = 0, integers = 0;
                for (java.lang.reflect.Field f : inner) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getType() == long.class) longs++;
                    else if (f.getType() == String.class) strings++;
                    else if (f.getType() == Integer.class) integers++;
                    else longs = -100;
                }
                if (longs == 1 && strings == 2 && integers == 1) {
                    field.setAccessible(true);
                    Object value = field.get(repo);
                    if (value == null) {
                        return "null";
                    }
                    StringBuilder sb = new StringBuilder();
                    for (java.lang.reflect.Field f : inner) {
                        if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                        f.setAccessible(true);
                        sb.append(f.get(value)).append(" | ");
                    }
                    return sb.toString();
                }
            }
        } catch (Throwable t) {
            return "unreadable: " + t;
        }
        return "state not found";
    }

    private static String reuse() {
        String cached = lastGood;
        if (cached != null && System.currentTimeMillis() - lastGoodAt < REUSE_MAX_AGE_MS) {
            return cached;
        }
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
                BridgeLog.log("timed out binding to " + packageName);
                return null;
            }
            IWeatherBridge bridge = holder[0];
            return bridge == null ? null : bridge.getWeatherJson();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            BridgeLog.log("could not read from " + packageName, e);
            return null;
        } finally {
            try {
                context.unbindService(connection);
            } catch (Exception ignored) {
                // Not bound.
            }
        }
    }

    /**
     * WeatherMaster says it has new data. Pull it in the background, then hand it to Niagara
     * on the main thread the way Niagara's own fetch does, which stores it and redraws the
     * home screen and agenda. {@code done} is called when finished.
     */
    public static void onWeatherBroadcast(Context context, final Runnable done) {
        BridgeLog.init(context);
        final Context app = context.getApplicationContext() != null
            ? context.getApplicationContext() : context;
        BACKGROUND.execute(() -> {
            final String json;
            String pulled = null;
            try {
                pulled = pullBlocking(app);
            } catch (Throwable t) {
                BridgeLog.log("pull after broadcast failed", t);
            }
            json = pulled;
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    if (json != null) {
                        applyWeather(json);
                    }
                } finally {
                    if (done != null) {
                        done.run();
                    }
                }
            });
        });
    }

    /** Stores the payload in Niagara and redraws, or falls back to a normal refresh. */
    private static void applyWeather(String json) {
        Object repo = repository;
        if (repo == null) {
            BridgeLog.log("no weather repository registered, nothing to update");
            return;
        }
        try {
            if (repo instanceof WeatherRepositoryBridge) {
                ((WeatherRepositoryBridge) repo).patch_applyWeather(json);
            } else {
                java.lang.reflect.Method method =
                    repo.getClass().getMethod("patch_applyWeather", String.class);
                method.setAccessible(true);
                method.invoke(repo, json);
            }
            BridgeLog.log("applied; Niagara now holds: " + describeNow(repo));
        } catch (Throwable t) {
            BridgeLog.log("could not apply weather, refreshing instead", t);
            requestRefresh();
        }
    }

    /** Runs Niagara's refresh, which pulls through {@link #pull(Context)}. */
    public static void requestRefresh() {
        Object repo = repository;
        if (repo == null) {
            BridgeLog.log("no weather repository registered, refresh skipped");
            return;
        }
        try {
            BridgeLog.log("refresh requested");
            if (repo instanceof WeatherRepositoryBridge) {
                ((WeatherRepositoryBridge) repo).patch_refreshNow();
            } else {
                java.lang.reflect.Method method = repo.getClass().getMethod("patch_refreshNow");
                method.setAccessible(true);
                method.invoke(repo);
            }
        } catch (Throwable t) {
            BridgeLog.log("refresh request failed", t);
        }
    }
}
