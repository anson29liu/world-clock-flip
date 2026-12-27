package tw.worldclockflip.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Decor style selection + custom decor storage.
 * Built-in styles render via setImageViewResource; custom images are
 * normalised to filesDir/decor/custom/<key>.webp (longest side 540)
 * and handed to RemoteViews as small 180x96 bitmaps: ~69 KB raw per
 * card, ~207 KB for three cards, well under the ~1 MB binder limit
 * even with several widget sizes alive. (setImageViewUri was
 * evaluated and rejected: the launcher process has no read grant
 * for this app's private content URIs, and the launcher package to
 * grant to is not knowable.)
 */
public final class DecorManager {
    private DecorManager() {}

    public static final long MAX_IMAGE_BYTES = 2L * 1024 * 1024;
    public static final long MAX_ZIP_BYTES = 10L * 1024 * 1024;
    private static final int STORE_MAX = 540;
    private static final int WIDGET_W = 180, WIDGET_H = 96;

    private static final Map<String, Bitmap> CACHE = new HashMap<>();
    private static final Map<String, String> CACHE_STAMP = new HashMap<>();

    public static int style(Context ctx) {
        int s = Store.prefs(ctx).getInt("decor_style", DecorRules.DEFAULT_STYLE);
        return (s >= 1 && s <= 10) ? s : DecorRules.DEFAULT_STYLE;
    }

    public static void setStyle(Context ctx, int style) {
        if (style < 1 || style > 10) return;
        Store.prefs(ctx).edit().putInt("decor_style", style).apply();
        WidgetProvider.requestUpdate(ctx, false);
    }

