package tw.worldclockflip.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_main);
        status = findViewById(R.id.main_status);

        Button loc = findViewById(R.id.main_btn_location);
        loc.setOnClickListener(v -> requestPermissions(
                new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, 1));
        Button card1 = findViewById(R.id.main_btn_card1);
        card1.setOnClickListener(v -> openPicker(1));
        Button card2 = findViewById(R.id.main_btn_card2);
        card2.setOnClickListener(v -> openPicker(2));
        Button decor = findViewById(R.id.main_btn_decor);
        decor.setOnClickListener(v -> startActivity(
                new Intent(this, DecorActivity.class)));
        Button refresh = findViewById(R.id.main_btn_refresh);
        refresh.setOnClickListener(v -> {
            WidgetProvider.requestUpdate(this, true);
            status.setText(R.string.main_updated);
        });
        TextView version = findViewById(R.id.main_version);
        version.setText(getString(R.string.main_version,
                UpdateManager.localVersionName(this)));
        Button update = findViewById(R.id.main_btn_update);
        update.setOnClickListener(v -> UpdateManager.check(this, true,
                msg -> status.setText(msg)));
        refreshStatus();
        UpdateManager.autoCheck(this, msg -> status.setText(msg));
    }

    private void openPicker(int slot) {
        Intent i = new Intent(this, PickerActivity.class);
        i.putExtra("slot", slot);
        startActivity(i);
    }

    private void refreshStatus() {
        if (status == null) return;
        boolean granted = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        status.setText("Card 1: " + Store.slot(this, 1).name
                + "   Card 2: " + Store.slot(this, 2).name
                + "\nLocation: " + (granted ? "allowed"
                        : "not allowed (top weather uses Kaohsiung)"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        TextView version = findViewById(R.id.main_version);
        version.setText(getString(R.string.main_version,
                UpdateManager.localVersionName(this)));
        Button update = findViewById(R.id.main_btn_update);
        update.setOnClickListener(v -> UpdateManager.check(this, true,
                msg -> status.setText(msg)));
        refreshStatus();
        UpdateManager.autoCheck(this, msg -> status.setText(msg));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        refreshStatus();
        WidgetProvider.requestUpdate(this, true);
    }
}
