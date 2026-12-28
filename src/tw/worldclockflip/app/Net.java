package tw.worldclockflip.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationManager;
import android.content.pm.PackageManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class Net {
    public static String get(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent", "WorldClockFlip/1.0");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }

    public static String condition(int code) {
        switch (code) {
            case 0: return "Clear";
            case 1: return "Mainly Clear";
            case 2: return "Partly Cloudy";
            case 3: return "Overcast";
            case 45: case 48: return "Fog";
            case 51: case 53: case 55: return "Drizzle";
            case 56: case 57: return "Freezing Drizzle";
            case 61: return "Light Rain";
            case 63: return "Rain";
            case 65: return "Heavy Rain";
            case 66: case 67: return "Freezing Rain";
            case 71: case 73: case 75: case 77: return "Snow";
            case 80: case 81: case 82: return "Showers";
            case 85: case 86: return "Snow Showers";
            case 95: return "Thunderstorm";
            case 96: case 99: return "Storm + Hail";
            default: return "—";
        }
    }

    public static int weatherIcon(int code, boolean isDay) {
        if (code == 0 || code == 1) return isDay ? R.drawable.ic_sun : R.drawable.ic_moon;
        if (code == 2) return isDay ? R.drawable.ic_partly : R.drawable.ic_partly_night;
        if (code == 3) return R.drawable.ic_cloud;
        if (code == 45 || code == 48) return R.drawable.ic_fog;
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return R.drawable.ic_snow;
        if (code >= 95) return R.drawable.ic_storm;
        return R.drawable.ic_rain;
    }

    /** Weather icon for a city card; pale icons get dark variants on light cards. */
    public static int weatherIconForCard(int code, boolean isDay, boolean lightCard) {
        if (lightCard) {
            if (code == 0 || code == 1)
                return isDay ? R.drawable.ic_sun_day : R.drawable.ic_moon_day;
            if (code == 2) return R.drawable.ic_partly_day;
            if (code == 3) return R.drawable.ic_cloud_day;
            if (code == 45 || code == 48) return R.drawable.ic_fog_day;
            if (code >= 71 && code <= 77 || code == 85 || code == 86)
                return R.drawable.ic_snow_day;
            if (code >= 95) return R.drawable.ic_storm_day;
            return R.drawable.ic_rain_day;
        }
        return weatherIcon(code, isDay);
    }

    /**
     * Fetch weather for a place and return staged display values under
     * prefix, or null on failure. Nothing is written here: the caller
     * commits local + all cards together only when the whole attempt
     * succeeds, so a failure preserves the complete old data.
     */
    public static Map<String, Object> fetchWeatherData(
            String prefix, double lat, double lon) {
        try {
            String url = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                            + "&current=temperature_2m,apparent_temperature,weather_code,is_day"
                            + ",wind_speed_10m,wind_gusts_10m,precipitation"
                            + "&hourly=precipitation_probability"
                            + "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset"
                            + "&timezone=auto&forecast_days=1", lat, lon);
            JSONObject j = new JSONObject(get(url));
            JSONObject cur = j.getJSONObject("current");
            JSONObject daily = j.getJSONObject("daily");
            int code = cur.getInt("weather_code");
            boolean isDay = cur.getInt("is_day") == 1;
            String rain = "--";
            try {
                JSONArray times = j.getJSONObject("hourly").getJSONArray("time");
                JSONArray probs = j.getJSONObject("hourly").getJSONArray("precipitation_probability");
                String curHour = cur.getString("time").substring(0, 13);
                for (int i = 0; i < times.length(); i++) {
                    if (times.getString(i).startsWith(curHour) && !probs.isNull(i)) {
                        rain = String.valueOf(probs.getInt(i));
                        break;
                    }
                }
            } catch (Exception ignored) {}
            // Optional fields for the sky-texture layer; missing values
            // cache as -1 and simply hide that texture, never fail fetch.
            double wind = cur.optDouble("wind_speed_10m", -1);
            double gust = cur.optDouble("wind_gusts_10m", -1);
            double precip = cur.optDouble("precipitation", -1);
            int rainProb = -1;
            try { rainProb = Integer.parseInt(rain); } catch (Exception ignored) {}
            String sunrise = daily.getJSONArray("sunrise").getString(0);
            if (sunrise.length() >= 16) sunrise = sunrise.substring(11, 16);
            String sunset = daily.getJSONArray("sunset").getString(0);
            if (sunset.length() >= 16) sunset = sunset.substring(11, 16);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put(prefix + "_temp", String.valueOf(Math.round(cur.getDouble("temperature_2m"))));
            out.put(prefix + "_feels", String.valueOf(Math.round(cur.getDouble("apparent_temperature"))));
            out.put(prefix + "_cond", condition(code));
            out.put(prefix + "_code", code);
            out.put(prefix + "_isday", isDay);
            out.put(prefix + "_rain", rain);
            out.put(prefix + "_hi", String.valueOf(Math.round(
                    daily.getJSONArray("temperature_2m_max").getDouble(0))));
            out.put(prefix + "_lo", String.valueOf(Math.round(
                    daily.getJSONArray("temperature_2m_min").getDouble(0))));
            out.put(prefix + "_sunrise", sunrise);
            out.put(prefix + "_sunset", sunset);
            out.put(prefix + "_wind", (float) wind);
            out.put(prefix + "_gust", (float) gust);
            out.put(prefix + "_precip", (float) precip);
            out.put(prefix + "_rainprob", rainProb);
            return out;
        } catch (Exception ignored) {
            // Staged only: cached values stay untouched on failure.
            return null;
        }
    }

    /** Compatibility wrapper for a single-place fetch. */
    public static boolean fetchWeather(Context ctx, String prefix,
                                       double lat, double lon) {
        Map<String, Object> data = fetchWeatherData(prefix, lat, lon);
        if (data == null) return false;
        applyStaged(Store.prefs(ctx).edit(), data).apply();
        return true;
    }

    static SharedPreferences.Editor applyStaged(
            SharedPreferences.Editor e, Map<String, Object> data) {
        if (data == null) return e;
        for (Map.Entry<String, Object> en : data.entrySet()) {
            Object v = en.getValue();
            if (v instanceof String) e.putString(en.getKey(), (String) v);
            else if (v instanceof Integer) e.putInt(en.getKey(), (Integer) v);
            else if (v instanceof Long) e.putLong(en.getKey(), (Long) v);
            else if (v instanceof Float) e.putFloat(en.getKey(), (Float) v);
            else if (v instanceof Boolean) e.putBoolean(en.getKey(), (Boolean) v);
        }
        return e;
    }

    /** English place name for coordinates via Android Geocoder (no API key). */
    public static String[] reverseName(Context ctx, double lat, double lon) {
        try {
            android.location.Geocoder g =
                    new android.location.Geocoder(ctx, Locale.ENGLISH);
            java.util.List<android.location.Address> list =
                    g.getFromLocation(lat, lon, 1);
            if (list != null && !list.isEmpty()) {
                android.location.Address a = list.get(0);
                String city = a.getLocality();
                if (city == null || city.isEmpty()) city = a.getSubAdminArea();
                if (city == null || city.isEmpty()) city = a.getAdminArea();
                String country = a.getCountryName();
                String code = a.getCountryCode();
                if (city != null && !city.isEmpty()) {
                    return new String[]{city, country == null ? "" : country,
                            code == null ? "" : code};
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    /** County + township candidates for coordinates (CWA
     *  matching). Geocoder locale is forced to zh-TW; returns
     *  {county, locality, subLocality, subAdminArea} with empty
     *  candidates dropped, or null. County falls back to
     *  subAdminArea when adminArea is missing. */
    public static String[] reverseZh(Context ctx, double lat, double lon) {
        try {
            android.location.Geocoder g = new android.location.Geocoder(
                    ctx, java.util.Locale.forLanguageTag("zh-TW"));
            java.util.List<android.location.Address> list =
                    g.getFromLocation(lat, lon, 1);
            if (list != null && !list.isEmpty()) {
                android.location.Address a = list.get(0);
                String county = a.getAdminArea();
                if (county == null || county.isEmpty())
                    county = a.getSubAdminArea();
                if (county == null || county.isEmpty()) return null;
                java.util.List<String> out =
                        new java.util.ArrayList<>();
                out.add(county);
                for (String cand : new String[]{a.getLocality(),
                        a.getSubLocality(), a.getSubAdminArea(),
                        a.getFeatureName(), a.getAddressLine(0)}) {
                    if (cand != null && !cand.isEmpty()
                            && !out.contains(cand))
                        out.add(cand);
                }
                return out.toArray(new String[0]);
            }
        } catch (Exception ignored) {}
        return null;
    }

    public static double[] localCoords(Context ctx) {
        Object[] r = localCoordsWithSource(ctx);
        return new double[]{(Double) r[0], (Double) r[1]};
    }

    /** Local coordinates plus provenance for diagnostics:
     *  {lat, lon, kind, ageMinutes}. kind is "last-known"
     *  (a provider's last fix, possibly stale), "cached"
     *  (coords saved by an earlier fix; no provider fix now),
     *  or "fallback" (never located: Kaohsiung default).
     *  ageMinutes is the fix age for last-known, else -1. */
    public static Object[] localCoordsWithSource(Context ctx) {
        SharedPreferences p = Store.prefs(ctx);
        if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            try {
                LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
                Location best = null;
                for (String prov : new String[]{LocationManager.GPS_PROVIDER,
                        LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}) {
                    try {
                        Location l = lm.getLastKnownLocation(prov);
                        if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
                    } catch (Exception ignored) {}
                }
                if (best != null) {
                    p.edit().putString("local_lat", String.valueOf(best.getLatitude()))
                            .putString("local_lon", String.valueOf(best.getLongitude()))
                            .putBoolean("local_real", true).apply();
                    long ageMin = Math.max(0,
                            (System.currentTimeMillis() - best.getTime()) / 60000L);
                    return new Object[]{best.getLatitude(),
                            best.getLongitude(), "last-known", ageMin};
                }
            } catch (Exception ignored) {}
        }
        p.edit().putBoolean("local_real", false).apply();
        String la = p.getString("local_lat", null);
        if (la != null) return new Object[]{Double.parseDouble(la),
                Double.parseDouble(p.getString("local_lon", "120.3014")),
                "cached", -1L};
        return new Object[]{Store.KAOHSIUNG.lat, Store.KAOHSIUNG.lon,
                "fallback", -1L};
    }

    public static String encode(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }
}
