package tw.worldclockflip.app;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PickerActivity extends Activity {
    private int slot = 1;
    private final List<Store.City> results = new ArrayList<>();
    private final List<String> subtitles = new ArrayList<>();
    private final List<Store.City> offline = new ArrayList<>();
    private final List<String> offlineZh = new ArrayList<>();
    private ArrayAdapter<Store.City> adapter;
    private ProgressBar loading;
    private TextView status;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        slot = getIntent().getIntExtra("slot", 1);
        setContentView(R.layout.activity_picker);
        TextView title = findViewById(R.id.picker_title);
        title.setText(getString(R.string.picker_title_card, slot));
        EditText input = findViewById(R.id.picker_input);
        Button search = findViewById(R.id.picker_search);
        ListView list = findViewById(R.id.picker_list);
        loading = findViewById(R.id.picker_loading);
        status = findViewById(R.id.picker_status);

        // Must pass the TextView id: the 3-arg ArrayAdapter constructor
        // assumes the layout root itself is a TextView and casts it,
        // crashing with ClassCastException on the LinearLayout root
        // of item_picker.xml as soon as the list renders.
        adapter = new ArrayAdapter<Store.City>(this, R.layout.item_picker,
                R.id.picker_item_text, results) {
            @Override
            public View getView(int pos, View convert, ViewGroup parent) {
                View v = super.getView(pos, convert, parent);
                TextView name = v.findViewById(R.id.picker_item_text);
                TextView sub = v.findViewById(R.id.picker_item_subtitle);
                Store.City c = results.get(pos);
                name.setText(c.name);
                sub.setText(pos < subtitles.size() ? subtitles.get(pos)
                        : c.country + " · " + c.tz);
                return v;
            }
        };
        list.setAdapter(adapter);
        loadOffline();
        showSuggested();

        search.setOnClickListener(v -> {
            String q = input.getText().toString().trim();
            if (!q.isEmpty()) doSearch(q);
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            boolean ime = actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN);
            if (!ime) return false;
            String q = input.getText().toString().trim();
            if (!q.isEmpty()) doSearch(q);
            return true;
        });
        list.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos < results.size()) choose(results.get(pos));
        });
    }

    private void loadOffline() {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                getAssets().open("cities.json"), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            JSONArray arr = new JSONArray(sb.toString());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                offline.add(new Store.City(o.getString("name"), o.optString("country", ""),
                        o.getString("tz"), o.getDouble("lat"), o.getDouble("lon")));
                offlineZh.add(o.optString("zh", ""));
            }
        } catch (Exception ignored) {}
    }

    private void setResults(List<Store.City> cities, List<String> subs) {
        results.clear(); subtitles.clear();
        results.addAll(cities); subtitles.addAll(subs);
        adapter.notifyDataSetChanged();
    }

    private void showSuggested() {
        String[] names = {"Barcelona", "Devine", "Berlin", "Hamburg", "Munich",
                "Sendai", "Tokyo", "Hong Kong", "Bangkok", "Ho Chi Minh City",
                "Kuala Lumpur", "Singapore", "Jakarta", "Bengaluru", "Istanbul",
                "Kaohsiung"};
        List<Store.City> cities = new ArrayList<>();
        List<String> subs = new ArrayList<>();
        for (String n : names) {
            for (int i = 0; i < offline.size(); i++) {
                if (offline.get(i).name.equals(n)) {
                    Store.City c = offline.get(i);
                    cities.add(c);
                    subs.add(c.country + " · " + c.tz
                            + (offlineZh.get(i).isEmpty() ? "" : " · " + offlineZh.get(i)));
                    break;
                }
            }
        }
        status.setText(R.string.picker_suggested);
        setResults(cities, subs);
    }

    private void doSearch(String q) {
        // 1) Offline table first: match Chinese, English or country.
        String ql = q.toLowerCase(Locale.ROOT).replace(" ", "");
        List<Store.City> found = new ArrayList<>();
        List<String> subs = new ArrayList<>();
        for (int i = 0; i < offline.size(); i++) {
            Store.City c = offline.get(i);
            String zh = offlineZh.get(i);
            if (zh.contains(q)
                    || c.name.toLowerCase(Locale.ROOT).replace(" ", "").contains(ql)
                    || c.country.toLowerCase(Locale.ROOT).contains(ql)) {
                found.add(c);
                subs.add(c.country + " · " + c.tz + (zh.isEmpty() ? "" : " · " + zh));
            }
        }
        setResults(found, subs);
        loading.setVisibility(View.VISIBLE);
        status.setText(R.string.picker_searching);

        // 2) Online geocoding fallback / supplement, deduped against offline hits.
        new Thread(() -> {
            boolean networkOk = true;
            try {
                boolean cjk = q.codePoints().anyMatch(cp -> cp > 0x2E7F);
                String url = "https://geocoding-api.open-meteo.com/v1/search?name="
                        + Net.encode(q) + "&count=12&language=" + (cjk ? "zh" : "en")
                        + "&format=json";
                JSONObject j = new JSONObject(Net.get(url));
                JSONArray arr = j.optJSONArray("results");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject r = arr.getJSONObject(i);
                        String name = r.getString("name");
                        String tz = r.optString("timezone", "UTC");
                        double lat = r.getDouble("latitude");
                        double lon = r.getDouble("longitude");
                        boolean dup = false;
                        for (Store.City c : found) {
                            if (Math.abs(c.lat - lat) < 0.15 && Math.abs(c.lon - lon) < 0.15) {
                                dup = true; break;
                            }
                        }
                        if (dup) continue;
                        String country = r.optString("country", "");
                        String admin = r.optString("admin1", "");
                        found.add(new Store.City(name, country, tz, lat, lon));
                        subs.add((admin.isEmpty() ? "" : admin + ", ")
                                + country + " · " + tz);
                    }
                }
            } catch (Exception e) {
                networkOk = false;
            }
            boolean ok = networkOk;
            runOnUiThread(() -> {
                loading.setVisibility(View.GONE);
                if (found.isEmpty()) {
                    status.setText(ok ? R.string.picker_no_result
                            : R.string.picker_offline_no_result);
                } else {
                    status.setText("");
                }
                setResults(found, subs);
            });
        }).start();
    }

    private void choose(Store.City city) {
        loading.setVisibility(View.VISIBLE);
        new Thread(() -> {
            String[] en = Net.reverseName(this, city.lat, city.lon);
            Store.City finalCity = city;
            if (en != null && en[0].codePoints().allMatch(cp -> cp < 0x2E7F)) {
                String country = city.country;
                if (country.codePoints().anyMatch(cp -> cp > 0x2E7F) && !en[1].isEmpty()) {
                    country = en[1];
                }
                // Keep offline English name if reverse geocode returns a district.
                boolean known = false;
                for (Store.City c : offline) {
                    if (c.name.equals(city.name)) { known = true; break; }
                }
                finalCity = new Store.City(known ? city.name : en[0], country,
                        city.tz, city.lat, city.lon);
            }
            Store.setSlot(this, slot, finalCity);
            WidgetProvider.requestUpdate(this, true);
            Store.City shown = finalCity;
            runOnUiThread(() -> {
                Toast.makeText(this, getString(R.string.picker_changed, shown.name),
                        Toast.LENGTH_SHORT).show();
                finish();
            });
        }).start();
    }
}
