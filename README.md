# World Clock Flip — World Clock & Weather Widget

> English | [繁體中文](README.zh-TW.md)

An Android home-screen widget: a local flip clock plus weather on top,
world-city cards below. Travelling abroad automatically adds a Taiwan
card, tapping a card lets you pick any city, and the app updates itself
in-app — no need to download an APK by hand every time.

> A compact wide-flat (about 4×2) Android home-screen widget with a local flip
> clock + weather on top and world-city cards below. 2 cards at home
> (Taiwan), 3 cards abroad with Taiwan first. Tap the flip clock for
> alarms, tap a card to pick any city. Weather refreshes every
> 6 hours. Cards recolour by sky phase × weather × temperature.
> In-app self-update via a public `version.json` + GitHub Releases.
>
> Repo: https://github.com/anson29liu/world-clock-flip

---

## Features (actual specification)

- **Size**: compact wide-flat layout by default (about 4×2 cells), one
  integrated widget. The layout keys on the actual width and height
  (dp) the launcher provides: when stretched taller, card height is
  capped and content is vertically centred instead of stretching into
  a long strip; when made shorter or narrower, text shrinks
  automatically without clipping. Cell height varies by phone/launcher
  (on Nova it depends on the desktop row count); drag freely to resize.
  Recommended: full width, about 2 cells tall.
- **Top local section**: place name, date, flip clock (24-hour),
  large temperature, a vertical temperature-range capsule (low on top,
  orange line, high below), weather condition, a large weather icon,
  and three info chips for feels-like temperature / rain chance /
  sunset time. All-English UI, temperatures in Celsius.
- **City cards below**:
  - In Taiwan: 2 wide cards with cities of your choice.
  - Abroad: automatically becomes 3 cards — the first is fixed to
    Taiwan (HOME), followed by your two chosen cities; back in Taiwan
    it returns to 2 cards. Countries that are also UTC+8 (e.g.
    Malaysia, Singapore) are correctly detected as abroad via the
    located country.
  - Each card: city name + small landmark icon, country (left) and
    date + time difference (right) on one row, local time, with
    weather beside the time (icon + current temperature + condition,
    no temperature range), the condition text bottom flush with the
    time digits' bottom. Cards are not numbered.
- **Tap actions**:
  - Tap the flip clock → opens the Google Clock alarms page, handy
    for setting alarms.
  - Tap the temperature / weather icon / condition (top left) →
    refreshes the weather immediately (local + both cities),
    bypassing the 6-hour schedule; the source pill shows
    UPDATING while fetching, then CWA / Open-Meteo again, or
    FAILED briefly if the fetch fails (old values are kept).
    Repeated taps within 30 seconds do not refetch.
  - Tap a city card → opens the city picker; search any city
    (Chinese or English, e.g. 「東京」 or `Munich`), backed by a
    built-in offline city table plus online search; the selection
    applies immediately, no settings screen or editor needed.
- **Weather updates**: fetched automatically every 6 hours
  (Open-Meteo). Fetched immediately on city change, manual refresh,
  timezone change (landing abroad), and boot; a failed fetch retries
  after about 15 minutes instead of waiting the full 6 hours.
  The clock ticks every minute; day/night colours switch locally in
  real time from local sunrise/sunset, without waiting for the next
  weather fetch.
- **Three-layer card visuals**:
  1. Sky phase: dawn / morning / noon / afternoon / golden hour /
     dusk / night / deep night — eight gradients; a small sun dot
     moves across the top of the card with daylight progress, replaced
     by moon and stars at night.
  2. Weather texture: cloud layers, fog bands, drizzle, rain streaks
     (three tiers by rainfall), heavy rain, thunderstorm lightning,
     hail, snow dots, frost edges, heat waves, wind arcs, rainbow,
     and aurora (high-latitude nights) as a decor layer.
  3. Temperature mood: frosty ice-blue at or below 0°C, heat-wave
     orange at 32°C and above.
  The Taiwan card keeps a warm identity (warm yellow by day, deep
  amber at night) while weather decor still shows.
- **Translucency**: the panel and cards are semi-transparent so the
  wallpaper shows through, yet stay readable on bright wallpapers.
- **In-app updates**: the app checks for, downloads, verifies, and
  installs new versions itself (see the flow below). Overwrite
  installs keep your city settings and widget position — no need to
  remove and re-place the widget.

