package io.github.pixelseasons;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Runs the scene at 20 frames a second and scales its 320x180 pixels up to the screen, sharp. */
final class SeasonsView extends View {
    private static final long FRAME_MS = 50;

    final Scene scene;
    private final Yr yr;
    private final Bitmap bitmap = Bitmap.createBitmap(Scene.W, Scene.H, Bitmap.Config.ARGB_8888);
    private final Paint paint = new Paint();
    private final Rect src = new Rect(0, 0, Scene.W, Scene.H), dst = new Rect();
    private long offsetMs;
    private Weather override;
    private boolean running;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            invalidate();
            postDelayed(this, FRAME_MS);
        }
    };

    SeasonsView(Context context) {
        super(context);
        double lat = Double.parseDouble(context.getString(R.string.latitude));
        double lon = Double.parseDouble(context.getString(R.string.longitude));
        scene = new Scene(lat, lon);
        yr = new Yr(context, lat, lon);
        paint.setFilterBitmap(false);
        paint.setAntiAlias(false);
        setFocusable(false);
    }

    void start() {
        if (running) return;
        running = true;
        yr.start();
        post(tick);
    }

    void stop() {
        running = false;
        removeCallbacks(tick);
        yr.stop();
    }

    /** Preview only: show another time of day. */
    void shift(long ms) {
        offsetMs += ms;
    }

    void setOffset(long ms) {
        offsetMs = ms;
    }

    /** Preview only: show this weather instead of yr's (null for yr's). */
    void setWeather(Weather w) {
        override = w;
    }

    Weather weather() {
        return override != null ? override : yr.now();
    }

    Instant now() {
        return Instant.now().plusMillis(offsetMs);
    }

    @Override protected void onDraw(Canvas canvas) {
        Instant now = now();
        scene.render(LocalDateTime.ofInstant(now, ZoneId.systemDefault()), now, weather());
        bitmap.setPixels(scene.px, 0, Scene.W, 0, 0, Scene.W, Scene.H);
        int w = getWidth(), h = getHeight();
        float k = Math.min(w / (float) Scene.W, h / (float) Scene.H);
        int dw = Math.round(Scene.W * k), dh = Math.round(Scene.H * k);
        dst.set((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2);
        canvas.drawColor(0xFF000000);
        canvas.drawBitmap(bitmap, src, dst, paint);
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }
}
