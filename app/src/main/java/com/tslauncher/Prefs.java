package com.tslauncher;

import android.content.res.Configuration;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Stores theme, weather cities, favourites, hidden apps and the app order. */
final class Prefs {
    private static final String FILE = "ts_launcher";
    private static final String KEY_THEME = "theme";
    private static final String KEY_CITIES = "cities";
    private static final String KEY_CURRENT_CITY = "current_city";
    private static final String KEY_FAVORITES = "favorites";
    private static final String KEY_HIDDEN = "hidden";
    private static final String KEY_ORDER = "order";
    private static final String KEY_GRID = "grid";
    private static final String KEY_WALLPAPER = "wallpaper";
    private static final String KEY_WALLPAPER_URI = "wallpaper_uri";
    private static final String KEY_HIDDEN_WIDGETS = "hidden_widgets";
    private static final String KEY_RECENT = "recent_apps";
    private static final String KEY_LANGUAGE = "language";

    private final SharedPreferences sp;

    Prefs(Context context) {
        sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    String getLanguage() { return sp.getString(KEY_LANGUAGE, "ru"); }
    void setLanguage(String language) { sp.edit().putString(KEY_LANGUAGE, "en".equals(language) ? "en" : "ru").commit(); }

    private static final String KEY_AURORA_DEFAULT = "aurora_default_v1";

    /** Once, existing installs switch to the Aurora theme and its wallpaper; then the choice is kept. */
    String getTheme() {
        if (!sp.getBoolean(KEY_AURORA_DEFAULT, false)) {
            String wp = sp.getString(KEY_WALLPAPER, "theme");
            sp.edit().putString(KEY_THEME, Theme.AURORA)
                    .putString(KEY_WALLPAPER, "custom".equals(wp) ? wp : defaultWallpaper())
                    .putBoolean(KEY_AURORA_DEFAULT, true).commit();
        }
        return sp.getString(KEY_THEME, Theme.AURORA);
    }

    void setTheme(String theme) {
        sp.edit().putString(KEY_THEME, theme).commit();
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
            list.add(new City("Душанбе", 38.5598, 68.7870));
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
        sp.edit().putString(KEY_CITIES, arr.toString()).commit();
    }

    int getCurrentCityIndex() {
        return sp.getInt(KEY_CURRENT_CITY, 0);
    }

    void setCurrentCityIndex(int index) {
        sp.edit().putInt(KEY_CURRENT_CITY, index).commit();
    }

    List<String> getFavorites() {
        return splitList(sp.getString(KEY_FAVORITES, ""));
    }

    void saveFavorites(List<String> packages) {
        sp.edit().putString(KEY_FAVORITES, String.join(",", packages)).commit();
    }

    List<String> getHidden() {
        return splitList(sp.getString(KEY_HIDDEN, ""));
    }

    void saveHidden(List<String> packages) {
        sp.edit().putString(KEY_HIDDEN, String.join(",", packages)).commit();
    }

    /** Package names in the order chosen by the user. */
    /** A folder on the app grid: a name and the packages inside it. */
    static final class Folder {
        final String id;
        final String name;
        final List<String> pkgs;

        Folder(String id, String name, List<String> pkgs) {
            this.id = id;
            this.name = name;
            this.pkgs = pkgs;
        }
    }

    private static final String KEY_FOLDERS = "folders";

    List<Folder> getFolders() {
        List<Folder> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_FOLDERS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                JSONArray members = o.getJSONArray("pkgs");
                List<String> pkgs = new ArrayList<>();
                for (int j = 0; j < members.length(); j++) {
                    pkgs.add(members.getString(j));
                }
                out.add(new Folder(o.getString("id"), o.getString("name"), pkgs));
            }
        } catch (JSONException e) {
            // Keep whatever could be read.
        }
        return out;
    }

    void saveFolders(List<Folder> folders) {
        JSONArray arr = new JSONArray();
        try {
            for (Folder f : folders) {
                JSONObject o = new JSONObject();
                o.put("id", f.id);
                o.put("name", f.name);
                o.put("pkgs", new JSONArray(f.pkgs));
                arr.put(o);
            }
        } catch (JSONException e) {
            return;
        }
        sp.edit().putString(KEY_FOLDERS, arr.toString()).commit();
    }

    /** Packages that are inside some folder (they are not shown on the grid itself). */
    Set<String> folderMembers() {
        Set<String> out = new HashSet<>();
        for (Folder f : getFolders()) {
            out.addAll(f.pkgs);
        }
        return out;
    }

    /** The id of the folder that holds this package, or null. */
    String folderOf(String pkg) {
        for (Folder f : getFolders()) {
            if (f.pkgs.contains(pkg)) {
                return f.id;
            }
        }
        return null;
    }

    List<String> getOrder() {
        return splitList(sp.getString(KEY_ORDER, ""));
    }

    void saveOrder(List<String> packages) {
        sp.edit().putString(KEY_ORDER, String.join(",", packages)).commit();
    }

    /** Apps per row: 4, 5 or 6. */
    int getGrid() {
        return sp.getInt(KEY_GRID, 5);
    }

    void setGrid(int columns) {
        sp.edit().putInt(KEY_GRID, columns).commit();
    }

    /** Interface scale: 0 small, 1 normal, 2 large. Applies to every dp value. */
    static final float[] UI_SCALE = {0.85f, 1f, 1.2f};
    /** App icon size: 0 small, 1 normal, 2 large. */
    static final float[] ICON_SCALE = {0.8f, 1f, 1.25f};
    /** Home widget height: 0 small, 1 normal, 2 large. */
    static final float[] WIDGET_SCALE = {0.8f, 1f, 1.3f};
    private static final String KEY_UI_SCALE = "ui_scale";
    private static final String KEY_ICON_SIZE = "icon_size";
    private static final String KEY_WIDGET_SIZE = "widget_size";

    int getUiScale() {
        return sp.getInt(KEY_UI_SCALE, 1);
    }

    void setUiScale(int level) {
        sp.edit().putInt(KEY_UI_SCALE, level).commit();
    }

    int getIconSize() {
        return sp.getInt(KEY_ICON_SIZE, 1);
    }

    void setIconSize(int level) {
        sp.edit().putInt(KEY_ICON_SIZE, level).commit();
    }

    int getWidgetSize() {
        return sp.getInt(KEY_WIDGET_SIZE, 1);
    }

    void setWidgetSize(int level) {
        sp.edit().putInt(KEY_WIDGET_SIZE, level).commit();
    }

    /** App icon style: 0 square icons, 1 the wide TV banners that apps provide (icon if none). */
    static final int ICONS_PLAIN = 0;
    static final int ICONS_BANNER = 1;
    private static final String KEY_ICON_STYLE = "icon_style";

    int getIconStyle() {
        return sp.getInt(KEY_ICON_STYLE, ICONS_BANNER);
    }

    void setIconStyle(int style) {
        sp.edit().putInt(KEY_ICON_STYLE, style).commit();
    }

    /** App tile size, matched to the reference launcher: 0 wide 180x90 dp, 1 square 128x128 dp. */
    static final int TILES_WIDE = 0;
    static final int TILES_SQUARE = 1;
    private static final String KEY_TILE_STYLE = "tile_style";

    int getTileStyle() {
        return sp.getInt(KEY_TILE_STYLE, TILES_WIDE);
    }

    void setTileStyle(int style) {
        sp.edit().putInt(KEY_TILE_STYLE, style).commit();
    }

    /** Clock widget: 0 digital, 1 analog watch face. */
    static final int CLOCK_DIGITAL = 0;
    static final int CLOCK_ANALOG = 1;
    private static final String KEY_CLOCK_STYLE = "clock_style";

    int getClockStyle() {
        return sp.getInt(KEY_CLOCK_STYLE, CLOCK_DIGITAL);
    }

    void setClockStyle(int style) {
        sp.edit().putInt(KEY_CLOCK_STYLE, style).commit();
    }

    float iconScale() {
        return ICON_SCALE[getIconSize()];
    }

    float widgetScale() {
        return WIDGET_SCALE[getWidgetSize()];
    }

    /** Fine sizes in percent (60..140, step 10): app tile width and height, widget width and height. */
    static final int SIZE_MIN = 60;
    static final int SIZE_MAX = 140;
    static final int SIZE_STEP = 10;
    private static final String KEY_TILE_W = "tile_w_pct";
    private static final String KEY_TILE_H = "tile_h_pct";
    private static final String KEY_WIDGET_W = "widget_w_pct";
    private static final String KEY_WIDGET_H = "widget_h_pct";

    int tileWidthPct() { return sp.getInt(KEY_TILE_W, 100); }
    int tileHeightPct() { return sp.getInt(KEY_TILE_H, 100); }
    int widgetWidthPct() { return sp.getInt(KEY_WIDGET_W, 100); }
    int widgetHeightPct() { return sp.getInt(KEY_WIDGET_H, 100); }

    void setTileWidthPct(int v) { sp.edit().putInt(KEY_TILE_W, clampSize(v)).commit(); }
    void setTileHeightPct(int v) { sp.edit().putInt(KEY_TILE_H, clampSize(v)).commit(); }
    void setWidgetWidthPct(int v) { sp.edit().putInt(KEY_WIDGET_W, clampSize(v)).commit(); }
    void setWidgetHeightPct(int v) { sp.edit().putInt(KEY_WIDGET_H, clampSize(v)).commit(); }

    static int clampSize(int v) {
        return Math.max(SIZE_MIN, Math.min(SIZE_MAX, v));
    }

    /** Context whose density is scaled by the chosen interface size; use it in attachBaseContext. */
    static Context withUiScale(Context base) {
        float scale = UI_SCALE[new Prefs(base).getUiScale()];
        if (scale == 1f) {
            return base;
        }
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.densityDpi = Math.round(base.getResources().getDisplayMetrics().densityDpi * scale);
        return base.createConfigurationContext(cfg);
    }

    /** "theme", "grad0".."grad2" or "custom". */
    String getWallpaper() {
        String wp = sp.getString(KEY_WALLPAPER, defaultWallpaper());
        // Online wallpapers were removed: an old choice falls back to the built-in picture.
        return wp.startsWith(ONLINE_PREFIX) ? defaultWallpaper() : wp;
    }

    void setWallpaper(String value) {
        sp.edit().putString(KEY_WALLPAPER, value).commit();
    }

    String getWallpaperUri() {
        return sp.getString(KEY_WALLPAPER_URI, null);
    }

    void setWallpaperUri(String uri) {
        sp.edit().putString(KEY_WALLPAPER_URI, uri).commit();
    }

    /** Widget keys: "clock", "weather" or "cleaner". */
    boolean isWidgetVisible(String key) {
        return !getHiddenWidgets().contains(key);
    }

    void setWidgetVisible(String key, boolean visible) {
        List<String> hidden = new ArrayList<>(getHiddenWidgets());
        if (visible) {
            hidden.remove(key);
        } else if (!hidden.contains(key)) {
            hidden.add(key);
        }
        sp.edit().putString(KEY_HIDDEN_WIDGETS, String.join(",", hidden)).commit();
    }

    private List<String> getHiddenWidgets() {
        return splitList(sp.getString(KEY_HIDDEN_WIDGETS, ""));
    }


    List<String> getRecent() { return splitList(sp.getString(KEY_RECENT, "")); }

    void addRecent(String pkg) {
        List<String> list = new ArrayList<>(getRecent());
        list.remove(pkg);
        list.add(0, pkg);
        while (list.size() > 8) list.remove(list.size() - 1);
        sp.edit().putString(KEY_RECENT, String.join(",", list)).commit();
    }

    /** Last weather response for a key, so the weather still shows without a connection. */
    void putWeatherCache(String key, String json) {
        sp.edit().putString("wx_" + key, json).putLong("wx_time_" + key, System.currentTimeMillis()).commit();
    }

    String getWeatherCache(String key) {
        return sp.getString("wx_" + key, null);
    }

    long getWeatherCacheTime(String key) {
        return sp.getLong("wx_time_" + key, 0L);
    }

    /** Prefix of a wallpaper value that is an online preset, e.g. "online:10". */
    static final String ONLINE_PREFIX = "online:";
    /** Wallpaper stored in the app itself, as a drawable name. */
    static final String LOCAL_PREFIX = "local:";
    /**
     * Address of an online wallpaper. New values are full addresses (Wikimedia Commons);
     * older values were Lorem Picsum photo ids and are still understood.
     */
    static String onlineWallpaperUrl(String value) {
        if (value.startsWith("http")) {
            return value;
        }
        return "https://picsum.photos/id/" + value + "/1920/1080";
    }

    /** Default wallpaper: the built-in picture of mountains under a crescent moon. */
    static String defaultWallpaper() {
        return LOCAL_PREFIX + "wallpaper_night";
    }

    String exportJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("theme", getTheme()); o.put("cities", new JSONArray(sp.getString(KEY_CITIES, "[]")));
            o.put("current_city", getCurrentCityIndex());
            o.put("hidden", String.join(",", getHidden())); o.put("order", String.join(",", getOrder()));
            o.put("grid", getGrid()); o.put("wallpaper", getWallpaper()); o.put("language", getLanguage());
            o.put("wallpaper_uri", getWallpaperUri());
            return o.toString(2);
        } catch (JSONException e) { return "{}"; }
    }

    /** Applies a backup made by exportJson. Returns false if the text is not a valid backup. */
    boolean importJson(String json) {
        try {
            JSONObject o = new JSONObject(json);
            SharedPreferences.Editor ed = sp.edit();
            if (o.has("theme")) ed.putString(KEY_THEME, o.getString("theme"));
            if (o.has("cities")) ed.putString(KEY_CITIES, o.getJSONArray("cities").toString());
            if (o.has("current_city")) ed.putInt(KEY_CURRENT_CITY, o.getInt("current_city"));
            if (o.has("hidden")) ed.putString(KEY_HIDDEN, o.getString("hidden"));
            if (o.has("order")) ed.putString(KEY_ORDER, o.getString("order"));
            if (o.has("grid")) ed.putInt(KEY_GRID, o.getInt("grid"));
            if (o.has("wallpaper")) ed.putString(KEY_WALLPAPER, o.getString("wallpaper"));
            if (o.has("language")) ed.putString(KEY_LANGUAGE, o.getString("language"));
            if (o.has("wallpaper_uri") && !o.isNull("wallpaper_uri")) {
                ed.putString(KEY_WALLPAPER_URI, o.getString("wallpaper_uri"));
            }
            // The restored theme must not be replaced by the one-time Aurora migration.
            ed.putBoolean(KEY_AURORA_DEFAULT, true);
            return ed.commit();
        } catch (JSONException e) {
            return false;
        }
    }

    private static List<String> splitList(String raw) {
        List<String> list = new ArrayList<>();
        for (String s : raw.split(",")) {
            if (!s.isEmpty()) {
                list.add(s);
            }
        }
        return list;
    }
}
