package io.github.pixelseasons;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Random;

/**
 * The whole picture, drawn into a 320x180 pixel buffer that the view scales up six times without smoothing: a red
 * house by a fjord with two people living their day, the light from the real sun, MET's weather falling on it, the
 * season and the special days from the calendar, and now and then something odd passing through.
 */
final class Scene {
    static final int W = 320, H = 180;
    final int[] px = new int[W * H];

    enum Event { SANTA, BATS, UFO, AURORA, MOOSE, SHOOTING_STAR, BALLOON, PLANE }

    private static final int FPS = 20;
    private static final int SKY_H = 110, HX = 172, HY = 150, DOOR_X = HX + 36, FEET_Y = 158;
    private static final int[][] BAYER = {{0, 8, 2, 10}, {12, 4, 14, 6}, {3, 11, 1, 9}, {15, 7, 13, 5}};
    private static final float[] SKY_E = {-18, -10, -4, 0, 6, 20};
    private static final int[] SKY_TOP = {0x070b1d, 0x0e1533, 0x1f2d63, 0x2f4f8f, 0x3f78c4, 0x3d86d6};
    private static final int[] SKY_BOT = {0x141c3a, 0x2a2f5e, 0x7a5a8c, 0xe59a6a, 0xf2c38c, 0x9fd0f2};

    private final Random rnd = new Random(1717);
    private final double lat, lon;
    private final int[] far = new int[W], near = new int[W], groundTop = new int[W];
    private final int[] starX = new int[90], starY = new int[90], starP = new int[90];
    private final float[] dropX = new float[260], dropY = new float[260];
    private final float[] cloudX = new float[9], cloudY = new float[9], cloudS = new float[9];
    private final float[] smokeX = new float[30], smokeY = new float[30];
    private final int[] smokeLife = new int[30];
    private final Person[] people = {new Person(0x2f6fb5, 0x5a3a22), new Person(0xc8443a, 0xe0c070)};
    // Fireworks: rockets rise, then burst into sparks.
    private final float[] rkX = new float[6], rkY = new float[6], rkTop = new float[6];
    private final int[] rkAge = new int[6], rkCol = new int[6];
    private final float[] spX = new float[200], spY = new float[200], spVX = new float[200], spVY = new float[200];
    private final int[] spLife = new int[200], spCol = new int[200];

    private long frame, nextRocket;
    private Event event;
    private long eventStart, nextEventAt = FPS * 25L, abductedUntil;
    private int eventDur, shootX, shootY;
    private String abducted = "";
    private Event forced;
    private String toast = "";
    private long toastUntil;
    private int flash, boltX;

    // Per-frame light.
    private float amb, warm, night, oc;
    private int skyBottom;

    Scene(double lat, double lon) {
        this.lat = lat;
        this.lon = lon;
        for (int x = 0; x < W; x++) {
            far[x] = (int) (80 + 9 * Math.sin(x * 0.029 + 0.6) + 6 * Math.sin(x * 0.071 + 2.1) + 3 * Math.sin(x * 0.19 + 1.3));
            near[x] = (int) (109 + 4 * Math.sin(x * 0.043 + 1) + 3 * Math.sin(x * 0.113 + 0.2) + 1.5 * Math.sin(x * 0.31));
            groundTop[x] = (int) (127 + 2 * Math.sin(x * 0.021 + 0.5));
        }
        for (int i = 0; i < starX.length; i++) {
            starX[i] = rnd.nextInt(W);
            starY[i] = rnd.nextInt(92);
            starP[i] = rnd.nextInt(400);
        }
        for (int i = 0; i < dropX.length; i++) { dropX[i] = rnd.nextFloat() * W; dropY[i] = rnd.nextFloat() * H; }
        for (int i = 0; i < cloudX.length; i++) {
            cloudX[i] = rnd.nextFloat() * (W + 80) - 40;
            cloudY[i] = 8 + rnd.nextFloat() * 50;
            cloudS[i] = 0.7f + rnd.nextFloat() * 0.8f;
        }
        people[1].x = DOOR_X + 4;
    }

    /** Debug and preview: start this event now, and again each time it ends. */
    void force(Event e) {
        forced = e;
        event = null;
        nextEventAt = frame + 2;
    }

    void say(String s) {
        toast = s;
        toastUntil = frame + FPS * 3;
    }

    void render(LocalDateTime t, Instant now, Weather w) {
        double elev = Sun.elevation(now, lat, lon);
        float day = Sun.daylight(elev);
        oc = w.overcast();
        amb = Math.max(0.40f, 0.42f + 0.58f * day - 0.12f * oc);
        warm = elev > -6 && elev < 12 ? (float) Math.max(0, 1 - Math.abs(elev - 2) / 8) * (1 - oc) : 0;
        night = 1 - day;
        Occasion.Season season = Occasion.season(t);
        boolean snow = Occasion.snowOnGround(t, w);

        schedule(t, elev, w, season);
        sky(elev);
        stars(elev);
        if (event == Event.AURORA) aurora();
        clouds(w);
        landscape(season, snow);
        if (event == Event.SANTA) santa();
        if (event == Event.BALLOON) balloon();
        if (event == Event.PLANE) plane();
        if (event == Event.SHOOTING_STAR) shootingStar();
        if (event == Event.BATS) bats();
        if (Occasion.newYear(t)) fireworks();
        trees(season, snow, Occasion.christmasLights(t), true);
        house(t, snow, elev, w);
        trees(season, snow, Occasion.christmasLights(t), false);
        yard(t, season, snow, elev);
        if (Occasion.flagDay(t)) flag();
        people(t, season, snow, elev, w);
        smoke(w, snow);
        if (event == Event.UFO) ufo(season, snow, elev);
        if (event == Event.MOOSE) moose();
        weather(w);
        hud(t, w);
        frame++;
    }

    // ---------------------------------------------------------------- events

