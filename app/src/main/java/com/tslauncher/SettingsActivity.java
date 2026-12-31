package com.tslauncher;

import android.content.Context;
import android.os.Build;
import android.util.DisplayMetrics;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.content.pm.PackageManager;
import android.app.Activity;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.inputmethod.EditorInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.view.Gravity;
import android.view.View;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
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
    private int wallpaperTab = 0;

    private static final int REQ_PICK_IMAGE = 1;
    private static final int REQ_BACKUP = 2;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Prefs.withUiScale(base));
    }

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
            case "display": buildDisplay(); break;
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
        addOption(content, Lang.t(this, "Экран и размеры"), () -> openSection("display"), null);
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
        addOption(content, mark(Theme.AURORA.equals(currentTheme), Lang.t(this, "Аврора")),
                () -> setTheme(Theme.AURORA), null);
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

    private void buildDisplay() {
        // Screen information (real pixels, not the scaled values)
        DisplayMetrics real = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(real);
        content.addView(sectionLabel("Экран"));
        content.addView(Ui.text(this, Lang.t(this, "Разрешение: ") + real.widthPixels + " × " + real.heightPixels + " px",
                18, theme.text, false));
        if (real.xdpi > 0 && real.ydpi > 0) {
            double inches = Math.sqrt(Math.pow(real.widthPixels / real.xdpi, 2) + Math.pow(real.heightPixels / real.ydpi, 2));
            content.addView(Ui.text(this, Lang.t(this, "Диагональ: ")
                    + String.format(java.util.Locale.US, "%.1f", inches) + " \"", 18, theme.text, false));
        }
        content.addView(Ui.text(this, Lang.t(this, "Плотность: ") + real.densityDpi + " dpi", 18, theme.text, false));
        content.addView(Ui.text(this, Lang.t(this, "Модель: ") + Build.MANUFACTURER + " " + Build.MODEL, 18, theme.text, false));

        // Interface scale: changes every size; the launcher restarts to apply it.
        content.addView(sectionLabel("Масштаб интерфейса"));
        addLevelOptions(prefs.getUiScale(), new String[]{"Маленький", "Обычный", "Большой"}, level -> {
            prefs.setUiScale(level);
            recreate();
        });

        // App icons: square icons, or the wide TV banners that apps provide.
        content.addView(sectionLabel("Иконки приложений"));
        addLevelOptions(prefs.getIconStyle(), new String[]{"Иконки", "ТВ-баннеры"}, level -> {
            prefs.setIconStyle(level);
            build();
        });

        // Grid of apps
        content.addView(sectionLabel("Сетка приложений"));
        int cols = prefs.getGrid();
        addOption(content, mark(cols == 4, Lang.t(this, "4 в ряд")), () -> setGrid(4), null);
        addOption(content, mark(cols == 5, Lang.t(this, "5 в ряд")), () -> setGrid(5), null);
        addOption(content, mark(cols == 6, Lang.t(this, "6 в ряд")), () -> setGrid(6), null);

        // App icon size
        content.addView(sectionLabel("Размер иконок"));
        addLevelOptions(prefs.getIconSize(), new String[]{"Маленькие", "Обычные", "Большие"}, level -> {
            prefs.setIconSize(level);
            build();
        });

        // Home widget size
        content.addView(sectionLabel("Размер виджетов"));
        addLevelOptions(prefs.getWidgetSize(), new String[]{"Маленькие", "Обычные", "Большие"}, level -> {
            prefs.setWidgetSize(level);
            build();
        });
    }

    private TextView sectionLabel(String text) {
        TextView t = Ui.text(this, Lang.t(this, text), 16, theme.textSecondary, true);
        t.setPadding(0, Ui.dp(this, 18), 0, 0);
        return t;
    }

    /** Options for a small, normal and large setting; the chosen one is marked. */
    private void addLevelOptions(int current, String[] labels, java.util.function.IntConsumer onPick) {
        for (int i = 0; i < labels.length; i++) {
            final int level = i;
            addOption(content, mark(current == i, Lang.t(this, labels[i])), () -> onPick.accept(level), null);
        }
    }

    private void buildWallpaper() {
        String wp = prefs.getWallpaper();
        // Tabs: wallpapers, and the screensaver (not yet available).
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        addWallpaperTab(tabs, Lang.t(this, "Обои"), 0);
        addWallpaperTab(tabs, Lang.t(this, "Заставка"), 1);
        content.addView(tabs, matchWrap());
        if (wallpaperTab == 1) {
            content.addView(Ui.text(this, Lang.t(this, "Заставка появится в следующей версии."), 16, theme.textSecondary, false));
            return;
        }
        // Categories from Wikimedia Commons: a heading with a count, then a row of pictures.
        for (Wallpapers.Category cat : Wallpapers.CATEGORIES) {
            content.addView(wallpaperHeader(Lang.t(this, cat.title), cat.pics.length));
            content.addView(wallpaperRow(cat, wp), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        content.addView(wallpaperHeader(Lang.t(this, "Другое"), -1));
        addOption(content, mark("theme".equals(wp), Lang.t(this, "Из темы")), () -> setWallpaper("theme"), null);
        addOption(content, mark("grad0".equals(wp), Lang.t(this, "Градиент 1")), () -> setWallpaper("grad0"), null);
        addOption(content, mark("grad1".equals(wp), Lang.t(this, "Градиент 2")), () -> setWallpaper("grad1"), null);
        addOption(content, mark("grad2".equals(wp), Lang.t(this, "Градиент 3")), () -> setWallpaper("grad2"), null);
        addOption(content, mark("custom".equals(wp), Lang.t(this, "Своё изображение")), this::pickImage, null);
    }

    private void addWallpaperTab(LinearLayout parent, String label, final int index) {
        boolean selected = wallpaperTab == index;
        TextView t = Ui.text(this, label, 18, selected ? theme.accent : theme.textSecondary, selected);
        int p = Ui.dp(this, 14);
        t.setPadding(p, p, p, p);
        t.setGravity(Gravity.CENTER);
        Ui.makeFocusable(t, this, () -> theme.surface(this, 14), theme.accent);
        t.setOnClickListener(v -> {
            wallpaperTab = index;
            build();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        int m = Ui.dp(this, 6);
        lp.setMargins(m, m, m, m);
        parent.addView(t, lp);
    }

    /** Category heading with a count badge (count below 0 hides the badge). */
    private View wallpaperHeader(String title, int count) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 10));
        row.addView(Ui.text(this, title, 22, theme.text, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (count >= 0) {
            TextView badge = Ui.text(this, String.valueOf(count), 14, theme.textSecondary, false);
            int bp = Ui.dp(this, 10);
            badge.setPadding(bp, Ui.dp(this, 4), bp, Ui.dp(this, 4));
            badge.setBackground(theme.surface(this, 12));
            row.addView(badge);
        }
        return row;
    }

    /** A horizontally scrolling row of picture cards. */
    private View wallpaperRow(Wallpapers.Category cat, String current) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (Wallpapers.Pic pic : cat.pics) {
            row.addView(wallpaperCard(pic, current));
        }
        scroll.addView(row);
        return scroll;
    }

    /** One picture card: thumbnail, caption and an "Active" badge on the current wallpaper. */
    private View wallpaperCard(final Wallpapers.Pic pic, String current) {
        final boolean local = pic.local != null;
        final String thumbUrl = local ? "" : Wallpapers.commonsUrl(pic.file, 480);
        final String value = local
                ? Prefs.LOCAL_PREFIX + pic.local
                : Prefs.ONLINE_PREFIX + Wallpapers.commonsUrl(pic.file, 1920);
        final boolean active = value.equals(current);
        int width = Ui.dp(this, 260);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);

        FrameLayout frame = new FrameLayout(this);
        final ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackground(theme.surface(this, 16));
        Ui.roundClip(img, Ui.dp(this, 16));
        frame.addView(img, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 150)));
        if (active) {
            TextView badge = Ui.text(this, Lang.t(this, "Активно"), 14, 0xFFFFFFFF, true);
            int bp = Ui.dp(this, 10);
            badge.setPadding(bp, Ui.dp(this, 4), bp, Ui.dp(this, 4));
            GradientDrawable g = new GradientDrawable();
            g.setColor(theme.accent);
            g.setCornerRadius(Ui.dp(this, 10));
            badge.setBackground(g);
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.START);
            blp.setMargins(bp, bp, bp, bp);
            frame.addView(badge, blp);
        }
        card.addView(frame, new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView caption = Ui.text(this, pic.title, 16, theme.text, false);
        caption.setSingleLine(true);
        caption.setEllipsize(TextUtils.TruncateAt.END);
        caption.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), 0);
        card.addView(caption, new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));

        Ui.makeFocusable(card, this, () -> theme.surface(this, 16), theme.accent);
        card.setOnClickListener(v -> setWallpaper(value));

        bg.execute(() -> {
            Bitmap bitmap;
            if (local) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 4;
                bitmap = BitmapFactory.decodeResource(getResources(),
                        getResources().getIdentifier(pic.local, "drawable", getPackageName()), o);
            } else {
                bitmap = Wallpapers.load(this, thumbUrl, 1);
            }
            if (bitmap != null) {
                ui.post(() -> img.setImageBitmap(bitmap));
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, Ui.dp(this, 14), 0);
        card.setLayoutParams(lp);
        return card;
    }

    private void buildExtras() {
        addOption(content, Lang.t(this, "Экспортировать резервную копию настроек"), this::exportBackup, null);
        addOption(content, Lang.t(this, "Восстановить настройки из копии"), this::restoreBackup, null);
        content.addView(Ui.text(this, Lang.t(this, "Резервная копия сохраняет тему, обои, города и порядок приложений."), 14, theme.textSecondary, false));
        content.addView(Ui.text(this, "Файл копии: " + backupFile().getAbsolutePath(), 14, theme.textSecondary, false));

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

    /**
     * The backup lives in the app's own folder, so no system file picker is needed
     * (many TV boxes have none, which made the old export do nothing).
     */
    private File backupFile() {
        File dir = getExternalFilesDir(null);
        if (dir == null) {
            dir = getFilesDir();
        }
        return new File(dir, "TsLauncher-backup.json");
    }

    private void exportBackup() {
        File file = backupFile();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(prefs.exportJson().getBytes(StandardCharsets.UTF_8));
            Toast.makeText(this, "Резервная копия сохранена: " + file.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Toast.makeText(this, "Не удалось сохранить копию: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void restoreBackup() {
        File file = backupFile();
        if (!file.exists()) {
            Toast.makeText(this, "Копия не найдена. Сначала сохраните её", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            String json = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            if (prefs.importJson(json)) {
                Toast.makeText(this, "Настройки восстановлены", Toast.LENGTH_LONG).show();
                recreate();
            } else {
                Toast.makeText(this, "Файл копии повреждён", Toast.LENGTH_LONG).show();
            }
        } catch (IOException e) {
            Toast.makeText(this, "Не удалось прочитать копию: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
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
