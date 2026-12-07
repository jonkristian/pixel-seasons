package io.github.pixelseasons;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Place names to coordinates, with Open-Meteo's free geocoding API. Only the words typed are sent. */
final class Geocode {
    static final class Hit {
        final String name, detail;
        final double lat, lon;

        Hit(String name, String detail, double lat, double lon) {
            this.name = name;
            this.detail = detail;
            this.lat = lat;
            this.lon = lon;
        }

        /** "Trondheim, Norway": what the settings screen saves as the place's name. */
        String label() {
            int comma = detail.lastIndexOf(", ");
            String country = comma >= 0 ? detail.substring(comma + 2) : detail;
            return country.isEmpty() ? name : name + ", " + country;
        }
    }

    static List<Hit> search(String query, String language) throws IOException, JSONException {
        String url = "https://geocoding-api.open-meteo.com/v1/search?count=10&format=json&name="
                + URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
                + "&language=" + URLEncoder.encode(language, StandardCharsets.UTF_8.name());
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setRequestProperty("User-Agent", Met.AGENT);
            c.setConnectTimeout(10_000);
            c.setReadTimeout(15_000);
            if (c.getResponseCode() != 200) throw new IOException("the place search answered " + c.getResponseCode());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
            return parse(out.toString(StandardCharsets.UTF_8.name()));
        } finally {
            c.disconnect();
        }
    }

    static List<Hit> parse(String json) throws JSONException {
        List<Hit> hits = new ArrayList<>();
        JSONArray results = new JSONObject(json).optJSONArray("results");
        if (results == null) return hits;
        for (int i = 0; i < results.length(); i++) {
            JSONObject r = results.getJSONObject(i);
            if (!r.has("latitude") || !r.has("longitude")) continue;
            StringBuilder detail = new StringBuilder();
            for (String key : new String[]{"admin2", "admin1", "country"}) {
                String v = r.optString(key, "");
                if (v.isEmpty() || detail.indexOf(v) >= 0 || v.equals(r.optString("name"))) continue;
                if (detail.length() > 0) detail.append(", ");
                detail.append(v);
            }
            hits.add(new Hit(r.optString("name", "?"), detail.toString(),
                    r.getDouble("latitude"), r.getDouble("longitude")));
        }
        return hits;
    }
}
