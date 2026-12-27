package tw.worldclockflip.app;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure (Android-free) rules for decor styles / custom import, so the
 * import validation can be unit-checked on a plain JVM harness.
 */
public final class DecorRules {
    private DecorRules() {}

    /** Built-in styles 1..10; 10 = hand-drawn (default). */
    public static final String[] STYLE_NAMES = {
            "Original Combo", "Vivid", "Whisper", "Fine Line",
            "Watercolor", "Neon Night", "Paper Cut", "Gradient Glow",
            "Particles", "Hand Drawn"};
    public static final int DEFAULT_STYLE = 10;

    /** Primary custom-import categories (key -> English label). */
    public static final Map<String, String> CATEGORIES = new LinkedHashMap<>();
    /** Optional advanced categories; missing ones fall back. */
    public static final Map<String, String> ADVANCED = new LinkedHashMap<>();
    static {
        CATEGORIES.put("sun", "Clear day");
        CATEGORIES.put("clouds", "Cloudy");
        CATEGORIES.put("rain", "Rain");
        CATEGORIES.put("drizzle", "Drizzle");
        CATEGORIES.put("snow", "Snow");
        CATEGORIES.put("storm", "Thunderstorm");
        CATEGORIES.put("hail", "Hail");
        CATEGORIES.put("fog", "Fog");
        CATEGORIES.put("heat", "Heatwave");
        CATEGORIES.put("wind", "Windy");
        CATEGORIES.put("rainbow", "Rainbow");
        CATEGORIES.put("aurora", "Aurora");
        CATEGORIES.put("moon_stars", "Clear night");
        CATEGORIES.put("frost", "Frost");
        ADVANCED.put("rain_light", "Light rain");
        ADVANCED.put("rain_heavy", "Heavy rain");
        ADVANCED.put("stars", "Stars");
        ADVANCED.put("stars_dense", "Dense stars");
    }

    public static boolean isCategory(String key) {
        return key != null && (CATEGORIES.containsKey(key)
                || ADVANCED.containsKey(key));
    }

    /** Fallback category when an advanced slot has no custom image. */
    public static String fallbackKey(String key) {
        if ("rain_light".equals(key) || "rain_heavy".equals(key)) return "rain";
        if ("stars".equals(key) || "stars_dense".equals(key)) return "moon_stars";
        return key;
    }

    /**
     * Map a zip entry / file name to a category key, or null when the
     * name is not a decor image. Accepts decor_rain.png, rain.webp,
     * subfolder/decor_snow.png. Rejects path traversal and non-images.
     */
    public static String keyForEntry(String entryName) {
        if (entryName == null || !isSafeEntry(entryName)) return null;
        String base = entryName.substring(entryName.lastIndexOf('/') + 1)
                .toLowerCase(Locale.US);
        if (!base.endsWith(".png") && !base.endsWith(".webp")) return null;
        String stem = base.substring(0, base.lastIndexOf('.'));
        if (stem.startsWith("decor_")) stem = stem.substring(6);
        return isCategory(stem) ? stem : null;
    }

    /** Zip entry safety: no absolute paths, no .. segments, no drive
     *  letters, no backslashes, no NUL. Directories are not files. */
    public static boolean isSafeEntry(String entryName) {
        if (entryName == null || entryName.isEmpty()) return false;
        if (entryName.endsWith("/")) return false;
        // Reject absolute/drive/backslash/NUL/control chars and any
        // percent-encoding (%2e%2e etc.): entry names are only ever
        // used to look up a whitelisted category, never as a path.
        if (entryName.startsWith("/") || entryName.contains("\\")
                || entryName.contains("%")) return false;
        for (int i = 0; i < entryName.length(); i++) {
            if (entryName.charAt(i) < 0x20) return false;
        }
        if (entryName.length() > 1 && entryName.charAt(1) == ':') return false;
        for (String seg : entryName.split("/", -1)) {
            // Empty segment = "//" (or leading/trailing slash).
            if (seg.isEmpty() || seg.equals("..") || seg.equals("."))
                return false;
        }
        return true;
    }

    /** Style-pack zip limits (zip-bomb defence). */
    public static final int MAX_ZIP_ENTRIES = 40;
    public static final long MAX_ZIP_UNCOMPRESSED = 20L * 1024 * 1024;
    public static final long MAX_MANIFEST_BYTES = 64L * 1024;

    public static boolean zipWithinLimits(int entryCount,
                                          long uncompressedBytes) {
        return entryCount >= 0 && entryCount <= MAX_ZIP_ENTRIES
                && uncompressedBytes >= 0
                && uncompressedBytes <= MAX_ZIP_UNCOMPRESSED;
    }

    public static boolean hasDuplicate(Collection<String> names) {
        if (names == null) return false;
        return new HashSet<>(names).size() != names.size();
    }

    /**
     * Sniff the real image format from magic bytes (never trust the
     * MIME type / extension a file manager reports). Returns "png",
     * "webp", or null for anything else (JPEG/GIF/BMP/SVG/PDF/...).
     */
    public static String imageFormat(byte[] data) {
        if (data == null) return null;
        if (data.length >= 8
                && (data[0] & 0xFF) == 0x89 && data[1] == 'P'
                && data[2] == 'N' && data[3] == 'G'
                && data[4] == 0x0D && data[5] == 0x0A
                && data[6] == 0x1A && data[7] == 0x0A) return "png";
        if (data.length >= 12
                && data[0] == 'R' && data[1] == 'I'
                && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E'
                && data[10] == 'B' && data[11] == 'P') return "webp";
        return null;
    }