## Installation

1. Download the latest `WorldClockFlip.apk` from this repo's
   **Releases**: https://github.com/anson29liu/world-clock-flip/releases
2. Tap the APK to install. On first install the system asks whether
   to allow "Install unknown apps" — allow it for your browser / file
   manager (a normal step for sideloaded apps).
3. Long-press an empty spot on the home screen → Widgets → find
   **World Clock Flip** (about 4×2) and drag it onto the desktop.
   Third-party launchers such as Nova Launcher work the same way;
   if the cell count differs, long-press the widget and drag its
   edges — the layout adapts automatically.
4. Open the app and allow **location permission**: the local weather
   on top and the "am I abroad" detection need it. Location is used
   only to look up local weather and the current country; it is not
   uploaded or tracked. The widget also works without it — the top
   section shows a default place and abroad detection falls back to
   the timezone.
5. Tap a city card on the desktop, search for and pick your two
   cities. Done.

## Usage

- **Set an alarm**: tap the flip clock on top to go straight to the
  Clock app's alarms page.
- **Change a city**: tap any city card → search (Chinese or English)
  → tap to apply; weather refetches immediately. The built-in city
  table still works offline.
- **Refresh weather manually**: tap the temperature or weather
  icon at the top left of the widget (or open the app and tap
  "Update widget now"). Normally unnecessary — it updates every
  6 hours on its own.
- **Travelling**: after landing, local time follows the destination
  automatically and the cards switch to 3 (Taiwan first). If no
  location fix is available yet right after landing, detection may
  first rely on the timezone and correct itself once location is
  available.

- **Decor styles**: open the app and tap
  "Decor style & custom images" → ten built-in styles (Original Combo /
  Vivid / Whisper / Fine Line / Watercolor / Neon Night / Paper Cut /
  Gradient Glow / Particles / Hand Drawn, Hand Drawn by default).
  Tap to apply; the widget updates immediately and remembers the choice.
- **Custom decor images**: on the same page, import your own image
  per weather category (clear / cloudy / rain / drizzle / snow /
  storm / hail / fog / heat / wind / rainbow / aurora / moonlit night /
  frost, with optional light rain / heavy rain / starfield).
  Rules: transparent-background PNG or WebP (verified by file-header
  magic bytes; JPG/GIF/BMP/SVG/PDF and fake extensions are rejected
  with an explanation; transparent pixels ≥10% and the corners/edges
  must be transparent), single file ≤2 MB, 1080×576 recommended,
  decor subject in the top-right, city-name area kept clear.
  Importing opens a safe-area crop page (drag / pinch-zoom, red frame
  for the decor area, green frame for the city-name clear zone,
  opacity 30–100%). Custom images take priority over the built-in
  style; categories without a custom image fall back to the current
  built-in style. Each category can be reset individually, or clear
  all at once.
- **Sharing style packs**: "Export my decor pack" exports a zip via
  the system share sheet to send to friends; they use
  "Import style pack (.zip)" and it applies immediately. Zip ≤10 MB,
  containing filename-mapped images such as decor_rain.png and
  decor_snow.webp, with an optional manifest.json (name / opacity /
  files mapping). Unknown categories are ignored; path traversal,
  duplicate entries, and non-image files reject the whole pack.
  Entries ≤40 and total uncompressed size ≤20 MB (zip-bomb
  protection); write paths are always assembled from a category
  whitelist.
- **CWA weather (Taiwan only)**: Taiwan's Central Weather
  Administration (CWA) covers **Taiwan townships only** — if you are
  not in Taiwan, skip this; other countries always keep Open-Meteo.
  With your own free CWA authorization key, local weather while in
  Taiwan uses the CWA township forecast (every 3 hours: temperature,
  feels-like, rain probability, condition). No key, abroad, or any
  failure falls back to Open-Meteo automatically, and the widget
  shows a small CWA / Open-Meteo source label. The key is stored
  AES-GCM-encrypted (AndroidKeyStore) in a backup-excluded file;
  if your township cannot be matched, or the key is rejected
  (401, retried after 24 h or when you save/test again), the
  widget simply keeps Open-Meteo. Open the app, scroll
  to "CWA Weather (Taiwan only)", paste your key, Save, and use Test
  to verify. The key is stored only on your phone — it is never in
  the public code, so do not share it with anyone.

  台灣使用者申請教學（中央氣象署）：
  1. 到 https://opendata.cwa.gov.tw 註冊會員（免費）。
  2. 完成信箱驗證後登入，在「會員專區」取得授權碼。
  3. 打開 World Clock Flip，捲到「CWA Weather (Taiwan only)」，
     貼上授權碼，按 Save，再按 Test 確認連線成功。
  4. 授權碼只存在你的手機，請勿分享、勿貼到公開頁面或截圖外傳；
     更新授權碼後舊碼會失效，記得回 app 重新貼上新碼。
