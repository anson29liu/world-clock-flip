package tw.worldclockflip.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.util.Map;

/**
 * Decor Style picker: 10 built-in styles (tap = apply + persist +
 * widget update) plus custom import per weather category and
 * style-pack zip import/export.
 */
public class DecorActivity extends Activity {
    private static final int REQ_IMAGE = 41;
    private static final int REQ_ZIP = 42;
    private String pendingKey;
    private LinearLayout root;
    private TextView status;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#16283C"));
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);
        setContentView(scroll);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildUi();
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private void buildUi() {
        root.removeAllViews();
        root.addView(text(getString(R.string.decor_title), 24, Color.WHITE, true));
        TextView help = text(getString(R.string.decor_help), 14,
                Color.parseColor("#DCE9F2"), false);
        help.setPadding(0, dp(8), 0, dp(12));
        root.addView(help);
        status = text("", 14, Color.parseColor("#F2A93B"), false);
        root.addView(status);

        // Applied-effect preview: current style storm + sun decor.
        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.HORIZONTAL);
        preview.setGravity(Gravity.CENTER);
        preview.setBackgroundColor(Color.parseColor("#2A3F58"));
        preview.setPadding(dp(8), dp(8), dp(8), dp(8));
        for (String key : new String[]{"storm", "rain", "sun"}) {
            ImageView iv = new ImageView(this);
            Bitmap custom = DecorManager.customBitmap(this, key);
            if (custom != null) iv.setImageBitmap(custom);
            else iv.setImageResource(DecorManager.builtinRes(this, key));
            preview.addView(iv, new LinearLayout.LayoutParams(dp(96), dp(51)));
        }
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        pp.bottomMargin = dp(16);
        root.addView(preview, pp);

        // 10 built-in styles, 2 per row.
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        int current = DecorManager.style(this);
        for (int style = 1; style <= 10; style++) {
            final int s = style;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(8), dp(8), dp(8), dp(8));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(Color.parseColor(s == current ? "#3D5A78" : "#22384F"));
            if (s == current) bg.setStroke(dp(2), Color.parseColor("#F2A93B"));
            cell.setBackground(bg);
            ImageView thumb = new ImageView(this);
            int res = DecorManager.builtinResForStyle(s, "storm");
            if (res != 0) thumb.setImageResource(res);
            cell.addView(thumb, new LinearLayout.LayoutParams(dp(120), dp(64)));
            cell.addView(text((s == current ? "✓ " : "") + s + ". "
                    + DecorRules.STYLE_NAMES[s - 1], 14, Color.WHITE,
                    s == current));
            cell.setOnClickListener(v -> {
                DecorManager.setStyle(this, s);
                Toast.makeText(this, getString(R.string.decor_applied,
                        DecorRules.STYLE_NAMES[s - 1]), Toast.LENGTH_SHORT).show();
                buildUi();
            });
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = 0;
            gp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            gp.setMargins(dp(4), dp(4), dp(4), dp(4));
            grid.addView(cell, gp);
        }
        root.addView(grid);

        TextView customTitle = text(getString(R.string.decor_custom_title),
                19, Color.WHITE, true);
        customTitle.setPadding(0, dp(20), 0, dp(4));
        root.addView(customTitle);
        TextView customHelp = text(getString(R.string.decor_custom_help),
                13, Color.parseColor("#DCE9F2"), false);
        customHelp.setPadding(0, 0, 0, dp(10));
        root.addView(customHelp);

        addCategoryRows(DecorRules.CATEGORIES);
        TextView adv = text(getString(R.string.decor_advanced), 15,
                Color.parseColor("#9FB6C9"), true);
        adv.setPadding(0, dp(12), 0, dp(6));
        root.addView(adv);
        addCategoryRows(DecorRules.ADVANCED);

        Button importZip = button(getString(R.string.decor_import_pack));
        importZip.setOnClickListener(v -> pickFile(REQ_ZIP,
                new String[]{"application/zip", "application/octet-stream"}));
        root.addView(importZip);
        Button exportZip = button(getString(R.string.decor_export_pack));
        exportZip.setOnClickListener(v -> exportPack());
        root.addView(exportZip);
        Button clearAll = button(getString(R.string.decor_clear_all));
        clearAll.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage(R.string.decor_clear_all_confirm)
                .setPositiveButton(R.string.decor_clear, (d, w) -> {
                    DecorManager.clearAllCustom(this);
                    buildUi();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        root.addView(clearAll);
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private void addCategoryRows(Map<String, String> categories) {
        for (Map.Entry<String, String> e : categories.entrySet()) {
            final String key = e.getKey();
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));
            ImageView iv = new ImageView(this);
            Bitmap custom = DecorManager.customBitmap(this, key);
            if (custom != null) iv.setImageBitmap(custom);
            else {
                int res = DecorManager.builtinRes(this, key);
                if (res != 0) iv.setImageResource(res);
            }
            row.addView(iv, new LinearLayout.LayoutParams(dp(72), dp(38)));
            boolean has = DecorManager.hasCustom(this, key);
            TextView label = text(e.getValue()
                    + (has ? "  ✓ " + getString(R.string.decor_custom) : ""),
                    15, Color.WHITE, false);
            label.setPadding(dp(10), 0, 0, 0);
            row.addView(label, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            Button pick = new Button(this);
            pick.setText(has ? R.string.decor_replace : R.string.decor_import);
            pick.setOnClickListener(v -> {
                pendingKey = key;
                pickFile(REQ_IMAGE, new String[]{"image/png", "image/webp"});
            });
            row.addView(pick);
            if (has) {
                Button reset = new Button(this);
                reset.setText(R.string.decor_reset);
                reset.setOnClickListener(v -> {
                    DecorManager.clearCustom(this, key);
                    buildUi();
                });
                row.addView(reset);
            }
            root.addView(row);
        }
    }

    private void pickFile(int request, String[] mimeTypes) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        startActivityForResult(i, request);
    }

    private void exportPack() {
        new Thread(() -> {
            try {
                File zip = DecorManager.exportZip(this);
                runOnUiThread(() -> {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("application/zip");
                    android.net.Uri pack = DecorFileProvider.packUri();
                    share.putExtra(Intent.EXTRA_STREAM, pack);
                    // Grant read on this single file URI only; the
                    // ClipData makes the grant survive the chooser.
                    share.setClipData(android.content.ClipData.newUri(
                            getContentResolver(), "decor pack", pack));
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(share,
                            getString(R.string.decor_export_pack)));
                });
            } catch (Exception ex) {
                runOnUiThread(() -> status.setText(ex.getMessage()));
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == REQ_IMAGE && pendingKey != null) {
            final String key = pendingKey;
            new Thread(() -> {
                try {
                    byte[] bytes;
                    try (InputStream in = getContentResolver()
                            .openInputStream(uri)) {
                        if (in == null) throw new java.io.IOException(
                                "Could not open that file");
                        bytes = DecorManager.readCapped(in,
                                DecorManager.MAX_IMAGE_BYTES);
                    }
                    String err = DecorManager.validateImage(bytes);
                    if (err != null) {
                        runOnUiThread(() -> new AlertDialog.Builder(this)
                                .setMessage(err)
                                .setPositiveButton(android.R.string.ok, null)
                                .show());
                        return;
                    }
                    // Hand the bytes to the crop page via a cache file.
                    File tmp = new File(getCacheDir(), "decor-import.bin");
                    try (java.io.FileOutputStream fos =
                                 new java.io.FileOutputStream(tmp)) {
                        fos.write(bytes);
                    }
                    runOnUiThread(() -> {
                        Intent i = new Intent(this, DecorEditActivity.class);
                        i.putExtra("key", key);
                        startActivity(i);
                    });
                } catch (Exception ex) {
                    runOnUiThread(() -> status.setText(
                            ex.getMessage() != null && ex.getMessage()
                                    .contains("too large")
                                    ? getString(R.string.decor_too_large)
                                    : String.valueOf(ex.getMessage())));
                }
            }).start();
        } else if (request == REQ_ZIP) {
            status.setText(R.string.decor_importing);
            new Thread(() -> {
                try {
                    int applied = DecorManager.importZip(this, uri);
                    runOnUiThread(() -> {
                        status.setText(getString(
                                R.string.decor_pack_applied, applied));
                        buildUi();
                    });
                } catch (Exception ex) {
                    runOnUiThread(() -> new AlertDialog.Builder(this)
                            .setMessage(String.valueOf(ex.getMessage()))
                            .setPositiveButton(android.R.string.ok, null)
                            .show());
                }
            }).start();
        }
    }
}