    private void schedule(LocalDateTime t, double elev, Weather w, Occasion.Season season) {
        if (event != null && frame - eventStart >= eventDur) {
            event = null;
            nextEventAt = forced != null ? frame + FPS * 2 : frame + FPS * (40 + rnd.nextInt(80));
        }
        if (event != null || frame < nextEventAt) return;
        Event pick = forced;
        if (pick == null) {
            int[] weight = new int[Event.values().length];
            if (Occasion.christmas(t) && elev < 2) weight[Event.SANTA.ordinal()] = 6;
            if (Occasion.halloween(t) && elev < 3) weight[Event.BATS.ordinal()] = 6;
            weight[Event.UFO.ordinal()] = elev < -4 ? 2 : 1;
            if (season == Occasion.Season.WINTER && elev < -8 && oc < 0.5f) weight[Event.AURORA.ordinal()] = 4;
            if (elev > -8) weight[Event.MOOSE.ordinal()] = 2;
            if (elev < -8 && oc < 0.5f) weight[Event.SHOOTING_STAR.ordinal()] = 3;
            if ((season == Occasion.Season.SUMMER || season == Occasion.Season.SPRING) && elev > 8 && !w.wet())
                weight[Event.BALLOON.ordinal()] = 2;
            if (elev < -4) weight[Event.PLANE.ordinal()] = 2;
            int sum = 0;
            for (int v : weight) sum += v;
            int r = rnd.nextInt(Math.max(1, sum));
            for (Event e : Event.values()) {
                r -= weight[e.ordinal()];
                if (r < 0 && weight[e.ordinal()] > 0) { pick = e; break; }
            }
        }
        if (pick == null) { nextEventAt = frame + FPS * 30; return; }
        event = pick;
        eventStart = frame;
        switch (pick) {
            case SANTA: eventDur = 260; break;
            case BATS: eventDur = 240; break;
            case UFO: eventDur = 400; break;
            case AURORA: eventDur = 1400; break;
            case MOOSE: eventDur = 600; break;
            case SHOOTING_STAR: eventDur = 30; shootX = 150 + rnd.nextInt(150); shootY = 8 + rnd.nextInt(24); break;
            case BALLOON: eventDur = 1000; break;
            default: eventDur = 700; break;
        }
    }

    private float progress() {
        return Math.min(1f, (frame - eventStart) / (float) eventDur);
    }

    // ---------------------------------------------------------------- sky

    private int skyAt(double elev, float t) {
        int i = 0;
        while (i < SKY_E.length - 2 && elev > SKY_E[i + 1]) i++;
        float f = (float) Math.max(0, Math.min(1, (elev - SKY_E[i]) / (SKY_E[i + 1] - SKY_E[i])));
        int top = mix(SKY_TOP[i], SKY_TOP[i + 1], f), bot = mix(SKY_BOT[i], SKY_BOT[i + 1], f);
        int c = mix(top, bot, t * t);
        int lum = (int) (0.3 * r(c) + 0.59 * g(c) + 0.11 * b(c));
        int grey = rgb(lum * 0.92f, lum * 0.95f, lum * 1.02f + 6);
        return mix(c, grey, oc * 0.8f);
    }

    private void sky(double elev) {
        int bands = 14;
        int[] col = new int[bands + 1];
        for (int i = 0; i <= bands; i++) col[i] = skyAt(elev, i / (float) bands);
        skyBottom = col[bands];
        for (int y = 0; y < SKY_H; y++) {
            float p = y / (float) (SKY_H - 1) * bands;
            int band = Math.min(bands - 1, (int) p);
            float f = p - band;
            for (int x = 0; x < W; x++) {
                float th = (BAYER[y & 3][x & 3] + 0.5f) / 16f;
                px[y * W + x] = 0xFF000000 | (f > th ? col[band + 1] : col[band]);
            }
        }
    }

    private void stars(double elev) {
        float a = (float) Math.max(0, Math.min(1, (-elev - 6) / 6)) * (1 - oc);
        if (a > 0) {
            for (int i = 0; i < starX.length; i++) {
                long ph = (frame + starP[i]) % 400;
                if (ph < 6) continue;
                blend(starX[i], starY[i], 0xffffff, a * (i % 3 == 0 ? 1f : 0.55f));
            }
        }
        float moon = (float) Math.max(0, Math.min(1, (-elev + 1) / 6)) * (1 - oc * 0.85f);
        if (moon > 0) {
            disc(262, 26, 9, 0xfff6d8, moon * 0.12f);
            disc(262, 26, 6, 0xf4f1dc, moon);
            blend(260, 24, 0xd6d2b8, moon);
            blend(261, 24, 0xd6d2b8, moon);
            blend(264, 28, 0xd6d2b8, moon);
            blend(263, 27, 0xd6d2b8, moon * 0.6f);
        }
    }

    private void aurora() {
        float env = (float) Math.sin(Math.PI * progress());
        for (int x = 0; x < W; x++) {
            float base = (float) (14 + 7 * Math.sin(x * 0.031 + frame * 0.018) + 5 * Math.sin(x * 0.077 - frame * 0.011));
            float h = (float) (30 + 14 * Math.sin(x * 0.052 + frame * 0.015));
            float shimmer = (float) (0.6 + 0.4 * Math.sin(x * 0.21 + frame * 0.06));
            for (int y = (int) base; y < base + h && y < SKY_H; y++) {
                float k = (y - base) / h;
                int c = k < 0.25f ? mix(0x9a7cff, 0x58ffb0, k * 4) : 0x58ffb0;
                blend(x, y, c, env * 0.5f * (1 - k) * shimmer);
            }
        }
    }

    private void clouds(Weather w) {
        int n;
        switch (w.kind) {
            case CLEAR: n = 0; break;
            case PARTLY: n = 4; break;
            case FOG: n = 5; break;
            default: n = 9; break;
        }
        int c = lit(oc > 0.6f ? 0xaab1bd : 0xf4f6fa);
        for (int i = 0; i < n; i++) {
            cloudX[i] += 0.03f * (1 + i % 3);
            if (cloudX[i] > W + 40) cloudX[i] = -50;
            float s = cloudS[i];
            int cx = (int) cloudX[i], cy = (int) cloudY[i];
            ellipse(cx, cy, (int) (14 * s), (int) (5 * s), c, 0.92f);
            ellipse(cx - (int) (10 * s), cy + 2, (int) (9 * s), (int) (4 * s), c, 0.92f);
            ellipse(cx + (int) (11 * s), cy + 1, (int) (10 * s), (int) (4 * s), c, 0.92f);
            ellipse(cx + 2, cy - (int) (3 * s), (int) (8 * s), (int) (4 * s), mix(c, 0xffffff, 0.15f * amb), 0.92f);
        }
    }

    // ---------------------------------------------------------------- land

