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
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.provider.AlarmClock;
import android.util.TypedValue;
import android.widget.RemoteViews;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public class WidgetProvider extends AppWidgetProvider {
    public static final String ACTION_TICK = "tw.worldclockflip.app.TICK";
    public static final String ACTION_REFRESH = "tw.worldclockflip.app.REFRESH";
    /** Tap on the top temperature/weather area: fetch weather now. */
    public static final String ACTION_TAP_REFRESH =
            "tw.worldclockflip.app.TAP_REFRESH";
    /** Clears one widget's FAILED pill; carries widget id + attempt. */
    public static final String ACTION_TAP_CLEAR =
            "tw.worldclockflip.app.TAP_CLEAR";
    static final String EXTRA_WIDGET_ID = "appWidgetId";
    static final String EXTRA_ATTEMPT = "attemptId";
    /** Repeated taps within this window do not refetch. */
    static final long TAP_DEBOUNCE_MS = 30 * 1000L;
    /** How long the FAILED pill stays up after a failed tap-refresh. */
    static final long TAP_FAILED_SHOW_MS = 8 * 1000L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("EEE dd MMM", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_SHORT =
            DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH);
    /** Weather is fetched at most every 6 hours (exceptions fetch at once). */
    static final long FETCH_INTERVAL_MS = 6 * 3600 * 1000L;
    /** A failed fetch retries after ~15 minutes instead of waiting 6 hours. */
    static final long FETCH_RETRY_MS = 15 * 60 * 1000L;
    // Fetch state machine, all transitions under FETCH_LOCK. The
    // in-flight flag is released only in the worker loop's finally /
    // completion transition, on success and failure alike. A newer
    // attempt supersedes the active one: the old attempt may finish
    // its network calls but can no longer commit data or settle a
    // pill, and the queued newer attempt runs right after it.
    private static final Object FETCH_LOCK = new Object();
    private static final Object TAP_LOCK = new Object();
    private static boolean fetchInFlight = false;
    private static FetchRequest fetchActive = null;
    private static FetchRequest fetchPending = null;
    // Seeded from wall time so attempt ids are not reused after a
    // process restart (a stale clear alarm must never match a new tap).
    private static final AtomicLong FETCH_SEQ =
            new AtomicLong(System.currentTimeMillis());
    private static final AtomicLong FETCH_CURRENT = new AtomicLong(0);

    static class FetchRequest {
        final long attempt;
        final boolean manual;
        final int widgetId;
        /** [widgetId, attempt] pairs whose pill this run settles. */
        final List<long[]> settlements = new ArrayList<>();
        FetchRequest(long attempt, boolean manual, int widgetId) {
            this.attempt = attempt;
            this.manual = manual;
            this.widgetId = widgetId;
            if (manual && widgetId > 0)
                settlements.add(new long[]{widgetId, attempt});
        }
    }

    /** Pure debounce rule (harness-tested) on elapsedRealtime, so
     *  wall-clock changes cannot extend or bypass the window. A
     *  stored stamp ahead of now means the device rebooted (elapsed
     *  reset) and the tap is allowed. */
    static boolean tapAllowed(long nowElapsed, long lastTapElapsed) {
        return lastTapElapsed <= 0 || nowElapsed < lastTapElapsed
                || nowElapsed - lastTapElapsed >= TAP_DEBOUNCE_MS;
    }

    /** Pill label for the manual-refresh state; null = show source.
     *  Render-time expiry: FAILED disappears after 8 s even if the
     *  inexact clear alarm is delayed by Doze. */
    static String tapPillText(String state, long stateAtElapsed,
                              long nowElapsed) {
        if ("updating".equals(state)) return "UPDATING";
        if ("failed".equals(state) && nowElapsed >= stateAtElapsed
                && nowElapsed - stateAtElapsed < TAP_FAILED_SHOW_MS)
            return "FAILED";
        return null;
    }

    /** A clear alarm may act only on its own attempt's FAILED state,
     *  once the 8 s window has passed (or elapsed reset by reboot). */
    static boolean tapClearDue(String state, long stateAttempt,
                               long alarmAttempt, long stateAtElapsed,
                               long nowElapsed) {
        return "failed".equals(state) && stateAttempt == alarmAttempt
                && (nowElapsed < stateAtElapsed
                        || nowElapsed - stateAtElapsed >= TAP_FAILED_SHOW_MS);
    }

    /** Only the newest attempt may commit data / settle pills. */
    static boolean attemptCurrent(long attempt, long current) {
        return attempt > 0 && attempt == current;
    }

    /** Unique PendingIntent identity per widget (and attempt). */
    static String widgetUri(String kind, int widgetId, long attempt) {
        return "worldclockflip://" + kind + "/" + widgetId
                + (attempt > 0 ? "/" + attempt : "");
    }

    static int tapRequestCode(int widgetId) { return 51 + widgetId; }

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
        String decorKey;
        Sky(int bg, boolean dark, int decor, boolean showSun, double sunFrac,
            String decorKey) {
            this.bg = bg; this.dark = dark; this.decor = decor;
            this.showSun = showSun; this.sunFrac = sunFrac;
            this.decorKey = decorKey;
        }
    }

    /** Explicit weather state: decor and the sun dot are chosen from
     *  this state, never inferred back from an empty decor.
     *  State table (code/day -> decor, sun dot):
     *  AURORA (lat>=55,night,code<=2) aurora/no; HAIL (96/99) hail/no;
     *  STORM (>=95) storm/no; SNOW snow/no; RAINBOW (day 80-82)
     *  rainbow/no; HEAVY_RAIN rain_heavy/no; RAIN rain tier/no;
     *  DRIZZLE drizzle/no; FOG (45/48) fog/no; FROST frost/no;
     *  HEAT heat/no; WINDY wind/no; CLOUDY (2/3, incl. night) clouds/no;
     *  CLEAR_DAY (day code<=1) hand sun/no; CLEAR_NIGHT (night code<=1)
     *  moon+stars (deep night: dense stars)/no. The travelling sun dot
     *  is reserved for a future explicit no-decor clear-day state and
     *  is therefore off in every current state (single decor layer). */
    enum WeatherState {
        AURORA, HAIL, STORM, SNOW, RAINBOW, HEAVY_RAIN, RAIN, DRIZZLE,
        FOG, FROST, HEAT, WINDY, CLOUDY, CLEAR_DAY, CLEAR_NIGHT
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

        WeatherState state;
        if (aurora) state = WeatherState.AURORA;
        else if (hail) state = WeatherState.HAIL;
        else if (storm) state = WeatherState.STORM;
        else if (snow) state = WeatherState.SNOW;
        else if (rainbow) state = WeatherState.RAINBOW;
        else if (heavyRain) state = WeatherState.HEAVY_RAIN;
        else if (rain) state = WeatherState.RAIN;
        else if (drizzle) state = WeatherState.DRIZZLE;
        else if (fog) state = WeatherState.FOG;
        else if (frost) state = WeatherState.FROST;
        else if (heat) state = WeatherState.HEAT;
        else if (windy) state = WeatherState.WINDY;
        else if (code == 2 || code == 3) state = WeatherState.CLOUDY;
        else if (day) state = WeatherState.CLEAR_DAY;
        else state = WeatherState.CLEAR_NIGHT;

        String decorKey;
        switch (state) {
            case AURORA: decorKey = "aurora"; break;
            case HAIL: decorKey = "hail"; break;
            case STORM: decorKey = "storm"; break;
            case SNOW: decorKey = "snow"; break;
            case RAINBOW: decorKey = "rainbow"; break;
            case HEAVY_RAIN: decorKey = "rain_heavy"; break;
            case RAIN: decorKey = (precip >= 1f || rainProb >= 75)
                    ? "rain_heavy"
                    : (precip >= 0 && precip < 0.2f && rainProb >= 0 && rainProb < 40)
                            ? "rain_light" : "rain";
                break;
            case DRIZZLE: decorKey = "drizzle"; break;
            case FOG: decorKey = "fog"; break;
            case FROST: decorKey = "frost"; break;
            case HEAT: decorKey = "heat"; break;
            case WINDY: decorKey = "wind"; break;
            case CLOUDY: decorKey = "clouds"; break;
            case CLEAR_DAY: decorKey = "sun"; break;
            case CLEAR_NIGHT: decorKey = phase == Phase.DEEP_NIGHT
                    ? "stars_dense" : "moon_stars";
                break;
            default: decorKey = "clouds"; break;
        }
        // Explicit: every current state carries its own decor, so the
        // travelling sun dot stays off (no double layer, and never on
        // rainbow/fog/hail/clear-night cards).
        boolean showSun = false;
        return new Sky(bg, dark, 0, showSun, sunFrac, decorKey);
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
        i.setData(Uri.parse(widgetUri(fetch ? "refresh" : "tick", 0, 0)));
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

    @Override
    public void onDeleted(Context ctx, int[] ids) {
        SharedPreferences.Editor e = Store.prefs(ctx).edit();
        for (int id : ids) {
            cancelStateClear(ctx, id);
            e.remove("last_tier_" + id)
             .remove("stage_" + id)
             .remove("last_widget_w_" + id)
             .remove("last_widget_h_" + id)
             .remove("tap_state_" + id)
             .remove("tap_state_at_" + id)
             .remove("tap_attempt_" + id)
             .remove("tap_clear_attempt_" + id);
        }
        // Legacy global hysteresis / tap keys are no longer used.
        e.remove("last_tier").remove("last_widget_w").remove("last_widget_h")
         .remove("tap_state").remove("tap_state_at")
         .remove("last_tap_refresh");
        e.apply();
        super.onDeleted(ctx, ids);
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
        if (ACTION_TAP_REFRESH.equals(a)) {
            handleTapRefresh(ctx,
                    intent.getIntExtra(EXTRA_WIDGET_ID, -1));
            return;
        }
        if (ACTION_TAP_CLEAR.equals(a)) {
            handleTapClear(ctx,
                    intent.getIntExtra(EXTRA_WIDGET_ID, -1),
                    intent.getLongExtra(EXTRA_ATTEMPT, 0));
            return;
        }
        renderAll(ctx);
        scheduleTick(ctx);
        if (ACTION_REFRESH.equals(a) || fetchDue(ctx)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a)
                || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            fetchAndRender(ctx);
        }
    }

    /** Tap on temperature/weather: fetch local + city weather now,
     *  bypassing the 6-hour rhythm. Global 30 s debounce on
     *  elapsedRealtime (one fetch however many widgets are tapped);
     *  pill state is per widget. UPDATING while fetching, then the
     *  source again on success or FAILED for 8 s on failure, with
     *  the complete old data preserved either way. */
    private void handleTapRefresh(Context ctx, int widgetId) {
        if (widgetId <= 0) { renderAll(ctx); return; }
        long nowElapsed = SystemClock.elapsedRealtime();
        long attempt;
        synchronized (TAP_LOCK) {
            SharedPreferences p = Store.prefs(ctx);
            if (!tapAllowed(nowElapsed,
                    p.getLong("last_tap_elapsed", 0))) {
                renderAll(ctx);
                return;
            }
            attempt = FETCH_SEQ.incrementAndGet();
            // commit(): debounce + pill state must be durable before
            // any concurrent tap / render reads them.
            p.edit().putLong("last_tap_elapsed", nowElapsed)
                    .putString("tap_state_" + widgetId, "updating")
                    .putLong("tap_state_at_" + widgetId, nowElapsed)
                    .putLong("tap_attempt_" + widgetId, attempt)
                    .remove("tap_state").remove("tap_state_at")
                    .remove("last_tap_refresh")
                    .commit();
        }
        cancelStateClear(ctx, widgetId);
        renderAll(ctx);
        scheduleTick(ctx);
        enqueueFetch(ctx, new FetchRequest(attempt, true, widgetId));
    }

    /** FAILED-pill clear alarm: acts only on its own attempt. */
    private void handleTapClear(Context ctx, int widgetId, long attempt) {
        if (widgetId <= 0 || attempt <= 0) return;
        SharedPreferences p = Store.prefs(ctx);
        String state = p.getString("tap_state_" + widgetId, "");
        long stateAttempt = p.getLong("tap_attempt_" + widgetId, 0);
        long stateAt = p.getLong("tap_state_at_" + widgetId, 0);
        long nowElapsed = SystemClock.elapsedRealtime();
        if ("failed".equals(state) && stateAttempt == attempt
                && !tapClearDue(state, stateAttempt, attempt,
                        stateAt, nowElapsed)) {
            // Inexact alarm fired early: re-arm for the remainder.
            scheduleStateClear(ctx, widgetId, attempt,
                    TAP_FAILED_SHOW_MS - (nowElapsed - stateAt) + 500);
            return;
        }
        if (tapClearDue(state, stateAttempt, attempt, stateAt, nowElapsed)) {
            p.edit().putString("tap_state_" + widgetId, "")
                    .remove("tap_clear_attempt_" + widgetId).apply();
            renderAll(ctx);
        }
        // Attempt mismatch: a newer tap owns the pill; do nothing.
    }

    private PendingIntent clearPI(Context ctx, int widgetId, long attempt,
                                  int flags) {
        Intent i = new Intent(ctx, WidgetProvider.class)
                .setAction(ACTION_TAP_CLEAR)
                .setData(Uri.parse(widgetUri("tap-clear", widgetId, attempt)))
                .putExtra(EXTRA_WIDGET_ID, widgetId)
                .putExtra(EXTRA_ATTEMPT, attempt);
        return PendingIntent.getBroadcast(ctx, 20051 + widgetId, i,
                flags | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Cancel this widget's pending clear alarm, if any. */
    private void cancelStateClear(Context ctx, int widgetId) {
        try {
            long attempt = Store.prefs(ctx)
                    .getLong("tap_clear_attempt_" + widgetId, 0);
            if (attempt <= 0) return;
            PendingIntent pi = clearPI(ctx, widgetId, attempt,
                    PendingIntent.FLAG_NO_CREATE);
            if (pi != null) {
                AlarmManager am = (AlarmManager)
                        ctx.getSystemService(Context.ALARM_SERVICE);
                am.cancel(pi);
                pi.cancel();
            }
            Store.prefs(ctx).edit()
                    .remove("tap_clear_attempt_" + widgetId).apply();
        } catch (Exception ignored) {}
    }

    /** Re-render after a FAILED pill so it clears itself even though
     *  the normal tick is only once a minute. Inexact alarm (no
     *  exact-alarm permission); render-time expiry covers Doze delay,
     *  and the attempt check covers a newer tap in between. Any
     *  previous clear alarm for this widget is cancelled first. */
    private void scheduleStateClear(Context ctx, int widgetId,
                                    long attempt, long delayMs) {
        try {
            cancelStateClear(ctx, widgetId);
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = clearPI(ctx, widgetId, attempt,
                    PendingIntent.FLAG_UPDATE_CURRENT);
            Store.prefs(ctx).edit()
                    .putLong("tap_clear_attempt_" + widgetId, attempt)
                    .apply();
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME,
                    SystemClock.elapsedRealtime() + Math.max(0, delayMs),
                    pi);
        } catch (Exception ignored) {}
    }

    private void scheduleTick(Context ctx) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            Intent i = new Intent(ctx, WidgetProvider.class)
                    .setAction(ACTION_TICK)
                    .setData(Uri.parse(widgetUri("tick", 0, 0)));
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 99, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long next = (System.currentTimeMillis() / 60000L + 1) * 60000L + 500;
            am.setAndAllowWhileIdle(AlarmManager.RTC, next, pi);
        } catch (Exception ignored) {}
    }

    private void fetchAndRender(final Context ctx) {
        enqueueFetch(ctx, new FetchRequest(
                FETCH_SEQ.incrementAndGet(), false, -1));
    }

    /**
     * Receiver entry point: network never runs in onReceive. When a
     * fetch starts here, goAsync() + a background thread carry it;
     * when one is already in flight, this attempt is queued as the
     * single pending run (superseding the active attempt's commit)
     * and the active worker's goAsync keeps the process alive until
     * the queued run finishes.
     */
    private void enqueueFetch(final Context ctx, FetchRequest req) {
        synchronized (FETCH_LOCK) {
            FETCH_CURRENT.set(req.attempt);
            if (fetchInFlight) {
                if (fetchPending != null)
                    req.settlements.addAll(fetchPending.settlements);
                if (fetchActive != null)
                    req.settlements.addAll(fetchActive.settlements);
                fetchPending = req;
                return;
            }
            fetchInFlight = true;
            fetchActive = req;
        }
        PendingResult tmp;
        try {
            tmp = goAsync();
        } catch (Exception e) {
            tmp = null;
        }
        final PendingResult result = tmp;
        try {
            new Thread(() -> runFetchLoop(ctx, result)).start();
        } catch (Exception e) {
            synchronized (FETCH_LOCK) {
                fetchActive = null;
                fetchPending = null;
                fetchInFlight = false;
            }
            if (result != null) {
                try { result.finish(); } catch (Exception ignored) {}
            }
        }
    }

    private void runFetchLoop(Context ctx, PendingResult result) {
        try {
            while (true) {
                FetchRequest req;
                synchronized (FETCH_LOCK) { req = fetchActive; }
                if (req == null) break;
                boolean ok = performFetch(ctx, req);
                FetchRequest next;
                synchronized (FETCH_LOCK) {
                    next = fetchPending;
                    fetchPending = null;
                    if (next != null) {
                        fetchActive = next;
                    } else {
                        fetchActive = null;
                        fetchInFlight = false;
                    }
                }
                if (next != null) {
                    // Superseded run: its settlements ride along with
                    // the newer attempt; pill stays UPDATING.
                    renderAll(ctx);
                    continue;
                }
                try { settleTapStates(ctx, req, ok); }
                catch (Exception ignored) {}
                renderAll(ctx);
                break;
            }
        } catch (Exception ignored) {
            // Never leak the in-flight lock.
            synchronized (FETCH_LOCK) {
                fetchActive = null;
                fetchPending = null;
                fetchInFlight = false;
            }
            renderAll(ctx);
        } finally {
            if (result != null) {
                try { result.finish(); } catch (Exception ignored) {}
            }
        }
    }

    /** Settle manual pill(s) for a finished, non-superseded run.
     *  A widget whose tap attempt has moved on is left alone. */
    private void settleTapStates(Context ctx, FetchRequest req, boolean ok) {
        if (req.settlements.isEmpty()) return;
        SharedPreferences p = Store.prefs(ctx);
        long nowElapsed = SystemClock.elapsedRealtime();
        for (long[] st : req.settlements) {
            int widgetId = (int) st[0];
            long attempt = st[1];
            if (p.getLong("tap_attempt_" + widgetId, 0) != attempt)
                continue;
            p.edit().putString("tap_state_" + widgetId,
                            ok ? "" : "failed")
                    .putLong("tap_state_at_" + widgetId, nowElapsed)
                    .commit();
            if (ok) cancelStateClear(ctx, widgetId);
            else scheduleStateClear(ctx, widgetId, attempt,
                    TAP_FAILED_SHOW_MS + 500);
        }
    }

    /**
     * One fetch attempt, staged: local (Open-Meteo and/or CWA) plus
     * both city cards and home are fetched into memory first and
     * committed in a single editor only when every required part
     * succeeded and this attempt is still the newest. Any failure
     * (or being superseded mid-flight) leaves the complete old
     * weather data untouched; only the retry timestamp moves.
     */
    private boolean performFetch(Context ctx, FetchRequest req) {
        try {
            double[] local = Net.localCoords(ctx);
            boolean real = Store.prefs(ctx).getBoolean("local_real", false);
            String[] place = real ? Net.reverseName(ctx, local[0], local[1]) : null;
            Map<String, Object> staged = new LinkedHashMap<>();
            if (place != null) {
                staged.put("local_place", place[0]);
                staged.put("local_country", place[1]);
                staged.put("local_country_code",
                        place.length > 2 ? place[2] : "");
                staged.put("local_country_at", System.currentTimeMillis());
            }
            Map<String, Object> localOm =
                    Net.fetchWeatherData("local", local[0], local[1]);
            if (!attemptCurrent(req.attempt, FETCH_CURRENT.get()))
                return false;
            // Taiwan + user CWA key: township forecast overrides the
            // Open-Meteo local values; any failure keeps them.
            Map<String, Object> cwa =
                    Cwa.fetchLocalData(ctx, local[0], local[1]);
            if (!attemptCurrent(req.attempt, FETCH_CURRENT.get()))
                return false;
            if (localOm != null) staged.putAll(localOm);
            if (cwa != null) staged.putAll(cwa);
            Store.City c1 = Store.slot(ctx, 1);
            Store.City c2 = Store.slot(ctx, 2);
            Map<String, Object> s1 =
                    Net.fetchWeatherData("slot1", c1.lat, c1.lon);
            if (!attemptCurrent(req.attempt, FETCH_CURRENT.get()))
                return false;
            Map<String, Object> s2 =
                    Net.fetchWeatherData("slot2", c2.lat, c2.lon);
            if (!attemptCurrent(req.attempt, FETCH_CURRENT.get()))
                return false;
            Map<String, Object> home = Net.fetchWeatherData("home",
                    Store.KAOHSIUNG.lat, Store.KAOHSIUNG.lon);
            boolean ok = (localOm != null || cwa != null)
                    && s1 != null && s2 != null && home != null;
            long now = System.currentTimeMillis();
            synchronized (FETCH_LOCK) {
                // Late finish of a superseded attempt commits nothing.
                if (!attemptCurrent(req.attempt, FETCH_CURRENT.get()))
                    return false;
                SharedPreferences.Editor e = Store.prefs(ctx).edit();
                if (ok) {
                    staged.putAll(s1);
                    staged.putAll(s2);
                    staged.putAll(home);
                    // local_source written only here, uniformly.
                    staged.put("local_source",
                            cwa != null ? "CWA" : "Open-Meteo");
                    Net.applyStaged(e, staged);
                    if (!real) {
                        // No real location: don't let a fallback
                        // (Kaohsiung) pin Taiwan mode while abroad.
                        e.remove("local_country_code");
                    }
                    e.putLong("last_fetch", now)
                     .putLong("weather_updated_at", now);
                } else {
                    // Complete old data stays; retry in ~15 minutes
                    // instead of waiting the full 6 hours.
                    e.putLong("last_fetch",
                            now - FETCH_INTERVAL_MS + FETCH_RETRY_MS);
                }
                e.commit();
            }
            return ok;
        } catch (Exception ignored) {
            synchronized (FETCH_LOCK) {
                if (attemptCurrent(req.attempt, FETCH_CURRENT.get())) {
                    long now = System.currentTimeMillis();
                    Store.prefs(ctx).edit().putLong("last_fetch",
                            now - FETCH_INTERVAL_MS + FETCH_RETRY_MS)
                            .commit();
                }
            }
            return false;
        }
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
                        open.setData(Uri.parse(
                                widgetUri("fallback", id, 0)));
                        open.putExtra(EXTRA_WIDGET_ID, id);
                        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        fb.setOnClickPendingIntent(R.id.fallback_text,
                                PendingIntent.getActivity(ctx, 40051 + id, open,
                                        PendingIntent.FLAG_UPDATE_CURRENT
                                                | PendingIntent.FLAG_IMMUTABLE));
                        mgr.updateAppWidget(id, fb);
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {}
    }

    private PendingIntent pickerPI(Context ctx, int widgetId, int slot) {
        Intent i = new Intent(ctx, PickerActivity.class);
        i.setData(Uri.parse(widgetUri("picker-" + slot, widgetId, 0)));
        i.putExtra("slot", slot);
        i.putExtra(EXTRA_WIDGET_ID, widgetId);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(ctx, 30000 + widgetId * 10 + slot, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }


    /** Width-first layout metrics: Nova's real cell width is the main
     *  scaling factor; height only caps it, never inflates past width. */
    static class Metrics {
        float scale, cardScale, rootPad, flipW, flipH, icon, capsuleW, leftAvail;
        float cardW, cardPad, innerW, cardH, capsuleH, cardMargin, topDeduction, rootPadV;
        boolean showStage;
    }

    /** RemoteViews.setViewPadding takes PIXELS. Always convert dp
     *  with display density (never scaledDensity/fontScale). Margins
     *  via setViewLayoutMargin instead pass COMPLEX_UNIT_DIP. */
    private static int dpToPx(Context ctx, float dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Largest sp (<= base, >= min) whose measured width fits availDp.
     *  Paint measures at 100px; width in dp = measure * sp * fontScale
     *  / 100. 11% safety margin: Nova's reported width can exceed the
     *  usable width by 8-24dp. fontScale is clamped 0.9-1.15 because
     *  Android 14+ scales large text non-linearly; dividing by the raw
     *  scale would over-shrink. Output stays COMPLEX_UNIT_SP so the
     *  system applies fontScale once, exactly as measured here. */
    static float fitSp(String text, float availDp, float base, float min,
                       boolean bold, float fontScale) {
        if (text == null || text.isEmpty() || availDp <= 0) return min;
        Paint paint = new Paint();
        paint.setTextSize(100f);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        float w100 = paint.measureText(text);
        if (w100 <= 0) return base;
        float fit = availDp * 0.89f * 100f / (w100 * clamp(fontScale, 0.9f, 1.15f));
        return clamp(fit, min, base);
    }

    static float textWidthDp(String text, float sp, boolean bold,
                             float fontScale) {
        Paint paint = new Paint();
        paint.setTextSize(100f);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        return paint.measureText(text) * sp * clamp(fontScale, 0.9f, 1.15f) / 100f;
    }

    private Metrics metrics(int widgetW, int widgetH, int cards, float fontScale,
                            boolean showChips, boolean prevStage, int prevWidgetH) {
        Metrics m = new Metrics();
        // Drag hysteresis in the 265-280dp band: while both the previous
        // and current heights sit in the band, keep the previous height
        // for scale/card-growth so content does not pull back and forth.
        // The real height still governs the no-clip budget below.
        int effH = (prevWidgetH >= 265 && prevWidgetH <= 280
                && widgetH >= 265 && widgetH <= 280) ? prevWidgetH : widgetH;
        float wScale = clamp(widgetW / 370f, 0.70f, 1.02f);
        float hScale = clamp(effH / 255f, 0.85f, 1.04f);
        float scale = Math.min(wScale, hScale);
        if (effH < 240) scale *= clamp(effH / 240f, 0.62f, 1f);

        // Height budget: top section + minimum card must fit the real
        // height. At extreme short heights (150-170dp) shrink scale
        // (flip/icon/capsule/pads/card together) until it fits, rather
        // than letting floors clip the bottom.
        for (int iter = 0; iter < 24; iter++) {
            m.scale = scale;
            boolean extreme = widgetH < 200;
            m.rootPad = clamp(12f * scale, extreme ? 4f : 6f, 13f);
            m.rootPadV = clamp(10f * scale, extreme ? 3f : 6f, 12f);
            m.flipW = clamp(76f * scale, extreme ? 34f : 44f, 78f);
            m.flipH = m.flipW * 94f / 76f;
            m.icon = clamp(52f * scale, extreme ? 22f : 30f, 56f);
            m.capsuleW = clamp(32f * scale, extreme ? 20f : 24f, 34f);
            m.capsuleH = clamp(66f * scale, extreme ? 30f : 38f, 68f);
            m.cardMargin = clamp(10f * scale / 0.85f, extreme ? 4f : 6f, 10f);
            float leftH = (11f + 9f + 6f) * Math.min(1f, scale / 0.85f)
                    + Math.max(56f * scale * 1.05f, m.capsuleH)
                    + 12.5f * scale * 1.15f;
            float rightH = 12f * scale * 1.15f + 8f * Math.min(1f, scale / 0.85f)
                    + m.flipH;
            float chipsH = showChips ? 12f * scale * 1.15f + 16f + 8f : 0f;
            m.topDeduction = 2 * m.rootPadV + Math.max(leftH, rightH)
                    + chipsH + m.cardMargin;
            float minCardH = extreme ? 52f : 64f;
            if (m.topDeduction + minCardH <= widgetH || scale <= 0.36f) break;
            scale *= 0.94f;
        }
        m.leftAvail = widgetW - 2 * m.rootPad - (2 * m.flipW + 8) - m.icon - 4;
        if (m.leftAvail < 72f) {
            float cut = Math.min(m.icon - 22f, 72f - m.leftAvail);
            if (cut > 0) { m.icon -= cut; m.leftAvail += cut; }
        }
        if (m.leftAvail < 64f) {
            float cut = Math.min(m.flipW - 34f, (64f - m.leftAvail) / 2f);
            if (cut > 0) { m.flipW -= cut; m.flipH = m.flipW * 94f / 76f;
                           m.leftAvail += 2 * cut; }
        }
        m.leftAvail = Math.max(30f, m.leftAvail);
        float desiredCardH = effH <= 270 ? 98f
                : clamp(98f + (effH - 270f) * 0.35f, 98f, 182f);
        float minCardH = widgetH < 200 ? 52f : 64f;
        m.cardH = clamp(Math.min(desiredCardH, widgetH - m.topDeduction),
                minCardH, 182f);
        m.showStage = prevStage ? m.cardH >= 136f : m.cardH >= 148f;
        m.cardW = (widgetW - 2 * m.rootPad - (cards - 1) * 8) / cards;
        m.cardPad = clamp((cards == 3 ? 12f : 14f) * m.scale, 4f, 15f);
        m.cardScale = m.scale * (widgetH < 200 ? 0.80f
                : widgetH < 240 ? 0.88f : 1f);
        // Strict: inner width is card width minus BOTH card pads.
        m.innerW = Math.max(0f, m.cardW - 2 * m.cardPad);
        return m;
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
        rv.setTextViewText(R.id.local_date, DATE.format(now).toUpperCase(Locale.ENGLISH));
        rv.setTextViewText(R.id.flip_h, String.format(Locale.US, "%02d", now.getHour()));
        rv.setTextViewText(R.id.flip_m, String.format(Locale.US, "%02d", now.getMinute()));
        rv.setTextViewText(R.id.local_temp, p.getString("local_temp", "--") + "°");
        rv.setTextViewText(R.id.local_cond,
                p.getString("local_cond", "—").toUpperCase(Locale.ENGLISH)
                        + " · FEELS " + p.getString("local_feels", "--") + "°");
        rv.setTextViewText(R.id.local_lo, p.getString("local_lo", "--") + "°");
        rv.setTextViewText(R.id.local_hi, p.getString("local_hi", "--") + "°");
        rv.setImageViewResource(R.id.local_wicon,
                Net.weatherIcon(p.getInt("local_code", 2),
                        isDayNow(p, "local", ZoneId.systemDefault())));
        rv.setTextViewText(R.id.chip_feels, "FEELS " + p.getString("local_feels", "--") + "°");
        rv.setTextViewText(R.id.chip_rain, "RAIN " + p.getString("local_rain", "--") + "%");
        rv.setTextViewText(R.id.chip_sunset, "SUNSET " + p.getString("local_sunset", "--:--"));

        // Tap flip clock -> Google Clock alarms tab. Request code
        // is unique per widget so instances can never share (or
        // overwrite) each other's PendingIntent. No data Uri here:
        // SHOW_ALARMS handlers declare no data scheme and adding
        // one could make the intent unresolvable.
        Intent alarm = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
        alarm.putExtra(EXTRA_WIDGET_ID, widgetId);
        alarm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent alarmPI = PendingIntent.getActivity(
                ctx, 10051 + widgetId, alarm,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.flip_area, alarmPI);

        // Tap temperature / weather icon / condition / source pill ->
        // refresh weather now. These views sit left of the flip clock
        // and above the cards, so they never overlap the alarm or
        // city-picker targets.
        Intent tap = new Intent(ctx, WidgetProvider.class);
        tap.setAction(ACTION_TAP_REFRESH);
        tap.setData(Uri.parse(widgetUri("tap-refresh", widgetId, 0)));
        tap.putExtra(EXTRA_WIDGET_ID, widgetId);
        PendingIntent tapPI = PendingIntent.getBroadcast(
                ctx, tapRequestCode(widgetId), tap,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.local_temp, tapPI);
        rv.setOnClickPendingIntent(R.id.local_capsule, tapPI);
        rv.setOnClickPendingIntent(R.id.local_wicon, tapPI);
        rv.setOnClickPendingIntent(R.id.local_cond, tapPI);
        rv.setOnClickPendingIntent(R.id.local_source, tapPI);

        int cards = abroad ? 3 : 2;
        // Responsive tiers from the launcher's real size. Portrait width
        // is MIN_WIDTH and portrait height is MAX_HEIGHT (the min/max
        // pair swaps with orientation); fall back to the other value.
        // First placement can report 0/stale options: fall back to the
        // last known size, then a sane 320x400 default. Both onUpdate
        // (via renderAll) and onAppWidgetOptionsChanged land here.
        int widgetW = p.getInt("last_widget_w_" + widgetId, 320);
        int widgetH = p.getInt("last_widget_h_" + widgetId, 250);
        int prevWidgetH = widgetH;
        try {
            Bundle opt = AppWidgetManager.getInstance(ctx)
                    .getAppWidgetOptions(widgetId);
            int minW = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            int maxW = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
            int minH = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
            int maxH = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (minW > 0) widgetW = minW; else if (maxW > 0) widgetW = maxW;
            if (maxH > 0) widgetH = maxH; else if (minH > 0) widgetH = minH;
            p.edit().putInt("last_widget_w_" + widgetId, widgetW)
                    .putInt("last_widget_h_" + widgetId, widgetH).apply();
        } catch (Exception ignored) {}
        // Width is the primary scaling factor (narrow <300dp, normal
        // 300-360, wide >360); height tier only caps scale and hides
        // chips when short, so a tall-but-narrow Nova cell can never
        // inflate text past its width again.
        // Hysteresis on the chips tier so resizing across the boundary
        // does not flicker; scale itself is continuous, no jump.
        int prevTier = p.getInt("last_tier_" + widgetId, 0);
        int tier = prevTier == 0 ? (widgetH > 310 ? 1 : 0)
                : (widgetH < 285 ? 0 : 1);
        boolean prevStage = p.getBoolean("stage_" + widgetId, false);
        float fontScale = ctx.getResources().getConfiguration().fontScale;
        Metrics m = metrics(widgetW, widgetH, cards, fontScale,
                tier == 1, prevStage, prevWidgetH);
        p.edit().putInt("last_tier_" + widgetId, tier)
                .putBoolean("stage_" + widgetId, m.showStage)
                .remove("last_tier").remove("last_widget_w")
                .remove("last_widget_h").apply();
        applyResponsive(ctx, rv, tier, m, cards, widgetH, fontScale,
                placeText, p, widgetId);
        int cardW = Math.round(m.cardW);
        if (abroad) {
            fillCard(ctx, rv, 1, Store.KAOHSIUNG, "home", true, true, m, fontScale);
            fillCard(ctx, rv, 2, Store.slot(ctx, 1), "slot1", false, true, m, fontScale);
            fillCard(ctx, rv, 3, Store.slot(ctx, 2), "slot2", false, true, m, fontScale);
            rv.setOnClickPendingIntent(R.id.card2, pickerPI(ctx, widgetId, 1));
            rv.setOnClickPendingIntent(R.id.card3, pickerPI(ctx, widgetId, 2));
        } else {
            fillCard(ctx, rv, 1, Store.slot(ctx, 1), "slot1", false, false, m, fontScale);
            fillCard(ctx, rv, 2, Store.slot(ctx, 2), "slot2", false, false, m, fontScale);
            rv.setOnClickPendingIntent(R.id.card1, pickerPI(ctx, widgetId, 1));
            rv.setOnClickPendingIntent(R.id.card2, pickerPI(ctx, widgetId, 2));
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

    /** Local condition + feels-like, FEELS always preserved: try the
     *  full word, then abbreviations, then FEELS alone; the caller
     *  measures/shrinks the result into the left column (negative
     *  feels like -12° included in the measurement). */
    static String localCondText(SharedPreferences p, float leftAvail,
                                float scale, float fontScale) {
        String cond = p.getString("local_cond", "—");
        String feels = "FEELS " + p.getString("local_feels", "--") + "°";
        String[] candidates = {
                cond.toUpperCase(Locale.ENGLISH) + " · " + feels,
                shortCond(cond).toUpperCase(Locale.ENGLISH) + " · " + feels,
                feels};
        float base = 12.5f * scale;
        for (String c : candidates) {
            if (textWidthDp(c, base, true, fontScale) <= leftAvail * 0.89f)
                return c;
        }
        return feels;
    }

    /** Width-first sizing within RemoteViews limits. Every top-section
     *  text is measured and shrunk to its real column width, so nothing
     *  wraps or ellipsises in a narrow Nova cell. Colours are hard-coded
     *  so system dark mode cannot break contrast. */
    private void applyResponsive(Context ctx, RemoteViews rv, int tier,
                                 Metrics m, int cards, int widgetH,
                                 float fontScale, String placeText,
                                 SharedPreferences p, int widgetId) {
        float scale = m.scale;
        // Short widget: chips row goes away before anything gets clipped.
        rv.setViewVisibility(R.id.chips_row,
                tier == 0 ? View.GONE : View.VISIBLE);
        rv.setTextViewTextSize(R.id.local_place, TypedValue.COMPLEX_UNIT_SP,
                fitSp(placeText, m.leftAvail, 11f, 6.5f, false, fontScale));
        String tempText = p.getString("local_temp", "--") + "°";
        rv.setTextViewTextSize(R.id.local_temp, TypedValue.COMPLEX_UNIT_SP,
                fitSp(tempText, m.leftAvail - m.capsuleW - 8,
                        56f * scale, 24f, false, fontScale));
        float capSp = fitSp("19°", m.capsuleW - 4, 13f * scale, 8f,
                true, fontScale);
        rv.setTextViewTextSize(R.id.local_lo, TypedValue.COMPLEX_UNIT_SP, capSp);
        rv.setTextViewTextSize(R.id.local_hi, TypedValue.COMPLEX_UNIT_SP, capSp);
        String source = p.getString("local_source", "Open-Meteo");
        // Manual tap-refresh state overrides the source pill:
        // UPDATING while fetching, FAILED briefly after a failure
        // (old values stay), then back to CWA / Open-Meteo.
        String tapPill = tapPillText(
                p.getString("tap_state_" + widgetId, ""),
                p.getLong("tap_state_at_" + widgetId, 0),
                SystemClock.elapsedRealtime());
        String pillText = tapPill != null ? tapPill : source;
        boolean showSource = m.leftAvail >= 120f || tapPill != null;
        rv.setViewVisibility(R.id.local_source,
                showSource ? View.VISIBLE : View.GONE);
        rv.setTextViewText(R.id.local_source, pillText);
        float condAvail = m.leftAvail - (showSource
                ? ("CWA".equals(pillText) ? 40f
                        : "FAILED".equals(pillText) ? 52f : 66f) : 0f);
        String condText = localCondText(p, condAvail, scale, fontScale);
        rv.setTextViewText(R.id.local_cond, condText);
        rv.setTextViewTextSize(R.id.local_cond, TypedValue.COMPLEX_UNIT_SP,
                fitSp(condText, condAvail, 12.5f * scale, 7f, true, fontScale));
        float flipSp = fitSp("23", m.flipW - 8, 48f * scale, 20f,
                true, fontScale);
        rv.setTextViewTextSize(R.id.flip_h, TypedValue.COMPLEX_UNIT_SP, flipSp);
        rv.setTextViewTextSize(R.id.flip_m, TypedValue.COMPLEX_UNIT_SP, flipSp);
        rv.setTextViewTextSize(R.id.local_date, TypedValue.COMPLEX_UNIT_SP,
                fitSp("SUN 27 DEC", 2 * m.flipW + 8, 12f * scale, 8f,
                        false, fontScale));
        float chipW = Math.max(50f, (2 * m.rootPad + 2 * m.leftAvail
                + m.icon + 2 * m.flipW - 16) / 3f);
        String[] chipTexts = {
                "FEELS " + p.getString("local_feels", "--") + "°",
                "RAIN " + p.getString("local_rain", "--") + "%",
                "SUNSET " + p.getString("local_sunset", "--:--")};
        int[] chipIds = {R.id.chip_feels, R.id.chip_rain, R.id.chip_sunset};
        for (int i = 0; i < chipIds.length; i++) {
            rv.setTextViewTextSize(chipIds[i], TypedValue.COMPLEX_UNIT_SP,
                    fitSp(chipTexts[i], chipW - 10, 12f * scale, 8f,
                            false, fontScale));
        }
        int chipPad = dpToPx(ctx, 8f);
        for (int chipId : chipIds) {
            rv.setViewPadding(chipId, 0, chipPad, 0, chipPad);
        }
        int rootPad = dpToPx(ctx, m.rootPad);
        int rootPadV = dpToPx(ctx, m.rootPadV);
        rv.setViewPadding(R.id.content_panel, rootPad, rootPadV, rootPad, rootPadV);
        int cardPad = dpToPx(ctx, m.cardPad);
        int cardPadTop = dpToPx(ctx, clamp(10f * scale, 4f, 11f));
        int cardPadBot = dpToPx(ctx, clamp(8f * scale, 3f, 9f));
        for (int i = 1; i <= cards; i++) {
            rv.setViewPadding(id("c" + i + "_content"),
                    cardPad, cardPadTop, cardPad, cardPadBot);
        }
        // Stage visibility is not API-gated. On API <31 the card row
        // keeps its XML 112dp height, so the stage stays hidden there.
        boolean stageVisible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && m.showStage;
        for (int i = 1; i <= cards; i++) {
            rv.setViewVisibility(id("c" + i + "_stage"),
                    stageVisible ? View.VISIBLE : View.GONE);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            rv.setViewLayoutWidth(R.id.flip_h, m.flipW, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutHeight(R.id.flip_h, m.flipH, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutWidth(R.id.flip_m, m.flipW, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutHeight(R.id.flip_m, m.flipH, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutWidth(R.id.local_wicon, m.icon, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutHeight(R.id.local_wicon, m.icon, TypedValue.COMPLEX_UNIT_DIP);
            // Capsule shrinks in narrow cells but never disappears.
            rv.setViewLayoutWidth(R.id.local_capsule, m.capsuleW,
                    TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutHeight(R.id.local_capsule, m.capsuleH,
                    TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutMargin(R.id.chips_row,
                    RemoteViews.MARGIN_TOP, 8f,
                    TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutMargin(R.id.card_row,
                    RemoteViews.MARGIN_TOP, m.cardMargin,
                    TypedValue.COMPLEX_UNIT_DIP);
            boolean narrow = cards == 3;
            // Card row height is capped (see metrics); stage/halo only
            // appear once the card is tall enough to hold them without
            // squeezing the time row, and stay modest.
            rv.setViewLayoutHeight(R.id.card_row, m.cardH,
                    TypedValue.COMPLEX_UNIT_DIP);
            // Minimum 36dp halo once the stage threshold is crossed,
            // so it never renders as a thin sliver at cardH ~= 148dp.
            float halo = Math.min((narrow ? 64f : 84f) * scale,
                    Math.min(m.cardW * 0.62f,
                            clamp(m.cardH - 118f, 36f, 64f)));
            float big = halo * 0.82f;
            float decorW = Math.min((narrow ? 54f : 72f) * scale, m.cardW * 0.55f);
            for (int i = 1; i <= cards; i++) {
                rv.setViewLayoutWidth(id("c" + i + "_halo"), halo,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutHeight(id("c" + i + "_halo"), halo,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutWidth(id("c" + i + "_bigicon"), big,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutHeight(id("c" + i + "_bigicon"), big,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutWidth(id("c" + i + "_decor"), decorW,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutHeight(id("c" + i + "_decor"), decorW * 0.52f,
                        TypedValue.COMPLEX_UNIT_DIP);
                float wicon = clamp(17f * m.cardScale, 11f, 17f);
                rv.setViewLayoutWidth(id("c" + i + "_wicon"), wicon,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutHeight(id("c" + i + "_wicon"), wicon,
                        TypedValue.COMPLEX_UNIT_DIP);
                float landmark = clamp((narrow ? 15f : 17f) * m.cardScale, narrow ? 11f : 13f, 18f);
                rv.setViewLayoutWidth(id("c" + i + "_icon"), landmark,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutHeight(id("c" + i + "_icon"), landmark,
                        TypedValue.COMPLEX_UNIT_DIP);
                float mg = m.cardScale / 0.85f;
                // v7: no orange line above the city; content moved up.
                rv.setViewLayoutMargin(id("c" + i + "_namerow"),
                        RemoteViews.MARGIN_TOP, 0f,
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutMargin(id("c" + i + "_metarow"),
                        RemoteViews.MARGIN_TOP, clamp(3f * mg, 1f, 3f),
                        TypedValue.COMPLEX_UNIT_DIP);
                rv.setViewLayoutMargin(id("c" + i + "_divider"),
                        RemoteViews.MARGIN_TOP, clamp(6f * mg, 2f, 6f),
                        TypedValue.COMPLEX_UNIT_DIP);
            }
        }
    }

    private void fillCard(Context ctx, RemoteViews rv, int idx, Store.City city,
                          String prefix, boolean home, boolean narrow, Metrics m,
                          float fontScale) {
        float scale = m.cardScale;
        int cardW = Math.round(m.cardW);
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
        int decorId = id("c" + idx + "_decor");
        if (sky.decorKey != null) {
            // Custom decor wins; missing categories fall back to the
            // selected built-in style. Custom bitmaps are pre-sized
            // 180x96 so three cards stay far under the binder limit.
            android.graphics.Bitmap custom =
                    DecorManager.customBitmap(ctx, sky.decorKey);
            if (custom != null) {
                rv.setImageViewBitmap(decorId, custom);
            } else {
                rv.setImageViewResource(decorId,
                        DecorManager.builtinRes(ctx, sky.decorKey));
            }
            rv.setViewVisibility(decorId, View.VISIBLE);
            boolean drift = sky.decorKey.startsWith("rain")
                    || sky.decorKey.equals("snow")
                    || sky.decorKey.equals("drizzle")
                    || sky.decorKey.equals("hail");
            int off = drift ? new int[]{0, 1, 2, 1}[t.getMinute() % 4] : 0;
            int offPx = dpToPx(ctx, off);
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
            int sunX = dpToPx(ctx, (float) (cardW * (0.55 + 0.38 * f) - 10));
            int sunY = dpToPx(ctx, (float) (7 - Math.sin(Math.PI * f) * 4));
            rv.setViewPadding(id("c" + idx + "_sunbox"), sunX, sunY, 0, 0);
        } else {
            rv.setViewVisibility(sunId, View.GONE);
        }
        rv.setInt(id("c" + idx + "_divider"), "setBackgroundResource",
                dark ? R.drawable.bg_divider_night : R.drawable.bg_divider_day);
        rv.setInt(id("c" + idx + "_vdivider"), "setBackgroundResource",
                dark ? R.drawable.bg_accent : R.drawable.bg_accent_day);

        float inner = m.innerW;
        String nameText = city.name.toUpperCase(Locale.ENGLISH);
        setText(rv, idx, "name", nameText, ink);
        float landmark = clamp((narrow ? 15f : 17f) * scale, narrow ? 11f : 13f, 18f);
        rv.setTextViewTextSize(id("c" + idx + "_name"),
                TypedValue.COMPLEX_UNIT_SP,
                fitSp(nameText, inner - (narrow ? 12 : 30) - landmark - 4,
                        (narrow ? 15f : 16f) * scale, 6f, true, fontScale));
        // Country left, date + time difference right, same row. Date is
        // measured first; country gets exactly what remains.
        String countryText = city.country.toUpperCase(Locale.ENGLISH);
        setText(rv, idx, "country", countryText, muted);
        String dateText = DATE_SHORT.format(t).toUpperCase(Locale.ENGLISH)
                + (home ? " · HOME" : " · " + diff);
        setText(rv, idx, "date", dateText, muted);
        float metaBase = (narrow ? 9.5f : 10f) * scale;
        float dateSp = fitSp(dateText, inner * (narrow ? 0.58f : 0.62f), metaBase, 5.5f,
                true, fontScale);
        rv.setTextViewTextSize(id("c" + idx + "_date"),
                TypedValue.COMPLEX_UNIT_SP, dateSp);
        float dateW = textWidthDp(dateText, dateSp, true, fontScale);
        rv.setTextViewTextSize(id("c" + idx + "_country"),
                TypedValue.COMPLEX_UNIT_SP,
                fitSp(countryText, inner - dateW - (narrow ? 6 : 10),
                        metaBase, 4.5f, true, fontScale));
        // Time + weather column must fit the card together: reserve the
        // weather column, fit the time into what is left.
        String timeText = TIME.format(t);
        setText(rv, idx, "time", timeText, ink);
        // Reserve extra weather width when the temp can go negative
        // ("-12°" is one glyph wider than the usual two digits).
        float weatherW = narrow ? clamp(inner * 0.42f, 34f, 44f)
                : clamp(inner * 0.36f, 40f, 54f);
        if (temp < 0) weatherW += 6f;
        // inner already deducts 2*cardPad (see metrics); decor sits in
        // the city row and never eats into the time row width.
        float timeAvail = inner - weatherW - 10;
        // Dynamic stack threshold: measured width of the widest time
        // "88:88" at the minimum readable size, plus safety margin.
        float minTimeSp = Math.max(12f, 15f * scale);
        float neededTimeW = textWidthDp("88:88", minTimeSp, false, fontScale)
                / 0.89f + 3f;
        boolean stacked = timeAvail < neededTimeW;
        rv.setViewVisibility(id("c" + idx + "_timerow"),
                stacked ? View.GONE : View.VISIBLE);
        rv.setViewVisibility(id("c" + idx + "_timerow_v"),
                stacked ? View.VISIBLE : View.GONE);
        // Measure with 88:88 (widest digits) + tnum in XML, so the
        // fitted size never overflows when the minute rolls to 88-like
        // widths. Stacked time gets the full inner width.
        float timeSp = fitSp("88:88", stacked ? inner : timeAvail,
                31f * scale, 13f, false, fontScale);
        rv.setTextViewTextSize(id("c" + idx + "_time"),
                TypedValue.COMPLEX_UNIT_SP, timeSp);
        String wtempText = p.getString(prefix + "_temp", "--") + "°";
        setText(rv, idx, "wtemp", wtempText, ink);
        float wicon = clamp(17f * m.cardScale, 11f, 17f);
        rv.setTextViewTextSize(id("c" + idx + "_wtemp"),
                TypedValue.COMPLEX_UNIT_SP,
                fitSp(wtempText, weatherW - wicon - 2,
                        (narrow ? 12.5f : 14.5f) * scale, 9f, true, fontScale));
        String cond = shortCond(p.getString(prefix + "_cond", "—"))
                .toUpperCase(Locale.ENGLISH);
        setText(rv, idx, "wcond", cond, muted);
        float condSp = fitSp(cond, weatherW,
                (narrow ? 8.5f : 9.5f) * scale, 7f, true, fontScale);
        rv.setTextViewTextSize(id("c" + idx + "_wcond"),
                TypedValue.COMPLEX_UNIT_SP, condSp);
        // Bottom alignment without baselineAligned (which clipped the
        // time digits to the weather column's height): row min-height
        // follows the time size, condition bottom padding compensates
        // the descent difference so its letter bottom = time bottom.
        int condPadPx = dpToPx(ctx, Math.max(2f, (timeSp - condSp) * 0.21f));
        rv.setViewPadding(id("c" + idx + "_wcond"), 0, 0, 0, condPadPx);
        // NOTE: View.setMinimumHeight is NOT a @RemotableViewMethod;
        // setInt reflection on it throws ActionException and the whole
        // widget fails to load. XML android:minHeight is the floor;
        // API 31+ setViewLayoutHeight gives the dynamic height.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            rv.setViewLayoutHeight(id("c" + idx + "_vdivider"),
                    Math.max(18f, timeSp * 1.05f), TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutWidth(id("c" + idx + "_wcol"), weatherW,
                    TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewLayoutHeight(id("c" + idx + (stacked ? "_timerow_v" : "_timerow")),
                    stacked ? timeSp * 1.2f + condSp * 2.6f + 6f
                            : timeSp * 1.22f,
                    TypedValue.COMPLEX_UNIT_DIP);
        }
        // Mirror everything into the stacked arrangement.
        setText(rv, idx, "time_v", timeText, ink);
        setText(rv, idx, "wtemp_v", wtempText, ink);
        setText(rv, idx, "wcond_v", cond, muted);
        rv.setTextViewTextSize(id("c" + idx + "_time_v"),
                TypedValue.COMPLEX_UNIT_SP, timeSp);
        float wtempSpV = fitSp(wtempText, inner - wicon - 2,
                (narrow ? 12.5f : 14.5f) * scale, 9f, true, fontScale);
        rv.setTextViewTextSize(id("c" + idx + "_wtemp_v"),
                TypedValue.COMPLEX_UNIT_SP, wtempSpV);
        rv.setTextViewTextSize(id("c" + idx + "_wcond_v"),
                TypedValue.COMPLEX_UNIT_SP,
                fitSp(cond, inner - wicon - textWidthDp(wtempText, wtempSpV, true, fontScale) - 8,
                        (narrow ? 8.5f : 9.5f) * scale, 7f, true, fontScale));
        rv.setImageViewResource(id("c" + idx + "_wicon_v"),
                Net.weatherIconForCard(code, isDay, !dark));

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
            case "Storm + Hail": return "Hail";
            case "Showers": return "Rain";
            case "Drizzle": return "Driz";
            default: return cond;
        }
    }

    private void setText(RemoteViews rv, int idx, String field, String text, int color) {
        int viewId = id("c" + idx + "_" + field);
        rv.setTextViewText(viewId, text);
        rv.setTextColor(viewId, color);
    }
}
