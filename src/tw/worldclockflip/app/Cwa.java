package tw.worldclockflip.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.security.KeyStore;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Taiwan Central Weather Administration (CWA) township forecast,
 * bring-your-own-key. Taiwan only: CWA covers Taiwan townships;
 * other countries keep Open-Meteo. The user's authorization key is
 * stored only on their phone, AES-GCM encrypted with an
 * AndroidKeyStore key in a dedicated SharedPreferences file that
 * backup rules exclude — never in source, the public repo, or
 * logs. No key, a
 * non-Taiwan location, or any failure falls back to Open-Meteo.
 *
 * Auth uses the Authorization HTTP header (no "Bearer" prefix),
 * verified against the live API; the key never appears in a URL
 * we log or display.
 */
public class Cwa {
    static final String PREF_KEY = "cwa_key";
    /** Dedicated prefs file for the key; excluded from backup. */
    private static final String SECRET_PREFS = "cwa_secret";
    private static final String PREF_401_AT = "cwa_401_at";
    static final long COOLDOWN_MS = 24L * 60 * 60 * 1000;
    private static final String BASE =
            "https://opendata.cwa.gov.tw/api/v1/rest/datastore/";

    /** County -> F-D0047 3-day township dataset id. */
    private static final Map<String, String> COUNTY_DS = new HashMap<>();
    static {
        String[][] rows = {
                {"宜蘭縣", "001"}, {"桃園市", "005"}, {"新竹縣", "009"},
                {"苗栗縣", "013"}, {"彰化縣", "017"}, {"南投縣", "021"},
                {"雲林縣", "025"}, {"嘉義縣", "029"}, {"屏東縣", "033"},
                {"臺東縣", "037"}, {"花蓮縣", "041"}, {"澎湖縣", "045"},
                {"基隆市", "049"}, {"新竹市", "053"}, {"嘉義市", "057"},
                {"臺北市", "061"}, {"高雄市", "065"}, {"新北市", "069"},
                {"臺中市", "073"}, {"臺南市", "077"}, {"連江縣", "081"},
                {"金門縣", "085"}};
        for (String[] r : rows) COUNTY_DS.put(r[0], "F-D0047-" + r[1]);
        // English county names: some devices' Geocoder returns
        // English despite a zh-TW locale request.
        String[][] en = {
                {"yilancounty", "宜蘭縣"}, {"taoyuancity", "桃園市"},
                {"hsinchucounty", "新竹縣"}, {"miaolicounty", "苗栗縣"},
                {"changhuacounty", "彰化縣"}, {"nantoucounty", "南投縣"},
                {"yunlincounty", "雲林縣"}, {"chiayicounty", "嘉義縣"},
                {"pingtungcounty", "屏東縣"}, {"taitungcounty", "臺東縣"},
                {"hualiencounty", "花蓮縣"}, {"penghucounty", "澎湖縣"},
                {"keelungcity", "基隆市"}, {"hsinchucity", "新竹市"},
                {"chiayicity", "嘉義市"}, {"taipeicity", "臺北市"},
                {"kaohsiungcity", "高雄市"}, {"newtaipeicity", "新北市"},
                {"taichungcity", "臺中市"}, {"tainancity", "臺南市"},
                {"lienchiangcounty", "連江縣"}, {"matsu", "連江縣"},
                {"kinmencounty", "金門縣"}};
        for (String[] r : en) COUNTY_DS.put(r[0], COUNTY_DS.get(r[1]));
    }

    /** Trim and strip CR/LF so a pasted key can never break or
     *  inject into the Authorization header. */
    static String sanitizeKey(String k) {
        if (k == null) return "";
        return k.replace("\r", "").replace("\n", "").trim();
    }

    private static SharedPreferences secretPrefs(Context ctx) {
        return ctx.getSharedPreferences(SECRET_PREFS,
                Context.MODE_PRIVATE);
    }