- **Check for updates**: the app checks once automatically when
  opened; you can also tap "Check for updates" manually.

## In-app update flow

```
Open the app / tap "Check for updates"
  → fetch version.json (versionCode / versionName / apkUrl / sha256 / release notes)
  → newer than installed? → prompt (with release notes)
  → download the APK into the app's private directory
  → verify SHA-256 (mismatch: discard, do not install); the system
    also verifies the signature — a different signature cannot install
  → install via PackageInstaller (same package, same signature
    overwrite; settings and widget position are kept)
```

- **First-time authorization**: before the first in-app update, the
  system requires authorizing this app to "Install unknown apps";
  the app guides you to the settings page. Authorize once and it is
  not needed again.
- **No-tap conditions**: on Android 12 and above, self-updates can
  conditionally install without a confirmation tap (install source
  authorized and system conditions met). The app requests no-tap
  install; if the system still requires confirmation, the system
  install screen appears automatically — tap "Update" once.
  The first self-update is more likely to need a tap; later ones may
  be tap-free. Actual behaviour depends on the device.
- A failed update (no network, file verification failure) does not
  affect the installed version; just try again later.

## Why this repo is public

- Auto-update does **not** require public source code, but the app
  must be able to fetch `version.json` and the APK **without logging
  in**, so the download endpoint must be publicly readable.
- A private repo would require embedding an access token in the app;
  a token can be extracted from the APK, which is like handing the
  key to everyone. Not recommended.
