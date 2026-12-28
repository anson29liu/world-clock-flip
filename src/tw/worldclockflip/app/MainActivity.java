package tw.worldclockflip.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.net.Uri;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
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
        setupCwa();
        refreshStatus();
        UpdateManager.autoCheck(this, msg -> status.setText(msg));
    }

    private void setupCwa() {
        EditText input = findViewById(R.id.cwa_key_input);
        TextView cwaStatus = findViewById(R.id.cwa_status);
        String saved = Cwa.key(this);
        if (!saved.isEmpty()) input.setText(saved);
        cwaStatus.setText(saved.isEmpty()
                ? getString(R.string.cwa_none)
                : getString(R.string.cwa_saved));
        Button show = findViewById(R.id.cwa_btn_show);
        show.setOnClickListener(v -> {
            boolean hidden = (input.getInputType()
                    & InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0;
            input.setInputType(InputType.TYPE_CLASS_TEXT | (hidden
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            input.setSelection(input.getText().length());
            show.setText(hidden ? R.string.cwa_hide : R.string.cwa_show);
        });
        findViewById(R.id.cwa_btn_save).setOnClickListener(v -> {
            Cwa.saveKey(this, input.getText().toString());
            cwaStatus.setText(Cwa.key(this).isEmpty()
                    ? getString(R.string.cwa_none)
                    : getString(R.string.cwa_saved));
            WidgetProvider.requestUpdate(this, true);
        });
        findViewById(R.id.cwa_btn_test).setOnClickListener(v -> {
            cwaStatus.setText(R.string.cwa_testing);
            String k = input.getText().toString();
            new Thread(() -> {
                String msg = Cwa.testKey(this, k);
                runOnUiThread(() -> cwaStatus.setText(msg));
            }).start();
        });
        findViewById(R.id.cwa_btn_apply).setOnClickListener(v ->
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://opendata.cwa.gov.tw"))));
        findViewById(R.id.cwa_btn_clear).setOnClickListener(v -> {
            Cwa.clearKey(this);
            input.setText("");
            cwaStatus.setText(R.string.cwa_cleared);
            WidgetProvider.requestUpdate(this, true);
        });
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