    private void landscape(Occasion.Season season, boolean snow) {
        int farC = mix(lit(0x56688e), skyBottom, 0.4f), farSnow = mix(lit(0xe8eef6), skyBottom, 0.25f);
        for (int x = 0; x < W; x++) {
            int cap = Math.max(0, 84 - far[x]) + (snow ? 4 : 1);
            for (int y = far[x]; y < 108; y++) set(x, y, y - far[x] < cap ? farSnow : farC);
        }
        int water = mix(lit(0x26405a), skyBottom, 0.35f), glint = mix(water, 0xffffff, 0.18f);
        for (int y = 104; y < 118; y++)
            for (int x = 0; x < W; x++)
                set(x, y, ((x * 7 + y * 13 + frame / 5) % 41 == 0) ? glint : water);
        int hill, dot;
        switch (season) {
            case WINTER: hill = 0xcfd9e6; dot = 0x2f453a; break;
            case AUTUMN: hill = 0x5a4a2a; dot = 0x8a5a26; break;
            case SPRING: hill = 0x3c5a34; dot = 0x557a40; break;
            default: hill = 0x2c4a32; dot = 0x3a5e3e; break;
        }
        if (snow) { hill = 0xcfd9e6; dot = 0x2f453a; }
        hill = lit(hill);
        dot = lit(dot);
        for (int x = 0; x < W; x++)
            for (int y = near[x]; y < 132; y++)
                set(x, y, ((((x * 73856093) ^ (y * 19349663)) & 15) == 0 && y > near[x] + 1) ? dot : hill);
        int g1, g2;
        if (snow) { g1 = 0xeef3f9; g2 = 0xd3dceb; }
        else if (season == Occasion.Season.SUMMER) { g1 = 0x4e8a3a; g2 = 0x5a9944; }
        else if (season == Occasion.Season.SPRING) { g1 = 0x66a04a; g2 = 0x74ad55; }
        else { g1 = 0x7c7a3a; g2 = 0x8a6a32; }
        g1 = lit(g1);
        g2 = lit(g2);
        for (int x = 0; x < W; x++)
            for (int y = groundTop[x]; y < H; y++)
                set(x, y, BAYER[y & 3][x & 3] < (y - groundTop[x]) / 4 ? g2 : g1);
        // Ground detail: tufts, flowers, leaves.
        Random d = new Random(99);
        for (int i = 0; i < 90; i++) {
            int x = d.nextInt(W), y = 132 + d.nextInt(46);
            int c;
            if (snow) c = d.nextInt(3) == 0 ? 0xffffff : 0xc4cfe0;
            else if (season == Occasion.Season.SUMMER) c = d.nextInt(5) == 0 ? new int[]{0xf2d34a, 0xffffff, 0xd8496a}[d.nextInt(3)] : 0x3f7430;
            else if (season == Occasion.Season.AUTUMN) c = new int[]{0xd8782a, 0xb8441e, 0xe8b23a}[d.nextInt(3)];
            else c = 0x4f8a3a;
            set(x, y, lit(c));
        }
        // The path from the door.
        int path = lit(snow ? 0xc5d0e0 : 0x9c8c6c);
        for (int y = HY; y < H; y++) {
            int half = 3 + (y - HY) / 4;
            for (int x = DOOR_X - half; x <= DOOR_X + half; x++) set(x, y, path);
        }
    }

    private void trees(Occasion.Season season, boolean snow, boolean lights, boolean back) {
        if (back) {
            spruce(18, 140, 22, snow, false);
            spruce(30, 142, 28, snow, false);
            spruce(44, 140, 18, snow, false);
            spruce(232, 146, 26, snow, false);
            spruce(246, 145, 18, snow, false);
            spruce(300, 143, 24, snow, false);
            birch(110, 152, 28, season, snow);
        } else {
            spruce(154, 154, 32, snow, lights);
            spruce(262, 156, 22, snow, false);
        }
    }

    private void spruce(int cx, int base, int h, boolean snow, boolean lights) {
        int dark = lit(0x1c3a28), edge = lit(0x2f5a3c), white = lit(0xeef3fa);
        set(cx, base, lit(0x4a3020));
        set(cx, base + 1, lit(0x4a3020));
        for (int i = 0; i < h; i++) {
            int y = base - h + i;
            int w = 1 + (int) (i * 0.34f) - (i % 4 == 3 ? 1 : 0);
            for (int x = cx - w; x <= cx + w; x++) {
                int c = x == cx - w ? edge : dark;
                if (snow && (i % 4 == 0 || (i % 4 == 1 && Math.abs(x - cx) == w))) c = white;
                set(x, y, c);
                if (lights && i > 3 && (x * 5 + i * 3) % 7 == 0 && Math.abs(x - cx) < w) {
                    int[] bulbs = {0xff3b3b, 0x48ff6a, 0x4aa8ff, 0xffd84a};
                    int k = (int) ((x + i + frame / 12) % 4);
                    set(x, y, mix(bulbs[k], 0xffffff, 0.1f));
                }
            }
        }
        if (lights) {
            set(cx, base - h - 1, 0xffe27a);
            blend(cx - 1, base - h - 1, 0xffe27a, 0.5f);
            blend(cx + 1, base - h - 1, 0xffe27a, 0.5f);
        }
    }

    private void birch(int cx, int base, int h, Occasion.Season season, boolean snow) {
        int bark = lit(0xe6e2d6), mark = lit(0x2a2a2a);
        for (int i = 0; i < h; i++) set(cx, base - i, i % 5 == 2 ? mark : bark);
        if (season == Occasion.Season.WINTER || snow) {
            int twig = lit(0x6a5a4a);
            for (int i = 0; i < 5; i++) {
                set(cx - 1 - i, base - h + 6 + i, twig);
                set(cx + 1 + i, base - h + 4 + i, twig);
            }
            return;
        }
        int leaf, leaf2;
        switch (season) {
            case AUTUMN: leaf = 0xe0a02a; leaf2 = 0xc8641e; break;
            case SPRING: leaf = 0x9ad060; leaf2 = 0x7ab848; break;
            default: leaf = 0x4e9a3e; leaf2 = 0x3c7e30; break;
        }
        int r = season == Occasion.Season.SPRING ? 6 : 8;
        for (int y = -r; y <= r; y++)
            for (int x = -r; x <= r; x++)
                if (x * x + y * y * 1.4 <= r * r && ((x * 3 + y * 5) & 7) != 0)
                    set(cx + x, base - h + 4 + y, lit((x + y) % 3 == 0 ? leaf2 : leaf));
    }

