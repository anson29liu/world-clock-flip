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
import java.util.LinkedHashMap;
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
        if (lat >= 25.95 && lat <= 26.45 && lon >= 119.85 && lon <= 120.55)
            return true; // Matsu / Lienchiang (incl. Dongyin)
        return false;
    }

    private static String get(String dataset, String key) throws Exception {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(BASE + dataset).openConnection();
        // Bounded timeouts; callers always run on a background
        // thread (WidgetProvider fetch thread / settings Test).
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "WorldClockFlip/1.17");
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

    /** Case-tolerant field access: CWA adjusted data tags in
     *  2024-12; accept both records.locations/locationName and
     *  the documented Locations/LocationName capital forms so a
     *  tag-case change can never silently break matching. */
    static JSONArray optArr(JSONObject o, String lower, String upper) {
        JSONArray a = o == null ? null : o.optJSONArray(lower);
        return a != null ? a : (o == null ? null : o.optJSONArray(upper));
    }

    static String optStr(JSONObject o, String lower, String upper) {
        if (o == null) return "";
        String v = o.optString(lower, "");
        return v.isEmpty() ? o.optString(upper, "") : v;
    }

    /** elementValue[0] payload: "value" in the current API, or a
     *  named field (Temperature / Weather / ...) in the adjusted
     *  tags. Skips the measures/unit field. */
    static String elementValue(JSONObject ev) {
        if (ev == null) return null;
        String v = ev.optString("value", null);
        if (v != null && !v.isEmpty()) return v;
        java.util.Iterator<String> it = ev.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (k.equalsIgnoreCase("measures")
                    || k.equalsIgnoreCase("unit")) continue;
            v = ev.optString(k, null);
            if (v != null && !v.isEmpty()) return v;
        }
        return null;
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
            JSONArray vals = optArr(t, "elementValue", "ElementValue");
            if (vals == null || vals.length() == 0) continue;
            String v = elementValue(vals.optJSONObject(0));
            if (v == null || v.isEmpty() || "-".equals(v)) continue;
            try {
                LocalDateTime start = LocalDateTime.parse(
                        optStr(t, "startTime", "StartTime"), TS);
                LocalDateTime end = LocalDateTime.parse(
                        optStr(t, "endTime", "EndTime"), TS);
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
            JSONArray elements = optArr(loc, "weatherElement",
                    "WeatherElement");
            if (elements == null) return null;
            Map<String, JSONArray> byName = new HashMap<>();
            for (int i = 0; i < elements.length(); i++) {
                JSONObject e = elements.getJSONObject(i);
                byName.put(optStr(e, "elementName", "ElementName"),
                        optArr(e, "time", "Time"));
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
                String start = optStr(t, "startTime", "StartTime");
                if (!start.startsWith(now.toLocalDate().toString())) continue;
                JSONArray vals = optArr(t, "elementValue",
                        "ElementValue");
                if (vals == null || vals.length() == 0) continue;
                try {
                    double v = Double.parseDouble(
                            elementValue(vals.getJSONObject(0)));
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

    /** English / romanization variants of major townships ->
     *  Chinese dataset name. Some devices' Geocoder returns an
     *  English locality ("Zhubei City", older "Chupei") despite
     *  a zh-TW locale request. Keys are lowercased with spaces,
     *  hyphens and a trailing city/district/township stripped. */
    private static final Map<String, String> EN_TOWNSHIP = new HashMap<>();
    static {
        String[][] en = {
                {"zhubei", "竹北市"}, {"chupei", "竹北市"},
                {"jhubei", "竹北市"}, {"zhudong", "竹東鎮"},
                {"chutung", "竹東鎮"}, {"hukou", "湖口鄉"},
                {"xinfeng", "新豐鄉"}, {"xinpu", "新埔鎮"},
                {"guanxi", "關西鎮"}, {"zhongli", "中壢區"},
                {"chungli", "中壢區"}, {"taoyuan", "桃園區"},
                {"banqiao", "板橋區"}, {"panchiao", "板橋區"},
                {"tamsui", "淡水區"}, {"danshui", "淡水區"},
                {"xindian", "新店區"}, {"shilin", "士林區"},
                {"beitou", "北投區"}, {"neihu", "內湖區"},
                {"wenshan", "文山區"}, {"zhongzheng", "中正區"},
                {"daan", "大安區"}, {"xinyi", "信義區"},
                {"sanchong", "三重區"}, {"zhonghe", "中和區"},
                {"xinzhuang", "新莊區"}, {"fengyuan", "豐原區"},
                {"dali", "大里區"}, {"yongkang", "永康區"},
                {"anping", "安平區"}, {"zuoying", "左營區"},
                {"fengshan", "鳳山區"}, {"qianzhen", "前鎮區"},
                {"yilan", "宜蘭市"}, {"luodong", "羅東鎮"},
                {"miaoli", "苗栗市"}, {"toufen", "頭份市"},
                {"zhunan", "竹南鎮"}, {"changhua", "彰化市"},
                {"yuanlin", "員林市"}, {"nantou", "南投市"},
                {"caotun", "草屯鎮"}, {"puli", "埔里鎮"},
                {"douliu", "斗六市"}, {"touliu", "斗六市"},
                {"taibao", "太保市"}, {"puzi", "朴子市"},
                {"pingtung", "屏東市"}, {"chaozhou", "潮州鎮"},
                {"hengchun", "恆春鎮"}, {"taitung", "臺東市"},
                {"hualien", "花蓮市"}, {"jian", "吉安鄉"},
                {"magong", "馬公市"}, {"keelung", "仁愛區"},
                {"jinmen", "金城鎮"}, {"kinmen", "金城鎮"}};
        for (String[] r : en) EN_TOWNSHIP.put(r[0], r[1]);
    }

    /** Chinese name for an English Geocoder locality, else null. */
    static String englishTownship(String cand) {
        if (cand == null) return null;
        String k = cand.toLowerCase(Locale.ROOT)
                .replace(" ", "").replace("-", "").replace("'", "");
        for (String suf : new String[]{"township", "district",
                "city", "town"}) {
            if (k.endsWith(suf) && k.length() > suf.length()) {
                k = k.substring(0, k.length() - suf.length());
                break;
            }
        }
        return EN_TOWNSHIP.get(k);
    }

    /** All 22 Chinese county names, for address-line checks. */
    private static final String[] COUNTY_NAMES = {
            "宜蘭縣", "桃園市", "新竹縣", "苗栗縣", "彰化縣",
            "南投縣", "雲林縣", "嘉義縣", "屏東縣", "臺東縣",
            "花蓮縣", "澎湖縣", "基隆市", "新竹市", "嘉義市",
            "臺北市", "高雄市", "新北市", "臺中市", "臺南市",
            "連江縣", "金門縣"};

    /** Address-line containment match, guarded against false
     *  hits (a road or a same-named township in another county):
     *  the candidate must contain the full township name (stem
     *  + 區/鄉/鎮/市 suffix) with no conflicting county name,
     *  or the bare stem together with this dataset's county
     *  name. A bare stem alone ("竹北路…") never matches. */
    static boolean addressLineMatches(String cand, String name,
                                      String county) {
        String c = norm(cand), n = norm(name), co = norm(county);
        if (c.isEmpty() || n.isEmpty()) return false;
        if (c.contains(n)) {
            // Reject when the address names a different county
            // (e.g. 基隆市中正區 against the 臺北市 dataset).
            for (String other : COUNTY_NAMES) {
                if (!norm(other).equals(co) && c.contains(norm(other))
                        && (co.isEmpty() || !c.contains(co)))
                    return false;
            }
            return true;
        }
        String stem = normTownship(n);
        // Stem must be >= 2 chars: 東區/西區 stems are a single
        // character that appears in countless road names.
        return stem.length() >= 2 && !co.isEmpty()
                && c.contains(stem) && c.contains(co);
    }

    /** Find a township in a county dataset response by any of
     *  the candidate names (Geocoder locality / subLocality /
     *  subAdminArea / address line). Returns null when nothing
     *  matches — the caller then falls back to Open-Meteo
     *  rather than showing some other township's weather. */
    static JSONObject findTownship(JSONObject root,
                                   String... candidates) {
        try {
            JSONObject records = root.optJSONObject("records");
            JSONArray locations = optArr(records, "locations",
                    "Locations");
            if (locations == null || locations.length() == 0)
                return null;
            String county = optStr(locations.getJSONObject(0),
                    "locationsName", "LocationsName");
            JSONArray locs = optArr(locations.getJSONObject(0),
                    "location", "Location");
            if (locs == null) return null;
            for (String cand : candidates) {
                if (norm(cand).isEmpty()) continue;
                String enName = englishTownship(cand);
                for (int i = 0; i < locs.length(); i++) {
                    JSONObject l = locs.getJSONObject(i);
                    String name = optStr(l, "locationName",
                            "LocationName");
                    if (townshipMatches(cand, name)
                            || (enName != null
                            && townshipMatches(enName, name))
                            || addressLineMatches(cand, name, county))
                        return l;
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Approximate representative points of major townships/
     *  districts (several per county, incl. offshore islands
     *  and mountain townships), used ONLY when Geocoder name
     *  matching fails (e.g. Zhubei, where the device Geocoder
     *  may return an English locality or the neighbouring
     *  Hsinchu City as admin area, so "竹北市" never matches
     *  the fetched county dataset). Areas with no point within
     *  NEAREST_MAX_KM are deliberately NOT covered: they fall
     *  back to Open-Meteo rather than risk a wrong township.
     *  {county, township, lat, lon} */
    static final double NEAREST_MAX_KM = 8.0;
    /** Cross-county nearest is adopted only when this close… */
    static final double NEAREST_CROSS_MAX_KM = 6.0;
    /** …and at least this much nearer than the same-county best. */
    static final double NEAREST_CROSS_GAP_KM = 2.0;
    /** Same-county distance weight in the comparison. */
    static final double NEAREST_SAME_WEIGHT = 0.7;
    private static final Object[][] CENTROIDS = {
        {"宜蘭縣","宜蘭市",24.702,121.738},{"宜蘭縣","羅東鎮",24.677,121.769},
        {"宜蘭縣","礁溪鄉",24.821,121.772},{"宜蘭縣","蘇澳鎮",24.596,121.851},
        {"宜蘭縣","冬山鄉",24.635,121.791},{"宜蘭縣","大同鄉",24.675,121.605},
        {"桃園市","桃園區",24.994,121.300},{"桃園市","中壢區",24.954,121.225},
        {"桃園市","龍潭區",24.864,121.215},{"桃園市","大溪區",24.881,121.287},
        {"桃園市","楊梅區",24.912,121.146},{"桃園市","復興區",24.820,121.352},
        {"新竹縣","竹北市",24.838,121.012},{"新竹縣","竹東鎮",24.739,121.088},
        {"新竹縣","湖口鄉",24.900,120.995},{"新竹縣","新豐鄉",24.898,120.968},
        {"新竹縣","新埔鎮",24.845,121.070},{"新竹縣","關西鎮",24.790,121.177},
        {"新竹縣","北埔鄉",24.700,121.057},{"新竹縣","尖石鄉",24.709,121.204},
        {"新竹縣","五峰鄉",24.637,121.124},
        {"苗栗縣","苗栗市",24.560,120.821},{"苗栗縣","頭份市",24.685,120.908},
        {"苗栗縣","竹南鎮",24.684,120.873},{"苗栗縣","苑裡鎮",24.442,120.655},
        {"苗栗縣","通霄鎮",24.490,120.678},{"苗栗縣","大湖鄉",24.425,120.865},
        {"苗栗縣","南庄鄉",24.600,120.999},{"苗栗縣","泰安鄉",24.467,120.917},
        {"彰化縣","彰化市",24.081,120.538},{"彰化縣","員林市",23.958,120.572},
        {"彰化縣","鹿港鎮",24.058,120.434},{"彰化縣","二林鎮",23.904,120.369},
        {"彰化縣","北斗鎮",23.873,120.524},{"彰化縣","溪湖鎮",23.960,120.479},
        {"南投縣","南投市",23.913,120.684},{"南投縣","草屯鎮",23.978,120.687},
        {"南投縣","埔里鎮",23.967,120.967},{"南投縣","竹山鎮",23.756,120.677},
        {"南投縣","集集鎮",23.828,120.785},{"南投縣","魚池鄉",23.893,120.933},
        {"南投縣","仁愛鄉",24.024,121.134},{"南投縣","信義鄉",23.699,120.864},
        {"雲林縣","斗六市",23.709,120.543},{"雲林縣","斗南鎮",23.677,120.478},
        {"雲林縣","虎尾鎮",23.708,120.433},{"雲林縣","西螺鎮",23.800,120.466},
        {"雲林縣","北港鎮",23.567,120.304},{"雲林縣","麥寮鄉",23.754,120.252},
        {"嘉義縣","太保市",23.458,120.333},{"嘉義縣","朴子市",23.465,120.244},
        {"嘉義縣","民雄鄉",23.551,120.431},{"嘉義縣","大林鎮",23.603,120.466},
        {"嘉義縣","梅山鄉",23.581,120.556},{"嘉義縣","阿里山鄉",23.510,120.805},
        {"嘉義縣","布袋鎮",23.379,120.164},{"嘉義縣","東石鄉",23.459,120.148},
        {"屏東縣","屏東市",22.673,120.487},{"屏東縣","潮州鎮",22.551,120.541},
        {"屏東縣","東港鎮",22.462,120.447},{"屏東縣","恆春鎮",21.945,120.746},
        {"屏東縣","內埔鄉",22.614,120.565},{"屏東縣","枋寮鄉",22.363,120.595},
        {"屏東縣","萬丹鄉",22.586,120.488},{"屏東縣","霧臺鄉",22.742,120.714},
        {"臺東縣","臺東市",22.758,121.144},{"臺東縣","成功鎮",23.099,121.371},
        {"臺東縣","關山鎮",23.047,121.161},{"臺東縣","池上鄉",23.122,121.218},
        {"臺東縣","太麻里鄉",22.616,120.978},{"臺東縣","大武鄉",22.342,120.896},
        {"臺東縣","綠島鄉",22.661,121.490},{"臺東縣","蘭嶼鄉",22.046,121.556},
        {"花蓮縣","花蓮市",23.991,121.602},{"花蓮縣","吉安鄉",23.967,121.568},
        {"花蓮縣","玉里鎮",23.339,121.317},{"花蓮縣","鳳林鎮",23.746,121.453},
        {"花蓮縣","新城鄉",24.130,121.645},{"花蓮縣","秀林鄉",24.114,121.624},
        {"花蓮縣","瑞穗鄉",23.500,121.377},{"花蓮縣","光復鄉",23.669,121.420},
        {"澎湖縣","馬公市",23.570,119.579},{"澎湖縣","湖西鄉",23.592,119.667},
        {"澎湖縣","白沙鄉",23.658,119.600},{"澎湖縣","西嶼鄉",23.595,119.508},
        {"澎湖縣","望安鄉",23.371,119.500},{"澎湖縣","七美鄉",23.205,119.430},
        {"基隆市","仁愛區",25.128,121.741},{"基隆市","中正區",25.141,121.768},
        {"基隆市","安樂區",25.131,121.711},{"基隆市","七堵區",25.096,121.710},
        {"新竹市","東區",24.801,120.971},{"新竹市","北區",24.821,120.963},
        {"新竹市","香山區",24.763,120.925},
        {"嘉義市","東區",23.481,120.456},{"嘉義市","西區",23.478,120.438},
        {"臺北市","中正區",25.032,121.519},{"臺北市","大安區",25.026,121.543},
        {"臺北市","信義區",25.030,121.565},{"臺北市","士林區",25.093,121.525},
        {"臺北市","內湖區",25.069,121.589},{"臺北市","文山區",24.989,121.575},
        {"臺北市","北投區",25.132,121.501},
        {"新北市","板橋區",25.011,121.461},{"新北市","新莊區",25.036,121.450},
        {"新北市","中和區",24.999,121.500},{"新北市","三重區",25.062,121.487},
        {"新北市","淡水區",25.169,121.445},{"新北市","新店區",24.968,121.541},
        {"新北市","汐止區",25.066,121.640},{"新北市","土城區",24.972,121.444},
        {"新北市","樹林區",24.991,121.424},{"新北市","三峽區",24.934,121.369},
        {"新北市","瑞芳區",25.109,121.806},{"新北市","烏來區",24.865,121.551},
        {"臺中市","西屯區",24.162,120.617},{"臺中市","豐原區",24.253,120.720},
        {"臺中市","大里區",24.099,120.680},{"臺中市","北屯區",24.177,120.690},
        {"臺中市","沙鹿區",24.233,120.568},{"臺中市","大甲區",24.348,120.622},
        {"臺中市","太平區",24.126,120.718},{"臺中市","霧峰區",24.065,120.697},
        {"臺中市","和平區",24.198,121.010},
        {"臺南市","東區",22.980,120.228},{"臺南市","永康區",23.022,120.253},
        {"臺南市","安平區",22.992,120.165},{"臺南市","新營區",23.308,120.317},
        {"臺南市","佳里區",23.160,120.176},{"臺南市","麻豆區",23.181,120.248},
        {"臺南市","善化區",23.130,120.296},{"臺南市","玉井區",23.124,120.461},
        {"高雄市","前鎮區",22.575,120.318},{"高雄市","鳳山區",22.627,120.356},
        {"高雄市","左營區",22.687,120.293},{"高雄市","三民區",22.650,120.323},
        {"高雄市","岡山區",22.796,120.295},{"高雄市","旗山區",22.888,120.482},
        {"高雄市","美濃區",22.901,120.541},{"高雄市","林園區",22.509,120.397},
        {"金門縣","金城鎮",24.432,118.318},{"金門縣","金湖鎮",24.454,118.413},
        {"金門縣","金沙鎮",24.490,118.419},{"金門縣","金寧鄉",24.457,118.329},
        {"金門縣","烈嶼鄉",24.431,118.237},
        {"連江縣","南竿鄉",26.150,119.935},{"連江縣","北竿鄉",26.222,119.999},
        {"連江縣","莒光鄉",25.960,119.935},{"連江縣","東引鄉",26.368,120.485},
    };

    static double haversineKm(double lat1, double lon1,
                              double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** Nearest known township representative point, as
     *  {county, township, actualDistanceKm}, else null.
     *  Rules (Gemini v1.16 review): overall cap NEAREST_MAX_KM
     *  (8 km); same-county candidates (countyHint from the
     *  Geocoder) compete at NEAREST_SAME_WEIGHT (0.7x) of their
     *  actual distance; a cross-county point is adopted only
     *  when it is < NEAREST_CROSS_MAX_KM (6 km) away AND more
     *  than NEAREST_CROSS_GAP_KM (2 km) nearer (actual) than
     *  the same-county best AND still wins the weighted
     *  comparison. With no usable county hint, plain nearest
     *  within the cap. Beyond the cap: null -> Open-Meteo. */
    static Object[] nearestPlace(double lat, double lon,
                                 String countyHint) {
        String hint = norm(countyHint);
        boolean hasHint = datasetForCounty(countyHint) != null;
        Object[] bestSame = null, bestCross = null, bestAny = null;
        double sameKm = Double.MAX_VALUE, crossKm = Double.MAX_VALUE,
                anyKm = Double.MAX_VALUE;
        for (Object[] c : CENTROIDS) {
            double km = haversineKm(lat, lon,
                    (Double) c[2], (Double) c[3]);
            if (km < anyKm) {
                anyKm = km;
                bestAny = new Object[]{c[0], c[1], km};
            }
            if (hasHint && norm((String) c[0]).equals(hint)) {
                if (km < sameKm) {
                    sameKm = km;
                    bestSame = new Object[]{c[0], c[1], km};
                }
            } else if (km < crossKm) {
                crossKm = km;
                bestCross = new Object[]{c[0], c[1], km};
            }
        }
        if (!hasHint)
            return anyKm <= NEAREST_MAX_KM ? bestAny : null;
        boolean crossOk = bestCross != null
                && crossKm < NEAREST_CROSS_MAX_KM
                && (bestSame == null
                    || sameKm - crossKm > NEAREST_CROSS_GAP_KM)
                && crossKm < NEAREST_SAME_WEIGHT * sameKm;
        if (crossOk) return bestCross;
        return sameKm <= NEAREST_MAX_KM ? bestSame : null;
    }

    static Object[] nearestPlace(double lat, double lon) {
        return nearestPlace(lat, lon, null);
    }

    /** One-line diagnostic for the settings Test result, safe to
     *  screenshot: coordinates rounded to 2 decimals, coordinate
     *  source, judged county, Geocoder candidates, nearest known
     *  township + distance, dataset id. Never contains the key. */
    static String diagLine(double lat, double lon, String src,
            String county, String[] cands, Object[] near,
            String dataset) {
        StringBuilder d = new StringBuilder("\nDiag: ");
        d.append(String.format(Locale.US, "%.2f,%.2f", lat, lon));
        if (src != null) d.append(" (").append(src).append(")");
        d.append(" county=").append(county == null ? "?" : county);
        d.append(" cands=[");
        if (cands != null) {
            for (int i = 0; i < cands.length; i++) {
                if (i > 0) d.append("/");
                d.append(cands[i]);
            }
        }
        d.append("] nearest=");
        if (near == null) d.append("none");
        else d.append(near[0]).append(near[1]).append(" ")
                .append(String.format(Locale.US, "%.1fkm",
                        (Double) near[2]));
        d.append(" dataset=").append(dataset == null ? "?" : dataset);
        return d.toString();
    }

    /** Resolve a township location: name match first; on failure,
     *  nearest-centroid fallback (fetching that county's dataset
     *  when it differs, e.g. Geocoder said Hsinchu City but the
     *  coordinates are in Zhubei, Hsinchu County). Returns
     *  {county, JSONObject location} or null. diag (nullable)
     *  collects the nearest place for the Test diagnostic. */
    private static Object[] resolveTownship(String key, String county,
            JSONObject root, String[] cands, double lat, double lon,
            Object[][] diagNear)
            throws Exception {
        JSONObject loc = findTownship(root, cands);
        if (loc != null) return new Object[]{county, loc};
        Object[] near = nearestPlace(lat, lon, county);
        if (diagNear != null) diagNear[0] = near;
        if (near == null) return null;
        String nearCounty = (String) near[0];
        String nearTown = (String) near[1];
        if (norm(nearCounty).equals(norm(county))) {
            loc = findTownship(root, nearTown);
        } else {
            String ds = datasetForCounty(nearCounty);
            if (ds == null) return null;
            JSONObject root2 = new JSONObject(get(ds, key));
            if (!"true".equals(root2.optString("success"))) return null;
            loc = findTownship(root2, nearTown);
            county = nearCounty;
        }
        return loc == null ? null : new Object[]{county, loc};
    }

    /**
     * THE shared resolve path for widget fetch and settings Test
     * (v1.17: they must never diverge again). Reverse-geocodes,
     * picks the county dataset, resolves the township. When the
     * Geocoder fails or returns an unusable county (e.g.
     * 臺灣省 / Taiwan Province), falls back to the nearest known
     * township's county dataset instead of giving up or silently
     * substituting Kaohsiung. Returns {county, location, dataset}
     * or null; diag fields are filled for the Test message.
     * Throws on network/HTTP errors (401 included).
     */
    private static Object[] resolveForCoords(Context ctx, String key,
            double lat, double lon, String[] diagCounty,
            String[][] diagCands, Object[][] diagNear,
            String[] diagDataset) throws Exception {
        String[] zh = Net.reverseZh(ctx, lat, lon);
        String county = zh == null ? null : zh[0];
        String[] cands = zh == null ? new String[0]
                : java.util.Arrays.copyOfRange(zh, 1, zh.length);
        if (diagCounty != null) diagCounty[0] = county;
        if (diagCands != null) diagCands[0] = cands;
        String ds = datasetForCounty(county);
        if (ds == null) {
            // Geocoder unusable: nearest township decides county.
            Object[] near = nearestPlace(lat, lon, null);
            if (diagNear != null) diagNear[0] = near;
            if (near == null) return null;
            county = (String) near[0];
            ds = datasetForCounty(county);
            if (ds == null) return null;
            if (diagCounty != null)
                diagCounty[0] = (diagCounty[0] == null ? "geocoder-fail"
                        : diagCounty[0]) + "->" + county;
            JSONObject root = new JSONObject(get(ds, key));
            if (diagDataset != null) diagDataset[0] = ds;
            if (!"true".equals(root.optString("success"))) return null;
            JSONObject loc = findTownship(root, cands);
            if (loc == null)
                loc = findTownship(root, (String) near[1]);
            return loc == null ? null
                    : new Object[]{county, loc, ds};
        }
        JSONObject root = new JSONObject(get(ds, key));
        if (diagDataset != null) diagDataset[0] = ds;
        if (!"true".equals(root.optString("success"))) return null;
        Object[] resolved = resolveTownship(key, county, root,
                cands, lat, lon, diagNear);
        if (resolved == null) return null;
        return new Object[]{resolved[0], resolved[1], ds};
    }

    /**
     * Try CWA for the local place. On success returns staged local_*
     * display values (temp/feels/cond/code/rain/hi/lo), not
     * local_source — the caller commits uniformly. Sunrise/
     * sunset/wind stay from Open-Meteo. Returns null on no key /
     * 401 cooldown / not Taiwan / match failure / any error,
     * leaving the Open-Meteo cache untouched.
     * Blocking: call off the UI thread.
     */
    public static Map<String, Object> fetchLocalData(
            Context ctx, double lat, double lon) {
        String key = key(ctx);
        if (key.isEmpty() || coolingDown(ctx)
                || !inTaiwanBox(lat, lon)) return null;
        try {
            Object[] resolved = resolveForCoords(ctx, key, lat, lon,
                    null, null, null, null);
            if (resolved == null) return null;
            String county = (String) resolved[0];
            JSONObject loc = (JSONObject) resolved[1];
            LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Taipei"));
            Map<String, String> v = parseTownship(loc, now);
            if (v == null) return null;
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("local_temp", v.get("temp"));
            out.put("local_feels", v.get("feels"));
            out.put("local_cond", v.get("cond"));
            out.put("local_code", Integer.parseInt(v.get("code")));
            out.put("local_rain", v.get("rain"));
            out.put("cwa_place", county
                    + optStr(loc, "locationName", "LocationName"));
            try {
                out.put("local_rainprob", Integer.parseInt(v.get("rain")));
            } catch (Exception ignored) {}
            if (v.containsKey("hi")) {
                out.put("local_hi", v.get("hi"));
                out.put("local_lo", v.get("lo"));
            }
            clearCooldown(ctx);
            return out;
        } catch (Exception e) {
            // A rejected key must not be retried every fetch cycle:
            // cool down 24 h (ended by saving a key / Test success).
            if (e.getMessage() != null
                    && e.getMessage().contains("401"))
                note401(ctx);
            return null;
        }
    }

    /** Compatibility wrapper; widget fetch uses staged data. */
    public static boolean fetchLocal(Context ctx, double lat, double lon) {
        Map<String, Object> data = fetchLocalData(ctx, lat, lon);
        if (data == null) return false;
        Net.applyStaged(Store.prefs(ctx).edit(), data).apply();
        return true;
    }

    /** Test a key from settings, through the exact widget resolve
     *  path. Bypasses the 401 cooldown; a success clears it, a
     *  401 on the saved key restarts it. The result always ends
     *  with a screenshot-safe diagnostic line (no key). When no
     *  location was ever obtained, or the coordinates are
     *  outside Taiwan, that is said plainly and only key
     *  validity is checked. Blocking: call off the UI thread. */
    public static String testKey(Context ctx, String key) {
        String clean = sanitizeKey(key);
        if (clean.isEmpty())
            return "Enter your CWA authorization key first.";
        Object[] info = Net.localCoordsWithSource(ctx);
        double lat = (Double) info[0], lon = (Double) info[1];
        String kind = (String) info[2];
        long ageMin = (Long) info[3];
        String src = kind + (ageMin >= 0 ? " " + ageMin + "m" : "");
        String[] diagCounty = new String[1];
        String[][] diagCands = new String[1][];
        Object[][] diagNear = new Object[1][];
        String[] diagDataset = new String[1];
        try {
            if ("fallback".equals(kind) || !inTaiwanBox(lat, lon)) {
                // No usable Taiwan location: validate the key
                // only, never pretend a township matched.
                JSONObject root = new JSONObject(get("F-D0047-065",
                        clean));
                diagDataset[0] = "F-D0047-065";
                if (!"true".equals(root.optString("success")))
                    return "CWA rejected the key. Check it and try again."
                            + diagLine(lat, lon, src, null, null,
                                    null, diagDataset[0]);
                clearCooldown(ctx);
                String why = "fallback".equals(kind)
                        ? "no location yet (allow location, then "
                          + "open Maps once) — key itself works; "
                          + "widget uses Open-Meteo until located"
                        : "outside Taiwan — key itself works; "
                          + "abroad stays Open-Meteo";
                return "OK — " + why + diagLine(lat, lon, src, null,
                        null, nearestPlace(lat, lon, null),
                        diagDataset[0]);
            }
            Object[] resolved = resolveForCoords(ctx, clean, lat, lon,
                    diagCounty, diagCands, diagNear, diagDataset);
            String diag = diagLine(lat, lon, src, diagCounty[0],
                    diagCands[0], diagNear[0], diagDataset[0]);
            if (resolved == null)
                return "OK — key works (township not matched here; "
                        + "widget will fall back to Open-Meteo)."
                        + diag;
            clearCooldown(ctx);
            String county = (String) resolved[0];
            JSONObject loc = (JSONObject) resolved[1];
            LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Taipei"));
            Map<String, String> v = parseTownship(loc, now);
            if (v == null)
                return "Key works, township matched, but no forecast "
                        + "parsed." + diag;
            return "OK — " + county
                    + optStr(loc, "locationName", "LocationName")
                    + ": " + v.get("cond") + " " + v.get("temp")
                    + "°, rain " + v.get("rain") + "%" + diag;
        } catch (Exception e) {
            String m = e.getMessage();
            String diag = diagLine(lat, lon, src, diagCounty[0],
                    diagCands[0], diagNear[0], diagDataset[0]);
            if (m != null && m.contains("401")) {
                if (clean.equals(key(ctx))) note401(ctx);
                return "401 — key not accepted. Re-copy the full key "
                        + "from opendata.cwa.gov.tw." + diag;
            }
            return "Test failed (" + (m == null ? "network" : m)
                    + "). Check connection and try again." + diag;
        }
    }
}