    // --- Key storage: AndroidKeyStore AES-GCM, no third-party dep.
    // Stored as "enc1:" + Base64(IV || ciphertext). If KeyStore is
    // unavailable on a device we fall back to "plain:" storage in
    // the same backup-excluded private file (still app-private,
    // never logged or uploaded) rather than losing the feature.
    private static SecretKey keyStoreKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias("worldclock_cwa_key")) {
            return ((KeyStore.SecretKeyEntry) ks.getEntry(
                    "worldclock_cwa_key", null)).getSecretKey();
        }
        KeyGenerator gen = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder("worldclock_cwa_key",
                KeyProperties.PURPOSE_ENCRYPT
                        | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                        KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return gen.generateKey();
    }

    private static String encryptKey(String plain) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, keyStoreKey());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] all = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, all, 0, iv.length);
            System.arraycopy(ct, 0, all, iv.length, ct.length);
            return "enc1:" + Base64.encodeToString(all, Base64.NO_WRAP);
        } catch (Exception e) {
            return "plain:" + plain;
        }
    }

    private static String decryptKey(String stored) {
        if (stored == null || stored.isEmpty()) return "";
        if (stored.startsWith("plain:"))
            return sanitizeKey(stored.substring(6));
        if (!stored.startsWith("enc1:")) return sanitizeKey(stored);
        try {
            byte[] all = Base64.decode(stored.substring(5),
                    Base64.NO_WRAP);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, keyStoreKey(),
                    new GCMParameterSpec(128, all, 0, 12));
            return sanitizeKey(new String(
                    c.doFinal(all, 12, all.length - 12),
                    StandardCharsets.UTF_8));
        } catch (Exception e) {
            return "";
        }
    }

    public static String key(Context ctx) {
        String stored = secretPrefs(ctx).getString(PREF_KEY, "");
        if (stored != null && !stored.isEmpty())
            return decryptKey(stored);
        // Migrate a pre-v1.15-fix plaintext key out of the main
        // (backed-up) prefs into the secret file, then delete it.
        String legacy = Store.prefs(ctx).getString(PREF_KEY, "");
        if (legacy != null && !legacy.trim().isEmpty()) {
            String k = sanitizeKey(legacy);
            secretPrefs(ctx).edit()
                    .putString(PREF_KEY, encryptKey(k)).apply();
            Store.prefs(ctx).edit().remove(PREF_KEY).apply();
            return k;
        }
        return "";
    }

    public static void saveKey(Context ctx, String k) {
        String clean = sanitizeKey(k);
        SharedPreferences.Editor e = secretPrefs(ctx).edit()
                .remove(PREF_401_AT); // new key: end any 401 cooldown
        if (clean.isEmpty()) e.remove(PREF_KEY);
        else e.putString(PREF_KEY, encryptKey(clean));
        e.apply();
        Store.prefs(ctx).edit().remove(PREF_KEY).apply();
    }

    public static void clearKey(Context ctx) {
        secretPrefs(ctx).edit().remove(PREF_KEY)
                .remove(PREF_401_AT).apply();
        Store.prefs(ctx).edit().remove(PREF_KEY).apply();
        // local_source is written only by the fetch caller
        // (WidgetProvider), never here.
    }

    /** True while a 401 cooldown is active (24 h from the 401,
     *  ended early by saving a key or a successful Test). */
    static boolean inCooldown(long nowMs, long atMs) {
        return atMs > 0 && nowMs - atMs < COOLDOWN_MS;
    }

    private static boolean coolingDown(Context ctx) {
        return inCooldown(System.currentTimeMillis(),
                secretPrefs(ctx).getLong(PREF_401_AT, 0));
    }

    private static void note401(Context ctx) {
        secretPrefs(ctx).edit().putLong(PREF_401_AT,
                System.currentTimeMillis()).apply();
    }

    private static void clearCooldown(Context ctx) {
        secretPrefs(ctx).edit().remove(PREF_401_AT).apply();
    }

    /** Normalize 台->臺 and strip spaces for name matching. */
    static String norm(String s) {
        if (s == null) return "";
        return s.replace("台", "臺").replace(" ", "").trim();
    }

    /** Township name normalized for matching: 台->臺, no spaces,
     *  and one trailing 市/區/鄉/鎮 suffix stripped, so Geocoder
     *  "前鎮區" / "前鎮" / dataset "前鎮區" all compare equal.
     *  A name that is only a suffix (e.g. "區") is left alone. */
    static String normTownship(String s) {
        String n = norm(s);
        if (n.length() > 1) {
            char last = n.charAt(n.length() - 1);
            if (last == '市' || last == '區' || last == '鄉'
                    || last == '鎮')
                n = n.substring(0, n.length() - 1);
        }
        return n;
    }

    /** Township name match tolerant of a missing/extra suffix:
     *  "前鎮區"="前鎮區", "前鎮"="前鎮區", "斗六"="斗六市".
     *  (Comparing only suffix-stripped forms would turn the
     *  already-bare "前鎮" into "前" and miss.) */
    static boolean townshipMatches(String a, String b) {
        return norm(a).equals(norm(b))
                || normTownship(a).equals(normTownship(b))
                || norm(a).equals(normTownship(b))
                || normTownship(a).equals(norm(b));
    }

    static String datasetForCounty(String county) {
        if (county == null) return null;
        String ds = COUNTY_DS.get(norm(county));
        if (ds != null) return ds;
        // English fallback (Geocoder ignoring the zh-TW locale).
        String en = county.toLowerCase(Locale.ROOT)
                .replace(" ", "").replace("-", "");
        return COUNTY_DS.get(en);
    }

    /** Taiwan pre-filter boxes: main island + Penghu, Kinmen,
     *  Matsu (Lienchiang). Tight enough to exclude the mainland
     *  coast (Xiamen/Fuzhou/Shantou); the county-name check in
     *  fetchLocal is the authoritative gate. */
    static boolean inTaiwanBox(double lat, double lon) {
        if (lat >= 21.8 && lat <= 25.4 && lon >= 119.3 && lon <= 122.1)
            return true; // main island + Penghu + Green/Orchid Is.
        if (lat >= 24.35 && lat <= 24.55 && lon >= 118.2 && lon <= 118.55)
            return true; // Kinmen (Xiamen at lon 118.09 excluded)
        if (lat >= 25.95 && lat <= 26.35 && lon >= 119.85 && lon <= 120.55)
            return true; // Matsu / Lienchiang
        return false;
    }

    private static String get(String dataset, String key) throws Exception {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(BASE + dataset).openConnection();
        // Bounded timeouts; callers always run on a background
        // thread (WidgetProvider fetch thread / settings Test).
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "WorldClockFlip/1.15");
        conn.setRequestProperty("accept", "application/json");
        // Header auth (verified live); key stays out of the URL.
        conn.setRequestProperty("Authorization", sanitizeKey(key));
        int code = conn.getResponseCode();
        if (code != 200) throw new Exception("HTTP " + code);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }

    /** Chinese weather phenomenon -> {English condition, WMO-ish code}. */
    static Object[] mapWx(String wx) {
        String w = wx == null ? "" : wx;
        if (w.contains("雷")) return new Object[]{"Thunderstorm", 95};
        if (w.contains("雪")) return new Object[]{"Snow", 71};
        if (w.contains("霧")) return new Object[]{"Fog", 45};
        if (w.contains("大雨") || w.contains("豪雨"))
            return new Object[]{"Heavy Rain", 65};
        if (w.contains("雨")) return new Object[]{"Rain", 63};
        if (w.equals("晴")) return new Object[]{"Clear", 0};
        if (w.contains("晴時多雲") || w.contains("多雲時晴"))
            return new Object[]{"Partly Cloudy", 2};
        if (w.contains("陰")) return new Object[]{"Overcast", 3};
        if (w.contains("多雲")) return new Object[]{"Partly Cloudy", 2};
        return new Object[]{"Cloudy", 3};
    }

    private static final DateTimeFormatter TS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Value of an element at the period containing now (Taipei),
     *  else the next period, else the first. Null when absent. */
    static String valueAt(JSONArray times, LocalDateTime now) {
        String next = null;
        for (int i = 0; i < times.length(); i++) {
            JSONObject t = times.optJSONObject(i);
            if (t == null) continue;
            JSONArray vals = t.optJSONArray("elementValue");
            if (vals == null || vals.length() == 0) continue;
            String v = vals.optJSONObject(0) == null ? null
                    : vals.optJSONObject(0).optString("value", null);
            if (v == null || v.isEmpty() || "-".equals(v)) continue;
            try {
                LocalDateTime start = LocalDateTime.parse(
                        t.optString("startTime"), TS);
                LocalDateTime end = LocalDateTime.parse(
                        t.optString("endTime"), TS);
                if (!now.isBefore(start) && now.isBefore(end)) return v;
                if (next == null && start.isAfter(now)) next = v;
            } catch (Exception ignored) {
                if (next == null) next = v;
            }
        }
        return next;
    }

    /** Parse one township location object into display values.
     *  Returns null when the essentials are missing. Pure logic,
     *  unit-tested with sample JSON. */
    static Map<String, String> parseTownship(JSONObject loc,
                                             LocalDateTime now) {
        try {
            JSONArray elements = loc.getJSONArray("weatherElement");
            Map<String, JSONArray> byName = new HashMap<>();
            for (int i = 0; i < elements.length(); i++) {
                JSONObject e = elements.getJSONObject(i);
                byName.put(e.optString("elementName"),
                        e.optJSONArray("time"));
            }
            String temp = valueAt(byName.get("溫度"), now);
            if (temp == null) return null;
            Map<String, String> out = new HashMap<>();
            out.put("temp", String.valueOf(Math.round(
                    Double.parseDouble(temp))));
            String feels = valueAt(byName.get("體感溫度"), now);
            out.put("feels", feels == null ? out.get("temp")
                    : String.valueOf(Math.round(Double.parseDouble(feels))));
            String rain = valueAt(byName.get("3小時降雨機率"), now);
            if (rain == null) rain = valueAt(byName.get("降雨機率"), now);
            out.put("rain", rain == null ? "--"
                    : String.valueOf(Math.round(Double.parseDouble(rain))));
            String wx = valueAt(byName.get("天氣現象"), now);
            Object[] mapped = mapWx(wx);
            out.put("cond", (String) mapped[0]);
            out.put("code", String.valueOf(mapped[1]));
            // Today's hi/lo from the temperature periods.
            JSONArray tTimes = byName.get("溫度");
            double hi = -99, lo = 99;
            for (int i = 0; i < tTimes.length(); i++) {
                JSONObject t = tTimes.optJSONObject(i);
                if (t == null) continue;
                String start = t.optString("startTime", "");
                if (!start.startsWith(now.toLocalDate().toString())) continue;
                JSONArray vals = t.optJSONArray("elementValue");
                if (vals == null || vals.length() == 0) continue;
                try {
                    double v = Double.parseDouble(
                            vals.getJSONObject(0).optString("value"));
                    hi = Math.max(hi, v);
                    lo = Math.min(lo, v);
                } catch (Exception ignored) {}
            }
            if (hi > -99) {
                out.put("hi", String.valueOf(Math.round(hi)));
                out.put("lo", String.valueOf(Math.round(lo)));
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /** Find a township in a county dataset response by any of
     *  the candidate names (Geocoder locality / subLocality /
     *  subAdminArea). Returns null when nothing matches — the
     *  caller then falls back to Open-Meteo rather than showing
     *  some other township's weather. */
    static JSONObject findTownship(JSONObject root,
                                   String... candidates) {
        try {
            JSONArray locations = root.getJSONObject("records")
                    .getJSONArray("locations");
            if (locations.length() == 0) return null;
            JSONArray locs = locations.getJSONObject(0)
                    .getJSONArray("location");
            for (String cand : candidates) {
                if (norm(cand).isEmpty()) continue;
                for (int i = 0; i < locs.length(); i++) {
                    JSONObject l = locs.getJSONObject(i);
                    if (townshipMatches(cand,
                            l.optString("locationName")))
                        return l;
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Try CWA for the local place. On success overrides the local_*
     * display cache (temp/feels/cond/code/rain/hi/lo) but NOT
     * local_source — the caller writes that uniformly. Sunrise/
     * sunset/wind stay from Open-Meteo. Returns false on no key /
     * 401 cooldown / not Taiwan / county or township match failure
     * / any error, leaving the Open-Meteo cache untouched.
     * Blocking: call off the UI thread.
     */
    public static boolean fetchLocal(Context ctx, double lat, double lon) {
        String key = key(ctx);
        if (key.isEmpty() || coolingDown(ctx)
                || !inTaiwanBox(lat, lon)) return false;
        try {
            String[] zh = Net.reverseZh(ctx, lat, lon);
            if (zh == null) return false;
            String county = zh[0];
            String ds = datasetForCounty(county);
            if (ds == null) return false;
            JSONObject root = new JSONObject(get(ds, key));
            if (!"true".equals(root.optString("success"))) return false;
            String[] cands = new String[zh.length - 1];
            System.arraycopy(zh, 1, cands, 0, cands.length);
            JSONObject loc = findTownship(root, cands);
            if (loc == null) return false;
            LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Taipei"));
            Map<String, String> v = parseTownship(loc, now);
            if (v == null) return false;
            SharedPreferences.Editor e = Store.prefs(ctx).edit()
                    .putString("local_temp", v.get("temp"))
                    .putString("local_feels", v.get("feels"))
                    .putString("local_cond", v.get("cond"))
                    .putInt("local_code", Integer.parseInt(v.get("code")))
                    .putString("local_rain", v.get("rain"))
                    .putString("cwa_place", county
                            + loc.optString("locationName", ""));
            try {
                e.putInt("local_rainprob", Integer.parseInt(v.get("rain")));
            } catch (Exception ignored) {}
            if (v.containsKey("hi")) {
                e.putString("local_hi", v.get("hi"))
                 .putString("local_lo", v.get("lo"));
            }
            e.apply();
            clearCooldown(ctx);
            return true;
        } catch (Exception e) {
            // A rejected key must not be retried every fetch cycle:
            // cool down 24 h (ended by saving a key / Test success).
            if (e.getMessage() != null
                    && e.getMessage().contains("401"))
                note401(ctx);
            return false;
        }
    }

    /** Test a key from settings. Bypasses the 401 cooldown; a
     *  success clears it, a 401 on the saved key restarts it.
     *  Returns a user-facing message; never includes the key.
     *  Blocking: call off the UI thread. */
    public static String testKey(Context ctx, String key) {
        String clean = sanitizeKey(key);
        if (clean.isEmpty())
            return "Enter your CWA authorization key first.";
        try {
            double[] c = Net.localCoords(ctx);
            String[] zh = inTaiwanBox(c[0], c[1])
                    ? Net.reverseZh(ctx, c[0], c[1]) : null;
            String county = zh == null ? "高雄市" : zh[0];
            String ds = datasetForCounty(county);
            if (ds == null) { county = "高雄市"; ds = "F-D0047-065"; }
            JSONObject root = new JSONObject(get(ds, clean));
            if (!"true".equals(root.optString("success")))
                return "CWA rejected the key. Check it and try again.";
            clearCooldown(ctx);
            String[] cands = zh == null ? new String[0]
                    : java.util.Arrays.copyOfRange(zh, 1, zh.length);
            JSONObject loc = findTownship(root, cands);
            if (loc == null)
                return "OK — key works (township not matched here; "
                        + "widget will fall back to Open-Meteo).";
            LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Taipei"));
            Map<String, String> v = parseTownship(loc, now);
            if (v == null) return "Key works, but no forecast parsed.";
            return "OK — " + county + loc.optString("locationName", "")
                    + ": " + v.get("cond") + " " + v.get("temp")
                    + "°, rain " + v.get("rain") + "%";
        } catch (Exception e) {
            String m = e.getMessage();
            if (m != null && m.contains("401")) {
                if (clean.equals(key(ctx))) note401(ctx);
                return "401 — key not accepted. Re-copy the full key "
                        + "from opendata.cwa.gov.tw.";
            }
            return "Test failed (" + (m == null ? "network" : m)
                    + "). Check connection and try again.";
        }
    }
}
