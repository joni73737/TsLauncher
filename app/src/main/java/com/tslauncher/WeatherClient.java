package com.tslauncher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Live weather and city search from Open-Meteo (free, no API key needed).
 * Must be called from a background thread.
 */
final class WeatherClient {
    private WeatherClient() {
    }

    static final class Current {
        double temp;
        int humidity;
        double wind;
        double pressure;
        int code;
    }

    /** One day of the daily forecast. rain is the max chance of precipitation in %, or -1 if unknown. */
    static final class Day {
        String date;
        int code;
        double tmax;
        double tmin;
        int rain;
    }

    /** Cache key for a city's weather, e.g. "current_38.5600_68.7700". */
    static String key(double lat, double lon, String kind) {
        return String.format(Locale.US, "%s_%.4f_%.4f", kind, lat, lon);
    }

    static String fetchCurrentJson(double lat, double lon) throws Exception {
        String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                        + "&current=temperature_2m,relative_humidity_2m,weather_code,"
                        + "wind_speed_10m,pressure_msl&timezone=auto",
                lat, lon);
        return get(url);
    }

    static Current parseCurrent(String json) throws Exception {
        JSONObject cur = new JSONObject(json).getJSONObject("current");
        Current c = new Current();
        c.temp = cur.getDouble("temperature_2m");
        c.humidity = cur.getInt("relative_humidity_2m");
        c.wind = cur.getDouble("wind_speed_10m");
        c.pressure = cur.getDouble("pressure_msl");
        c.code = cur.getInt("weather_code");
        return c;
    }

    /** Ten-day daily forecast (no hourly data), as raw JSON. */
    static String fetchDailyJson(double lat, double lon) throws Exception {
        String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,"
                        + "precipitation_probability_max&forecast_days=10&timezone=auto",
                lat, lon);
        return get(url);
    }

    static List<Day> parseDaily(String json) throws Exception {
        JSONObject daily = new JSONObject(json).getJSONObject("daily");
        JSONArray time = daily.getJSONArray("time");
        JSONArray codes = daily.getJSONArray("weather_code");
        JSONArray maxs = daily.getJSONArray("temperature_2m_max");
        JSONArray mins = daily.getJSONArray("temperature_2m_min");
        JSONArray rains = daily.optJSONArray("precipitation_probability_max");
        List<Day> out = new ArrayList<>();
        for (int i = 0; i < time.length(); i++) {
            Day d = new Day();
            d.date = time.getString(i);
            d.code = codes.getInt(i);
            d.tmax = maxs.getDouble(i);
            d.tmin = mins.getDouble(i);
            d.rain = (rains == null || rains.isNull(i)) ? -1 : rains.getInt(i);
            out.add(d);
        }
        return out;
    }

    static List<City> search(String query) throws Exception {
        String url = "https://geocoding-api.open-meteo.com/v1/search?name="
                + URLEncoder.encode(query, "UTF-8")
                + "&count=6&language=ru&format=json";
        List<City> out = new ArrayList<>();
        JSONArray results = new JSONObject(get(url)).optJSONArray("results");
        if (results == null) {
            return out;
        }
        for (int i = 0; i < results.length(); i++) {
            JSONObject o = results.getJSONObject(i);
            String name = o.getString("name");
            String country = o.optString("country", "");
            String label = country.isEmpty() ? name : name + ", " + country;
            out.add(new City(label, o.getDouble("latitude"), o.getDouble("longitude")));
        }
        return out;
    }

    /** Russian text for a WMO weather code. */
    static String describe(int code) {
        if (code == 0) return "Ясно";
        if (code <= 2) return "Переменная облачность";
        if (code == 3) return "Пасмурно";
        if (code == 45 || code == 48) return "Туман";
        if (code >= 51 && code <= 57) return "Морось";
        if (code >= 61 && code <= 67) return "Дождь";
        if (code >= 71 && code <= 77) return "Снег";
        if (code >= 80 && code <= 82) return "Ливень";
        if (code >= 85 && code <= 86) return "Снегопад";
        if (code >= 95) return "Гроза";
        return "—";
    }

    /** Condition icon for a WMO weather code. */
    static int iconFor(int code) {
        if (code == 0) return R.drawable.ic_wx_sun;
        if (code <= 2) return R.drawable.ic_wx_partly;
        if (code == 3) return R.drawable.ic_wx_cloud;
        if (code == 45 || code == 48) return R.drawable.ic_wx_fog;
        if (code >= 51 && code <= 57) return R.drawable.ic_wx_drizzle;
        if (code >= 61 && code <= 67) return R.drawable.ic_wx_rain;
        if (code >= 71 && code <= 77) return R.drawable.ic_wx_snow;
        if (code >= 80 && code <= 82) return R.drawable.ic_wx_rain;
        if (code >= 85 && code <= 86) return R.drawable.ic_wx_snow;
        if (code >= 95) return R.drawable.ic_wx_storm;
        return R.drawable.ic_wx_cloud;
    }

    private static String get(String address) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        try (InputStream in = conn.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toString("UTF-8");
        } finally {
            conn.disconnect();
        }
    }
}
