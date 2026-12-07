package io.github.pixelseasons;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import java.util.Locale;

/**
 * Where the sun and the weather are read for: the place chosen on the TV, or the one the app was built with.
 * Kept on the TV only, rounded to four decimals as MET Norway asks.
 */
final class Place {
    final double lat, lon;
    final String name;
    final boolean chosen;

    private Place(double lat, double lon, String name, boolean chosen) {
        this.lat = lat;
        this.lon = lon;
        this.name = name;
        this.chosen = chosen;
    }

    static Place get(Context c) {
        SharedPreferences p = prefs(c);
        if (p.contains("lat") && p.contains("lon")) {
            double lat = Double.longBitsToDouble(p.getLong("lat", 0)), lon = Double.longBitsToDouble(p.getLong("lon", 0));
            if (valid(lat, lon)) return new Place(lat, lon, p.getString("name", ""), true);
        }
        return new Place(Double.parseDouble(c.getString(R.string.latitude)),
                Double.parseDouble(c.getString(R.string.longitude)), "", false);
    }

    /** False, and nothing saved, when the coordinates are outside the globe. */
    static boolean save(Context c, double lat, double lon, String name) {
        if (!valid(lat, lon)) return false;
        prefs(c).edit().putLong("lat", Double.doubleToLongBits(round(lat)))
                .putLong("lon", Double.doubleToLongBits(round(lon)))
                .putString("name", name == null ? "" : name.trim()).apply();
        return true;
    }

    static void clear(Context c) {
        prefs(c).edit().clear().apply();
    }

    /**
     * From adb: --es lat 59.91 --es lon 10.75, and optionally --es name Oslo. True when a place was saved; with no
     * lat and lon nothing happens.
     */
    static boolean fromExtras(Context c, Bundle x) {
        if (x == null || !x.containsKey("lat") || !x.containsKey("lon")) return false;
        double lat = parse(x.get("lat")), lon = parse(x.get("lon"));
        Object name = x.get("name");
        return save(c, lat, lon, name == null ? "" : name.toString());
    }

    static boolean valid(double lat, double lon) {
        return !Double.isNaN(lat) && !Double.isNaN(lon) && lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
    }

    static double round(double v) {
        return Math.round(v * 1e4) / 1e4;
    }

    /** "59.91, 10.75" from what was typed or sent; NaN when it is not a number. Accepts a decimal comma. */
    static double parse(Object o) {
        if (o == null) return Double.NaN;
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return Double.parseDouble(o.toString().trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    String coordinates() {
        return String.format(Locale.ROOT, "%.2f, %.2f", lat, lon);
    }

    String describe() {
        if (!chosen) return "the built-in location (" + coordinates() + ")";
        return name.isEmpty() ? coordinates() : name + "  (" + coordinates() + ")";
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("place", Context.MODE_PRIVATE);
    }
}
