package com.tslauncher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Stores theme, weather cities and favourite apps. */
final class Prefs {
    private static final String FILE = "ts_launcher";
    private static final String KEY_THEME = "theme";
    private static final String KEY_CITIES = "cities";
    private static final String KEY_CURRENT_CITY = "current_city";
    private static final String KEY_FAVORITES = "favorites";

    private final SharedPreferences sp;

    Prefs(Context context) {
        sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    String getTheme() {
        return sp.getString(KEY_THEME, Theme.DARK);
    }

    void setTheme(String theme) {
        sp.edit().putString(KEY_THEME, theme).apply();
    }

    List<City> getCities() {
        List<City> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_CITIES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new City(o.getString("name"), o.getDouble("lat"), o.getDouble("lon")));
            }
        } catch (JSONException ignored) {
            list.clear();
        }
        if (list.isEmpty()) {
            list.add(new City("Москва", 55.7558, 37.6173));
        }
        return list;
    }

    void saveCities(List<City> cities) {
        JSONArray arr = new JSONArray();
        try {
            for (City c : cities) {
                JSONObject o = new JSONObject();
                o.put("name", c.name);
                o.put("lat", c.lat);
                o.put("lon", c.lon);
                arr.put(o);
            }
        } catch (JSONException ignored) {
            // Cities are plain values, so this does not happen in practice.
        }
        sp.edit().putString(KEY_CITIES, arr.toString()).apply();
    }

    int getCurrentCityIndex() {
        return sp.getInt(KEY_CURRENT_CITY, 0);
    }

    void setCurrentCityIndex(int index) {
        sp.edit().putInt(KEY_CURRENT_CITY, index).apply();
    }

    List<String> getFavorites() {
        List<String> list = new ArrayList<>();
        String raw = sp.getString(KEY_FAVORITES, "");
        for (String s : raw.split(",")) {
            if (!s.isEmpty()) {
                list.add(s);
            }
        }
        return list;
    }

    void saveFavorites(List<String> packages) {
        sp.edit().putString(KEY_FAVORITES, String.join(",", packages)).apply();
    }
}
