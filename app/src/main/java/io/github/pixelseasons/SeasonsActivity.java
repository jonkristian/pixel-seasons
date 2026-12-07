package io.github.pixelseasons;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;

/**
 * The app tile and the module card open the scene full screen. The remote explores it: Up and Down move the
 * clock an hour, Left and Right play the events, OK steps through the weather (back to MET's at the end), Back
 * leaves, Menu opens the settings. From adb, extras do the same: --es at 2026-12-24T21:00 --es weather heavysnow --es event SANTA.
 */
public final class SeasonsActivity extends Activity {
    private static final String[] WEATHER = {"", "clearsky_night", "partlycloudy_day", "cloudy", "fog",
            "lightrain", "heavyrain", "lightsnow", "heavysnow", "sleet", "rainandthunder"};
    private SeasonsView view;
    private int weatherIndex, eventIndex = -1;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        Bundle x = getIntent().getExtras();
        Place.fromExtras(this, x);
        view = new SeasonsView(this);
        setContentView(view);
        if (x != null) {
            String at = x.getString("at");
            if (at != null) {
                try {
                    LocalDateTime t = LocalDateTime.parse(at);
                    view.setOffset(Duration.between(LocalDateTime.now(ZoneId.systemDefault()), t).toMillis());
                } catch (Exception ignored) {
                    // A date that does not parse leaves the real time.
                }
            }
            String w = x.getString("weather");
            if (w != null && !w.isEmpty()) view.setWeather(Weather.fromSymbol(w, x.getFloat("temp", -2f)));
            String e = x.getString("event");
            if (e != null) {
                try {
                    view.scene.force(Scene.Event.valueOf(e.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {
                    // Unknown name: no event.
                }
            }
        }
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                view.shift(3_600_000L);
                view.scene.say("+1 HOUR");
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                view.shift(-3_600_000L);
                view.scene.say("-1 HOUR");
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_LEFT: {
                int n = Scene.Event.values().length;
                eventIndex = (eventIndex + (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : n - 1) + n) % n;
                Scene.Event e = Scene.Event.values()[eventIndex];
                view.scene.force(e);
                view.scene.say(e.name().replace('_', ' '));
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                weatherIndex = (weatherIndex + 1) % WEATHER.length;
                String s = WEATHER[weatherIndex];
                view.setWeather(s.isEmpty() ? null : Weather.fromSymbol(s, view.weather().temp));
                view.scene.say(s.isEmpty() ? "MET WEATHER" : view.weather().label());
                return true;
            case KeyEvent.KEYCODE_MENU:
                startActivity(new Intent(this, SettingsActivity.class));
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        view.start();
    }

    @Override protected void onPause() {
        view.stop();
        super.onPause();
    }
}
