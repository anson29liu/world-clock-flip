package tw.worldclockflip.app;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/**
 * Safe-area crop page for one custom decor image: drag to move,
 * pinch to scale, opacity slider. Red frame = decor safe area
 * (top-right), green frame = city-name clear zone. Apply renders a
 * 540x288 canvas exactly as the card will show it.
 */
public class DecorEditActivity extends Activity {
    private String key;
    private Bitmap source;
    private CropView crop;
    private SeekBar opacityBar;
    private TextView opacityLabel;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        key = getIntent().getStringExtra("key");
        File tmp = new File(getCacheDir(), "decor-import.bin");
        // Bounds-first downsample (long side <= 1080): the crop
        // output is 540x288, full-res decode only risks OOM.
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(tmp.getAbsolutePath(), bounds);
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = DecorRules.sampleSize(
                bounds.outWidth, bounds.outHeight, 1080);
        source = bounds.outWidth > 0
                ? BitmapFactory.decodeFile(tmp.getAbsolutePath(), opts)
                : null;
        if (key == null || source == null) {
            Toast.makeText(this, R.string.decor_import_failed,
                    Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#16283C"));
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        String label = DecorRules.CATEGORIES.get(key);
        if (label == null) label = DecorRules.ADVANCED.get(key);
        title.setText(getString(R.string.decor_edit_title, label));
        title.setTextSize(20);
        title.setTextColor(Color.WHITE);
        root.addView(title);
        TextView help = new TextView(this);
        help.setText(R.string.decor_edit_help);
        help.setTextSize(13);
        help.setTextColor(Color.parseColor("#DCE9F2"));
        help.setPadding(0, dp(8), 0, dp(12));
        root.addView(help);

        crop = new CropView();
        int w = getResources().getDisplayMetrics().widthPixels - 2 * pad;
        root.addView(crop, new LinearLayout.LayoutParams(w, w * 288 / 540));

        opacityLabel = new TextView(this);
        opacityLabel.setTextColor(Color.WHITE);
        opacityLabel.setPadding(0, dp(14), 0, 0);
        root.addView(opacityLabel);
        opacityBar = new SeekBar(this);
        opacityBar.setMin(30);
        opacityBar.setMax(100);
        opacityBar.setProgress(DecorManager.opacity(this, key));
        opacityBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(SeekBar bar,
                            int progress, boolean fromUser) {
                        updateOpacityLabel(progress);
                        crop.invalidate();
                    }
                    @Override public void onStartTrackingTouch(SeekBar bar) {}
                    @Override public void onStopTrackingTouch(SeekBar bar) {}
                });
        root.addView(opacityBar);
        updateOpacityLabel(opacityBar.getProgress());

        Button apply = new Button(this);
        apply.setText(R.string.decor_apply);
        apply.setOnClickListener(v -> applyCrop());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        root.addView(apply, lp);
        Button cancel = new Button(this);
        cancel.setText(android.R.string.cancel);
        cancel.setOnClickListener(v -> finish());
        root.addView(cancel);
        setContentView(root);
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void updateOpacityLabel(int pct) {
        opacityLabel.setText(getString(R.string.decor_opacity, pct));
    }

    private void applyCrop() {
        try {
            Bitmap out = Bitmap.createBitmap(540, 288,
                    Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            float k = 540f / crop.getWidth();
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG
                    | Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(source, null, new RectF(
                    crop.offsetX * k, crop.offsetY * k,
                    (crop.offsetX + source.getWidth() * crop.scale) * k,
                    (crop.offsetY + source.getHeight() * crop.scale) * k),
                    paint);
            DecorManager.saveCustom(this, key, out, opacityBar.getProgress());
            out.recycle();
            Toast.makeText(this, R.string.decor_applied_custom,
                    Toast.LENGTH_SHORT).show();
            finish();
        } catch (Exception e) {
            Toast.makeText(this, R.string.decor_import_failed,
                    Toast.LENGTH_SHORT).show();
        }
    }

    private class CropView extends View {
        float scale = -1f; // view px per image px
        float offsetX, offsetY;
        private float lastX, lastY;
        private final ScaleGestureDetector scaler =
                new ScaleGestureDetector(DecorEditActivity.this,
                        new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            @Override
                            public boolean onScale(ScaleGestureDetector d) {
                                float old = scale;
                                scale = Math.max(0.05f, Math.min(4f,
                                        scale * d.getScaleFactor()));
                                float fx = d.getFocusX(), fy = d.getFocusY();
                                offsetX = fx - (fx - offsetX) * scale / old;
                                offsetY = fy - (fy - offsetY) * scale / old;
                                invalidate();
                                return true;
                            }
                        });

        CropView() { super(DecorEditActivity.this); }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (scale < 0 && source != null) {
                scale = Math.min(w / (float) source.getWidth(),
                        h / (float) source.getHeight());
                offsetX = (w - source.getWidth() * scale) / 2f;
                offsetY = (h - source.getHeight() * scale) / 2f;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            scaler.onTouchEvent(e);
            if (e.getPointerCount() == 1) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    lastX = e.getX(); lastY = e.getY();
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    offsetX += e.getX() - lastX;
                    offsetY += e.getY() - lastY;
                    lastX = e.getX(); lastY = e.getY();
                    invalidate();
                }
            }
            return true;
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int w = getWidth(), h = getHeight();
            // Card mock background so transparency reads correctly.
            Paint bg = new Paint();
            bg.setColor(Color.parseColor("#8FB6CC"));
            c.drawRoundRect(0, 0, w, h, dp(16), dp(16), bg);
            Paint name = new Paint(Paint.ANTI_ALIAS_FLAG);
            name.setColor(Color.parseColor("#1F2D3B"));
            name.setTextSize(dp(17));
            name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            c.drawText("BARCELONA", dp(14), h * 0.38f, name);
            if (source != null && scale > 0) {
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG
                        | Paint.FILTER_BITMAP_FLAG);
                paint.setAlpha(Math.round(255f
                        * (opacityBar == null ? 85
                                : opacityBar.getProgress()) / 100f));
                c.drawBitmap(source, null, new RectF(offsetX, offsetY,
                        offsetX + source.getWidth() * scale,
                        offsetY + source.getHeight() * scale), paint);
            }
            Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG);
            guide.setStyle(Paint.Style.STROKE);
            guide.setStrokeWidth(dp(1.5f));
            guide.setColor(Color.parseColor("#E5484D"));
            c.drawRect(w * 0.45f, 0, w * 0.98f, h * 0.70f, guide);
            guide.setColor(Color.parseColor("#30A46C"));
            c.drawRect(0, h * 0.15f, w * 0.55f, h * 0.55f, guide);
            Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
            label.setTextSize(dp(10));
            label.setColor(Color.parseColor("#E5484D"));
            c.drawText("decor safe area", w * 0.47f, dp(13), label);
            label.setColor(Color.parseColor("#1E7A4C"));
            c.drawText("city name clear zone", dp(6), h * 0.15f - dp(3), label);
        }
    }
}
