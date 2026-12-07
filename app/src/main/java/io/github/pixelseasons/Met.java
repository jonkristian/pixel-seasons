package io.github.pixelseasons;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Weather from MET Norway's locationforecast, fetched in the background every 30 minutes while the scene
 * runs, and kept so the next start shows the last known sky at once. MET's terms ask for an identifying
 * User-Agent and no more than one request per place every few minutes; this stays far below that.
 */
final class Met {
    private static final String TAG = "PixelSeasons";
    private static final long REFRESH_MS = 30 * 60_000L, STALE_MS = 6 * 3_600_000L;
    static final String AGENT = "PixelSeasons/1.0 (Android TV screensaver; +https://github.com/jonkristian/pixel-seasons)";

    private final SharedPreferences prefs;
    private final double lat, lon;
    private volatile Weather current;
    private ScheduledExecutorService worker;

    Met(Context context, double lat, double lon) {
        this.prefs = context.getSharedPreferences("met", Context.MODE_PRIVATE);
        this.lat = lat;
        this.lon = lon;
        // The cached weather belongs to one place: after a move it is dropped and fetched again at once.
        String where = String.format(Locale.ROOT, "%.4f,%.4f", lat, lon);
        if (!where.equals(prefs.getString("where", ""))) prefs.edit().clear().putString("where", where).apply();
        long at = prefs.getLong("at", 0);
        current = System.currentTimeMillis() - at < STALE_MS
                ? Weather.fromSymbol(prefs.getString("symbol", ""), prefs.getFloat("temp", Float.NaN))
                : Weather.UNKNOWN;
    }

    Weather now() {
        return current;
    }

    void start() {
        if (worker != null) return;
        worker = Executors.newSingleThreadScheduledExecutor();
        long age = System.currentTimeMillis() - prefs.getLong("at", 0);
        long first = age >= REFRESH_MS ? 0 : REFRESH_MS - age;
        worker.scheduleWithFixedDelay(this::fetch, first, REFRESH_MS, TimeUnit.MILLISECONDS);
    }

    void stop() {
        if (worker != null) worker.shutdownNow();
        worker = null;
    }

    private void fetch() {
        HttpURLConnection c = null;
        try {
            URL url = new URL(String.format(Locale.ROOT,
                    "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f", lat, lon));
            c = (HttpURLConnection) url.openConnection();
            c.setRequestProperty("User-Agent", AGENT);
            c.setConnectTimeout(15_000);
            c.setReadTimeout(20_000);
            if (c.getResponseCode() != 200 && c.getResponseCode() != 203) {
                Log.w(TAG, "MET answered " + c.getResponseCode());
                return;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
            Weather w = Weather.parse(out.toString(StandardCharsets.UTF_8.name()));
            current = w;
            prefs.edit().putString("symbol", w.symbol).putFloat("temp", (float) w.temp)
                    .putLong("at", System.currentTimeMillis()).apply();
        } catch (Exception e) {
            Log.w(TAG, "MET fetch failed: " + e);
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
