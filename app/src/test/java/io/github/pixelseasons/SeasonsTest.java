package io.github.pixelseasons;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.Test;

public class SeasonsTest {
    private static final double LAT = 59.91, LON = 10.75; // Oslo

    @Test public void sunIsHighAtMidsummerNoonAndBelowAtMidwinterMidnight() {
        double summer = Sun.elevation(Instant.parse("2026-06-21T11:20:00Z"), LAT, LON);
        double winter = Sun.elevation(Instant.parse("2026-12-21T23:20:00Z"), LAT, LON);
        double winterNoon = Sun.elevation(Instant.parse("2026-12-21T11:20:00Z"), LAT, LON);
        assertTrue("midsummer noon " + summer, summer > 51 && summer < 56);
        assertTrue("midwinter midnight " + winter, winter < -45);
        assertTrue("midwinter noon " + winterNoon, winterNoon > 4.5 && winterNoon < 8.5);
    }

    @Test public void midsummerNightNeverGetsFullyDark() {
        double e = Sun.elevation(Instant.parse("2026-06-21T23:20:00Z"), LAT, LON);
        assertTrue("" + e, e > -9 && e < -4);
        assertTrue(Sun.daylight(e) > 0.2f);
    }

    @Test public void metSymbolsBecomeKindsAndIntensities() {
        assertEquals(Weather.Kind.CLEAR, Weather.fromSymbol("clearsky_night", 1).kind);
        assertEquals(Weather.Kind.PARTLY, Weather.fromSymbol("fair_day", 1).kind);
        assertEquals(Weather.Kind.RAIN, Weather.fromSymbol("lightrainshowers_polartwilight", 1).kind);
        assertEquals(0, Weather.fromSymbol("lightrainshowers_day", 1).intensity);
        assertEquals(2, Weather.fromSymbol("heavysnow", 1).intensity);
        assertEquals(Weather.Kind.SNOW, Weather.fromSymbol("heavysnowshowers_night", 1).kind);
        assertEquals(Weather.Kind.SLEET, Weather.fromSymbol("sleet", 1).kind);
        assertEquals(Weather.Kind.THUNDER, Weather.fromSymbol("heavyrainandthunder", 1).kind);
        assertEquals(Weather.Kind.FOG, Weather.fromSymbol("fog", 1).kind);
        assertEquals("LIGHT RAIN", Weather.fromSymbol("lightrain", 1).label());
    }

    @Test public void parsesTheFirstHourOfACompactForecast() throws Exception {
        String json = "{\"properties\":{\"timeseries\":[{\"time\":\"2026-12-07T20:00:00Z\",\"data\":{"
                + "\"instant\":{\"details\":{\"air_temperature\":1.4}},"
                + "\"next_1_hours\":{\"summary\":{\"symbol_code\":\"rain\"}},"
                + "\"next_6_hours\":{\"summary\":{\"symbol_code\":\"cloudy\"}}}}]}}";
        Weather w = Weather.parse(json);
        assertEquals(Weather.Kind.RAIN, w.kind);
        assertEquals(1.4, w.temp, 1e-9);
    }

    @Test public void theCalendar() {
        LocalDateTime eve = LocalDateTime.parse("2026-12-24T19:00");
        assertTrue(Occasion.christmas(eve));
        assertTrue(Occasion.christmasLights(LocalDateTime.parse("2027-01-05T12:00")));
        assertFalse(Occasion.christmasLights(LocalDateTime.parse("2027-01-07T12:00")));
        assertTrue(Occasion.newYear(LocalDateTime.parse("2026-12-31T23:59")));
        assertTrue(Occasion.newYear(LocalDateTime.parse("2027-01-01T01:30")));
        assertFalse(Occasion.newYear(LocalDateTime.parse("2026-12-31T12:00")));
        assertTrue(Occasion.halloween(LocalDateTime.parse("2026-10-31T20:00")));
        assertTrue(Occasion.flagDay(LocalDateTime.parse("2027-05-17T10:00")));
        assertEquals(Occasion.Season.WINTER, Occasion.season(LocalDateTime.parse("2026-11-20T10:00")));
        assertEquals(Occasion.Season.AUTUMN, Occasion.season(LocalDateTime.parse("2026-11-10T10:00")));
        assertEquals(Occasion.Season.SUMMER, Occasion.season(LocalDateTime.parse("2027-07-01T10:00")));
    }

    @Test public void placesAreCheckedAndRounded() {
        assertTrue(Place.valid(59.91, 10.75));
        assertFalse(Place.valid(91, 10));
        assertFalse(Place.valid(10, -181));
        assertFalse(Place.valid(Double.NaN, 10));
        assertEquals(63.4305, Place.round(63.430512), 1e-9);
        assertEquals(59.91, Place.parse("59,91"), 1e-9);
        assertEquals(-33.87, Place.parse(" -33.87 "), 1e-9);
        assertTrue(Double.isNaN(Place.parse("north")));
    }

    @Test public void geocodingResultsBecomePlaces() throws Exception {
        String json = "{\"results\":[{\"name\":\"Trondheim\",\"latitude\":63.43049,\"longitude\":10.39506,"
                + "\"country\":\"Norway\",\"admin1\":\"Trøndelag\",\"admin2\":\"Trondheim\"},"
                + "{\"name\":\"Nowhere\"}]}";
        java.util.List<Geocode.Hit> hits = Geocode.parse(json);
        assertEquals(1, hits.size());
        assertEquals("Trøndelag, Norway", hits.get(0).detail);
        assertEquals("Trondheim, Norway", hits.get(0).label());
        assertEquals(63.43049, hits.get(0).lat, 1e-9);
        assertEquals(0, Geocode.parse("{\"generationtime_ms\":0.5}").size());
    }

    @Test public void everyGlyphIsFiveBySeven() {
        for (char c : "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ:°-. ".toCharArray()) {
            int on = 0;
            for (int y = 0; y < PixelFont.H; y++) for (int x = 0; x < PixelFont.W; x++) if (PixelFont.on(c, x, y)) on++;
            assertTrue("glyph " + c, c == ' ' || on > 0);
        }
    }

    @Test public void theSceneDrawsEveryEventAtEveryHourWithoutThrowing() {
        Scene s = new Scene(LAT, LON);
        Weather[] ws = {Weather.fromSymbol("clearsky_night", -5), Weather.fromSymbol("heavysnow", -3),
                Weather.fromSymbol("rainandthunder", 8), Weather.fromSymbol("fog", 2)};
        String[] days = {"2026-12-24", "2026-12-31", "2026-10-30", "2027-05-17", "2027-07-10"};
        for (Scene.Event e : Scene.Event.values()) {
            s.force(e);
            for (String d : days)
                for (int h = 0; h < 24; h += 3) {
                    LocalDateTime t = LocalDateTime.parse(d + String.format("T%02d:00", h));
                    Instant i = t.atZone(java.time.ZoneId.of("Europe/Oslo")).toInstant();
                    for (Weather w : ws) for (int f = 0; f < 15; f++) s.render(t, i, w);
                }
        }
        assertEquals(0xFF000000, s.px[0] & 0xFF000000);
    }
}
