package com.tslauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.content.pm.PackageManager;
import android.app.Activity;
import android.net.Uri;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.inputmethod.EditorInfo;
import android.graphics.Bitmap;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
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
    /** Index in Prefs.ONLINE_WALLPAPERS of the picture shown as preview. */
    private int previewIndex = 0;

    private static final int REQ_PICK_IMAGE = 1;
    private static final int REQ_BACKUP = 2;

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

    /** Section open in the settings; null shows the list of sections. */
    private String section = null;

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

        content.addView(Ui.text(this, Lang.t(this, "Настройки Ts launcher"), 30, theme.text, true));
        if (section == null) {
            buildMenu();
            return;
        }
        addOption(content, Lang.t(this, "Назад"), () -> openSection(null), null);
        switch (section) {
            case "language": buildLanguage(); break;
            case "theme": buildTheme(); break;
            case "cities": buildCities(); break;
            case "widgets": buildWidgets(); break;
            case "grid": buildGrid(); break;
            case "wallpaper": buildWallpaper(); break;
            case "extras": buildExtras(); break;
            case "hidden": buildHidden(); break;
            default: break;
        }
    }

    private void openSection(String name) {
        section = name;
        build();
    }

    /** Top-level list: each section opens its own options. */
    private void buildMenu() {
        addOption(content, Lang.t(this, "Язык / Language"), () -> openSection("language"), null);
        addOption(content, Lang.t(this, "Тема"), () -> openSection("theme"), null);
        addOption(content, Lang.t(this, "Города погоды"), () -> openSection("cities"), null);
        addOption(content, Lang.t(this, "Виджеты на главном экране"), () -> openSection("widgets"), null);
        addOption(content, Lang.t(this, "Сетка приложений"), () -> openSection("grid"), null);
        addOption(content, Lang.t(this, "Обои"), () -> openSection("wallpaper"), null);
        addOption(content, Lang.t(this, "Дополнительно"), () -> openSection("extras"), null);
        if (!prefs.getHidden().isEmpty()) {
            addOption(content, Lang.t(this, "Скрытые приложения"), () -> openSection("hidden"), null);
        }
        addOption(content, Lang.t(this, "Закрыть"), this::finish, null);
    }

    private void buildLanguage() {
        String currentLanguage = prefs.getLanguage();
        addOption(content, mark("ru".equals(currentLanguage), "Русский"), () -> setLanguage("ru"), null);
        addOption(content, mark("en".equals(currentLanguage), "English"), () -> setLanguage("en"), null);

    }

    private void buildTheme() {
        // Theme
        String currentTheme = prefs.getTheme();
        addOption(content, mark(Theme.DARK.equals(currentTheme), Lang.t(this, "Тёмная")),
                () -> setTheme(Theme.DARK), null);
        addOption(content, mark(Theme.LIGHT.equals(currentTheme), Lang.t(this, "Светлая")),
                () -> setTheme(Theme.LIGHT), null);
        addOption(content, mark(Theme.TRANSPARENT.equals(currentTheme), Lang.t(this, "Прозрачная")),
                () -> setTheme(Theme.TRANSPARENT), null);
        addOption(content, mark(Theme.GLASS.equals(currentTheme), Lang.t(this, "Стекло")),
                () -> setTheme(Theme.GLASS), null);
        addOption(content, mark(Theme.GRADIENT.equals(currentTheme), Lang.t(this, "Градиент")),
                () -> setTheme(Theme.GRADIENT), null);
        addOption(content, mark(Theme.COLORFUL.equals(currentTheme), Lang.t(this, "Цветная")),
                () -> setTheme(Theme.COLORFUL), null);

    }

    private void buildCities() {
        // Cities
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
        search = new EditText(this);
        search.setHint(Lang.t(this, "Название города, например Душанбе"));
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
        addOption(content, Lang.t(this, "Найти"), this::startSearch, null);

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);

    }

    private void buildWidgets() {
        // Widgets on the home screen
        addOption(content, mark(prefs.isWidgetVisible("clock"), Lang.t(this, "Часы")),
                () -> toggleWidget("clock"), null);
        addOption(content, mark(prefs.isWidgetVisible("weather"), Lang.t(this, "Погода")),
                () -> toggleWidget("weather"), null);
        addOption(content, mark(prefs.isWidgetVisible("cleaner"), Lang.t(this, "Очистка и ускорение")),
                () -> toggleWidget("cleaner"), null);

    }

    private void buildGrid() {
        // Grid size
        int cols = prefs.getGrid();
        addOption(content, mark(cols == 4, Lang.t(this, "4 в ряд")), () -> setGrid(4), null);
        addOption(content, mark(cols == 5, Lang.t(this, "5 в ряд")), () -> setGrid(5), null);
        addOption(content, mark(cols == 6, Lang.t(this, "6 в ряд")), () -> setGrid(6), null);

    }

    private void buildWallpaper() {
        // Wallpaper
        String wp = prefs.getWallpaper();
        // Preview: a picture from the internet that can be set straight away.
        final String previewId = Prefs.ONLINE_WALLPAPERS[previewIndex % Prefs.ONLINE_WALLPAPERS.length];
        final ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        preview.setBackground(theme.surface(this, 16));
        Ui.roundClip(preview, Ui.dp(this, 16));
        content.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 220)));
        bg.execute(() -> {
            Bitmap bitmap = Wallpapers.load(this, previewId, 4);
            if (bitmap != null) {
                ui.post(() -> preview.setImageBitmap(bitmap));
            }
        });
        addOption(content, Lang.t(this, "Установить эти обои"),
                () -> setWallpaper(Prefs.ONLINE_PREFIX + previewId), null);
        addOption(content, Lang.t(this, "Другая картинка"), () -> {
            previewIndex++;
            build();
        }, null);
        addOption(content, mark("theme".equals(wp), Lang.t(this, "Из темы")), () -> setWallpaper("theme"), null);
        addOption(content, mark("grad0".equals(wp), Lang.t(this, "Градиент 1")), () -> setWallpaper("grad0"), null);
        addOption(content, mark("grad1".equals(wp), Lang.t(this, "Градиент 2")), () -> setWallpaper("grad1"), null);
        addOption(content, mark("grad2".equals(wp), Lang.t(this, "Градиент 3")), () -> setWallpaper("grad2"), null);
        for (int i = 0; i < Prefs.ONLINE_WALLPAPERS.length; i++) {
            final String id = Prefs.ONLINE_WALLPAPERS[i];
            addOption(content, mark((Prefs.ONLINE_PREFIX + id).equals(wp), Lang.t(this, "Онлайн ") + (i + 1)),
                    () -> setWallpaper(Prefs.ONLINE_PREFIX + id), null);
        }
        addOption(content, mark("custom".equals(wp), Lang.t(this, "Своё изображение")), this::pickImage, null);

    }

    private void buildExtras() {
        addOption(content, Lang.t(this, "Экспортировать резервную копию настроек"), this::exportBackup, null);
        content.addView(Ui.text(this, Lang.t(this, "Резервная копия сохраняет тему, обои, города, избранное и порядок приложений."), 14, theme.textSecondary, false));

    }

    private void buildHidden() {
        // Hidden apps
        List<String> hidden = prefs.getHidden();
        if (!hidden.isEmpty()) {
            for (String pkg : hidden) {
                addOption(content, Lang.t(this, "Вернуть: ") + labelOf(pkg), () -> unhide(pkg), null);
            }
        }

    }

    @Override
    public void onBackPressed() {
        if (section != null) {
            openSection(null);
        } else {
            super.onBackPressed();
        }
    }

    private void exportBackup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "TsLauncher-backup.json");
        startActivityForResult(i, REQ_BACKUP);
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

    private void setLanguage(String language) {
        prefs.setLanguage(language);
        build();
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

    private void setGrid(int columns) {
        prefs.setGrid(columns);
        build();
    }

    private void setWallpaper(String value) {
        prefs.setWallpaper(value);
        build();
    }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(i, REQ_PICK_IMAGE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Выбор изображений недоступен на приставке", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BACKUP && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                if (out != null) {
                    out.write(prefs.exportJson().getBytes(StandardCharsets.UTF_8));
                    Toast.makeText(this, "Резервная копия сохранена", Toast.LENGTH_LONG).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "Не удалось сохранить копию", Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (requestCode == REQ_PICK_IMAGE && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // Some providers do not allow persistent access; the image still works for this session.
            }
            prefs.setWallpaperUri(uri.toString());
            setWallpaper("custom");
        }
    }

    private void toggleWidget(String key) {
        prefs.setWidgetVisible(key, !prefs.isWidgetVisible(key));
        build();
    }
}
