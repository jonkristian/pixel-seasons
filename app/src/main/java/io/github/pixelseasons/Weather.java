package io.github.pixelseasons;

import org.json.JSONArray;
import org.json.JSONObject;

/** What MET says the sky is doing, reduced to what the scene can draw. */
final class Weather {
    enum Kind { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SLEET, SNOW, THUNDER }

    final Kind kind;
    /** 0 light, 1 normal, 2 heavy. */
    final int intensity;
    /** Air temperature in Celsius, or NaN when unknown. */
    final double temp;
    final String symbol;

    Weather(Kind kind, int intensity, double temp, String symbol) {
        this.kind = kind;
        this.intensity = intensity;
        this.temp = temp;
        this.symbol = symbol;
    }

    static final Weather UNKNOWN = new Weather(Kind.PARTLY, 1, Double.NaN, "");

    /** MET's symbol codes: clearsky_day, lightrainshowers_night, heavysnowandthunder, fog... */
    static Weather fromSymbol(String symbol, double temp) {
        String s = symbol == null ? "" : symbol.toLowerCase(java.util.Locale.ROOT);
        int cut = s.indexOf('_');
        if (cut >= 0) s = s.substring(0, cut);
        Kind kind;
        if (s.contains("thunder")) kind = Kind.THUNDER;
        else if (s.contains("sleet")) kind = Kind.SLEET;
        else if (s.contains("snow")) kind = Kind.SNOW;
        else if (s.contains("rain")) kind = Kind.RAIN;
        else if (s.startsWith("fog")) kind = Kind.FOG;
        else if (s.startsWith("cloudy")) kind = Kind.CLOUDY;
        else if (s.startsWith("partlycloudy") || s.startsWith("fair")) kind = Kind.PARTLY;
        else if (s.startsWith("clearsky")) kind = Kind.CLEAR;
        else kind = Kind.PARTLY;
        int intensity = s.startsWith("light") ? 0 : s.startsWith("heavy") ? 2 : 1;
        return new Weather(kind, intensity, temp, symbol == null ? "" : symbol);
    }

    /** The first hour of a locationforecast/2.0/compact answer. */
    static Weather parse(String json) throws org.json.JSONException {
        JSONArray series = new JSONObject(json).getJSONObject("properties").getJSONArray("timeseries");
        JSONObject data = series.getJSONObject(0).getJSONObject("data");
        double temp = data.getJSONObject("instant").getJSONObject("details").optDouble("air_temperature", Double.NaN);
        String symbol = "";
        for (String key : new String[]{"next_1_hours", "next_6_hours", "next_12_hours"}) {
            JSONObject next = data.optJSONObject(key);
            if (next != null && next.optJSONObject("summary") != null) {
                symbol = next.getJSONObject("summary").optString("symbol_code", "");
                if (!symbol.isEmpty()) break;
            }
        }
        return fromSymbol(symbol, temp);
    }

    /** How much of the sky is grey, 0 to 1. */
    float overcast() {
        switch (kind) {
            case CLEAR: return 0f;
            case PARTLY: return 0.35f;
            case FOG: return 0.85f;
            case CLOUDY: return 0.75f;
            default: return 0.8f + 0.07f * intensity;
        }
    }

    boolean wet() {
        return kind == Kind.RAIN || kind == Kind.SLEET || kind == Kind.SNOW || kind == Kind.THUNDER;
    }

    String label() {
        String base;
        switch (kind) {
            case CLEAR: base = "CLEAR"; break;
            case PARTLY: base = "PARTLY CLOUDY"; break;
            case CLOUDY: base = "CLOUDY"; break;
            case FOG: base = "FOG"; break;
            case RAIN: base = "RAIN"; break;
            case SLEET: base = "SLEET"; break;
            case SNOW: base = "SNOW"; break;
            default: base = "THUNDER"; break;
        }
        if (kind == Kind.CLEAR || kind == Kind.PARTLY || kind == Kind.CLOUDY || kind == Kind.FOG) return base;
        return intensity == 0 ? "LIGHT " + base : intensity == 2 ? "HEAVY " + base : base;
    }
}