    public static File customDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), "decor/custom");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File customFile(Context ctx, String key) {
        return new File(customDir(ctx), key + ".webp");
    }

    public static boolean hasCustom(Context ctx, String key) {
        File f = customFile(ctx, key);
        if (f.isFile() && f.length() > 0) return true;
        String fb = DecorRules.fallbackKey(key);
        return !fb.equals(key) && customFile(ctx, fb).isFile();
    }

    public static int opacity(Context ctx, String key) {
        return Store.prefs(ctx).getInt("decor_opacity_" + key, 85);
    }

    public static void setOpacity(Context ctx, String key, int pct) {
        Store.prefs(ctx).edit()
                .putInt("decor_opacity_" + key,
                        Math.max(30, Math.min(100, pct))).apply();
        invalidate(key);
    }

    private static void invalidate(String key) {
        synchronized (CACHE) {
            CACHE.remove(key);
            CACHE_STAMP.remove(key);
        }
    }

    public static void clearCustom(Context ctx, String key) {
        File f = customFile(ctx, key);
        if (f.exists()) f.delete();
        invalidate(key);
        WidgetProvider.requestUpdate(ctx, false);
    }

    public static void clearAllCustom(Context ctx) {
        File[] files = customDir(ctx).listFiles();
        if (files != null) for (File f : files) f.delete();
        synchronized (CACHE) { CACHE.clear(); CACHE_STAMP.clear(); }
        WidgetProvider.requestUpdate(ctx, false);
    }

    /** Built-in drawable id for the selected style (0 if missing).
     *  Static DecorRes map -- no getIdentifier, shrink-safe. */
    public static int builtinRes(Context ctx, String key) {
        int id = DecorRes.id(style(ctx), key);
        if (id == 0 && style(ctx) != 10) id = DecorRes.id(10, key);
        return id;
    }

    /** Built-in drawable id for an explicit style (picker thumbs). */
    public static int builtinResForStyle(int style, String key) {
        int id = DecorRes.id(style, key);
        if (id == 0 && style != 10) id = DecorRes.id(10, key);
        return id;
    }

    /**
     * Custom bitmap sized for RemoteViews, or null when the category
     * has no custom image (caller falls back to the built-in style).
     * Cached by category + composite stamp (key|mtime|size|opacity).
     */
    public static Bitmap customBitmap(Context ctx, String key) {
        File f = customFile(ctx, key);
        String useKey = key;
        if (!f.isFile()) {
            String fb = DecorRules.fallbackKey(key);
            if (!fb.equals(key) && customFile(ctx, fb).isFile()) {
                f = customFile(ctx, fb);
                useKey = fb;
            } else return null;
        }
        String stamp = DecorRules.cacheStamp(useKey, f.lastModified(),
                f.length(), opacity(ctx, useKey));
        synchronized (CACHE) {
            Bitmap hit = CACHE.get(key);
            if (hit != null && !hit.isRecycled()
                    && stamp.equals(CACHE_STAMP.get(key))) return hit;
        }
        Bitmap src = decodeSampled(f, WIDGET_W * 2, WIDGET_H * 2);
        if (src == null) return null;
        Bitmap out = Bitmap.createBitmap(WIDGET_W, WIDGET_H,
                Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setAlpha(Math.round(255f * opacity(ctx, useKey) / 100f));
        float scale = Math.min(WIDGET_W / (float) src.getWidth(),
                WIDGET_H / (float) src.getHeight());
        float dw = src.getWidth() * scale, dh = src.getHeight() * scale;
        c.drawBitmap(src, null,
                new android.graphics.RectF((WIDGET_W - dw) / 2f,
                        (WIDGET_H - dh) / 2f,
                        (WIDGET_W + dw) / 2f, (WIDGET_H + dh) / 2f), paint);
        src.recycle();
        synchronized (CACHE) {
            CACHE.put(key, out);
            CACHE_STAMP.put(key, stamp);
        }
        return out;
    }

    private static Bitmap decodeSampled(File f, int reqW, int reqH) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= reqW
                && bounds.outHeight / (sample * 2) >= reqH) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
    }

    /** Read a SAF stream fully, refusing anything over the cap. */
    public static byte[] readCapped(InputStream in, long cap) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > cap) throw new IOException("File too large");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /**
     * Validate a candidate decor image: real PNG/WebP (magic bytes,
     * never the reported MIME/extension) with a transparent
     * background. Returns an error string, or null if OK. The
     * transparency probe decodes bounds-first, downsampled so the
     * long side is <= 512 px -- a 4000x3000 photo never allocates
     * tens of MB just to be rejected.
     */
    public static String validateImage(byte[] data) {
        String format = DecorRules.imageFormat(data);
        if (format == null) {
            return "Only transparent PNG or WebP decor images are "
                    + "supported. JPEG/GIF/BMP/SVG/PDF files have no "
                    + "usable transparent background here.";
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return "Could not read that image. Use a PNG or WebP file.";
        }
        // Decoder-reported MIME is a second opinion only; it may be
        // null and must never be dereferenced blindly.
        String mime = bounds.outMimeType;
        if (mime != null && !mime.equals("image/png")
                && !mime.equals("image/webp")) {
            return "Only PNG or WebP decor images are supported.";
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = DecorRules.sampleSize(
                bounds.outWidth, bounds.outHeight, 512);
        Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        if (bmp == null) return "Could not read that image.";
        try {
            if (!bmp.hasAlpha()) {
                return "This image has no transparent background. "
                        + "Decor needs transparency so the card shows through.";
            }
            int w = bmp.getWidth(), h = bmp.getHeight();
            int[] px = new int[w * h];
            bmp.getPixels(px, 0, w, 0, 0, w, h);
            if (DecorRules.transparentFraction(px)
                    < DecorRules.MIN_TRANSPARENT_FRACTION) {
                return "Almost no transparent area found (need at "
                        + "least 10%). Keep the decor in the top-right "
                        + "and leave the rest transparent.";
            }
            if (!DecorRules.hasEnoughTransparency(px, w, h)) {
                return "The image edges/corners are not transparent. "
                        + "Leave the frame border clear so the decor "
                        + "blends into the card.";
            }
            return null;
        } finally {
            bmp.recycle();
        }
    }

    /** Decode image bytes downsampled so the long side is <= maxLong. */
    public static Bitmap decodeSampledBytes(byte[] data, int maxLong) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = DecorRules.sampleSize(
                bounds.outWidth, bounds.outHeight, maxLong);
        return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
    }

    /** Normalise + store a validated bitmap for a category. */
    public static void saveCustom(Context ctx, String key, Bitmap bmp,
                                  int opacityPct) throws IOException {
        // The file name is composed from the whitelisted key only;
        // no caller-supplied path ever reaches the filesystem.
        if (!DecorRules.isCategory(key)) {
            throw new IOException("Unknown decor category: " + key);
        }
        int w = bmp.getWidth(), h = bmp.getHeight();
        float scale = Math.min(1f, STORE_MAX / (float) Math.max(w, h));
        Bitmap out = scale < 1f
                ? Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(w * scale)),
                        Math.max(1, Math.round(h * scale)), true)
                : bmp;
        File f = customFile(ctx, key);
        try (FileOutputStream fos = new FileOutputStream(f)) {
            if (!out.compress(Bitmap.CompressFormat.WEBP, 90, fos)) {
                throw new IOException("Could not save decor image");
            }
        }
        if (out != bmp) out.recycle();
        setOpacity(ctx, key, opacityPct);
        invalidate(key);
        WidgetProvider.requestUpdate(ctx, false);
    }

    /**
     * Import a style-pack zip. Manifest optional; entry names map to
     * categories; unknown categories ignored; path traversal and
     * non-image entries reject the whole pack. Returns count applied.
     */
    public static int importZip(Context ctx, Uri uri) throws IOException {
        byte[] data;
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Could not open that file");
            data = readCapped(in, MAX_ZIP_BYTES);
        }
        if (!DecorRules.isZipData(data)) {
            throw new IOException("That file is not a zip style pack.");
        }
        // First pass: collect entries + manifest, validate safety.
        // Zip-bomb defence: entry-count and total-uncompressed caps,
        // duplicate entry names rejected. Entry names are used only
        // to look up a whitelisted category below -- the write path
        // is always self-composed (custom/<key>.webp), so traversal,
        // //, %2e%2e and symlink-style entries have nowhere to land.
        Map<String, byte[]> images = new HashMap<>();
        Set<String> seenNames = new HashSet<>();
        DecorRules.Manifest manifest = new DecorRules.Manifest();
        int entryCount = 0;
        long uncompressed = 0;
        try (ZipInputStream zin = new ZipInputStream(
                new java.io.ByteArrayInputStream(data))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName();
                entryCount++;
                if (!DecorRules.zipWithinLimits(entryCount, uncompressed)) {
                    throw new IOException("Pack rejected: too many "
                            + "entries (max " + DecorRules.MAX_ZIP_ENTRIES
                            + ").");
                }
                if (!seenNames.add(name)) {
                    throw new IOException("Pack rejected: duplicate "
                            + "entry \"" + name + "\"");
                }
                if (e.isDirectory()) continue;
                if (!DecorRules.isAllowedEntry(name)) {
                    throw new IOException("Pack rejected: unsafe or "
                            + "non-image entry \"" + name + "\"");
                }
                byte[] entry = readCapped(zin, DecorRules.isManifest(name)
                        ? DecorRules.MAX_MANIFEST_BYTES : MAX_IMAGE_BYTES);
                uncompressed += entry.length;
                if (!DecorRules.zipWithinLimits(entryCount, uncompressed)) {
                    throw new IOException("Pack rejected: uncompressed "
                            + "size over "
                            + (DecorRules.MAX_ZIP_UNCOMPRESSED / 1048576)
                            + " MB.");
                }
                if (DecorRules.isManifest(name)) {
                    manifest = DecorRules.parseManifest(
                            new String(entry, "UTF-8"));
                } else {
                    images.put(name, entry);
                }
            }
        }
        // Resolve category -> entry (manifest mapping wins, else name).
        Map<String, byte[]> byKey = new HashMap<>();
        for (Map.Entry<String, String> m : manifest.files.entrySet()) {
            byte[] img = images.get(m.getValue());
            if (img != null) byKey.put(m.getKey(), img);
        }
        for (Map.Entry<String, byte[]> img : images.entrySet()) {
            String key = DecorRules.keyForEntry(img.getKey());
            if (key == null) continue; // unknown category: ignored
            if (byKey.containsKey(key)
                    && byKey.get(key) != img.getValue()) {
                throw new IOException("Pack rejected: two images for "
                        + "category \"" + key + "\"");
            }
            byKey.put(key, img.getValue());
        }
        if (byKey.isEmpty()) {
            throw new IOException("No decor images found in that pack. "
                    + "Name files decor_rain.png, decor_snow.png, ...");
        }
        int applied = 0;
        String firstError = null;
        for (Map.Entry<String, byte[]> item : byKey.entrySet()) {
            String err = validateImage(item.getValue());
            if (err != null) {
                if (firstError == null) firstError = item.getKey() + ": " + err;
                continue;
            }
            // Downsampled decode (long side <= 1080): saveCustom
            // stores at <= 540, full-res decode would only risk OOM.
            Bitmap bmp = decodeSampledBytes(item.getValue(), 1080);
            if (bmp == null) continue;
            try {
                int op = manifest.opacity > 0
                        ? manifest.opacity : opacity(ctx, item.getKey());
                saveCustom(ctx, item.getKey(), bmp, op);
                applied++;
            } finally {
                bmp.recycle();
            }
        }
        if (applied == 0 && firstError != null) throw new IOException(firstError);
        WidgetProvider.requestUpdate(ctx, false);
        return applied;
    }

    /** Export current custom decor as a shareable style-pack zip. */
    public static File exportZip(Context ctx) throws IOException {
        File out = new File(ctx.getCacheDir(), "worldclock-decor-pack.zip");
        int count = 0;
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
            StringBuilder files = new StringBuilder();
            for (String key : allKeys()) {
                File f = customFile(ctx, key);
                if (!f.isFile()) continue;
                zos.putNextEntry(new ZipEntry("decor_" + key + ".webp"));
                try (FileInputStream in = new FileInputStream(f)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) zos.write(buf, 0, n);
                }
                zos.closeEntry();
                if (files.length() > 0) files.append(",");
                files.append("\"").append(key).append("\":\"decor_")
                        .append(key).append(".webp\"");
                count++;
            }
            if (count == 0) throw new IOException("No custom decor to export yet");
            String manifest = "{\"name\":\"My decor pack\",\"version\":1,"
                    + "\"opacity\":" + opacity(ctx, "rain")
                    + ",\"files\":{" + files + "}}";
            zos.putNextEntry(new ZipEntry("manifest.json"));
            zos.write(manifest.getBytes("UTF-8"));
            zos.closeEntry();
        }
        return out;
    }

    public static java.util.List<String> allKeys() {
        java.util.List<String> keys = new java.util.ArrayList<>(
                DecorRules.CATEGORIES.keySet());
        keys.addAll(DecorRules.ADVANCED.keySet());
        return keys;
    }

    public static SharedPreferences prefs(Context ctx) {
        return Store.prefs(ctx);
    }
}
