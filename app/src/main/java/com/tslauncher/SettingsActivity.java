package com.tslauncher;

import android.content.Context;
import android.os.Build;
import android.util.DisplayMetrics;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.app.Activity;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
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
import android.widget.GridLayout;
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
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Settings: theme, weather cities. Opened from the Settings tile or the remote's Menu key. */
public class SettingsActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    /** Thumbnails load several at a time, so a grid of pictures fills in quickly. */
    private final ExecutorService thumbs = Executors.newFixedThreadPool(4);

    private Prefs prefs;
    /** While set, options are added to this grid as square tiles, like the theme cards. */
    private GridLayout tiles;
    private Theme theme;
    private LinearLayout content;
    private EditText search;
    private LinearLayout results;
    /** Index in Prefs.ONLINE_WALLPAPERS of the picture shown as preview. */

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
        thumbs.shutdownNow();
    }

    /** Section open in the settings; null shows the list of sections. */
    private String section = null;

    private void build() {
        tiles = null;
        theme = Theme.of(prefs.getTheme());
        // The settings page uses the theme's own background, so it matches the launcher. Only a fully
        // transparent theme (no background colour or gradient) falls back to the dark page.
        boolean ownBackground = hasOwnBackground(theme);
        Theme page = ownBackground ? theme : Theme.of(Theme.DARK);
        if (section == null) {
            section = "theme";
        }

        // Left: the title and the list of sections. Right: a card with the open section.
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        int pad = Ui.dp(this, 48);
        root.setPadding(pad, pad, pad, pad);

        ScrollView navScroll = new ScrollView(this);
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.VERTICAL);
        navScroll.addView(nav);
        root.addView(navScroll, new LinearLayout.LayoutParams(navWidth(), ViewGroup.LayoutParams.MATCH_PARENT));
        nav.addView(Ui.text(this, Lang.t(this, "Настройки"), 44, theme.text, false), matchWrap());
        buildNav(nav);

        ScrollView cardScroll = new ScrollView(this);
        cardScroll.setBackground(theme.surface(this, 28));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int inner = Ui.dp(this, 32);
        content.setPadding(inner, inner, inner, inner);
        cardScroll.addView(content);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        cardLp.setMargins(Ui.dp(this, 24), 0, 0, 0);
        root.addView(cardScroll, cardLp);

        // A transparent theme shows the wallpaper behind the page, dimmed so the text stays readable.
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(page.backdrop());
        if (!ownBackground) {
            final ImageView wall = new ImageView(this);
            wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.addView(wall, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            View scrim = new View(this);
            scrim.setBackgroundColor(0xB3000000);
            frame.addView(scrim, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            thumbs.execute(() -> {
                Bitmap b = currentWallpaperBitmap();
                if (b != null) {
                    ui.post(() -> wall.setImageBitmap(b));
                }
            });
        }
        frame.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);

        // Touch and remote alike: when the wallpaper list is scrolled near its end, the next page loads.
        if ("wallpaper".equals(section)) {
            cardScroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
                int cat = wallpaperCategory;
                String next = wallpaperNext.get(cat);
                ScrollView sv = (ScrollView) v;
                boolean nearEnd = sv.getChildAt(0).getHeight() - sv.getHeight() - y < Ui.dp(this, 300);
                if (nearEnd && next != null && !wallpaperLoading.contains(cat)) {
                    loadWallpaperPage(cat, next);
                }
            });
        }

        content.addView(pageTitle(sectionName(section)), matchWrap());
        switch (section) {
            case "language": buildLanguage(); break;
            case "theme": buildTheme(); break;
            case "cities": buildCities(); break;
            case "widgets": buildWidgets(); break;
            case "display": buildDisplay(); break;
            case "wallpaper": buildWallpaper(); break;
            case "extras": buildExtras(); break;
            case "apps": buildApps(); break;
            case "system": buildSystem(); break;
            case "about": buildAbout(); break;
            case "hidden": buildHidden(); break;
            default: break;
        }
    }

    private void openSection(String name) {
        section = name;
        build();
    }

    /** Left menu: each row opens its section in the card on the right. */
    private void buildNav(LinearLayout nav) {
        // Sorted by how often each part is used: looks first, then the home screen, then the rest.
        navItem(nav, "theme", "Темы", R.drawable.ic_star);
        navItem(nav, "display", "Экран и размеры", R.drawable.ic_settings);
        navItem(nav, "widgets", "Виджеты", R.drawable.ic_cleaner);
        navItem(nav, "wallpaper", "Обои", R.drawable.tv_banner);
        navItem(nav, "cities", "Погода", R.drawable.ic_weather);
        navItem(nav, "apps", "Приложения", R.drawable.ic_play);
        navItem(nav, "system", "Системные настройки", R.drawable.ic_wifi);
        navItem(nav, "language", "Язык / Language", R.drawable.ic_info);
        navItem(nav, "extras", "Дополнительно", R.drawable.ic_move);
        navItem(nav, "about", "О сборке", R.drawable.ic_info);
        addOption(nav, Lang.t(this, "Закрыть"), this::finish, null);
    }

    private void navItem(LinearLayout nav, final String key, String label, int iconRes) {
        final boolean selected = key.equals(section);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(this, 16);
        row.setPadding(p, p, p, p);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        // Semi-transparent and tinted with the theme's accent, so the icons shift with the theme.
        icon.setColorFilter(theme.accent);
        icon.setAlpha(0.7f);
        row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        TextView text = Ui.text(this, Lang.t(this, label), 20, theme.text, selected);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.dp(this, 20);
        row.addView(text, tlp);
        Ui.makeFocusable(row, this, () -> Ui.box(this, selected ? 0x33FFFFFF : 0x00000000, 18), theme.accent);
        row.setOnClickListener(v -> openSection(key));
        nav.addView(row, matchWrap());
    }

    private void buildLanguage() {
        String currentLanguage = prefs.getLanguage();
        beginTiles();
        addOption(content, mark("ru".equals(currentLanguage), "Русский"), () -> setLanguage("ru"), null);
        addOption(content, mark("en".equals(currentLanguage), "English"), () -> setLanguage("en"), null);
        endTiles();

    }

    private void buildTheme() {
        String currentTheme = prefs.getTheme();
        String[][] themes = {
                {Theme.AURORA, "Аврора"}, {Theme.DARK, "Тёмная"}, {Theme.LIGHT, "Светлая"},
                {Theme.TRANSPARENT, "Прозрачная"}, {Theme.GLASS, "Стекло"},
                {Theme.GRADIENT, "Градиент"}, {Theme.COLORFUL, "Цветная"}, {Theme.PEARL, "Перламутр"}
        };
        content.addView(Ui.text(this, Lang.t(this, "Тем: ") + themes.length
                + Lang.t(this, ", выберите одну"), 18, theme.textSecondary, false), matchWrap());

        // Three cards per row, sized from the free width of this screen, so any resolution fits.
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int cardArea = dm.widthPixels - Ui.dp(this, 96 + 24) - navWidth() - Ui.dp(this, 64);
        // Each cell adds its own padding and margins on top of the preview width.
        int previewW = cardArea / 3 - Ui.dp(this, 48);
        int previewH = (int) (previewW * 0.62f);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        for (String[] item : themes) {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            int m = Ui.dp(this, 10);
            lp.setMargins(m, m, m, m);
            grid.addView(themeCard(item[0], Lang.t(this, item[1]), item[0].equals(currentTheme),
                    previewW, previewH), lp);
        }
        content.addView(grid);
    }

    /** Width of the left menu: a share of the screen, so it scales with the resolution. */
    private int navWidth() {
        return (int) (getResources().getDisplayMetrics().widthPixels * 0.3f);
    }

    /** A theme preview: its backdrop, a card-coloured pill and an accent dot, with the name below. */
    private View themeCard(final String name, String label, final boolean selected, int previewW, int previewH) {
        final Theme t = Theme.of(name);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(this, 8);
        col.setPadding(p, p, p, p);

        FrameLayout preview = new FrameLayout(this);
        preview.setBackground(t.backdrop());
        Ui.roundClip(preview, Ui.dp(this, 20));
        if (!hasOwnBackground(t)) {
            // A transparent theme previews the real wallpaper, the way the launcher shows it.
            final ImageView wall = new ImageView(this);
            wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
            preview.addView(wall, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            thumbs.execute(() -> {
                Bitmap b = currentWallpaperBitmap();
                if (b != null) {
                    ui.post(() -> wall.setImageBitmap(b));
                }
            });
        }
        View pill = new View(this);
        pill.setBackground(Ui.box(this, t.card, 14));
        preview.addView(pill, new FrameLayout.LayoutParams(previewW / 2, previewH / 4, Gravity.CENTER));
        View dot = new View(this);
        dot.setBackground(Ui.box(this, t.accent, 18));
        int dotSize = previewH / 4;
        FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dotSize, dotSize, Gravity.END | Gravity.BOTTOM);
        dotLp.setMargins(0, 0, previewW / 14, previewH / 14);
        preview.addView(dot, dotLp);
        if (selected) {
            TextView check = Ui.text(this, "✓", 18, 0xFFFFFFFF, true);
            check.setGravity(Gravity.CENTER);
            check.setBackground(Ui.box(this, theme.accent, 16));
            int checkSize = previewH / 5;
            FrameLayout.LayoutParams checkLp = new FrameLayout.LayoutParams(
                    checkSize, checkSize, Gravity.START | Gravity.TOP);
            checkLp.setMargins(previewW / 24, previewW / 24, 0, 0);
            preview.addView(check, checkLp);
        }
        col.addView(preview, new LinearLayout.LayoutParams(previewW, previewH));

        TextView name2 = Ui.text(this, label, 20, theme.text, selected);
        name2.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 10);
        col.addView(name2, nlp);

        // The selected theme keeps an accent ring; the focused one gets the same ring plus growth.
        Ui.makeFocusable(col, this, () -> {
            android.graphics.drawable.GradientDrawable g = Ui.box(this, 0x00000000, 24);
            if (selected) {
                g.setStroke(Ui.dp(this, 3), theme.accent);
            }
            return g;
        }, theme.accent);
        col.setOnClickListener(v -> setTheme(name));
        return col;
    }

    private void buildCities() {
        // Cities
        hintLine(content, Lang.t(this, "OK — сделать город текущим, долгое нажатие — удалить"));
        List<City> cities = prefs.getCities();
        int currentCity = Math.min(prefs.getCurrentCityIndex(), cities.size() - 1);
        beginTiles();
        for (int i = 0; i < cities.size(); i++) {
            final int index = i;
            String label = mark(i == currentCity, cities.get(i).name);
            Runnable onLong = null;
            if (cities.size() > 1) {
                onLong = () -> removeCity(index);
            }
            addOption(content, label, () -> setCurrentCity(index), onLong);
        }
        endTiles();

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
        beginTiles();
        addOption(content, Lang.t(this, "Найти"), this::startSearch, null);
        endTiles();

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);

    }

    private void buildWidgets() {
        // Widgets on the home screen
        beginTiles();
        addOption(content, mark(prefs.isWidgetVisible("clock"), Lang.t(this, "Часы")),
                () -> toggleWidget("clock"), null);
        addOption(content, mark(prefs.isWidgetVisible("weather"), Lang.t(this, "Погода")),
                () -> toggleWidget("weather"), null);
        addOption(content, mark(prefs.isWidgetVisible("cleaner"), Lang.t(this, "Очистка и ускорение")),
                () -> toggleWidget("cleaner"), null);
        endTiles();

        // Clock style: digital, or the analog watch face.
        content.addView(sectionLabel("Стиль часов"));
        beginTiles();
        addLevelOptions(prefs.getClockStyle(), new String[]{"Цифровые", "Аналоговые"}, level -> {
            prefs.setClockStyle(level);
            build();
        });
        endTiles();
    }

    private void buildDisplay() {
        // Interface scale: changes every size; the launcher restarts to apply it.
        content.addView(sectionLabel("Масштаб интерфейса"));
        beginTiles();
        addLevelOptions(prefs.getUiScale(), new String[]{"Маленький", "Обычный", "Большой"}, level -> {
            prefs.setUiScale(level);
            recreate();
        });
        endTiles();

        // App tile size, same as the reference launcher.
        content.addView(sectionLabel("Размер плиток"));
        beginTiles();
        addLevelOptions(prefs.getTileStyle(), new String[]{"Широкие 180×90", "Квадратные 128×128"}, level -> {
            prefs.setTileStyle(level);
            build();
        });
        endTiles();

        // Grid of apps
        content.addView(sectionLabel("Сетка приложений"));
        int cols = prefs.getGrid();
        beginTiles();
        addOption(content, mark(cols == 4, Lang.t(this, "4 в ряд")), () -> setGrid(4), null);
        addOption(content, mark(cols == 5, Lang.t(this, "5 в ряд")), () -> setGrid(5), null);
        addOption(content, mark(cols == 6, Lang.t(this, "6 в ряд")), () -> setGrid(6), null);
        endTiles();

        // Home widget size
        content.addView(sectionLabel("Размер виджетов"));
        beginTiles();
        addLevelOptions(prefs.getWidgetSize(), new String[]{"Маленькие", "Обычные", "Большие"}, level -> {
            prefs.setWidgetSize(level);
            build();
        });
        endTiles();

        // Fine sizes: one step at a time, for width and height separately.
        addSizeStepper("Ширина плиток", prefs.tileWidthPct(), prefs::setTileWidthPct);
        addSizeStepper("Высота плиток", prefs.tileHeightPct(), prefs::setTileHeightPct);
        addSizeStepper("Ширина виджетов", prefs.widgetWidthPct(), prefs::setWidgetWidthPct);
        addSizeStepper("Высота виджетов", prefs.widgetHeightPct(), prefs::setWidgetHeightPct);
    }

    /** A size in percent with two arrows: Меньше (smaller) and Больше (bigger), one step of 10% each. */
    private void addSizeStepper(String title, int current, java.util.function.IntConsumer save) {
        content.addView(sectionLabel(title + ": " + current + "%"));
        beginTiles();
        addOption(content, Lang.t(this, "Меньше"), () -> {
            save.accept(current - Prefs.SIZE_STEP);
            build();
        }, null);
        addOption(content, Lang.t(this, "Больше"), () -> {
            save.accept(current + Prefs.SIZE_STEP);
            build();
        }, null);
        endTiles();
    }

    private TextView sectionLabel(String text) {
        TextView t = Ui.text(this, Lang.t(this, text), 20, theme.text, true);
        t.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 8));
        return t;
    }

    /** Title at the top of the card: the name of the open section. */
    private TextView pageTitle(String text) {
        TextView t = Ui.text(this, Lang.t(this, text), 30, theme.text, true);
        t.setPadding(0, 0, 0, Ui.dp(this, 16));
        return t;
    }

    /** A plain information line, drawn like an option row so every section looks the same. */
    private void infoRow(LinearLayout parent, String text) {
        TextView t = Ui.text(this, text, 18, theme.text, false);
        int p = Ui.dp(this, 18);
        t.setPadding(p, p, p, p);
        t.setLayoutParams(matchWrap());
        t.setBackground(theme.surface(this, 14));
        parent.addView(t);
    }

    /** A short hint under an option group, in the one secondary style used everywhere. */
    private void hintLine(LinearLayout parent, String text) {
        TextView t = Ui.text(this, text, 16, theme.textSecondary, false);
        t.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12));
        parent.addView(t, matchWrap());
    }

    private String sectionName(String key) {
        switch (key) {
            case "theme": return "Темы";
            case "widgets": return "Виджеты";
            case "wallpaper": return "Обои";
            case "display": return "Экран и размеры";
            case "cities": return "Погода";
            case "language": return "Язык / Language";
            case "extras": return "Дополнительно";
            case "apps": return "Приложения";
            case "system": return "Системные настройки";
            case "about": return "О сборке";
            default: return "";
        }
    }

    /** Options for a small, normal and large setting; the chosen one is marked. */
    private void addLevelOptions(int current, String[] labels, java.util.function.IntConsumer onPick) {
        for (int i = 0; i < labels.length; i++) {
            final int level = i;
            addOption(content, mark(current == i, Lang.t(this, labels[i])), () -> onPick.accept(level), null);
        }
    }

    /** Wallpaper categories loaded from Commons: the chosen one, and its pictures page by page. */
    private int wallpaperCategory = 0;
    private final java.util.Map<Integer, java.util.List<Wallpapers.Pic>> wallpaperPics = new java.util.HashMap<>();
    private final java.util.Map<Integer, String> wallpaperNext = new java.util.HashMap<>();
    private final java.util.Set<Integer> wallpaperLoading = new java.util.HashSet<>();
    private final java.util.Set<Integer> wallpaperFailed = new java.util.HashSet<>();

    private void buildWallpaper() {
        String wp = prefs.getWallpaper();
        if (Wallpapers.CATEGORIES.length == 0) {
            hintLine(content, Lang.t(this, "Онлайн-обоев нет. Ниже можно выбрать свою картинку или цвет."));
        } else {
        // Category row: the chosen category is highlighted, the rest are one tap away.
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < Wallpapers.CATEGORIES.length; i++) {
            chips.addView(wallpaperChip(i));
        }
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.addView(chips);
        content.addView(chipScroll, matchWrap());

        final int cat = wallpaperCategory;
        java.util.List<Wallpapers.Pic> pics = wallpaperPics.get(cat);
        if (pics == null && !wallpaperLoading.contains(cat)) {
            loadWallpaperPage(cat, null);
        }

        // Pictures in a grid of three per row, sized from this screen.
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int cardArea = dm.widthPixels - Ui.dp(this, 96 + 24) - navWidth() - Ui.dp(this, 64);
        int cardWidth = cardArea / 3 - Ui.dp(this, 20);
        if (pics != null) {
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(3);
            for (Wallpapers.Pic pic : pics) {
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                int m = Ui.dp(this, 10);
                lp.setMargins(m, m, m, m);
                grid.addView(wallpaperCard(pic, wp, cardWidth), lp);
            }
            content.addView(grid, matchWrap());
        }

        if (wallpaperLoading.contains(cat)) {
            hintLine(content, Lang.t(this, "Загрузка картинок…"));
        } else if (wallpaperFailed.contains(cat)) {
            hintLine(content, Lang.t(this, "Не удалось загрузить картинки. Проверьте подключение к интернету."));
            addOption(content, Lang.t(this, "Повторить"), () -> {
                wallpaperPics.remove(cat);
                wallpaperFailed.remove(cat);
                build();
            }, null);
        } else if (pics != null && pics.isEmpty()) {
            hintLine(content, Lang.t(this, "В этой категории пока нет картинок."));
        } else if (wallpaperNext.get(cat) != null) {
            addOption(content, Lang.t(this, "Загрузить ещё"), () -> loadWallpaperPage(cat, wallpaperNext.get(cat)), null);
        }
        }

        content.addView(sectionLabel("Другое"));
        beginTiles();
        addOption(content, mark("theme".equals(wp), Lang.t(this, "Из темы")), () -> setWallpaper("theme"), null);
        addOption(content, mark("grad0".equals(wp), Lang.t(this, "Градиент 1")), () -> setWallpaper("grad0"), null);
        addOption(content, mark("grad1".equals(wp), Lang.t(this, "Градиент 2")), () -> setWallpaper("grad1"), null);
        addOption(content, mark("grad2".equals(wp), Lang.t(this, "Градиент 3")), () -> setWallpaper("grad2"), null);
        addOption(content, mark("custom".equals(wp), Lang.t(this, "Своё изображение")), this::pickImage, null);
        endTiles();
    }

    private View wallpaperChip(final int index) {
        final boolean selected = wallpaperCategory == index;
        TextView t = Ui.text(this, Lang.t(this, Wallpapers.CATEGORIES[index][0]), 18, theme.text, selected);
        int p = Ui.dp(this, 14);
        t.setPadding(p, p, p, p);
        Ui.makeFocusable(t, this, () -> Ui.box(this, selected ? 0x33FFFFFF : 0x00000000, 14), theme.accent);
        t.setOnClickListener(v -> {
            wallpaperCategory = index;
            build();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int m = Ui.dp(this, 6);
        lp.setMargins(m, m, m, m);
        t.setLayoutParams(lp);
        return t;
    }

    /** Reads one page of a category in the background; the screen is rebuilt when it arrives. */
    private void loadWallpaperPage(final int cat, final String token) {
        if (!wallpaperLoading.add(cat)) {
            return;
        }
        final String name = Wallpapers.CATEGORIES[cat][1];
        bg.execute(() -> {
            final Wallpapers.Page page = Wallpapers.fetchPage(name, token);
            ui.post(() -> {
                wallpaperLoading.remove(cat);
                java.util.List<Wallpapers.Pic> list = wallpaperPics.get(cat);
                if (token == null || list == null) {
                    list = new java.util.ArrayList<>();
                }
                list.addAll(page.pics);
                wallpaperPics.put(cat, list);
                wallpaperNext.put(cat, page.next);
                if (page.failed) {
                    wallpaperFailed.add(cat);
                }
                if ("wallpaper".equals(section) && wallpaperCategory == cat) {
                    build();
                }
            });
        });
    }

    /** One picture card: thumbnail, caption and an "Active" badge on the current wallpaper. */
    private View wallpaperCard(final Wallpapers.Pic pic, String current, int width) {
        final String thumbUrl = pic.thumb;
        final String value = Prefs.ONLINE_PREFIX + pic.full;
        final boolean active = value.equals(current);
        int height = width * 9 / 16;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);

        FrameLayout frame = new FrameLayout(this);
        final ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackground(theme.surface(this, 16));
        Ui.roundClip(img, Ui.dp(this, 16));
        frame.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));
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
        card.setOnClickListener(v -> {
            if (pic.download != null) {
                bg.execute(() -> Wallpapers.triggerDownload(pic.download));
            }
            setWallpaper(value);
        });

        thumbs.execute(() -> {
            Bitmap bitmap = Wallpapers.load(this, thumbUrl, 1);
            if (bitmap != null) {
                ui.post(() -> img.setImageBitmap(bitmap));
            }
        });
        return card;
    }

    /** True when the theme paints its own background; a fully transparent one shows the wallpaper. */
    private static boolean hasOwnBackground(Theme t) {
        return t.gradient != null || (t.background >>> 24) != 0;
    }

    /** The wallpaper the launcher currently shows, decoded small. Null for colour-only wallpapers. */
    private Bitmap currentWallpaperBitmap() {
        String wp = prefs.getWallpaper();
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = 4;
        if (wp.startsWith(Prefs.ONLINE_PREFIX)) {
            return Wallpapers.load(this, Prefs.onlineWallpaperUrl(wp.substring(Prefs.ONLINE_PREFIX.length())), 4);
        }
        if (wp.startsWith(Prefs.LOCAL_PREFIX)) {
            int id = getResources().getIdentifier(
                    wp.substring(Prefs.LOCAL_PREFIX.length()), "drawable", getPackageName());
            return id == 0 ? null : BitmapFactory.decodeResource(getResources(), id, opts);
        }
        String uri = prefs.getWallpaperUri();
        if ("custom".equals(wp) && uri != null) {
            try (InputStream in = getContentResolver().openInputStream(Uri.parse(uri))) {
                return in == null ? null : BitmapFactory.decodeStream(in, null, opts);
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    /**
     * Every app that opens from the launcher, system ones included. A checked app is shown on the
     * home screen; a tap turns it off or on. Hidden apps are the same list the launcher already uses.
     */
    private void buildApps() {
        hintLine(content, Lang.t(this, "Нажмите приложение, чтобы показать или скрыть его на главном экране."));
        PackageManager pm = getPackageManager();
        List<ResolveInfo> found = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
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
                found.add(ri);
            }
        }
        java.util.Collections.sort(found,
                (a, b) -> a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
        List<String> hidden = prefs.getHidden();
        beginTiles();
        for (ResolveInfo ri : found) {
            final String pkg = ri.activityInfo.packageName;
            boolean system = (ri.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            String label = ri.loadLabel(pm).toString() + (system ? "  ·  системное" : "");
            addOption(content, mark(!hidden.contains(pkg), label), () -> toggleHidden(pkg), null);
        }
        endTiles();
    }

    private void toggleHidden(String pkg) {
        List<String> hidden = new ArrayList<>(prefs.getHidden());
        if (!hidden.remove(pkg)) {
            hidden.add(pkg);
        }
        prefs.saveHidden(hidden);
        build();
    }

    /** Shortcuts to Android's own settings screens. A screen the device lacks shows a message. */
    private void buildSystem() {
        String[][] screens = {
                // Opens Android's list of home apps; choose this launcher there and pick "always".
                {Settings.ACTION_HOME_SETTINGS, "Лаунчер по умолчанию"},
                {Settings.ACTION_SETTINGS, "Все настройки"},
                {Settings.ACTION_WIFI_SETTINGS, "Wi‑Fi"},
                {Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth"},
                {Settings.ACTION_DISPLAY_SETTINGS, "Экран"},
                {Settings.ACTION_SOUND_SETTINGS, "Звук"},
                {Settings.ACTION_DATE_SETTINGS, "Дата и время"},
                {Settings.ACTION_LOCALE_SETTINGS, "Язык и регион"},
                {Settings.ACTION_INPUT_METHOD_SETTINGS, "Клавиатура"},
                {Settings.ACTION_ACCESSIBILITY_SETTINGS, "Специальные возможности"},
                {Settings.ACTION_SECURITY_SETTINGS, "Безопасность"},
                {Settings.ACTION_APPLICATION_SETTINGS, "Приложения системы"},
                {Settings.ACTION_DEVICE_INFO_SETTINGS, "О устройстве"},
        };
        beginTiles();
        for (String[] screen : screens) {
            final Intent intent = new Intent(screen[0]);
            addOption(content, Lang.t(this, screen[1]), () -> openSystemScreen(intent), null);
        }
        endTiles();
    }

    private void openSystemScreen(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Этот экран недоступен на устройстве", Toast.LENGTH_LONG).show();
        }
    }

    /** Build details to quote when writing feedback about this build. */
    private void buildAbout() {
        String version = "?";
        int code = 0;
        String pkg = getPackageName();
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(pkg, 0);
            version = info.versionName;
            code = info.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            // Cannot happen for the running app; the fields keep their placeholder values.
        }
        infoRow(content, Lang.t(this, "Версия: ") + version);
        infoRow(content, Lang.t(this, "Номер сборки: ") + code);
        infoRow(content, Lang.t(this, "Пакет: ") + pkg);
        infoRow(content, Lang.t(this, "Android: ") + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        infoRow(content, Lang.t(this, "Устройство: ") + Build.MANUFACTURER + " " + Build.MODEL);
        hintLine(content, Lang.t(this, "В отзыве укажите эти данные и что именно не работает."));
        if (getPackageName().equals("com.tslauncher") || getPackageName().equals("com.tslauncher.android81")) {
            addOption(content, Lang.t(this, "Проверить обновления"), this::checkForUpdate, null);
        }
    }

    /** The "install this version" rows added by the last check, so a new check replaces them instead of stacking. */
    private final java.util.List<android.view.View> updateRows = new java.util.ArrayList<>();

    /** Asks the release server for a newer build in the background; the result is shown on this page. */
    private void checkForUpdate() {
        Toast.makeText(this, Lang.t(this, "Проверяю обновления…"), Toast.LENGTH_SHORT).show();
        bg.execute(() -> {
            UpdateChecker.Update found = null;
            String message;
            try {
                found = UpdateChecker.fetchNewer(this);
                message = found == null
                        ? Lang.t(this, "У вас последняя версия")
                        : Lang.t(this, "Доступна версия ") + found.versionName;
            } catch (Exception e) {
                message = Lang.t(this, "Не удалось проверить: нет связи с сервером обновлений");
            }
            final UpdateChecker.Update update = found;
            final String text = message;
            ui.post(() -> {
                Toast.makeText(this, text, Toast.LENGTH_LONG).show();
                for (android.view.View old : updateRows) {
                    content.removeView(old);
                }
                updateRows.clear();
                if (update != null && "about".equals(section)) {
                    int before = content.getChildCount();
                    addOption(content, Lang.t(this, "Установить версию ") + update.versionName,
                            () -> downloadAndInstall(update), null);
                    for (int i = before; i < content.getChildCount(); i++) {
                        updateRows.add(content.getChildAt(i));
                    }
                }
            });
        });
    }

    /** Downloads the update with a live percentage on this page, then hands it to the installer. */
    private void downloadAndInstall(final UpdateChecker.Update update) {
        final TextView status = Ui.text(this, Lang.t(this, "Скачиваю обновление… ") + "0%", 18, theme.text, false);
        int p = Ui.dp(this, 18);
        status.setPadding(p, p, p, p);
        status.setBackground(theme.surface(this, 14));
        status.setLayoutParams(matchWrap());
        content.addView(status);
        final String downloading = Lang.t(this, "Скачиваю обновление… ");
        bg.execute(() -> {
            File apk = new File(getCacheDir(), "update/tslauncher.apk");
            final int[] shown = {-1};
            try {
                UpdateChecker.download(update, apk, (done, total) -> {
                    if (total <= 0) {
                        return;
                    }
                    int pct = (int) (done * 100 / total);
                    if (pct != shown[0]) {
                        shown[0] = pct;
                        ui.post(() -> status.setText(downloading + pct + "%"));
                    }
                });
                ui.post(() -> status.setText(Lang.t(this, "Устанавливаю…")));
                UpdateChecker.install(this, apk);
                ui.post(() -> status.setText(Lang.t(this, "Подтвердите установку на экране")));
            } catch (Exception e) {
                ui.post(() -> status.setText(Lang.t(this, "Не удалось скачать обновление")));
            }
        });
    }

    private void buildExtras() {
        beginTiles();
        addOption(content, Lang.t(this, "Экспортировать резервную копию настроек"), this::exportBackup, null);
        addOption(content, Lang.t(this, "Восстановить настройки из копии"), this::restoreBackup, null);
        endTiles();
        hintLine(content, Lang.t(this, "Резервная копия сохраняет тему, обои, города и порядок приложений."));
        hintLine(content, Lang.t(this, "Файл копии: ") + backupFile().getAbsolutePath());

    }

    private void buildHidden() {
        // Hidden apps
        List<String> hidden = prefs.getHidden();
        if (!hidden.isEmpty()) {
            beginTiles();
            for (String pkg : hidden) {
                addOption(content, Lang.t(this, "Вернуть: ") + labelOf(pkg), () -> unhide(pkg), null);
            }
            endTiles();
        }

    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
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

    /** Starts a group of options drawn as square tiles, three to a row, like the theme cards. */
    private void beginTiles() {
        tiles = new GridLayout(this);
        tiles.setColumnCount(3);
        content.addView(tiles, matchWrap());
    }

    private void endTiles() {
        tiles = null;
    }

    /** Side of one square tile: a third of the card's width, less its margins. */
    private int tileSide() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int cardArea = dm.widthPixels - Ui.dp(this, 96 + 24) - navWidth() - Ui.dp(this, 64);
        return cardArea / 3 - Ui.dp(this, 24);
    }

    private void addTile(String label, Runnable onClick, Runnable onLong) {
        final boolean selected = label.startsWith("✓");
        // The check mark is its own view at the top, so the name itself sits exactly in the middle.
        String name = selected ? label.substring(1).trim() : label;
        int side = tileSide();
        FrameLayout t = new FrameLayout(this);
        TextView text = Ui.text(this, name, 18, theme.text, selected);
        text.setGravity(Gravity.CENTER);
        text.setMaxLines(3);
        text.setEllipsize(TextUtils.TruncateAt.END);
        int p = Ui.dp(this, 12);
        text.setPadding(p, p, p, p);
        t.addView(text, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        if (selected) {
            TextView check = Ui.text(this, "✓", 20, 0xFFFFFFFF, true);
            check.setGravity(Gravity.CENTER);
            check.setBackground(Ui.box(this, theme.accent, 12));
            int cs = Ui.dp(this, 24);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(cs, cs, Gravity.TOP | Gravity.END);
            clp.setMargins(0, Ui.dp(this, 8), Ui.dp(this, 8), 0);
            t.addView(check, clp);
        }
        Ui.makeFocusable(t, this, () -> {
            android.graphics.drawable.GradientDrawable g = theme.surface(this, 20);
            if (selected) {
                g.setStroke(Ui.dp(this, 3), theme.accent);
            }
            return g;
        }, theme.accent);
        t.setOnClickListener(v -> onClick.run());
        if (onLong != null) {
            t.setLongClickable(true);
            t.setOnLongClickListener(v -> {
                onLong.run();
                return true;
            });
        }
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = side;
        lp.height = side;
        int m = Ui.dp(this, 10);
        lp.setMargins(m, m, m, m);
        tiles.addView(t, lp);
    }

    private void addOption(LinearLayout parent, String label, Runnable onClick, Runnable onLong) {
        if (tiles != null) {
            addTile(label, onClick, onLong);
            return;
        }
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
