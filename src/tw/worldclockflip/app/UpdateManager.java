package tw.worldclockflip.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Online self-update from a public GitHub repo.
 * version.json: {versionCode, versionName, apkUrl, sha256, releaseNotes}.
 * Flow: check -> prompt -> download APK into the app-private dir ->
 * verify SHA-256 -> PackageInstaller session install. On Android 12+
 * we ask for USER_ACTION_NOT_REQUIRED (conditional no-click self
 * update); InstallReceiver handles STATUS_PENDING_USER_ACTION by
 * showing the system confirmation screen as the fallback.
 */
public final class UpdateManager {
    private UpdateManager() {}

    public interface Status {
        void onStatus(String message);
    }

    private static boolean checkedThisLaunch = false;

    /** Automatic check once per app launch; silent unless a new
     *  version exists. */
    public static void autoCheck(Activity act, Status status) {
        if (checkedThisLaunch) return;
        checkedThisLaunch = true;
        check(act, false, status);
    }

    public static void check(Activity act, boolean manual, Status status) {
        if (!Config.updateSourceConfigured()) {
            if (manual) {
                status.onStatus(act.getString(R.string.update_not_configured));
            }
            return;
        }
        if (manual) status.onStatus(act.getString(R.string.update_checking));
        new Thread(() -> {
            try {
                JSONObject json = fetchJson(Config.UPDATE_JSON_URL);
                int remoteCode = json.getInt("versionCode");
                String remoteName = json.optString("versionName", "");
                String apkUrl = json.getString("apkUrl");
                String sha256 = json.optString("sha256", "");
                String notes = json.optString("releaseNotes", "");
                int localCode = localVersionCode(act);
                act.runOnUiThread(() -> {
                    if (remoteCode > localCode) {
                        promptUpdate(act, remoteName, notes, apkUrl, sha256, status);
                    } else if (manual) {
                        status.onStatus(act.getString(R.string.update_latest,
                                localVersionName(act)));
                    }
                });
            } catch (Exception e) {
                if (manual) {
                    act.runOnUiThread(() -> status.onStatus(
                            act.getString(R.string.update_check_failed)));
                }
            }
        }).start();
    }

    private static void promptUpdate(Activity act, String name, String notes,
                                     String apkUrl, String sha256, Status status) {
        String msg = act.getString(R.string.update_available, name);
        if (!notes.isEmpty()) msg += "\n\n" + notes;
        new AlertDialog.Builder(act)
                .setTitle(R.string.update_title)
                .setMessage(msg)
                .setPositiveButton(R.string.update_now,
                        (d, w) -> downloadAndInstall(act, apkUrl, sha256, status))
                .setNegativeButton(R.string.update_later, null)
                .show();
    }

    private static void downloadAndInstall(Activity act, String apkUrl,
                                           String sha256, Status status) {
        if (!act.getPackageManager().canRequestPackageInstalls()) {
            // One-time authorisation: guide to the system setting.
            Store.prefs(act).edit().putBoolean("update_pending", true).apply();
            new AlertDialog.Builder(act)
                    .setTitle(R.string.update_title)
                    .setMessage(R.string.update_need_permission)
                    .setPositiveButton(R.string.update_open_settings, (d, w) -> {
                        Intent i = new Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + act.getPackageName()));
                        act.startActivity(i);
                    })
                    .setNegativeButton(R.string.update_later, null)
                    .show();
            return;
        }
        status.onStatus(act.getString(R.string.update_downloading));
        new Thread(() -> {
            try {
                File dir = new File(act.getFilesDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                File apk = new File(dir, "update.apk");
                download(apkUrl, apk);
                if (!sha256.isEmpty() && !sha256.equalsIgnoreCase(sha256Hex(apk))) {
                    apk.delete();
                    act.runOnUiThread(() -> status.onStatus(
                            act.getString(R.string.update_bad_checksum)));
                    return;
                }
                act.runOnUiThread(() -> {
                    status.onStatus(act.getString(R.string.update_installing));
                    install(act, apk, status);
                });
            } catch (Exception e) {
                act.runOnUiThread(() -> status.onStatus(
                        act.getString(R.string.update_download_failed)));
            }
        }).start();
    }

    /** Called from MainActivity.onResume after returning from the
     *  unknown-sources setting: if an update was waiting and the
     *  permission is now granted, tell the user to tap check again
     *  (the prompt re-downloads, keeping the flow simple and safe). */
    public static void onResume(Activity act, Status status) {
        if (Store.prefs(act).getBoolean("update_pending", false)
                && act.getPackageManager().canRequestPackageInstalls()) {
            Store.prefs(act).edit().putBoolean("update_pending", false).apply();
            status.onStatus(act.getString(R.string.update_permission_granted));
        }
        String last = Store.prefs(act).getString("update_result", "");
        if (!last.isEmpty()) {
            Store.prefs(act).edit().remove("update_result").apply();
            status.onStatus(last);
        }
    }

    private static void install(Activity act, File apk, Status status) {
        try {
            PackageInstaller installer =
                    act.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller
                    .SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(act.getPackageName());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Conditional no-click self-update (Android 12+); the
                // system may still ask, handled in InstallReceiver.
                params.setRequireUserAction(
                        PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            }
            int sessionId = installer.createSession(params);
            PackageInstaller.Session session = installer.openSession(sessionId);
            try (InputStream in = new FileInputStream(apk);
                 java.io.OutputStream out =
                         session.openWrite("update", 0, apk.length())) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                session.fsync(out);
            }
            Intent done = new Intent(act, InstallReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(act, sessionId, done,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_MUTABLE);
            session.commit(pi.getIntentSender());
            session.close();
        } catch (Exception e) {
            status.onStatus(act.getString(R.string.update_install_failed));
        }
    }

    private static JSONObject fetchJson(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "WorldClockFlip");
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                c.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            return new JSONObject(sb.toString());
        } finally {
            c.disconnect();
        }
    }

    private static void download(String url, File dest) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(60000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "WorldClockFlip");
        try (InputStream in = c.getInputStream();
             FileOutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            c.disconnect();
        }
    }

    private static String sha256Hex(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    static int localVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0);
            return (int) pi.getLongVersionCode();
        } catch (Exception e) {
            return 0;
        }
    }

    static String localVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    static void toast(Context ctx, String msg) {
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show();
    }
}