- This project is **fully public** (source code + this README +
  `version.json` + Releases APK) and free to share. The only things
  never uploaded are the signing key and personal settings: the APK
  contains no personal settings (cities and location live on each
  user's own phone).

## FAQ

- **What does the picker preview look like?** The preview is a
  dedicated sample layout (sample cities and weather); once placed
  on the desktop it switches to your location and chosen cities.
- **Wrong cell count on Nova Launcher?** The default is a wide-flat
  layout of about 4×2; Nova's cell height depends on the desktop row
  count, so different phone models give different heights.
  Long-press and drag the edges to adjust: stretching taller does
  not stretch the cards (content stays centred with whitespace), and
  when too short the info-chip row hides first. An already-placed
  widget from an older version does not shrink automatically after
  an update; drag it shorter manually or remove and re-place it.
- **It became 4×3, or needs to be taller?** Some launchers' 2-cell
  height is only about 110–135dp, shorter than this widget's compact
  content, so the system may grant 4×3 or require dragging taller.
  This is a launcher cell-height difference, not a fault; the layout
  shrinks aggressively to fit the actual height, and about 180dp or
  more shows everything most completely.
- **Is the widget still there after an update?** Yes. A same-signature
  overwrite install keeps settings and position, and the widget
  redraws automatically after updating — no need to remove and
  re-place it.
- **When do I need to remove and re-place it?** Only for major
  changes (e.g. cell-count changes, incompatible layout structure)
  or when the launcher caches a stale size.
- **How often does weather update?** Every 6 hours; city changes,
  landing in a new timezone, boot, and manual refresh fetch
  immediately. Weather conditions can be up to 6 hours old (e.g. it
  just started raining but the card has not recoloured yet), while
  day/night colours are real-time.
- **Is location permission required?** No, but without it the top
  weather shows a default place, and travelling to another UTC+8
  country may not trigger the 3-card layout automatically.
- **Tapping the flip clock does not open alarms?** The phone needs
  Google Clock (or a clock app supporting the "show alarms" intent).

## Changelog

Format: `## vX.Y (YYYY-MM-DD)` plus bullet changes; the `releaseNotes`
in `version.json` carry the same summary, shown in the app's update
prompt.

## Technical notes

- Responsiveness is implemented by reading the actual width/height in
  onAppWidgetOptionsChanged and measuring/shrinking text on the app
  side; the Android 12+ RemoteViews SizeF map multi-layout approach
  can be evaluated long-term but is not adopted for now (maintenance
  cost and Nova compatibility unverified).
- XML autoSize is not used (unreliable in RemoteViews); text shrinking
  is always done app-side via setTextViewTextSize.


## v1.15 (2026-12-28)

- CWA weather, bring your own key (Taiwan only): with a free Central
  Weather Administration authorization key saved in the app, local
  weather in Taiwan uses the CWA township forecast (F-D0047, every
  3 hours); no key / abroad / failure falls back to Open-Meteo.
  Header auth, key stored only on the phone, widget source label.

## v1.14 (2026-12-28)

- Ten built-in weather decor styles (Original Combo / Vivid / Whisper / Fine Line / Watercolor / Neon Night / Paper Cut / Gradient Glow / Particles / Hand Drawn default); tap in the app's Decor Style page to apply and persist, widget updates immediately; assets batch-generated by make_decor_styles.py (9 styles × 18 categories, 128-colour quantization)
- Custom import: 14 categories + 4 advanced, SAF picker for transparent PNG/WebP (magic-bytes whitelist, transparent pixels ≥10% plus corner/edge checks, downsampled validation to avoid OOM, single file ≤2 MB), safe-area crop page (drag / zoom, red/green frames, opacity 30–100%), normalized into the app's private directory (longest edge 540, WebP), per-category reset / clear all
- Fallback: custom images first, missing categories use the current built-in style, switching styles does not affect custom images
- Style-pack zip import (optional manifest.json, filename mapping, unknown categories ignored, path traversal / duplicate entries / non-image files rejected, entries ≤40, uncompressed total ≤20 MB, zip ≤10 MB, write paths assembled from a whitelist) and export sharing (read-only ContentProvider, canonical path boundary checks, single-file grant)
- Widget rendering: built-in decor via setImageViewResource (static DecorRes R mapping generated by gen_decor_res.py, with shrinkResources keep rules), custom images via setImageViewBitmap scaled to 180×96 and cached (composite key mtime+size+opacity); three cards together stay far below the binder limit
- Fixed a crash when tapping a city card: PickerActivity's ArrayAdapter now uses the four-argument constructor with R.id.picker_item_text (the three-argument version assumes the layout root is a TextView and failed casting item_picker.xml's LinearLayout root, so the city picker could not open)

## v1.13 (2026-12-28)
- Fixes from Gemini finished-code verification: padding units via dpToPx, explicit weather states deciding decor, extreme-short height budget, dynamic stacking threshold, FEELS abbreviation retention, decor kept as 270px PNG (WebP measured larger)

- Hand-drawn weather decor: all three-layer decor and weather icons redrawn with wobbly hand-drawn strokes (cloud, sun, rain streaks, snowflakes, lightning, fog bands, heat waves, aurora, moon), single layer, top-right aligned with the city row
- Orange line above the city name removed, card content moved up; compact card height about 98dp, time bottom about 8dp from the card bottom, bottom whitespace removed
- Flip clock enlarged (76×94dp baseline), digits centred; large temperature and vertical capsule (32×66) adjusted together
- Feels-like temperature beside the condition (OVERCAST · FEELS 14°)
- Three-card weather stays squeezed smaller at the right of the time; vertical stacking only when extremely narrow

## v1.12 (2026-12-27)

- Default changed to the wide-flat compact layout (about 4×2): top section + compact city cards, no halo stage, info chips only when height allows
- When stretched taller, card height is capped (about 182dp) with content vertically centred in whitespace instead of stretching into a strip; the stage appears moderately only when tall enough
- Golden-hour and other warm gradients softened so cards are not oversaturated orange-red
- At short heights (180dp) the top section and card containers shrink together without clipping; the panel background wraps only the content area so whitespace does not catch taps

## v1.11 (2026-12-27)

- Fixed the layout in narrow Nova cells: responsiveness uses width as the main scale factor (narrow <300dp / normal 300–360 / wide >360), height only caps, never enlarges
- All text measured and shrunk dynamically to the actual column width: place name, large temperature, city name, and country stay on one line without truncation; the vertical capsule shrinks instead of disappearing
- Card time row guaranteed fully visible, weather column scales with it, condition bottom flush with time bottom

