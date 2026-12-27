package tw.worldclockflip.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.provider.AlarmClock;
import android.util.TypedValue;
import android.widget.RemoteViews;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public class WidgetProvider extends AppWidgetProvider {
    public static final String ACTION_TICK = "tw.worldclockflip.app.TICK";
    public static final String ACTION_REFRESH = "tw.worldclockflip.app.REFRESH";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("EEE dd MMM", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_SHORT =
            DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH);
    /** Weather is fetched at most every 6 hours (exceptions fetch at once). */
    static final long FETCH_INTERVAL_MS = 6 * 3600 * 1000L;
    /** A failed fetch retries after ~15 minutes instead of waiting 6 hours. */
    static final long FETCH_RETRY_MS = 15 * 60 * 1000L;
    private static final AtomicBoolean FETCHING = new AtomicBoolean(false);
    private static final AtomicBoolean FETCH_PENDING = new AtomicBoolean(false);

    /**
     * Three-layer sky system.
     * Layer 1: sky phase from the city's sunrise/sunset (gradient base,
     * sun dot travelling across the card top, moon+stars at night).
     * Layer 2: weather texture decor overlay (rain streaks, snow dots,
     * fog bands, lightning, rainbow, aurora, ...), faint, top-right.
     * Layer 3: temperature mood (frost at <=0C, heat glow at >=32C).
     * Strong weather pulls the base gradient toward the weather colour
     * (dawn+rain, golden+snow, night+storm, noon+heat, dusk+fog);
     * the Taiwan home card keeps its warm identity in every phase and
     * only takes the decor. Ink/icon darkness follows the base colour.
     */
    enum Phase {
        DAWN(R.drawable.bg_card_dawn, false),
        MORNING(R.drawable.bg_card_morning, false),
        NOON(R.drawable.bg_card_noon, false),
        AFTERNOON(R.drawable.bg_card_afternoon, false),
        GOLDEN(R.drawable.bg_card_golden, false),
        DUSK(R.drawable.bg_card_dusk, true),
        NIGHT(R.drawable.bg_card_night, true),
        DEEP_NIGHT(R.drawable.bg_card_deepnight, true);
        final int bg; final boolean dark;
        Phase(int bg, boolean dark) { this.bg = bg; this.dark = dark; }
        boolean isDayPhase() { return ordinal() <= GOLDEN.ordinal(); }
    }

    static class Sky {
        int bg; boolean dark; int decor; boolean showSun; double sunFrac;
        Sky(int bg, boolean dark, int decor, boolean showSun, double sunFrac) {
            this.bg = bg; this.dark = dark; this.decor = decor;
            this.showSun = showSun; this.sunFrac = sunFrac;
        }
    }

    private static int minutesOf(String hhmm) {
        try {
            return Integer.parseInt(hhmm.substring(0, 2)) * 60
                    + Integer.parseInt(hhmm.substring(3, 5));
        } catch (Exception e) { return -1; }
    }

    /**
     * Phase from cached sunrise/sunset so colours flip on the minute
     * tick without waiting for the 6-hour fetch. DAWN = sunrise +-45m,
     * GOLDEN = last hour before sunset, DUSK = sunset..+45m,
     * DEEP_NIGHT = 00:30-04:30 (dawn window wins), day phases split by
     * sun progress. fracOut[0] = sun progress 0..1 across the day.
     */
    static Phase phaseNow(SharedPreferences p, String prefix, ZoneId zone,
                          double[] fracOut) {
        ZonedDateTime z = ZonedDateTime.now(zone);
        int now = z.getHour() * 60 + z.getMinute();
        int rise = minutesOf(p.getString(prefix + "_sunrise", ""));
        int set = minutesOf(p.getString(prefix + "_sunset", ""));
        return phaseAt(now, rise, set, fracOut);
    }

    static Phase phaseAt(int now, int rise, int set, double[] fracOut) {
        if (rise >= 0 && set > rise) {
            double f = (now - rise) / (double) (set - rise);
            fracOut[0] = Math.max(0, Math.min(1, f));
            if (now >= rise - 45 && now <= rise + 45) return Phase.DAWN;
            if (now >= set - 60 && now < set) return Phase.GOLDEN;
            if (now >= set && now <= set + 45) return Phase.DUSK;
            if (now > rise + 45 && now < set - 60) {
                if (f < 0.38) return Phase.MORNING;
                if (f < 0.62) return Phase.NOON;
                return Phase.AFTERNOON;
            }
            if (now >= 30 && now <= 270) return Phase.DEEP_NIGHT;
            return Phase.NIGHT;
        }
        int h = now / 60;
        fracOut[0] = Math.max(0, Math.min(1, (now - 360) / 720.0));
        if (h >= 0 && (now >= 30 && now <= 270)) return Phase.DEEP_NIGHT;
        if (h < 5) return Phase.NIGHT;
        if (h < 7) return Phase.DAWN;
        if (h < 11) return Phase.MORNING;
        if (h < 14) return Phase.NOON;
        if (h < 17) return Phase.AFTERNOON;
        if (h < 18) return Phase.GOLDEN;
        if (h < 19) return Phase.DUSK;
        return Phase.NIGHT;
    }

    static boolean isDayNow(SharedPreferences p, String prefix, ZoneId zone) {
        return phaseNow(p, prefix, zone, new double[1]).isDayPhase();
    }

    /** Combine phase + weather code + temperature/wind/precip into a Sky. */
    static Sky skyFor(int code, Phase phase, boolean home, int temp,
                      float wind, float gust, float precip, int rainProb,
                      double lat, double sunFrac) {
        boolean day = phase.isDayPhase();
        boolean nightish = phase == Phase.DUSK || phase == Phase.NIGHT
                || phase == Phase.DEEP_NIGHT;
        boolean storm = code >= 95;
        boolean hail = code == 96 || code == 99;
        boolean snow = (code >= 71 && code <= 77) || code == 85 || code == 86;
        boolean drizzle = code >= 51 && code <= 57;
        boolean rain = (code >= 61 && code <= 67) || (code >= 80 && code <= 82);
        boolean fog = code == 45 || code == 48;
        boolean rainbow = day && code >= 80 && code <= 82;
        boolean heavyRain = !rainbow && rain
                && (code == 65 || code == 82 || precip >= 2.5f);
        boolean aurora = Math.abs(lat) >= 55 && !day && code <= 2;
        boolean frost = temp <= 0 && code <= 2;
        boolean heat = temp >= 32 && code <= 2;
        boolean windy = (wind >= 30 || gust >= 50) && code <= 3
                && !frost && !heat;

        int bg; boolean dark;
        if (home) { // warm identity wins; decor still shows the weather
            if (phase == Phase.DAWN) { bg = R.drawable.bg_card_home_dawn; dark = false; }
            else if (phase == Phase.GOLDEN) { bg = R.drawable.bg_card_home_golden; dark = false; }
            else if (nightish) { bg = R.drawable.bg_card_home_night; dark = true; }
            else { bg = R.drawable.bg_card_home; dark = false; }
        } else if (aurora) { bg = R.drawable.bg_card_aurora; dark = true; }
        else if (storm) {
            bg = nightish ? R.drawable.bg_card_nightstorm : R.drawable.bg_card_storm;
            dark = true;
        } else if (hail) {
            bg = nightish ? R.drawable.bg_card_snow_night : R.drawable.bg_card_hail;
            dark = nightish;
        } else if (snow) {
            if (phase == Phase.GOLDEN || phase == Phase.DAWN) {
                bg = R.drawable.bg_card_goldensnow; dark = false;
            } else if (nightish) { bg = R.drawable.bg_card_snow_night; dark = true; }
            else { bg = R.drawable.bg_card_snow; dark = false; }
        } else if (heavyRain) { bg = R.drawable.bg_card_heavyrain; dark = true; }
        else if (rain && !rainbow) {
            if (phase == Phase.DAWN) { bg = R.drawable.bg_card_dawnrain; dark = false; }
            else if (nightish) { bg = R.drawable.bg_card_rain_night; dark = true; }
            else { bg = R.drawable.bg_card_rain; dark = true; }
        } else if (drizzle) {
            if (nightish) { bg = R.drawable.bg_card_rain_night; dark = true; }
            else { bg = R.drawable.bg_card_drizzle; dark = false; }
        } else if (fog) {
            if (nightish) { bg = R.drawable.bg_card_duskfog; dark = true; }
            else { bg = R.drawable.bg_card_fog; dark = false; }
        } else if (rainbow) { bg = R.drawable.bg_card_rainbow; dark = false; }
        else if (heat) {
            bg = phase == Phase.NOON ? R.drawable.bg_card_noonheat
                    : R.drawable.bg_card_heat;
            dark = false;
        } else if (frost && day) { bg = R.drawable.bg_card_frost; dark = false; }
        else if (windy && day) { bg = R.drawable.bg_card_windy; dark = false; }
        else if (code == 3 && day && phase != Phase.DAWN && phase != Phase.GOLDEN) {
            bg = R.drawable.bg_card_cloudy; dark = false;
        } else { bg = phase.bg; dark = phase.dark; }

        int decor;
        if (aurora) decor = R.drawable.decor_aurora;
        else if (hail) decor = R.drawable.decor_hail;
        else if (storm) decor = R.drawable.decor_storm;
        else if (snow) decor = R.drawable.decor_snow;
        else if (heavyRain) decor = R.drawable.decor_rain_heavy;
        else if (rainbow) decor = R.drawable.decor_rainbow;
        else if (rain) decor = (precip >= 1f || rainProb >= 75)
                ? R.drawable.decor_rain_heavy
                : (precip >= 0 && precip < 0.2f && rainProb >= 0 && rainProb < 40)
                        ? R.drawable.decor_rain_light : R.drawable.decor_rain;
        else if (drizzle) decor = R.drawable.decor_drizzle;
        else if (fog) decor = R.drawable.decor_fog;
        else if (frost) decor = R.drawable.decor_frost;
        else if (heat) decor = R.drawable.decor_heat;
        else if (windy) decor = R.drawable.decor_wind;
        else if (code == 2 || code == 3) decor = R.drawable.decor_clouds;
        else if (phase == Phase.DEEP_NIGHT) decor = R.drawable.decor_stars_dense;
        else if (phase == Phase.NIGHT || phase == Phase.DUSK)
            decor = R.drawable.decor_moon_stars;
        else decor = 0;

        boolean showSun = day && !storm && !hail && !snow && !fog
                && !heavyRain && !(rain && !rainbow);
        return new Sky(bg, dark, decor, showSun, sunFrac);
    }

    /**
     * Abroad = show the extra Taiwan card (3 cards); in Taiwan = 2 cards.
     * Precedence: a fresh reverse-geocoded country from real device
     * location wins (so Kuala Lumpur/Singapore at UTC+8 still count as
     * abroad, and a manually changed timezone inside Taiwan stays
     * 2 cards). Without fresh location country, fall back to timezone
     * offset != UTC+8.
     */
    public static boolean abroad(Context ctx) {
        SharedPreferences p = Store.prefs(ctx);
        String code = p.getString("local_country_code", "");
        long at = p.getLong("local_country_at", 0);
        boolean fresh = !code.isEmpty()
                && System.currentTimeMillis() - at < 12 * 3600 * 1000L;
        if (fresh) return !"TW".equalsIgnoreCase(code);
        return ZoneId.systemDefault().getRules()
                .getOffset(Instant.now()).getTotalSeconds() != 8 * 3600;
    }

    public static void requestUpdate(Context ctx, boolean fetch) {
        Intent i = new Intent(ctx, WidgetProvider.class);
        i.setAction(fetch ? ACTION_REFRESH : ACTION_TICK);
        ctx.sendBroadcast(i);
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        // Draw synchronously from cache/defaults first so the widget is
        // never blank while the network fetch runs.
        renderAll(ctx);
        scheduleTick(ctx);
        if (fetchDue(ctx)) fetchAndRender(ctx);
    }

    /** Launcher resized the widget: re-render at the new size tier. */
    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr,
                                          int id, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(ctx, mgr, id, newOptions);
        try {
            mgr.updateAppWidget(id, build(ctx, id));
        } catch (Exception ignored) {}
        scheduleTick(ctx);
    }

    /** Due when 6 hours passed since the last successful fetch (or never). */
    private boolean fetchDue(Context ctx) {
        SharedPreferences p = Store.prefs(ctx);
        long last = p.getLong("last_fetch", 0);
        return System.currentTimeMillis() - last > FETCH_INTERVAL_MS
                || !p.contains("local_sunrise") || !p.contains("slot1_wind");
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String a = intent.getAction();
        if (AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(a)) {
            // Let super dispatch to onUpdate only; handling it again below
            // would call goAsync() twice for one broadcast and crash.
            super.onReceive(ctx, intent);
            return;
        }
        super.onReceive(ctx, intent);
        if (a == null) return;
        renderAll(ctx);
        scheduleTick(ctx);
        if (ACTION_REFRESH.equals(a) || fetchDue(ctx)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a)
                || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            fetchAndRender(ctx);
        }
    }

    private void scheduleTick(Context ctx) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            Intent i = new Intent(ctx, WidgetProvider.class).setAction(ACTION_TICK);
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 99, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long next = (System.currentTimeMillis() / 60000L + 1) * 60000L + 500;
            am.setAndAllowWhileIdle(AlarmManager.RTC, next, pi);
        } catch (Exception ignored) {}
    }

    private void fetchAndRender(final Context ctx) {
        if (!FETCHING.compareAndSet(false, true)) {
            // e.g. city changed mid-fetch: run once more when it finishes
            FETCH_PENDING.set(true);
            return;
        }
        PendingResult tmp;
        try {
            tmp = goAsync();
        } catch (Exception e) {
            tmp = null;
        }
        final PendingResult result = tmp;
        new Thread(() -> {
            try {
                double[] local = Net.localCoords(ctx);
                boolean real = Store.prefs(ctx).getBoolean("local_real", false);
                String[] place = real ? Net.reverseName(ctx, local[0], local[1]) : null;
                if (place != null) {
                    Store.prefs(ctx).edit()
                            .putString("local_place", place[0])
                            .putString("local_country", place[1])
                            .putString("local_country_code",
                                    place.length > 2 ? place[2] : "")
                            .putLong("local_country_at",
                                    System.currentTimeMillis()).apply();
                } else if (!real) {
                    // No real location: don't let a fallback (Kaohsiung)
                    // pin the widget to Taiwan mode while abroad.
                    Store.prefs(ctx).edit()
                            .remove("local_country_code").apply();
                }
                boolean ok = Net.fetchWeather(ctx, "local", local[0], local[1]);
                Store.City c1 = Store.slot(ctx, 1);
                Store.City c2 = Store.slot(ctx, 2);
                ok &= Net.fetchWeather(ctx, "slot1", c1.lat, c1.lon);
                ok &= Net.fetchWeather(ctx, "slot2", c2.lat, c2.lon);
                ok &= Net.fetchWeather(ctx, "home",
                        Store.KAOHSIUNG.lat, Store.KAOHSIUNG.lon);
                long now = System.currentTimeMillis();
                // Only a fully successful fetch earns the 6-hour rest;
                // on failure, backdate so the tick retries in ~15 minutes.
                Store.prefs(ctx).edit().putLong("last_fetch",
                        ok ? now : now - FETCH_INTERVAL_MS + FETCH_RETRY_MS).apply();
            } catch (Exception ignored) {
                long now = System.currentTimeMillis();
                Store.prefs(ctx).edit().putLong("last_fetch",
                        now - FETCH_INTERVAL_MS + FETCH_RETRY_MS).apply();
            } finally {
                FETCHING.set(false);
                renderAll(ctx);
                if (FETCH_PENDING.getAndSet(false)) fetchAndRender(ctx);
                if (result != null) {
                    try { result.finish(); } catch (Exception ignored) {}
                }
            }
        }).start();
    }

    private void renderAll(Context ctx) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, WidgetProvider.class));
            for (int id : ids) {
                try {
                    mgr.updateAppWidget(id, build(ctx, id));
                } catch (Exception e) {
                    try {
                        RemoteViews fb = new RemoteViews(ctx.getPackageName(),
                                R.layout.widget_fallback);
                        fb.setTextViewText(R.id.fallback_text,
                                "Tap to open");
                        Intent open = new Intent(ctx, MainActivity.class);
                        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        fb.setOnClickPendingIntent(R.id.fallback_text,
                                PendingIntent.getActivity(ctx, 60, open,
                                        PendingIntent.FLAG_UPDATE_CURRENT
                                                | PendingIntent.FLAG_IMMUTABLE));
                        mgr.updateAppWidget(id, fb);
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {}
    }

    private PendingIntent pickerPI(Context ctx, int slot) {
        Intent i = new Intent(ctx, PickerActivity.class);
        i.putExtra("slot", slot);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(ctx, slot, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private RemoteViews build(Context ctx, int widgetId) {
        boolean abroad = abroad(ctx);
        RemoteViews rv = new RemoteViews(ctx.getPackageName(),
                abroad ? R.layout.widget_3 : R.layout.widget_2);
        SharedPreferences p = Store.prefs(ctx);
        ZonedDateTime now = ZonedDateTime.now();

        String place = p.getString("local_place", "Kaohsiung");
        String country = p.getString("local_country", "Taiwan");
        String placeText = (place + "  ·  " + country).toUpperCase(Locale.ENGLISH);
        rv.setTextViewText(R.id.local_place, placeText);
        float placeSp = placeText.length() > 30 ? 8f
                : placeText.length() > 22 ? 9f
                : placeText.length() > 16 ? 10f : 11f;
        rv.setTextViewTextSize(R.id.local_place, TypedValue.COMPLEX_UNIT_SP, placeSp);
        rv.setTextViewText(R.id.local_date, DATE.format(now).toUpperCase(Locale.ENGLISH));
        rv.setTextViewText(R.id.flip_h, String.format(Locale.US, "%02d", now.getHour()));
        rv.setTextViewText(R.id.flip_m, String.format(Locale.US, "%02d", now.getMinute()));
        rv.setTextViewText(R.id.local_temp, p.getString("local_temp", "--") + "°");
        rv.setTextViewText(R.id.local_cond,
                p.getString("local_cond", "—").toUpperCase(Locale.ENGLISH));
        rv.setTextViewText(R.id.local_lo, p.getString("local_lo", "--") + "°");
        rv.setTextViewText(R.id.local_hi, p.getString("local_hi", "--") + "°");
        rv.setImageViewResource(R.id.local_wicon,
                Net.weatherIcon(p.getInt("local_code", 2),
                        isDayNow(p, "local", ZoneId.systemDefault())));
        rv.setTextViewText(R.id.chip_feels, "FEELS " + p.getString("local_feels", "--") + "°");
        rv.setTextViewText(R.id.chip_rain, "RAIN " + p.getString("local_rain", "--") + "%");
        rv.setTextViewText(R.id.chip_sunset, "SUNSET " + p.getString("local_sunset", "--:--"));

        // Tap flip clock -> Google Clock alarms tab
        Intent alarm = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
        alarm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent alarmPI = PendingIntent.getActivity(ctx, 50, alarm,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.flip_area, alarmPI);

        int cards = abroad ? 3 : 2;
        // Responsive tiers from the launcher's real size. Portrait width
        // is MIN_WIDTH and portrait height is MAX_HEIGHT (the min/max
        // pair swaps with orientation); fall back to the other value.
        int widgetW = 330, widgetH = 400;
        try {
            Bundle opt = AppWidgetManager.getInstance(ctx)
                    .getAppWidgetOptions(widgetId);
            int minW = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            int maxW = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
            int minH = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
            int maxH = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (minW > 0) widgetW = minW; else if (maxW > 0) widgetW = maxW;
            if (maxH > 0) widgetH = maxH; else if (minH > 0) widgetH = minH;
        } catch (Exception ignored) {}
        // 0 compact (short), 1 normal 4x4, 2 tall. Font-scale guard:
        // system font enlargement shrinks our sizes a little instead of
        // clipping digits/degree signs.
        int tier = widgetH < 310 ? 0 : widgetH > 460 ? 2 : 1;
        float fontScale = ctx.getResources().getConfiguration().fontScale;
        float fs = fontScale > 1.15f ? (float) (1.0 / Math.sqrt(fontScale)) : 1f;
        float scale = (tier == 0 ? 0.86f : tier == 2 ? 1.10f : 1f) * fs;
        if (widgetW < 300) scale *= 0.92f;
        applyResponsive(ctx, rv, tier, scale, cards);
        int cardW = Math.max(70, (widgetW - 20 - (cards - 1) * 8) / cards);
        if (abroad) {
            fillCard(ctx, rv, 1, Store.KAOHSIUNG, "home", true, true, cardW, scale);
            fillCard(ctx, rv, 2, Store.slot(ctx, 1), "slot1", false, true, cardW, scale);
            fillCard(ctx, rv, 3, Store.slot(ctx, 2), "slot2", false, true, cardW, scale);
            rv.setOnClickPendingIntent(R.id.card2, pickerPI(ctx, 1));
            rv.setOnClickPendingIntent(R.id.card3, pickerPI(ctx, 2));
        } else {
            fillCard(ctx, rv, 1, Store.slot(ctx, 1), "slot1", false, false, cardW, scale);
            fillCard(ctx, rv, 2, Store.slot(ctx, 2), "slot2", false, false, cardW, scale);
            rv.setOnClickPendingIntent(R.id.card1, pickerPI(ctx, 1));
            rv.setOnClickPendingIntent(R.id.card2, pickerPI(ctx, 2));
        }
        return rv;
    }

    private int id(String name) {
        try {
            return R.id.class.getField(name).getInt(null);
        } catch (Exception e) {
            return 0;
        }
    }

    /** Size-tier adjustments within RemoteViews limits. Colours are
     *  hard-coded (dark scrim, sky cards) so system dark mode cannot
     *  break contrast; only sizes/visibility change here. */
    private void applyResponsive(Context ctx, RemoteViews rv, int tier,
                                 float scale, int cards) {
        // Short widget: chips row goes away before anything gets clipped.
        rv.setViewVisibility(R.id.chips_row,
                tier == 0 ? View.GONE : View.VISIBLE);
        rv.setTextViewTextSize(R.id.local_temp, TypedValue.COMPLEX_UNIT_SP,
                52f * scale);
        rv.setTextViewTextSize(R.id.local_cond, TypedValue.COMPLEX_UNIT_SP,
                14f * scale);
        rv.setTextViewTextSize(R.id.flip_h, TypedValue.COMPLEX_UNIT_SP,
                40f * scale);
        rv.setTextViewTextSize(R.id.flip_m, TypedValue.COMPLEX_UNIT_SP,
                40f * scale);
        for (int chip : new int[]{R.id.chip_feels, R.id.chip_rain,
                R.id.chip_sunset}) {
            rv.setTextViewTextSize(chip, TypedValue.COMPLEX_UNIT_SP,
                    12f * scale);
        }
        float dens = ctx.getResources().getDisplayMetrics().density;
        int rootPad = Math.round((tier == 0 ? 9 : tier == 2 ? 14 : 12) * dens);
        rv.setViewPadding(R.id.widget_root, rootPad, rootPad, rootPad, rootPad);
        if (Build.VERSION.SDK_INT >= 31) {
            // Flip cards, weather icon and the card halo stage follow
            // the tier instead of leaving one big empty gap.
            float flipW = 66f * scale, flipH = 82f * scale;
            rv.setViewLayoutWidth(R.id.flip_h, flipW, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutHeight(R.id.flip_h, flipH, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutWidth(R.id.flip_m, flipW, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutHeight(R.id.flip_m, flipH, TypedValue.COMPLEX_UNIT_DIP);
            float wicon = 66f * scale;
            rv.setViewLayoutWidth(R.id.local_wicon, wicon, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutHeight(R.id.local_wicon, wicon, TypedValue.COMPLEX_UNIT_DIP);
            boolean narrow = cards == 3;
            float halo = (narrow ? 72f : 108f) * scale;
            float big = (narrow ? 58f : 88f) * scale;
            for (int i = 1; i <= cards; i++) {
                rv.setViewLayoutWidth(id("c" + i + "_halo"), halo,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutHeight(id("c" + i + "_halo"), halo,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutWidth(id("c" + i + "_bigicon"), big,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutHeight(id("c" + i + "_bigicon"), big,
                        TypedValue.COMPLEX_UNIT_DIP);
            }
        }
    }

    private void fillCard(Context ctx, RemoteViews rv, int idx, Store.City city,
                          String prefix, boolean home, boolean narrow, int cardW,
                          float scale) {
        SharedPreferences p = Store.prefs(ctx);
        ZoneId zone;
        try {
            zone = ZoneId.of(city.tz);
        } catch (Exception e) {
            zone = ZoneId.of("UTC");
        }
        ZonedDateTime t = ZonedDateTime.now(zone);
        int localOff = ZoneId.systemDefault().getRules()
                .getOffset(Instant.now()).getTotalSeconds();
        int cityOff = zone.getRules().getOffset(Instant.now()).getTotalSeconds();
        int diffH = Math.round((cityOff - localOff) / 3600f);
        String diff = diffH == 0 ? "±0H"
                : (diffH > 0 ? "+" + diffH + "H" : diffH + "H");

        int code = p.getInt(prefix + "_code", 0);
        double[] frac = new double[1];
        Phase phase = phaseNow(p, prefix, zone, frac);
        boolean isDay = phase.isDayPhase();
        int temp;
        try { temp = Integer.parseInt(p.getString(prefix + "_temp", "99")); }
        catch (Exception e) { temp = 99; }
        Sky sky = skyFor(code, phase, home, temp,
                p.getFloat(prefix + "_wind", -1), p.getFloat(prefix + "_gust", -1),
                p.getFloat(prefix + "_precip", -1),
                p.getInt(prefix + "_rainprob", -1), city.lat, frac[0]);
        boolean dark = sky.dark;
        int ink = dark ? Color.WHITE : Color.parseColor("#1F2D3B");
        int muted = dark ? Color.parseColor("#CDDCE8") : Color.parseColor("#607080");

        rv.setInt(id("card" + idx), "setBackgroundResource", sky.bg);
        // Weather texture overlay; rain/snow/drizzle/hail drift a pixel
        // each minute tick so the card feels alive, not pasted on.
        float dens = ctx.getResources().getDisplayMetrics().density;
        int decorId = id("c" + idx + "_decor");
        if (sky.decor != 0) {
            rv.setImageViewResource(decorId, sky.decor);
            rv.setViewVisibility(decorId, View.VISIBLE);
            boolean drift = sky.decor == R.drawable.decor_rain
                    || sky.decor == R.drawable.decor_rain_light
                    || sky.decor == R.drawable.decor_rain_heavy
                    || sky.decor == R.drawable.decor_snow
                    || sky.decor == R.drawable.decor_drizzle
                    || sky.decor == R.drawable.decor_hail;
            int off = drift ? new int[]{0, 1, 2, 1}[t.getMinute() % 4] : 0;
            int offPx = Math.round(off * dens);
            rv.setViewPadding(id("c" + idx + "_decorbox"), 0, offPx, offPx, 0);
        } else {
            rv.setViewVisibility(decorId, View.GONE);
        }
        // Sun dot travels across the card top with the sun's progress.
        int sunId = id("c" + idx + "_sun");
        if (sky.showSun) {
            rv.setViewVisibility(sunId, View.VISIBLE);
            double f = sky.sunFrac;
            // Keep the dot in the top-right decor strip (x 55%-93% of the
            // card, y in the band above the city name) so it never sits
            // on the name or landmark icon.
            int sunX = Math.round((float) ((cardW * (0.55 + 0.38 * f) - 10) * dens));
            int sunY = Math.round((float) ((7 - Math.sin(Math.PI * f) * 4) * dens));
            rv.setViewPadding(id("c" + idx + "_sunbox"), sunX, sunY, 0, 0);
        } else {
            rv.setViewVisibility(sunId, View.GONE);
        }
        rv.setInt(id("c" + idx + "_divider"), "setBackgroundResource",
                dark ? R.drawable.bg_divider_night : R.drawable.bg_divider_day);
        rv.setInt(id("c" + idx + "_accent"), "setBackgroundResource",
                dark ? R.drawable.bg_accent : R.drawable.bg_accent_day);
        rv.setInt(id("c" + idx + "_vdivider"), "setBackgroundResource",
                dark ? R.drawable.bg_accent : R.drawable.bg_accent_day);

        setText(rv, idx, "name", city.name.toUpperCase(Locale.ENGLISH), ink);
        int nameLen = city.name.length();
        float nameSp = narrow
                ? (nameLen > 15 ? 11f : nameLen > 11 ? 12.5f : 14f)
                : (nameLen > 20 ? 12f : nameLen > 16 ? 14f : nameLen > 12 ? 16f : 18f);
        rv.setTextViewTextSize(id("c" + idx + "_name"),
                TypedValue.COMPLEX_UNIT_SP, nameSp * scale);
        // Country left, date + time difference right, same row.
        String countryText = city.country.toUpperCase(Locale.ENGLISH);
        setText(rv, idx, "country", countryText, muted);
        int countryLen = countryText.length();
        rv.setTextViewTextSize(id("c" + idx + "_country"),
                TypedValue.COMPLEX_UNIT_SP,
                (narrow ? (countryLen > 12 ? 7.5f : countryLen > 9 ? 8.5f : 9.5f)
                       : (countryLen > 12 ? 9.5f : countryLen > 9 ? 10f : 10.5f))
                        * scale);
        String dateText = DATE_SHORT.format(t).toUpperCase(Locale.ENGLISH)
                + (home ? " · HOME" : " · " + diff);
        setText(rv, idx, "date", dateText, muted);
        rv.setTextViewTextSize(id("c" + idx + "_date"),
                TypedValue.COMPLEX_UNIT_SP, (narrow ? 9f : 10.5f) * scale);
        setText(rv, idx, "time", TIME.format(t), ink);
        rv.setTextViewTextSize(id("c" + idx + "_time"),
                TypedValue.COMPLEX_UNIT_SP, (narrow ? 24f : 36f) * scale);
        // Weather squeezed beside the time: icon+temp / condition (no range).
        String wtempText = p.getString(prefix + "_temp", "--") + "°";
        setText(rv, idx, "wtemp", wtempText, ink);
        rv.setTextViewTextSize(id("c" + idx + "_wtemp"),
                TypedValue.COMPLEX_UNIT_SP,
                (narrow ? (wtempText.length() > 3 ? 11f : 13f)
                       : (wtempText.length() > 3 ? 14f : 16f)) * scale);
        String cond = shortCond(p.getString(prefix + "_cond", "—"))
                .toUpperCase(Locale.ENGLISH);
        setText(rv, idx, "wcond", cond, muted);
        rv.setTextViewTextSize(id("c" + idx + "_wcond"),
                TypedValue.COMPLEX_UNIT_SP,
                (narrow ? (cond.length() > 7 ? 7.5f : 9f)
                       : (cond.length() > 9 ? 9f : 10.5f)) * scale);

        // Bright amber landmark on dark cards, darker amber on light cards.
        int icon = dark ? R.drawable.ic_city : R.drawable.ic_city_day;
        String n = city.name.toLowerCase(Locale.ENGLISH);
        if (n.contains("barcelona"))
            icon = dark ? R.drawable.ic_barcelona : R.drawable.ic_barcelona_day;
        else if (n.contains("devine"))
            icon = dark ? R.drawable.ic_devine : R.drawable.ic_devine_day;
        else if (n.contains("kaohsiung"))
            icon = dark ? R.drawable.ic_kaohsiung : R.drawable.ic_kaohsiung_day;
        rv.setImageViewResource(id("c" + idx + "_icon"), icon);
        int weatherIcon = Net.weatherIconForCard(code, isDay, !dark);
        rv.setImageViewResource(id("c" + idx + "_wicon"), weatherIcon);
        // Large soft weather motif fills the tall card's middle stage.
        rv.setImageViewResource(id("c" + idx + "_bigicon"), weatherIcon);
    }

    /** Short condition for the weather column beside the time. */
    private static String shortCond(String cond) {
        switch (cond) {
            case "Mainly Clear": return "Clear";
            case "Partly Cloudy": return "Partly";
            case "Overcast": return "Cloudy";
            case "Freezing Drizzle": return "Frz Driz";
            case "Light Rain": return "L Rain";
            case "Heavy Rain": return "H Rain";
            case "Freezing Rain": return "Frz Rain";
            case "Snow Showers": return "Snow";
            case "Thunderstorm": return "Storm";
            case "Storm + Hail": return "Storm";
            default: return cond;
        }
    }

    private void setText(RemoteViews rv, int idx, String field, String text, int color) {
        int viewId = id("c" + idx + "_" + field);
        rv.setTextViewText(viewId, text);
        rv.setTextColor(viewId, color);
    }
}