    /** True for a real zip archive (local-file-header signature). */
    public static boolean isZipData(byte[] data) {
        return data != null && data.length >= 4
                && data[0] == 'P' && data[1] == 'K'
                && data[2] == 0x03 && data[3] == 0x04;
    }

    /**
     * BitmapFactory inSampleSize (power of two) so the decoded long
     * side is <= maxLong. Bounds-first decode with this sample keeps
     * a 4000x3000 import from allocating ~48-96 MB just to validate.
     */
    public static int sampleSize(int width, int height, int maxLong) {
        int sample = 1;
        int longest = Math.max(width, height);
        while (longest / sample > maxLong) sample *= 2;
        return sample;
    }

    /** Composite cache stamp: no arithmetic packing, no collisions
     *  between mtime (ms, sometimes 1 s FS granularity), file size
     *  and opacity. */
    public static String cacheStamp(String useKey, long mtime,
                                    long size, int opacity) {
        return useKey + "|" + mtime + "|" + size + "|" + opacity;
    }

    public static boolean isManifest(String entryName) {
        if (entryName == null || !isSafeEntry(entryName)) return false;
        String base = entryName.substring(entryName.lastIndexOf('/') + 1);
        return base.equalsIgnoreCase("manifest.json");
    }

    /** Non-image entries (other than manifest.json) reject the pack. */
    public static boolean isAllowedEntry(String entryName) {
        if (!isSafeEntry(entryName)) return false;
        if (isManifest(entryName)) return true;
        String lower = entryName.toLowerCase(Locale.US);
        return lower.endsWith(".png") || lower.endsWith(".webp");
    }

    /**
     * Fraction of fully/nearly transparent pixels (alpha < 16) in an
     * ARGB pixel array. Custom decor must be >= 10% transparent so a
     * solid photo cannot cover the card.
     */
    public static final double MIN_TRANSPARENT_FRACTION = 0.10;

    public static double transparentFraction(int[] argb) {
        if (argb == null || argb.length == 0) return 0;
        long clear = 0;
        for (int px : argb) {
            if (((px >>> 24) & 0xFF) < 16) clear++;
        }
        return clear / (double) argb.length;
    }

    /** How many of the 4 image corners are (nearly) transparent. */
    public static int transparentCorners(int[] argb, int w, int h) {
        if (argb == null || w <= 0 || h <= 0 || argb.length < w * h)
            return 0;
        int[] idx = {0, w - 1, (h - 1) * w, h * w - 1};
        int clear = 0;
        for (int i : idx) {
            if (((argb[i] >>> 24) & 0xFF) < 16) clear++;
        }
        return clear;
    }

    /** Fraction of border pixels that are (nearly) transparent. */
    public static double edgeTransparentFraction(int[] argb, int w, int h) {
        if (argb == null || w <= 0 || h <= 0 || argb.length < w * h)
            return 0;
        long total = 0, clear = 0;
        for (int x = 0; x < w; x++) {
            total += 2;
            if (((argb[x] >>> 24) & 0xFF) < 16) clear++;
            if (((argb[(h - 1) * w + x] >>> 24) & 0xFF) < 16) clear++;
        }
        for (int y = 1; y < h - 1; y++) {
            total += 2;
            if (((argb[y * w] >>> 24) & 0xFF) < 16) clear++;
            if (((argb[y * w + w - 1] >>> 24) & 0xFF) < 16) clear++;
        }
        return total == 0 ? 0 : clear / (double) total;
    }

    /**
     * Decor transparency gate: >= 10% transparent overall AND the
     * artwork must not seal the frame shut -- at least 3 transparent
     * corners, or at least half the border transparent. Normal decor
     * (subject top-right, rest clear) passes easily; a solid photo
     * or a full-bleed rectangle fails.
     */
    public static boolean hasEnoughTransparency(int[] argb, int w, int h) {
        if (transparentFraction(argb) < MIN_TRANSPARENT_FRACTION)
            return false;
        return transparentCorners(argb, w, h) >= 3
                || edgeTransparentFraction(argb, w, h) >= 0.5;
    }

    /** Minimal manifest.json reader (name/opacity/files) without a
     *  JSON dependency; unknown fields are ignored. */
    public static class Manifest {
        public String name = "";
        public int opacity = -1; // -1 = unspecified
        public final Map<String, String> files = new LinkedHashMap<>();
    }

    public static Manifest parseManifest(String json) {
        Manifest m = new Manifest();
        if (json == null) return m;
        Matcher name = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        if (name.find()) m.name = name.group(1);
        Matcher op = Pattern.compile("\"opacity\"\\s*:\\s*(\\d+)").matcher(json);
        if (op.find()) {
            try {
                m.opacity = Math.max(30, Math.min(100,
                        Integer.parseInt(op.group(1))));
            } catch (NumberFormatException ignored) {}
        }
        Matcher files = Pattern.compile("\"files\"\\s*:\\s*\\{([^}]*)\\}")
                .matcher(json);
        if (files.find()) {
            Matcher pair = Pattern.compile("\"([a-z_]+)\"\\s*:\\s*\"([^\"]+)\"")
                    .matcher(files.group(1));
            while (pair.find()) {
                if (isCategory(pair.group(1)) && isSafeEntry(pair.group(2))) {
                    m.files.put(pair.group(1), pair.group(2));
                }
            }
        }
        return m;
    }

    /** Resource name for a built-in style decor (style 10 = decor_*). */
    public static String resourceName(int style, String key) {
        if (style < 1 || style > 10) style = DEFAULT_STYLE;
        return style == 10 ? "decor_" + key
                : "decor_s" + style + "_" + key;
    }
}