    private void house(LocalDateTime t, boolean snow, double elev, Weather w) {
        int wall = lit(0xa3302b), plank = lit(0x87261f), trim = lit(0xe9e4da);
        for (int y = HY - 22; y < HY; y++)
            for (int x = HX; x < HX + 48; x++)
                set(x, y, x == HX || x == HX + 47 ? trim : (x - HX) % 3 == 0 ? plank : wall);
        // Roof, with snow on it in winter.
        int slate = lit(0x3b3f4c), slate2 = lit(0x323642), snowC = lit(0xeaf0f7), snowS = lit(0xc9d4e4);
        for (int r = 0; r < 15; r++) {
            int y = HY - 23 - r;
            int half = (int) (27 * (1 - r / 15f));
            for (int x = HX + 24 - half; x <= HX + 23 + half; x++) {
                boolean edge = x == HX + 24 - half || x == HX + 23 + half;
                int c = edge ? lit(0x2a2e3a) : (r % 2 == 0 ? slate : slate2);
                if (snow && !edge && r > 0) c = x > HX + 24 ? snowS : snowC;
                set(x, y, c);
            }
        }
        // Chimney.
        int brick = lit(0x7a4038);
        for (int y = HY - 39; y < HY - 30; y++) for (int x = HX + 33; x < HX + 37; x++) set(x, y, brick);
        if (snow) for (int x = HX + 32; x < HX + 38; x++) set(x, HY - 40, snowC);
        // Windows: lit in the dark, from six in the morning until half past eleven.
        int minute = t.getHour() * 60 + t.getMinute();
        boolean lightsOn = elev < 2 && (minute >= 6 * 60 && minute < 23 * 60 + 30 || Occasion.newYear(t));
        window(HX + 6, HY - 17, lightsOn, 0, t);
        window(HX + 20, HY - 17, lightsOn, 1, t);
        // Door.
        int door = lit(0x4a2a1e);
        for (int y = HY - 13; y < HY; y++) for (int x = DOOR_X - 3; x < DOOR_X + 3; x++) set(x, y, door);
        set(DOOR_X + 1, HY - 7, lit(0xd8b04a));
        if (Occasion.christmasLights(t)) {
            int wreath = lit(0x2f6a3a);
            for (int i = -2; i <= 2; i++) { set(DOOR_X + i, HY - 12, wreath); set(DOOR_X + i, HY - 8, wreath); }
            for (int j = -1; j <= 1; j++) { set(DOOR_X - 2, HY - 10 + j, wreath); set(DOOR_X + 2, HY - 10 + j, wreath); }
            set(DOOR_X, HY - 8, 0xd83a3a);
            int[] bulbs = {0xff3b3b, 0x48ff6a, 0x4aa8ff, 0xffd84a};
            for (int i = 0, x = HX - 2; x < HX + 50; x += 3, i++) {
                int c = bulbs[(int) ((i + frame / 10) % 4)];
                set(x, HY - 22, c);
                if (night > 0.4f) blend(x, HY - 21, c, 0.35f * night);
            }
        }
        if (Occasion.halloween(t)) {
            pumpkin(HX + 29, HY - 1, night);
            pumpkin(HX + 43, HY - 1, night);
        }
    }

