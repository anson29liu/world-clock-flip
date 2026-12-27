package tw.worldclockflip.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Receives PackageInstaller session results for self-update. */
public class InstallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // No-click was not granted this time: show the system
            // confirmation screen (one tap) as the fallback.
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(confirm);
            }
            return;
        }
        String msg;
        if (status == PackageInstaller.STATUS_SUCCESS) {
            msg = ctx.getString(R.string.update_success);
            WidgetProvider.requestUpdate(ctx, false);
        } else {
            String detail = intent.getStringExtra(
                    PackageInstaller.EXTRA_STATUS_MESSAGE);
            msg = ctx.getString(R.string.update_install_failed)
                    + (detail == null ? "" : " (" + detail + ")");
        }
        Store.prefs(ctx).edit().putString("update_result", msg).apply();
        UpdateManager.toast(ctx, msg);
    }
}
