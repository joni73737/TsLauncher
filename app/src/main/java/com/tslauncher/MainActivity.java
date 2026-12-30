package com.tslauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The home screen: clock, weather, cleaner, favourites and the app grid. */
public class MainActivity extends Activity {

    /** Apps per row in the grid. Will become a user setting (4, 5 or 6) later. */
    private static final int GRID_COLUMNS = 5;
    private static final long WEATHER_INTERVAL_MS = 10 * 60 * 1000L;
    private static final long CLOCK_INTERVAL_MS = 15 * 1000L;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final List<AppInfo> apps = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.US);
    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("ru"));

    private Prefs prefs;
    private Theme theme;

    private TextView clockTime;
    private TextView clockDate;
    private TextView weatherCity;
    private TextView weatherTemp;
    private TextView weatherDesc;
    private TextView weatherDetails;
    private TextView cleanerText;
    private View cleanerFill;
    private View cleanerRest;
    private LinearLayout favRow;
    private GridLayout appGrid;

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            ui.postDelayed(this, CLOCK_INTERVAL_MS);
        }
    };

    private final Runnable weatherTick = new Runnable() {
        @Override
        public void run() {
            refreshWeather();
            ui.postDelayed(this, WEATHER_INTERVAL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        theme = Theme.of(prefs.getTheme());
        loadApps();
        buildUi();
        refreshMemory();
        ui.removeCallbacks(clockTick);
        ui.removeCallbacks(weatherTick);
        ui.post(clockTick);
        ui.post(weatherTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(clockTick);
        ui.removeCallbacks(weatherTick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        bg.shutdownNow();
    }

    /** The Menu and Settings keys on the remote open our settings screen. */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_SETTINGS) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void loadApps() {
        apps.clear();
        PackageManager pm = getPackageManager();
        Set<String> seen = new HashSet<>();
        Intent[] queries = {
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        };
        for (Intent query : queries) {
            for (ResolveInfo ri : pm.queryIntentActivities(query, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || !seen.add(pkg)) {
                    continue;
                }
                apps.add(new AppInfo(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm)));
            }
        }
        Collections.sort(apps, (a, b) -> a.label.compareToIgnoreCase(b.label));
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(theme.backdrop());

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 40);
        column.setPadding(pad, pad, pad, pad);

        column.addView(buildHeader());
        column.addView(buildWidgets());

        column.addView(Ui.heading(this, "Избранное", theme.textSecondary));
        favRow = new LinearLayout(this);
        favRow.setOrientation(LinearLayout.HORIZONTAL);
        HorizontalScrollView favScroll = new HorizontalScrollView(this);
        favScroll.setHorizontalScrollBarEnabled(false);
        favScroll.addView(favRow);
        column.addView(favScroll);

        column.addView(Ui.heading(this, "Все приложения", theme.textSecondary));
        appGrid = new GridLayout(this);
        appGrid.setColumnCount(GRID_COLUMNS);
        column.addView(appGrid);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(column);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        fillFavorites();
        fillApps();
        updateClock();
    }

    /** Title on the left; Wi-Fi, Bluetooth and Settings shortcuts in the top-right corner. */
    private View buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = Ui.text(this, "Ts launcher", 22, theme.text, true);
        row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.addView(quickTile("Wi-Fi", () -> openSettings(Settings.ACTION_WIFI_SETTINGS)));
        row.addView(quickTile("Bluetooth", () -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS)));
        row.addView(quickTile("Настройки", () -> startActivity(new Intent(this, SettingsActivity.class))));
        return row;
    }

    private View quickTile(String label, Runnable action) {
        TextView t = Ui.text(this, label, 16, theme.text, false);
        t.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 14);
        t.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(this, 8), 0, 0, 0);
        t.setLayoutParams(lp);
        Ui.makeFocusable(t, this, () -> theme.surface(this, 12), theme.accent);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    private View buildWidgets() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(buildClockCard(), cardParams(1f));
        row.addView(buildWeatherCard(), cardParams(1.6f));
        row.addView(buildCleanerCard(), cardParams(1f));
        return row;
    }

    private LinearLayout.LayoutParams cardParams(float weight) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 240), weight);
        int m = Ui.dp(this, 8);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    private LinearLayout newCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 20);
        card.setPadding(p, p, p, p);
        card.setBackground(theme.surface(this, 24));
        return card;
    }

    private View buildClockCard() {
        LinearLayout card = newCard();
        clockTime = Ui.text(this, "--:--", 64, theme.text, true);
        clockDate = Ui.text(this, "", 16, theme.textSecondary, false);
        card.addView(clockTime);
        card.addView(clockDate);
        return card;
    }

    private View buildWeatherCard() {
        LinearLayout card = newCard();
        weatherCity = Ui.text(this, "Загрузка…", 16, theme.textSecondary, false);
        weatherTemp = Ui.text(this, "--°", 52, theme.text, true);
        weatherDesc = Ui.text(this, "", 18, theme.text, false);
        weatherDetails = Ui.text(this, "", 13, theme.textSecondary, false);
        card.addView(weatherCity);
        card.addView(weatherTemp);
        card.addView(weatherDesc);
        card.addView(weatherDetails);
        Ui.makeFocusable(card, this, () -> theme.surface(this, 24), theme.accent);
        card.setOnClickListener(v -> cycleCity());
        return card;
    }

    private View buildCleanerCard() {
        LinearLayout card = newCard();
        card.addView(Ui.text(this, "Очистка и ускорение", 16, theme.textSecondary, false));

        cleanerText = Ui.text(this, "", 20, theme.text, true);
        card.addView(cleanerText);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(Ui.box(this, 0x33808080, 5));
        cleanerFill = new View(this);
        cleanerFill.setBackground(Ui.box(this, theme.accent, 5));
        cleanerRest = new View(this);
        bar.addView(cleanerFill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f));
        bar.addView(cleanerRest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 10));
        barLp.setMargins(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        card.addView(bar, barLp);

        TextView button = Ui.text(this, "Очистить", 18, 0xFFFFFFFF, true);
        button.setGravity(Gravity.CENTER);
        int bp = Ui.dp(this, 12);
        button.setPadding(bp * 2, bp, bp * 2, bp);
        Ui.makeFocusable(button, this, () -> Ui.box(this, theme.accent, 14), theme.text);
        button.setOnClickListener(v -> runCleaner());
        card.addView(button);
        return card;
    }

    private void runCleaner() {
        cleanerText.setText("Очищаю…");
        final long before = CleanerHelper.memory(this)[1];
        bg.execute(() -> {
            final int stopped = CleanerHelper.clean(this);
            ui.postDelayed(() -> {
                if (isFinishing()) {
                    return;
                }
                long freed = Math.max(0, CleanerHelper.memory(this)[1] - before);
                Toast.makeText(this,
                        String.format(Locale.US, "Остановлено фоновых приложений: %d, освобождено %.0f МБ",
                                stopped, freed / 1048576.0),
                        Toast.LENGTH_LONG).show();
                refreshMemory();
            }, 1500);
        });
    }

    private void refreshMemory() {
        long[] m = CleanerHelper.memory(this);
        long total = m[0];
        long avail = m[1];
        int usedPct = (int) ((total - avail) * 100 / total);
        cleanerText.setText(usedPct + "% занято\nСвободно "
                + String.format(Locale.US, "%.1f ГБ", avail / 1073741824.0));
        setWeight(cleanerFill, usedPct);
        setWeight(cleanerRest, 100 - usedPct);
    }

    private void setWeight(View v, float weight) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        lp.weight = weight;
        v.setLayoutParams(lp);
    }

    private void cycleCity() {
        int count = prefs.getCities().size();
        prefs.setCurrentCityIndex((prefs.getCurrentCityIndex() + 1) % count);
        refreshWeather();
    }

    private void refreshWeather() {
        List<City> cities = prefs.getCities();
        int index = prefs.getCurrentCityIndex();
        if (index < 0 || index >= cities.size()) {
            index = 0;
        }
        final City city = cities.get(index);
        weatherCity.setText(city.name);
        weatherDesc.setText("Обновляю…");
        bg.execute(() -> {
            try {
                WeatherClient.Current w = WeatherClient.fetchCurrent(city.lat, city.lon);
                ui.post(() -> showWeather(w));
            } catch (Exception e) {
                ui.post(() -> weatherDesc.setText("Нет связи с сервером погоды"));
            }
        });
    }

    private void showWeather(WeatherClient.Current w) {
        weatherTemp.setText(Math.round(w.temp) + "°");
        weatherDesc.setText(WeatherClient.describe(w.code));
        weatherDetails.setText(String.format(Locale.US,
                "Влажность %d%%  ·  Ветер %.0f км/ч  ·  Давление %.0f гПа",
                w.humidity, w.wind, w.pressure));
    }

    private void updateClock() {
        Date now = new Date();
        clockTime.setText(timeFormat.format(now));
        clockDate.setText(dateFormat.format(now));
    }

    private void fillFavorites() {
        favRow.removeAllViews();
        int shown = 0;
        for (String pkg : prefs.getFavorites()) {
            AppInfo app = findApp(pkg);
            if (app == null) {
                continue;
            }
            favRow.addView(createTile(app), tileParams());
            shown++;
        }
        if (shown == 0) {
            TextView hint = Ui.text(this,
                    "Долго нажмите OK на приложении, чтобы добавить его сюда",
                    15, theme.textSecondary, false);
            int p = Ui.dp(this, 8);
            hint.setPadding(p, p, p, p);
            favRow.addView(hint);
        }
    }

    private void fillApps() {
        appGrid.removeAllViews();
        for (AppInfo app : apps) {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = Ui.dp(this, 168);
            lp.height = Ui.dp(this, 150);
            int m = Ui.dp(this, 8);
            lp.setMargins(m, m, m, m);
            appGrid.addView(createTile(app), lp);
        }
    }

    private LinearLayout.LayoutParams tileParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Ui.dp(this, 168), Ui.dp(this, 150));
        int m = Ui.dp(this, 8);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    private View createTile(AppInfo app) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 12);
        tile.setPadding(p, p, p, p);

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(app.icon);
        tile.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 72), Ui.dp(this, 72)));

        TextView label = Ui.text(this, app.label, 14, theme.text, false);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 8);
        tile.addView(label, lp);

        Ui.makeFocusable(tile, this, () -> theme.surface(this, 18), theme.accent);
        tile.setLongClickable(true);
        tile.setOnClickListener(v -> launch(app.pkg));
        tile.setOnLongClickListener(v -> {
            toggleFavorite(app.pkg);
            return true;
        });
        return tile;
    }

    private void launch(String pkg) {
        PackageManager pm = getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (intent == null) {
            intent = pm.getLaunchIntentForPackage(pkg);
        }
        if (intent == null) {
            Toast.makeText(this, "Это приложение нельзя открыть", Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(intent);
    }

    private void toggleFavorite(String pkg) {
        List<String> favs = new ArrayList<>(prefs.getFavorites());
        if (favs.remove(pkg)) {
            Toast.makeText(this, "Убрано из избранного", Toast.LENGTH_SHORT).show();
        } else {
            favs.add(pkg);
            Toast.makeText(this, "Добавлено в избранное", Toast.LENGTH_SHORT).show();
        }
        prefs.saveFavorites(favs);
        fillFavorites();
    }

    private AppInfo findApp(String pkg) {
        for (AppInfo app : apps) {
            if (app.pkg.equals(pkg)) {
                return app;
            }
        }
        return null;
    }

    private void openSettings(String action) {
        try {
            startActivity(new Intent(action));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Этот раздел недоступен на вашей приставке", Toast.LENGTH_SHORT).show();
        }
    }
}
