package io.github.pixelseasons;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The app tile, and the screensaver's settings: where the weather and the sun come from. The scene runs behind,
 * to the right. From adb the place can be set without the screen: --es lat 59.91 --es lon 10.75 --es name Oslo.
 */
public final class SettingsActivity extends Activity {
    private static final int ACCENT = 0xFFC8443A, FIELD = 0xFF1E2332, CARD = 0xFF262C3D, TEXT = 0xFFF6F2E6,
            DIM = 0xFFA3ACBF, PANEL = 0xFF0C0F18;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private SeasonsView scene;
    private TextView current, status;
    private EditText query, lat, lon;
    private LinearLayout results;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Place.fromExtras(this, getIntent().getExtras())) {
            Toast.makeText(this, "Weather for " + Place.get(this).describe(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);

        FrameLayout root = new FrameLayout(this);
        scene = new SeasonsView(this);
        root.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(PANEL);
        scroll.setFillViewport(true);
        int width = Math.round(getResources().getDisplayMetrics().widthPixels * 0.56f);
        root.addView(scroll, new FrameLayout.LayoutParams(width, -1, Gravity.START));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(56), dp(40), dp(40), dp(40));
        scroll.addView(col, new ViewGroup.LayoutParams(-1, -2));

        TextView title = text("Pixel Seasons", 32, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);
        current = text("", 19, TEXT);
        current.setPadding(0, dp(10), 0, 0);
        col.addView(current);

        col.addView(heading("Find a place"));
        LinearLayout searchRow = row();
        query = field("Town or city", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((v, action, ev) -> {
            boolean enter = ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN;
            if (action == EditorInfo.IME_ACTION_SEARCH || action == EditorInfo.IME_ACTION_DONE || enter) {
                search();
                return true;
            }
            return false;
        });
        searchRow.addView(query, new LinearLayout.LayoutParams(0, -2, 1));
        searchRow.addView(button("Search", v -> search()), spaced());
        col.addView(searchRow);
        status = text("", 16, DIM);
        status.setPadding(0, dp(8), 0, 0);
        col.addView(status);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        col.addView(results);

        col.addView(heading("Or enter coordinates"));
        LinearLayout coordRow = row();
        int number = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED;
        lat = field("Latitude, like 59.91", number);
        lon = field("Longitude, like 10.75", number);
        coordRow.addView(lat, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams lonParams = new LinearLayout.LayoutParams(0, -2, 1);
        lonParams.leftMargin = dp(12);
        coordRow.addView(lon, lonParams);
        coordRow.addView(button("Save", v -> saveCoordinates()), spaced());
        col.addView(coordRow);

        col.addView(heading(""));
        LinearLayout actions = row();
        actions.addView(button("Preview the scene", v -> startActivity(new Intent(this, SeasonsActivity.class))));
        actions.addView(button("Use the built-in location", v -> {
            Place.clear(this);
            refresh();
            status.setText("Back to the built-in location.");
        }), spaced());
        col.addView(actions);

        TextView note = text("Place search asks Open-Meteo's geocoding service with the words you type. The weather "
                + "comes from MET Norway (yr), every 30 minutes, for the coordinates shown above. They are kept on "
                + "this TV only. A new place shows from the screensaver's next start.", 14, DIM);
        note.setPadding(0, dp(28), 0, 0);
        col.addView(note);

        setContentView(root);
        refresh();
        query.requestFocus();
    }

    /** adb while the screen is already open: the extras arrive here instead of in onCreate. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (Place.fromExtras(this, intent.getExtras())) {
            refresh();
            status.setText("Saved from adb.");
        }
    }

    private void refresh() {
        Place p = Place.get(this);
        current.setText("Now: " + p.describe());
        if (p.chosen) {
            lat.setText(String.format(Locale.ROOT, "%.4f", p.lat));
            lon.setText(String.format(Locale.ROOT, "%.4f", p.lon));
        } else {
            lat.setText("");
            lon.setText("");
        }
    }

    private void search() {
        String q = query.getText().toString().trim();
        if (q.length() < 2) {
            status.setText("Type at least two letters of a place name.");
            return;
        }
        status.setText("Searching for " + q + "…");
        results.removeAllViews();
        String language = Locale.getDefault().getLanguage();
        io.execute(() -> {
            try {
                List<Geocode.Hit> hits = Geocode.search(q, language.isEmpty() ? "en" : language);
                runOnUiThread(() -> show(q, hits));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("The search did not work (" + e.getMessage() + "). Check the TV's "
                        + "internet connection, or enter coordinates below."));
            }
        });
    }

    private void show(String q, List<Geocode.Hit> hits) {
        if (isFinishing()) return;
        results.removeAllViews();
        if (hits.isEmpty()) {
            status.setText("No place called " + q + ". Try another spelling, or a nearby town.");
            return;
        }
        status.setText("Choose one:");
        for (Geocode.Hit h : hits) {
            String line = h.detail.isEmpty() ? h.name : h.name + "   ·   " + h.detail;
            Button b = button(line, v -> {
                Place.save(this, h.lat, h.lon, h.label());
                results.removeAllViews();
                refresh();
                status.setText("Saved: " + h.label() + ".");
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(8);
            results.addView(b, lp);
        }
        results.getChildAt(0).requestFocus();
    }

    private void saveCoordinates() {
        double a = Place.parse(lat.getText()), b = Place.parse(lon.getText());
        if (!Place.valid(a, b)) {
            status.setText("Latitude goes from -90 to 90 and longitude from -180 to 180, like 59.91 and 10.75.");
            return;
        }
        Place.save(this, a, b, "");
        refresh();
        status.setText("Saved.");
    }

    // ---------------------------------------------------------------- views

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    private TextView heading(String s) {
        TextView t = text(s.toUpperCase(Locale.ROOT), 14, ACCENT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLetterSpacing(0.12f);
        t.setPadding(0, dp(30), 0, dp(10));
        return t;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(12);
        return lp;
    }

    private GradientDrawable rounded(int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(10));
        if (stroke != 0) g.setStroke(dp(2), stroke);
        return g;
    }

    private Button button(String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(TEXT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(20), dp(12), dp(20), dp(12));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setStateListAnimator(null);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, rounded(ACCENT, 0));
        bg.addState(new int[]{}, rounded(CARD, 0));
        b.setBackground(bg);
        b.setOnClickListener(click);
        return b;
    }

    private EditText field(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setTextColor(TEXT);
        e.setHintTextColor(0xFF6F788C);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        e.setPadding(dp(16), dp(12), dp(16), dp(12));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, rounded(FIELD, ACCENT));
        bg.addState(new int[]{}, rounded(FIELD, 0xFF3A4256));
        e.setBackground(bg);
        return e;
    }

    @Override protected void onResume() {
        super.onResume();
        if (scene != null) scene.start();
    }

    @Override protected void onPause() {
        if (scene != null) scene.stop();
        super.onPause();
    }

    @Override protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
