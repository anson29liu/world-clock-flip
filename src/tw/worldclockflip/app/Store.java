package tw.worldclockflip.app;

import android.content.Context;
import android.content.SharedPreferences;

public class Store {
    public static class City {
        public String name, country, tz;
        public double lat, lon;
        public City(String n, String c, String t, double la, double lo) {
            name = n; country = c; tz = t; lat = la; lon = lo;
        }
    }

    public static final City KAOHSIUNG = new City("Kaohsiung", "Taiwan", "Asia/Taipei", 22.6273, 120.3014);
    public static final City BARCELONA = new City("Barcelona", "Spain", "Europe/Madrid", 41.3874, 2.1686);
    public static final City DEVINE = new City("Devine", "Texas, USA", "America/Chicago", 29.1397, -98.9061);

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("worldclock", Context.MODE_PRIVATE);
    }

    public static City slot(Context c, int i) {
        SharedPreferences p = prefs(c);
        City d = (i == 1) ? BARCELONA : DEVINE;
        String n = p.getString("slot" + i + "_name", null);
        if (n == null) return d;
        return new City(n,
                p.getString("slot" + i + "_country", ""),
                p.getString("slot" + i + "_tz", "UTC"),
                Double.parseDouble(p.getString("slot" + i + "_lat", "0")),
                Double.parseDouble(p.getString("slot" + i + "_lon", "0")));
    }

    public static void setSlot(Context c, int i, City city) {
        prefs(c).edit()
                .putString("slot" + i + "_name", city.name)
                .putString("slot" + i + "_country", city.country)
                .putString("slot" + i + "_tz", city.tz)
                .putString("slot" + i + "_lat", String.valueOf(city.lat))
                .putString("slot" + i + "_lon", String.valueOf(city.lon))
                .apply();
    }
}
