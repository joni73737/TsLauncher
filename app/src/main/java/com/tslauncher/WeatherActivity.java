package com.tslauncher;

import android.content.Context;
import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Ten-day forecast for one city, one row per day. Opened by tapping the weather card. */
public class WeatherActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();

    private Prefs prefs;
    private Theme theme;
    private android.widget.GridLayout list;
    private TextView status;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Prefs.withUiScale(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        theme = Theme.of(prefs.getTheme());
        // The forecast page is always opaque; the transparent theme uses the dark background here.
        Theme page = theme.translucent ? Theme.of(Theme.DARK) : theme;

        String name = getIntent().getStringExtra("name");
        final double lat = getIntent().getDoubleExtra("lat", 0);
        final double lon = getIntent().getDoubleExtra("lon", 0);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(page.backdrop());
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 48);
        content.setPadding(pad, pad, pad, pad);
        scroll.addView(content);
        setContentView(scroll);

        content.addView(Ui.text(this, name == null ? "" : name, 30, theme.text, true));
        content.addView(Ui.text(this, Lang.t(this, "Прогноз на 10 дней"), 16, theme.textSecondary, false));
        status = Ui.text(this, Lang.t(this, "Загрузка…"), 16, theme.textSecondary, false);
        status.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 16));
        content.addView(status);
        // Each day is a tall tile; five tiles sit in a row, so the ten days fit in two rows.
        list = new android.widget.GridLayout(this);
        list.setColumnCount(5);
        content.addView(list);

        final String key = WeatherClient.key(lat, lon, "daily");
        // Show the saved forecast straight away, so it works without internet.
        String cached = prefs.getWeatherCache(key);
        if (cached != null) {
            try {
                showDays(WeatherClient.parseDaily(cached), prefs.getWeatherCacheTime(key));
            } catch (Exception ignored) {
                // A damaged saved forecast is simply not shown.
            }
        }
        bg.execute(() -> {
            try {
                String json = WeatherClient.fetchDailyJson(lat, lon);
                prefs.putWeatherCache(key, json);
                List<WeatherClient.Day> days = WeatherClient.parseDaily(json);
                applyCurrentToday(days, lat, lon);
                ui.post(() -> showDays(days, 0));
            } catch (Exception e) {
                ui.post(() -> {
                    if (prefs.getWeatherCache(key) == null) {
                        status.setText(Lang.t(this, "Нет связи с сервером погоды"));
                    }
                });
            }
        });
    }

    /**
     * Today's card shows the condition right now, the same as the weather card on the home screen;
     * the daily code describes the whole day and can differ. Must be called from a background thread.
     */
    private void applyCurrentToday(List<WeatherClient.Day> days, double lat, double lon) {
        if (days.isEmpty()) {
            return;
        }
        try {
            days.get(0).code = WeatherClient.parseCurrent(WeatherClient.fetchCurrentJson(lat, lon)).code;
        } catch (Exception ignored) {
            // No current reading: today keeps the daily code.
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        bg.shutdownNow();
    }

    private void showDays(List<WeatherClient.Day> days, long savedAt) {
        list.removeAllViews();
        status.setText(savedAt > 0
                ? Lang.t(this, "Последние данные: ") + new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date(savedAt))
                : "");
        Locale locale = "en".equals(prefs.getLanguage()) ? Locale.ENGLISH : new Locale("ru");
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("EEE, d MMM", locale);
        for (int i = 0; i < days.size(); i++) {
            WeatherClient.Day d = days.get(i);
            String label;
            if (i == 0) {
                label = Lang.t(this, "Сегодня");
            } else {
                String text = LocalDate.parse(d.date).format(fmt);
                label = Character.toUpperCase(text.charAt(0)) + text.substring(1);
            }
            list.addView(dayRow(label, d.code, d.rain, d.tmin, d.tmax));
        }
    }

    /** One day as a tall tile: the colour icon on top, then the name, condition, rain and temperatures. */
    private LinearLayout dayRow(String day, int code, int rain, double tmin, double tmax) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(this, 14);
        tile.setPadding(p, p + Ui.dp(this, 6), p, p + Ui.dp(this, 6));
        tile.setBackground(theme.surface(this, 20));
        int m = Ui.dp(this, 8);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int width = (dm.widthPixels - Ui.dp(this, 96)) / 5 - 2 * m;
        android.widget.GridLayout.LayoutParams glp = new android.widget.GridLayout.LayoutParams();
        glp.width = width;
        glp.setMargins(m, m, m, m);
        tile.setLayoutParams(glp);
        Ui.makeFocusable(tile, this, () -> theme.surface(this, 20), theme.accent);

        // Colour icons keep their own colours, so no tint is set.
        ImageView icon = new ImageView(this);
        icon.setImageResource(WeatherClient.iconFor(code));
        icon.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 84)));
        tile.addView(icon);

        TextView dayText = Ui.text(this, day, 20, theme.text, true);
        dayText.setGravity(Gravity.CENTER);
        tile.addView(dayText);
        TextView description = Ui.text(this, WeatherClient.describe(code), 16, theme.textSecondary, false);
        description.setGravity(Gravity.CENTER);
        tile.addView(description);
        TextView temps = Ui.text(this, Math.round(tmax) + "° / " + Math.round(tmin) + "°", 26, theme.text, true);
        temps.setGravity(Gravity.CENTER);
        temps.setPadding(0, Ui.dp(this, 12), 0, 0);
        tile.addView(temps);
        String rainText = rain < 0 ? "" : Lang.t(this, "Осадки") + " " + rain + "%";
        TextView rainView = Ui.text(this, rainText, 15, theme.textSecondary, false);
        rainView.setGravity(Gravity.CENTER);
        tile.addView(rainView);
        return tile;
    }

    private LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }
}
