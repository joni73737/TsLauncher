package com.tslauncher;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Settings: theme, weather cities. Opened from the Settings tile or the remote's Menu key. */
public class SettingsActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();

    private Prefs prefs;
    private Theme theme;
    private LinearLayout content;
    private EditText search;
    private LinearLayout results;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        build();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        bg.shutdownNow();
    }

    private void build() {
        theme = Theme.of(prefs.getTheme());
        // The settings page is always opaque; the transparent theme uses the dark background here.
        Theme page = theme.translucent ? Theme.of(Theme.DARK) : theme;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(page.backdrop());
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 48);
        content.setPadding(pad, pad, pad, pad);
        scroll.addView(content);
        setContentView(scroll);

        content.addView(Ui.text(this, "Настройки Ts launcher", 30, theme.text, true));

        // Theme
        content.addView(Ui.heading(this, "Тема", theme.textSecondary));
        String currentTheme = prefs.getTheme();
        addOption(content, mark(Theme.DARK.equals(currentTheme), "Тёмная"),
                () -> setTheme(Theme.DARK), null);
        addOption(content, mark(Theme.LIGHT.equals(currentTheme), "Светлая"),
                () -> setTheme(Theme.LIGHT), null);
        addOption(content, mark(Theme.TRANSPARENT.equals(currentTheme), "Прозрачная"),
                () -> setTheme(Theme.TRANSPARENT), null);
        addOption(content, mark(Theme.GLASS.equals(currentTheme), "Стекло"),
                () -> setTheme(Theme.GLASS), null);
        addOption(content, mark(Theme.GRADIENT.equals(currentTheme), "Градиент"),
                () -> setTheme(Theme.GRADIENT), null);
        addOption(content, mark(Theme.COLORFUL.equals(currentTheme), "Цветная"),
                () -> setTheme(Theme.COLORFUL), null);

        // Cities
        content.addView(Ui.heading(this, "Города погоды", theme.textSecondary));
        content.addView(Ui.text(this,
                "OK — сделать город текущим, долгое нажатие — удалить",
                14, theme.textSecondary, false));
        List<City> cities = prefs.getCities();
        int currentCity = Math.min(prefs.getCurrentCityIndex(), cities.size() - 1);
        for (int i = 0; i < cities.size(); i++) {
            final int index = i;
            String label = mark(i == currentCity, cities.get(i).name);
            Runnable onLong = null;
            if (cities.size() > 1) {
                onLong = () -> removeCity(index);
            }
            addOption(content, label, () -> setCurrentCity(index), onLong);
        }

        // Add a city
        content.addView(Ui.heading(this, "Добавить город", theme.textSecondary));
        search = new EditText(this);
        search.setHint("Название города, например Душанбе");
        search.setSingleLine(true);
        search.setTextColor(theme.text);
        search.setHintTextColor(theme.textSecondary);
        search.setBackground(theme.surface(this, 14));
        int p = Ui.dp(this, 16);
        search.setPadding(p, p, p, p);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v, actionId, event) -> {
            startSearch();
            return true;
        });
        content.addView(search, matchWrap());
        addOption(content, "Найти", this::startSearch, null);

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);

        // Hidden apps
        List<String> hidden = prefs.getHidden();
        if (!hidden.isEmpty()) {
            content.addView(Ui.heading(this, "Скрытые приложения", theme.textSecondary));
            for (String pkg : hidden) {
                addOption(content, "Вернуть: " + labelOf(pkg), () -> unhide(pkg), null);
            }
        }

        addOption(content, "Закрыть", this::finish, null);
    }

    private static String mark(boolean selected, String label) {
        return (selected ? "✓  " : "") + label;
    }

    private void addOption(LinearLayout parent, String label, Runnable onClick, Runnable onLong) {
        TextView t = Ui.text(this, label, 18, theme.text, false);
        int p = Ui.dp(this, 18);
        t.setPadding(p, p, p, p);
        t.setLayoutParams(matchWrap());
        Ui.makeFocusable(t, this, () -> theme.surface(this, 14), theme.accent);
        t.setOnClickListener(v -> onClick.run());
        if (onLong != null) {
            t.setLongClickable(true);
            t.setOnLongClickListener(v -> {
                onLong.run();
                return true;
            });
        }
        parent.addView(t);
    }

    private LinearLayout.LayoutParams matchWrap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        int m = Ui.dp(this, 6);
        lp.setMargins(0, m, 0, m);
        return lp;
    }

    private void setTheme(String name) {
        prefs.setTheme(name);
        build();
    }

    private void setCurrentCity(int index) {
        prefs.setCurrentCityIndex(index);
        build();
    }

    private void removeCity(int index) {
        List<City> list = prefs.getCities();
        list.remove(index);
        if (prefs.getCurrentCityIndex() >= list.size()) {
            prefs.setCurrentCityIndex(0);
        }
        prefs.saveCities(list);
        build();
    }

    private void startSearch() {
        final String query = search.getText().toString().trim();
        if (query.isEmpty()) {
            return;
        }
        showMessage("Ищу…");
        bg.execute(() -> {
            try {
                List<City> found = WeatherClient.search(query);
                ui.post(() -> showResults(found));
            } catch (Exception e) {
                ui.post(() -> showMessage("Не удалось связаться с сервером, попробуйте ещё раз"));
            }
        });
    }

    private void showResults(List<City> found) {
        results.removeAllViews();
        if (found.isEmpty()) {
            showMessage("Ничего не найдено");
            return;
        }
        for (City c : found) {
            addOption(results, c.name, () -> addCity(c), null);
        }
    }

    private void showMessage(String text) {
        results.removeAllViews();
        results.addView(Ui.text(this, text, 16, theme.textSecondary, false));
    }

    private void addCity(City city) {
        List<City> list = prefs.getCities();
        list.add(city);
        prefs.saveCities(list);
        prefs.setCurrentCityIndex(list.size() - 1);
        Toast.makeText(this, "Город добавлен", Toast.LENGTH_SHORT).show();
        build();
    }

    private String labelOf(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private void unhide(String pkg) {
        List<String> hidden = new ArrayList<>(prefs.getHidden());
        hidden.remove(pkg);
        prefs.saveHidden(hidden);
        build();
    }
}