## v1.10 (2026-12-27)
- Update source points to the public repo's (anson29liu/world-clock-flip) version.json
- Full source code and documentation public, free to share

## v1.9 (2026-12-27)
- 4×4 responsive layout: font sizes / spacing / info rows adapt to actual height, tolerant of stretching taller or shorter
- Dedicated widget preview layout (sample data); main layout placeholders changed to a clean loading state
- In-app updates (check version.json, download and verify SHA-256, PackageInstaller)

## v1.8 (2026-12-27)
- Changed to a 4×4 layout with a halo weather stage in the card middle

## v1.7 (2026-12-27)
- Stretch-tolerant layout, translucent readability, country/degree sign not clipped, sun dot not covering text, bottom alignment

## v1.6 (2026-12-27)
- Vertical temperature range, card weather moved beside the time (no temperature range), country left / date right
- Three-layer card visuals (sky phase × weather texture × temperature mood)
- Weather fetched every 6 hours, day/night switches locally from sunrise/sunset

---

## Maintainer notes (for the maintainer; friends can skip)

### Publishing principles
- Public repo: source code + README + version.json + Releases APK.
- The signing key, personal data, and private city settings are
  **never** uploaded (.gitignore already blocks the keystore).
- `UPDATE_JSON_URL` in `Config.java` points to
  https://raw.githubusercontent.com/anson29liu/world-clock-flip/main/version.json

### Each new release
1. Bump the version (versionCode +1, versionName) and build the APK
   (same package, same signature, so settings and widget position are
   kept).
2. Create a GitHub Release (tag such as `v1.10`), upload
   `WorldClockFlip.apk`, and copy the asset download URL.
3. Generate version.json (the script reads the version and computes
   the SHA-256 automatically):
   ```
   python3 make_version_json.py \
     --apk ../your_files/WorldClockFlip.apk \
     --apk-url https://github.com/anson29liu/world-clock-flip/releases/download/v1.10/WorldClockFlip.apk \
     --notes "What changed in this version" \
     --out version.json
   ```
4. Commit `version.json` to the repo root
   (raw URL: `https://raw.githubusercontent.com/anson29liu/world-clock-flip/main/version.json`),
   or update the Release asset (pick one — maintain whichever the app
   constant points to).
5. Open the app on a phone and verify it picks up the new-version
   prompt.

## v1.18 (2026-12-29)

- Robustness: per-widget PendingIntents and pill state, elapsed-time debounce, attempt sequencing (a superseded fetch cannot overwrite newer data), staged all-or-nothing weather commit (failure keeps the complete old data), inexact 8-second FAILED clear with attempt check, and goAsync background fetching.
- Tap the top temperature / weather icon / condition / source pill to refresh the weather immediately (local CWA/Open-Meteo plus both city cards), bypassing the 6-hour schedule. The pill shows UPDATING while fetching and FAILED briefly on failure (old data kept); taps are debounced to one fetch per 30 seconds. Flip-clock alarm and city-card picker taps are unchanged.

## v1.17 (2026-12-28)

- CWA settings Test and the widget now share one township-resolve path. If the Geocoder fails or returns an unusable county (e.g. Taiwan Province), the nearest known township's county dataset is used instead of silently substituting Kaohsiung.
- Test result ends with a screenshot-safe diagnostic line: coordinates (2 decimals), coordinate source/age, judged county, Geocoder candidates, nearest township + distance, dataset id. No key is ever shown. No location yet, or being abroad, is stated plainly (key validity still checked).
- Tolerates CWA capital data tags (Locations/LocationName/ElementValue named fields) alongside the current lowercase form.

## v1.16 (2026-12-28)

- Fix CWA township matching failures (e.g. Zhubei, where the device Geocoder may return an English locality or the neighbouring county): name-match failure now falls back to the nearest known township point within 8 km (same-county points preferred; a neighbouring county is adopted only when clearly nearer), fetching that county's dataset when needed; beyond the threshold it falls back to Open-Meteo rather than risk a wrong township. Test shows the matched county + township.
- New app icon: flip-clock cards with a hand-drawn sun (adaptive + round icon).
