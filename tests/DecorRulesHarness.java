package tw.worldclockflip.app;

import java.util.Arrays;

/**
 * Plain-JVM harness for DecorRules (no Android). Build + run:
 *   javac -d /tmp/harness src/tw/worldclockflip/app/DecorRules.java \
 *       tests/DecorRulesHarness.java
 *   java -cp /tmp/harness tw.worldclockflip.app.DecorRulesHarness
 */
public final class DecorRulesHarness {
    private static int passed = 0, failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("PASS " + name); }
        else { failed++; System.out.println("FAIL " + name); }
    }

    private static byte[] bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) b[i] = (byte) v[i];
        return b;
    }

    /** w x h ARGB image, opaque except the given transparent rect. */
    private static int[] image(int w, int h, int tx, int ty, int tw, int th) {
        int[] px = new int[w * h];
        Arrays.fill(px, 0xFF336699);
        for (int y = ty; y < ty + th; y++)
            for (int x = tx; x < tx + tw; x++) px[y * w + x] = 0x00000000;
        return px;
    }

    public static void main(String[] args) {
        // --- magic bytes (format sniffing, extension/MIME untrusted)
        check("magic png", "png".equals(DecorRules.imageFormat(
                bytes(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2))));
        check("magic webp", "webp".equals(DecorRules.imageFormat(
                bytes('R', 'I', 'F', 'F', 0x24, 0, 0, 0,
                        'W', 'E', 'B', 'P', 'V', 'P', '8', ' '))));
        check("magic jpeg rejected", DecorRules.imageFormat(
                bytes(0xFF, 0xD8, 0xFF, 0xE0, 0, 0x10, 'J', 'F')) == null);
        check("magic gif rejected", DecorRules.imageFormat(
                bytes('G', 'I', 'F', '8', '9', 'a', 1, 0)) == null);
        check("magic bmp rejected", DecorRules.imageFormat(
                bytes('B', 'M', 0x46, 0, 0, 0, 0, 0)) == null);
        check("magic svg rejected", DecorRules.imageFormat(
                "<svg xmlns=".getBytes()) == null);
        check("magic pdf rejected", DecorRules.imageFormat(
                "%PDF-1.7".getBytes()) == null);
        check("magic riff-not-webp rejected", DecorRules.imageFormat(
                bytes('R', 'I', 'F', 'F', 0x24, 0, 0, 0,
                        'W', 'A', 'V', 'E')) == null);
        check("magic null/short safe", DecorRules.imageFormat(null) == null
                && DecorRules.imageFormat(new byte[0]) == null
                && DecorRules.imageFormat(bytes(0x89, 'P')) == null);
        check("zip magic", DecorRules.isZipData(bytes('P', 'K', 3, 4, 0))
                && !DecorRules.isZipData(bytes('P', 'K', 5, 6, 0))
                && !DecorRules.isZipData(null));

        // --- downsample sizing (validate probe long side <= 512)
        check("sample 4000x3000->512", DecorRules.sampleSize(4000, 3000, 512) == 8);
        check("sample 4000x100 tall/wide", DecorRules.sampleSize(4000, 100, 512) == 8);
        check("sample exact fit", DecorRules.sampleSize(512, 288, 512) == 1);
        check("sample 513", DecorRules.sampleSize(513, 100, 512) == 2);
        check("sample small", DecorRules.sampleSize(270, 144, 512) == 1);

        // --- transparency gate: >=10% + corners/edges
        int[] solid = image(100, 100, 0, 0, 0, 0);
        check("solid rejected", !DecorRules.hasEnoughTransparency(solid, 100, 100));
        int[] half = image(100, 100, 0, 0, 50, 100);
        check("50% clear passes", DecorRules.hasEnoughTransparency(half, 100, 100));
        // exactly 10% transparent, covering two corners + left edge:
        // corners=2 (<3) but edge fraction = (100 left + 10 top + 10
        // bottom) / 396 ~ 0.30 (<0.5) -> must fail frame test.
        int[] tenEdge = image(100, 100, 0, 0, 10, 100);
        check("10% but sealed frame rejected",
                DecorRules.transparentFraction(tenEdge) >= 0.10
                        && !DecorRules.hasEnoughTransparency(tenEdge, 100, 100));
        // 10% transparent as a border frame: corners 4 -> passes.
        int[] frame = image(100, 100, 0, 0, 100, 100);
        for (int y = 3; y < 97; y++)
            for (int x = 3; x < 97; x++) frame[y * 100 + x] = 0xFF336699;
        check("transparent frame passes",
                DecorRules.hasEnoughTransparency(frame, 100, 100));
        // decor-like: subject top-right, everything else clear.
        int[] decor = image(100, 100, 0, 0, 100, 100);
        for (int y = 5; y < 45; y++)
            for (int x = 55; x < 95; x++) decor[y * 100 + x] = 0xFF336699;
        check("decor-like passes", DecorRules.hasEnoughTransparency(decor, 100, 100)
                && DecorRules.transparentCorners(decor, 100, 100) == 4);
        // 9% transparent frame: below fraction gate.
        int[] nine = image(100, 100, 0, 0, 100, 100);
        for (int y = 2; y < 98; y++)
            for (int x = 3; x < 97; x++) nine[y * 100 + x] = 0xFF336699;
        check("below 10% rejected",
                DecorRules.transparentFraction(nine) < 0.10
                        && !DecorRules.hasEnoughTransparency(nine, 100, 100));
        check("corners counted", DecorRules.transparentCorners(half, 100, 100) == 2);

        // --- zip entry safety
        check("entry ok", DecorRules.isSafeEntry("decor_rain.png")
                && DecorRules.isSafeEntry("sub/decor_snow.webp"));
        check("entry traversal rejected",
                !DecorRules.isSafeEntry("../decor_rain.png")
                && !DecorRules.isSafeEntry("a/../../b.png")
                && !DecorRules.isSafeEntry("/abs.png")
                && !DecorRules.isSafeEntry("a\\b.png")
                && !DecorRules.isSafeEntry("C:/x.png"));
        check("entry // and %2e%2e rejected",
                !DecorRules.isSafeEntry("a//b.png")
                && !DecorRules.isSafeEntry("%2e%2e/decor_rain.png")
                && !DecorRules.isSafeEntry("decor_rain%2epng"));
        check("entry dir/control rejected",
                !DecorRules.isSafeEntry("folder/")
                && !DecorRules.isSafeEntry("a\u0000b.png")
                && !DecorRules.isSafeEntry(null));
        check("key mapping", "rain".equals(DecorRules.keyForEntry("decor_rain.png"))
                && "snow".equals(DecorRules.keyForEntry("x/snow.webp"))
                && DecorRules.keyForEntry("decor_unknown.png") == null
                && DecorRules.keyForEntry("evil.exe") == null);
        check("allowed entries", DecorRules.isAllowedEntry("manifest.json")
                && DecorRules.isAllowedEntry("decor_rain.png")
                && !DecorRules.isAllowedEntry("run.sh"));

        // --- zip bomb limits + duplicates
        check("zip limits ok", DecorRules.zipWithinLimits(40, 20L * 1024 * 1024));
        check("zip entry count cap", !DecorRules.zipWithinLimits(41, 0));
        check("zip uncompressed cap",
                !DecorRules.zipWithinLimits(1, 20L * 1024 * 1024 + 1));
        check("duplicate detection",
                DecorRules.hasDuplicate(Arrays.asList("a.png", "b.png", "a.png"))
                && !DecorRules.hasDuplicate(Arrays.asList("a.png", "b.png"))
                && !DecorRules.hasDuplicate(null));

        // --- cache stamp: no packing collisions
        String base = DecorRules.cacheStamp("rain", 1000L, 500L, 85);
        check("cache stamp distinct",
                !base.equals(DecorRules.cacheStamp("rain", 1000L, 501L, 85))
                && !base.equals(DecorRules.cacheStamp("rain", 1001L, 500L, 85))
                && !base.equals(DecorRules.cacheStamp("rain", 1000L, 500L, 86))
                && !base.equals(DecorRules.cacheStamp("snow", 1000L, 500L, 85))
                && base.equals(DecorRules.cacheStamp("rain", 1000L, 500L, 85)));

        // --- manifest + fallback (regression)
        DecorRules.Manifest m = DecorRules.parseManifest(
                "{\"name\":\"x\",\"opacity\":70,"
                        + "\"files\":{\"rain\":\"decor_rain.png\","
                        + "\"evil\":\"../x.png\"}}");
        check("manifest parse/filter", m.opacity == 70
                && "decor_rain.png".equals(m.files.get("rain"))
                && !m.files.containsKey("evil"));
        check("fallback keys", "rain".equals(DecorRules.fallbackKey("rain_heavy"))
                && "moon_stars".equals(DecorRules.fallbackKey("stars"))
                && "fog".equals(DecorRules.fallbackKey("fog")));
        check("resource names", "decor_rain".equals(DecorRules.resourceName(10, "rain"))
                && "decor_s3_rain".equals(DecorRules.resourceName(3, "rain")));

        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