    private void window(int x0, int y0, boolean lit, int which, LocalDateTime t) {
        int frameC = lit(0xe9e4da);
        int glass = lit ? 0xffcf72 : lit(mix(skyBottom, 0x1c2433, 0.6f));
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 9; x++) {
                boolean f = x == 0 || x == 8 || y == 0 || y == 7 || x == 4 || y == 3;
                set(x0 + x, y0 + y, f ? frameC : (lit && y > 4 ? 0xf0b85a : glass));
            }
        if (lit) {
            // Someone inside, in the window that matches the hour.
            boolean inside = people[which].inside;
            if (inside && (t.getHour() + which) % 3 != 2) {
                int s = 0x6a4a32;
                set(x0 + 2, y0 + 4, s);
                set(x0 + 2, y0 + 5, s);
                set(x0 + 1, y0 + 6, s);
                set(x0 + 2, y0 + 6, s);
                set(x0 + 3, y0 + 6, s);
            }
            for (int i = 1; i < 4; i++) blend(x0 + 4, y0 + 8 + i, 0xffcf72, 0.25f / i * night);
            if (Occasion.christmasLights(t) && which == 0) {
                set(x0 + 6, y0 + 1, 0xfff2a8);
                set(x0 + 5, y0 + 2, 0xfff2a8);
                set(x0 + 6, y0 + 2, 0xffffff);
                set(x0 + 7, y0 + 2, 0xfff2a8);
            }
        }
    }

    private void pumpkin(int x, int base, float night) {
        int o = lit(0xe0701e), face = night > 0.4f ? (frame / 3 % 5 == 0 ? 0xffd040 : 0xffe680) : lit(0x3a1e0a);
        for (int y = 0; y < 4; y++) for (int i = -2; i <= 2; i++) if (!(y == 0 && Math.abs(i) == 2)) set(x + i, base - y, o);
        set(x, base - 4, lit(0x3a6a2a));
        set(x - 1, base - 2, face);
        set(x + 1, base - 2, face);
        set(x - 1, base - 1, face);
        set(x, base - 1, face);
        set(x + 1, base - 1, face);
    }

    private void yard(LocalDateTime t, Occasion.Season season, boolean snow, double elev) {
        boolean lifting = event == Event.UFO && progress() > 0.35f;
        boolean away = frame < abductedUntil;
        int m = t.getMonthValue();
        if (snow && (m == 12 || m <= 2) && !lifting && !(away && abducted.equals("snowman"))) snowman(128, 160);
        if (!snow && m >= 4 && m <= 10 && elev > -4) {
            sheep(70, 162, 0);
            if (!lifting && !(away && abducted.equals("sheep"))) sheep(86, 164, 1);
        }
    }

    private void snowman(int x, int base) {
        int s = lit(0xf4f7fb), sh = lit(0xcdd7e6);
        ballAt(x, base - 4, 4, s, sh);
        ballAt(x, base - 10, 3, s, sh);
        ballAt(x, base - 14, 2, s, sh);
        set(x - 1, base - 15, 0x1a1a1a);
        set(x + 1, base - 15, 0x1a1a1a);
        set(x + 2, base - 14, 0xf07a1e);
        set(x + 3, base - 14, 0xf07a1e);
        int hat = 0x202028;
        for (int i = -2; i <= 2; i++) set(x + i, base - 17, hat);
        for (int i = -1; i <= 1; i++) { set(x + i, base - 18, hat); set(x + i, base - 19, hat); }
    }

    private void ballAt(int cx, int cy, int r, int c, int shade) {
        for (int y = -r; y <= r; y++)
            for (int x = -r; x <= r; x++)
                if (x * x + y * y <= r * r + r) set(cx + x, cy + y, x > r / 2 ? shade : c);
    }

    private void sheep(int x, int base, int k) {
        int wool = lit(0xf0eee6), wool2 = lit(0xd8d4c8), face = lit(0x2a2420);
        for (int y = 0; y < 4; y++) for (int i = 0; i < 6; i++) set(x + i, base - 2 - y, (i + y) % 3 == 0 ? wool2 : wool);
        boolean down = ((frame / 40) + k) % 3 == 0;
        int hy = down ? base - 2 : base - 4;
        set(x - 1, hy, face);
        set(x - 2, hy, face);
        set(x - 1, hy - 1, face);
        set(x + 1, base - 1, face);
        set(x + 4, base - 1, face);
        set(x + 1, base, face);
        set(x + 4, base, face);
    }

    private void flag() {
        int pole = lit(0xe6e6e6);
        for (int y = 108; y < 150; y++) set(226, y, pole);
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 11; x++) {
                // Norway: red field, a white cross three pixels wide, a blue cross one pixel wide inside it.
                int c = 0xba0c2f;
                if ((x >= 3 && x <= 5) || (y >= 3 && y <= 5)) c = 0xffffff;
                if (x == 4 || y == 4) c = 0x00205b;
                int wave = (int) Math.round(Math.sin(x * 0.7 + frame * 0.15) * 0.7);
                set(227 + x, 108 + y + wave, lit(c));
            }
    }

    // ---------------------------------------------------------------- people

    private static final class Person {
        final int jacket, hair;
        float x = DOOR_X, target = DOOR_X;
        boolean inside = true, walking;
        int wait, action;

        Person(int jacket, int hair) {
            this.jacket = jacket;
            this.hair = hair;
        }
    }

    private void people(LocalDateTime t, Occasion.Season season, boolean snow, double elev, Weather w) {
        int h = t.getHour();
        boolean bonfire = season == Occasion.Season.SUMMER && h >= 20 && h < 23 && !w.wet();
        boolean outdoors = elev > -3 && h >= 9 && h < 20 && !(w.wet() && w.kind != Weather.Kind.SNOW)
                && !(w.kind == Weather.Kind.SNOW && w.intensity == 2);
        boolean midnight = Occasion.newYear(t) && (h == 23 && t.getMinute() >= 30 || h == 0);
        if (bonfire || midnight) {
            if (bonfire) fire(112, 162);
            for (int i = 0; i < 2; i++) {
                Person p = people[i];
                p.inside = false;
                p.x = i == 0 ? 104 : 120;
                drawPerson(p, bonfire, snow, bonfire && i == 1);
            }
            return;
        }
        for (int i = 0; i < 2; i++) {
            Person p = people[i];
            if (!outdoors) {
                if (!p.inside) {
                    p.target = DOOR_X;
                    p.action = 0;
                    if (step(p)) p.inside = true;
                }
            } else if (p.inside) {
                if (rnd.nextInt(FPS * 20) == 0) {
                    p.inside = false;
                    p.x = DOOR_X;
                    p.target = 96 + rnd.nextInt(200);
                    p.walking = true;
                }
            } else if (p.walking) {
                if (step(p)) {
                    p.walking = false;
                    p.wait = FPS * (6 + rnd.nextInt(18));
                    p.action = snow && rnd.nextInt(2) == 0 ? 1 : 0;
                }
            } else if (--p.wait <= 0) {
                p.action = 0;
                p.walking = true;
                p.target = rnd.nextInt(5) == 0 ? DOOR_X : 96 + rnd.nextInt(200);
                if (Math.abs(p.target - DOOR_X) < 1 && Math.abs(p.x - DOOR_X) < 1) p.inside = true;
            }
            if (!p.walking && !p.inside && Math.abs(p.x - DOOR_X) < 1 && p.target == DOOR_X) p.inside = true;
            if (!p.inside) drawPerson(p, false, snow, p.target < p.x);
        }
    }

    /** One walking step; true once the person is there. */
    private boolean step(Person p) {
        float d = p.target - p.x;
        if (Math.abs(d) <= 0.3f) { p.x = p.target; return true; }
        p.x += Math.signum(d) * 0.3f;
        return false;
    }

    private void drawPerson(Person p, boolean sitting, boolean winter, boolean left) {
        int x = Math.round(p.x), feet = FEET_Y;
        int skin = lit(0xf0c8a0), coat = lit(p.jacket), legs = lit(0x2a2a3a), hat = lit(winter ? p.jacket : p.hair);
        int top = sitting ? feet - 5 : feet - 7;
        set(x - 1, top, hat);
        set(x, top, hat);
        set(x + 1, top, hat);
        if (winter) set(x, top - 1, lit(0xffffff));
        set(x - 1, top + 1, left ? skin : hat);
        set(x, top + 1, skin);
        set(x + 1, top + 1, left ? hat : skin);
        for (int y = top + 2; y < top + 5; y++) for (int i = -1; i <= 1; i++) set(x + i, y, coat);
        if (sitting) {
            set(x + (left ? -2 : 2), feet - 1, legs);
            set(x + (left ? -1 : 1), feet - 1, legs);
            return;
        }
        boolean stride = p.walking && (frame / 5) % 2 == 0;
        set(x - 1, feet - 1, legs);
        set(x + 1, feet - 1, legs);
        set(stride ? x : x - 1, feet, legs);
        set(stride ? x + 1 : x + 1, feet, legs);
        if (p.action == 1) {
            // Shovelling snow, with a puff now and then.
            int dir = left ? -1 : 1;
            int lift = (frame / 8) % 2 == 0 ? 0 : 1;
            int steel = lit(0x8a8f99);
            set(x + 2 * dir, feet - 4 + lift, lit(0x6a4a2a));
            set(x + 3 * dir, feet - 3 + lift, lit(0x6a4a2a));
            set(x + 4 * dir, feet - 2 + lift, steel);
            set(x + 5 * dir, feet - 2 + lift, steel);
            if (lift == 1 && (frame % 16) < 6) {
                blend(x + 6 * dir, feet - 5 - (int) (frame % 16) / 2, 0xffffff, 0.9f);
                blend(x + 7 * dir, feet - 6 - (int) (frame % 16) / 2, 0xffffff, 0.7f);
            }
        }
    }

    private void fire(int x, int base) {
        int wood = lit(0x5a3a22);
        for (int i = -3; i <= 3; i++) set(x + i, base, wood);
        for (int i = 0; i < 9; i++) {
            int fx = x - 2 + (int) ((i * 37 + frame) % 5);
            int fy = base - 1 - (int) ((i * 13 + frame * 2) % 6);
            set(fx, fy, i % 3 == 0 ? 0xffe27a : 0xff8a2a);
        }
        for (int r = 1; r < 10; r++) {
            float a = 0.05f * night * (10 - r) / 10f;
            for (int i = -r; i <= r; i++) blend(x + i, base - 2, 0xff9a40, a);
        }
    }

    private void smoke(Weather w, boolean snow) {
        boolean cold = snow || (!Double.isNaN(w.temp) && w.temp < 10);
        if (cold && frame % 12 == 0) {
            for (int i = 0; i < smokeLife.length; i++)
                if (smokeLife[i] <= 0) {
                    smokeX[i] = HX + 34 + rnd.nextFloat() * 2;
                    smokeY[i] = HY - 41;
                    smokeLife[i] = 140;
                    break;
                }
        }
        int c = lit(0xb4b8c0);
        for (int i = 0; i < smokeLife.length; i++) {
            if (smokeLife[i] <= 0) continue;
            smokeLife[i]--;
            smokeX[i] += 0.12f + (float) Math.sin((frame + i * 20) * 0.05) * 0.08f;
            smokeY[i] -= 0.22f;
            float a = smokeLife[i] / 140f * 0.6f;
            int x = (int) smokeX[i], y = (int) smokeY[i];
            blend(x, y, c, a);
            if (smokeLife[i] < 90) { blend(x + 1, y, c, a * 0.8f); blend(x, y - 1, c, a * 0.6f); }
        }
    }

    // ---------------------------------------------------------------- sky events

    private void santa() {
        float t = progress();
        int x = (int) (340 - t * 420), y = (int) (70 - t * 6 + 3 * Math.sin(t * 14));
        int deer = lit(0x7a4a26), antler = lit(0xc8a070), red = 0xd2262d, gold = 0xe8c040;
        for (int k = 0; k < 3; k++) {
            int dx = x + k * 9, dy = y + (int) Math.round(Math.sin(frame * 0.3 + k) * 0.8);
            for (int i = 1; i < 7; i++) set(dx + i, dy, deer);
            for (int i = 1; i < 7; i++) set(dx + i, dy - 1, deer);
            set(dx, dy - 2, deer);
            set(dx + 1, dy - 2, deer);
            set(dx, dy - 3, antler);
            set(dx + 2, dy - 3, antler);
            set(dx - 1, dy - 2, k == 0 ? ((frame / 6) % 2 == 0 ? 0xff2020 : 0xff8080) : deer);
            boolean step = (frame / 4 + k) % 2 == 0;
            set(dx + (step ? 1 : 2), dy + 1, deer);
            set(dx + (step ? 6 : 5), dy + 1, deer);
        }
        int sx = x + 30;
        set(sx - 3, y - 1, lit(0x5a3a22));
        set(sx - 2, y, lit(0x5a3a22));
        for (int i = 0; i < 10; i++) { set(sx + i, y + 2, gold); }
        set(sx - 1, y + 1, gold);
        for (int yy = -1; yy < 2; yy++) for (int i = 1; i < 10; i++) set(sx + i, y + yy, red);
        set(sx + 5, y - 2, red);
        set(sx + 6, y - 2, red);
        set(sx + 5, y - 3, 0xf0c8a0);
        set(sx + 6, y - 3, 0xffffff);
        set(sx + 5, y - 4, red);
        set(sx + 6, y - 5, 0xffffff);
        set(sx + 8, y - 2, 0x7a5a2a);
        set(sx + 9, y - 2, 0x7a5a2a);
        for (int i = 0; i < 8; i++) {
            int tx = sx + 11 + i * 3 + (int) ((frame + i) % 3);
            blend(tx, y + (i % 3) - 1, 0xffe27a, 0.8f * (1 - i / 8f));
        }
    }

    private void bats() {
        float t = progress();
        for (int i = 0; i < 6; i++) {
            int x = (int) (330 + i * 22 - t * 420 * (1 + i * 0.05f));
            int y = (int) (26 + i * 8 + Math.sin(frame * 0.2 + i) * 4);
            int c = 0x6a5480;
            boolean up = ((frame / 3) + i) % 2 == 0;
            set(x, y, c);
            set(x + 1, y, c);
            set(x - 1, y + (up ? -1 : 1), c);
            set(x + 2, y + (up ? -1 : 1), c);
            set(x - 2, y + (up ? -2 : 1), c);
            set(x + 3, y + (up ? -2 : 1), c);
            set(x - 3, y + (up ? -3 : 2), c);
            set(x + 4, y + (up ? -3 : 2), c);
            set(x, y - 1, c);
            set(x + 1, y - 1, c);
        }
    }

    private void balloon() {
        float t = progress();
        int x = (int) (290 - t * 110), y = (int) (100 - t * 85);
        int[] stripes = {0xd83a3a, 0xf2c23a, 0xd83a3a, 0x3a7ad8, 0xd83a3a};
        for (int yy = -6; yy <= 5; yy++) {
            int half = (int) Math.round(Math.sqrt(Math.max(0, 36 - yy * yy * (yy > 0 ? 1.6 : 1))));
            for (int i = -half; i <= half; i++) set(x + i, y + yy, lit(stripes[Math.min(4, (i + 6) * 5 / 13)]));
        }
        set(x - 1, y + 7, lit(0x5a3a22));
        set(x + 1, y + 7, lit(0x5a3a22));
        for (int i = -1; i <= 1; i++) { set(x + i, y + 8, lit(0x8a5a2a)); set(x + i, y + 9, lit(0x8a5a2a)); }
    }

    private void plane() {
        float t = progress();
        int x = (int) (-6 + t * 340), y = 16 + (int) (t * 6);
        set(x, y, 0x8a8f99);
        set(x - 1, y, 0x6a6f79);
        if ((frame / 10) % 2 == 0) set(x - 2, y, 0xff3030);
        if ((frame / 10) % 3 == 0) set(x + 1, y, 0xffffff);
    }

    private void shootingStar() {
        float t = progress();
        int hx = (int) (shootX - t * 60), hy = (int) (shootY + t * 26);
        for (int i = 0; i < 12; i++) blend(hx + i * 2, hy - i, 0xffffff, (1 - i / 12f) * (1 - t * 0.5f));
    }

    private void ufo(Occasion.Season season, boolean snow, double elev) {
        float t = progress();
        boolean hasSnowman = snow && abducted.isEmpty() || (snow && frame >= abductedUntil);
        boolean hasSheep = !snow && elev > -4;
        String target = hasSnowman ? "snowman" : hasSheep ? "sheep" : "";
        int tx = target.equals("snowman") ? 128 : target.equals("sheep") ? 89 : 150;
        int ty = target.equals("snowman") ? 150 : 160;
        float ux, uy;
        if (t < 0.25f) { float k = t / 0.25f; ux = 340 - (340 - tx) * k; uy = 10 + 38 * k; }
        else if (t < 0.75f) { ux = tx; uy = 48 + (float) Math.sin(frame * 0.1) * 1.5f; }
        else { float k = (t - 0.75f) / 0.25f; ux = tx - k * 160; uy = 48 - k * 70; }
        if (t >= 0.25f && t < 0.75f) {
            float flick = 0.22f + 0.06f * (float) Math.sin(frame * 0.7);
            for (int y = (int) uy + 4; y < ty + 2; y++) {
                int half = 3 + (y - (int) uy) / 7;
                for (int x = tx - half; x <= tx + half; x++) blend(x, y, 0xa8ffb8, flick);
            }
            if (!target.isEmpty() && t > 0.35f) {
                float k = Math.min(1, (t - 0.35f) / 0.35f);
                int lift = (int) ((ty - uy - 6) * k);
                if (k < 1) {
                    if (target.equals("snowman")) snowmanLifted(tx, 160 - lift);
                    else sheep(tx - 3, 164 - lift, 1);
                }
                if (k >= 1 && !abducted.equals(target)) {
                    abducted = target;
                    abductedUntil = frame + FPS * 180;
                }
            }
        }
        int x = Math.round(ux), y = Math.round(uy);
        int dome = 0x9ae8f0, body = lit(0xb8c0c8), under = lit(0x6a707a);
        for (int i = -2; i <= 2; i++) set(x + i, y - 2, dome);
        for (int i = -3; i <= 3; i++) set(x + i, y - 1, dome);
        for (int i = -7; i <= 7; i++) set(x + i, y, body);
        for (int i = -8; i <= 8; i++) set(x + i, y + 1, (i + 8) % 4 == (frame / 4) % 4 ? 0xffe060 : body);
        for (int i = -6; i <= 6; i++) set(x + i, y + 2, body);
        for (int i = -3; i <= 3; i++) set(x + i, y + 3, under);
        if (frame >= abductedUntil) abducted = "";
    }

    private void snowmanLifted(int x, int base) {
        snowman(x, base);
    }

    private void moose() {
        float t = progress();
        int x = (int) (-18 + t * 356), base = 172;
        int c = lit(0x5a3a22), dark = lit(0x3a2414), antler = lit(0xb89a6a);
        for (int y = 0; y < 5; y++) for (int i = 0; i < 11; i++) set(x + i, base - 6 - y, i < 2 && y > 2 ? dark : c);
        for (int y = 0; y < 3; y++) set(x + 11, base - 9 - y, c);
        for (int i = 0; i < 4; i++) set(x + 11 + i, base - 11, c);
        set(x + 15, base - 10, dark);
        set(x + 14, base - 10, c);
        set(x + 11, base - 12, antler);
        set(x + 10, base - 13, antler);
        set(x + 12, base - 13, antler);
        set(x + 9, base - 14, antler);
        set(x + 13, base - 14, antler);
        boolean step = (frame / 6) % 2 == 0;
        int[] legsX = {1, 3, 8, 10};
        for (int k = 0; k < 4; k++) {
            int lx = x + legsX[k] + ((k % 2 == 0) == step ? 1 : 0);
            for (int y = 0; y < 6; y++) set(lx, base - y, dark);
        }
    }

    private void fireworks() {
        if (frame >= nextRocket) {
            nextRocket = frame + 10 + rnd.nextInt(30);
            for (int i = 0; i < rkAge.length; i++)
                if (rkAge[i] <= 0) {
                    rkX[i] = 30 + rnd.nextInt(260);
                    rkY[i] = 128;
                    rkTop[i] = 18 + rnd.nextInt(40);
                    rkAge[i] = 1;
                    rkCol[i] = new int[]{0xff4a4a, 0x4affa0, 0x4ab0ff, 0xffe24a, 0xff6ad8, 0xffffff}[rnd.nextInt(6)];
                    break;
                }
        }
        for (int i = 0; i < rkAge.length; i++) {
            if (rkAge[i] <= 0) continue;
            rkY[i] -= 2.4f;
            set((int) rkX[i], (int) rkY[i], 0xffe8b0);
            blend((int) rkX[i], (int) rkY[i] + 1, 0xffb060, 0.6f);
            if (rkY[i] <= rkTop[i]) {
                int made = 0;
                for (int s = 0; s < spLife.length && made < 30; s++)
                    if (spLife[s] <= 0) {
                        double a = made / 30.0 * Math.PI * 2;
                        float v = 0.7f + rnd.nextFloat() * 0.5f;
                        spX[s] = rkX[i];
                        spY[s] = rkY[i];
                        spVX[s] = (float) Math.cos(a) * v;
                        spVY[s] = (float) Math.sin(a) * v;
                        spLife[s] = 40 + rnd.nextInt(10);
                        spCol[s] = rkCol[i];
                        made++;
                    }
                rkAge[i] = 0;
            }
        }
        for (int s = 0; s < spLife.length; s++) {
            if (spLife[s] <= 0) continue;
            spLife[s]--;
            spX[s] += spVX[s];
            spY[s] += spVY[s];
            spVY[s] += 0.03f;
            spVX[s] *= 0.97f;
            blend((int) spX[s], (int) spY[s], spCol[s], Math.min(1f, spLife[s] / 25f));
        }
    }

    // ---------------------------------------------------------------- weather

    private void weather(Weather w) {
        int n = 0;
        boolean rain = false, snowing = false;
        switch (w.kind) {
            case RAIN: case THUNDER: rain = true; n = 70 + 70 * w.intensity; break;
            case SNOW: snowing = true; n = 60 + 60 * w.intensity; break;
            case SLEET: rain = true; snowing = true; n = 60 + 50 * w.intensity; break;
            default: break;
        }
        n = Math.min(n, dropX.length);
        int rainC = mix(lit(0xb4cdf0), 0xb4cdf0, 0.5f), flake = mix(lit(0xffffff), 0xffffff, 0.6f);
        for (int i = 0; i < n; i++) {
            boolean isSnow = snowing && (!rain || i % 2 == 0);
            if (isSnow) {
                dropY[i] += 0.3f + (i % 3) * 0.14f;
                dropX[i] += (float) Math.sin((frame + i * 13) * 0.03) * 0.25f;
            } else {
                dropY[i] += 3.2f;
                dropX[i] -= 0.7f;
            }
            if (dropY[i] >= H) { dropY[i] -= H; dropX[i] = rnd.nextFloat() * W; }
            if (dropX[i] < 0) dropX[i] += W;
            if (dropX[i] >= W) dropX[i] -= W;
            int x = (int) dropX[i], y = (int) dropY[i];
            if (isSnow) {
                blend(x, y, flake, 0.95f);
                if (i % 5 == 0) blend(x + 1, y, flake, 0.6f);
            } else {
                blend(x, y, rainC, 0.55f);
                blend(x + 1, y - 1, rainC, 0.4f);
                blend(x + 1, y - 2, rainC, 0.25f);
            }
        }
        if (w.kind == Weather.Kind.FOG || (w.kind == Weather.Kind.CLOUDY && w.intensity == 2)) {
            int fog = lit(0xc9ced6);
            int[] ys = {96, 118, 140};
            for (int b = 0; b < 3; b++)
                for (int dy = -12; dy <= 12; dy++)
                    for (int x = 0; x < W; x++) {
                        float a = 0.32f * (1 - Math.abs(dy) / 12f)
                                * (0.7f + 0.3f * (float) Math.sin(x * 0.04 + frame * 0.01 + b * 2));
                        blend(x, ys[b] + dy, fog, a);
                    }
        }
        if (w.kind == Weather.Kind.THUNDER) {
            if (flash <= 0 && rnd.nextInt(FPS * 25) == 0) { flash = 5; boltX = 40 + rnd.nextInt(240); }
            if (flash > 0) {
                if (flash > 2) {
                    int x = boltX;
                    for (int y = 4; y < 130; y++) {
                        if (y % 6 == 0) x += rnd.nextInt(5) - 2;
                        set(x, y, 0xffffff);
                    }
                }
                float a = flash * 0.08f;
                for (int i = 0; i < px.length; i++) px[i] = 0xFF000000 | mix(px[i] & 0xFFFFFF, 0xffffff, a);
                flash--;
            }
        }
    }

    // ---------------------------------------------------------------- text

    private void hud(LocalDateTime t, Weather w) {
        int dx = (int) ((t.getMinute() / 5) % 4), dy = (int) ((t.getMinute() / 7) % 3);
        int ink = 0xf6f2e6, shadow = 0x0a0d18;
        String clock = String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute());
        text(clock, 10 + dx, 8 + dy, 3, ink, shadow);
        String date = t.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + t.getDayOfMonth()
                + " " + t.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
        text(date.toUpperCase(Locale.ROOT), 10 + dx, 34 + dy, 1, ink, shadow);
        if (!Double.isNaN(w.temp)) {
            String line = Math.round(w.temp) + "° " + w.label();
            text(line, 10 + dx, 45 + dy, 1, 0xbfe0ff, shadow);
        }
        if (frame < toastUntil && !toast.isEmpty()) {
            int tw = PixelFont.width(toast, 1);
            text(toast, W - tw - 8, H - 14, 1, 0xffe27a, shadow);
        }
    }

    private void text(String s, int x, int y, int scale, int ink, int shadow) {
        for (int pass = 0; pass < 2; pass++) {
            int c = pass == 0 ? shadow : ink, off = pass == 0 ? Math.max(1, scale / 2) : 0;
            int cx = x + off;
            for (int k = 0; k < s.length(); k++) {
                char ch = s.charAt(k);
                for (int gy = 0; gy < PixelFont.H; gy++)
                    for (int gx = 0; gx < PixelFont.W; gx++)
                        if (PixelFont.on(ch, gx, gy))
                            for (int sy = 0; sy < scale; sy++)
                                for (int sx = 0; sx < scale; sx++) {
                                    if (pass == 0) blend(cx + gx * scale + sx, y + off + gy * scale + sy, c, 0.75f);
                                    else set(cx + gx * scale + sx, y + gy * scale + sy, c);
                                }
                cx += (PixelFont.W + 1) * scale;
            }
        }
    }

    // ---------------------------------------------------------------- pixels

    private void set(int x, int y, int c) {
        if (x >= 0 && x < W && y >= 0 && y < H) px[y * W + x] = 0xFF000000 | c;
    }

    private void blend(int x, int y, int c, float a) {
        if (a <= 0 || x < 0 || x >= W || y < 0 || y >= H) return;
        int i = y * W + x;
        px[i] = 0xFF000000 | mix(px[i] & 0xFFFFFF, c, Math.min(1f, a));
    }

    private void disc(int cx, int cy, int r, int c, float a) {
        for (int y = -r; y <= r; y++) for (int x = -r; x <= r; x++) if (x * x + y * y <= r * r) blend(cx + x, cy + y, c, a);
    }

    private void ellipse(int cx, int cy, int rx, int ry, int c, float a) {
        if (rx <= 0 || ry <= 0) return;
        for (int y = -ry; y <= ry; y++)
            for (int x = -rx; x <= rx; x++)
                if ((x * x) / (float) (rx * rx) + (y * y) / (float) (ry * ry) <= 1) blend(cx + x, cy + y, c, a);
    }

    /** A colour under the scene's light: darker and bluer at night, warmer at golden hour. */
    private int lit(int c) {
        float rr = r(c) * amb, gg = g(c) * amb, bb = b(c) * amb;
        rr += r(c) * warm * 0.22f;
        gg += g(c) * warm * 0.04f;
        bb -= b(c) * warm * 0.12f;
        rr *= 1 - 0.18f * night;
        gg *= 1 - 0.06f * night;
        bb += 22 * night;
        return rgb(rr, gg, bb);
    }

    static int mix(int a, int b, float t) {
        return rgb(r(a) + (r(b) - r(a)) * t, g(a) + (g(b) - g(a)) * t, b(a) + (b(b) - b(a)) * t);
    }

    private static int r(int c) { return (c >> 16) & 255; }
    private static int g(int c) { return (c >> 8) & 255; }
    private static int b(int c) { return c & 255; }

    private static int rgb(float r, float g, float b) {
        int ri = (int) Math.max(0, Math.min(255, r)), gi = (int) Math.max(0, Math.min(255, g)), bi = (int) Math.max(0, Math.min(255, b));
        return (ri << 16) | (gi << 8) | bi;
    }
}
