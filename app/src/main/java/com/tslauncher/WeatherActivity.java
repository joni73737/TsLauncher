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
    private LinearLayout list;
    private TextView status;

    @Override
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
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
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

    private LinearLayout dayRow(String day, int code, int rain, double tmin, double tmax) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(this, 16);
        row.setPadding(p, p, p, p);
        row.setBackground(theme.surface(this, 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(this, 10));
        row.setLayoutParams(lp);
        Ui.makeFocusable(row, this, () -> theme.surface(this, 16), theme.accent);

        row.addView(Ui.text(this, day, 18, theme.text, true), weight(2.6f));
        LinearLayout condition = new LinearLayout(this);
        condition.setOrientation(LinearLayout.HORIZONTAL);
        condition.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageResource(WeatherClient.iconFor(code));
        icon.setColorFilter(theme.text);
        icon.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
        condition.addView(icon);
        TextView description = Ui.text(this, WeatherClient.describe(code), 16, theme.textSecondary, false);
        description.setPadding(Ui.dp(this, 12), 0, 0, 0);
        condition.addView(description);
        row.addView(condition, weight(2.2f));
        String rainText = rain < 0 ? "" : Lang.t(this, "Осадки") + " " + rain + "%";
        row.addView(Ui.text(this, rainText, 15, theme.textSecondary, false), weight(1.8f));
        row.addView(Ui.text(this, Math.round(tmax) + "° / " + Math.round(tmin) + "°", 20, theme.text, true), weight(1.6f));
        return row;
    }

    private LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }
}
