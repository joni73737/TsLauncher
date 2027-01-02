package com.tslauncher;

import android.content.Context;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.RenderEffect;
import android.os.Build;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.text.TextWatcher;
import android.text.Editable;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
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

    private static final long WEATHER_INTERVAL_MS = 10 * 60 * 1000L;
    private static final long CLOCK_INTERVAL_MS = 15 * 1000L;

    /** Wallpaper presets, chosen in settings as "grad0", "grad1" or "grad2". */
    private static final int[][] WALLPAPER_GRADIENTS = {
            {0xFF3A0CA3, 0xFF7B2CBF, 0xFFE85D75},
            {0xFF0F2027, 0xFF203A43, 0xFF2C5364},
            {0xFF134E5E, 0xFF71B280}
    };

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final List<AppInfo> apps = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.US);
    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("ru"));

    private Prefs prefs;
    private Theme theme;
    private FrameLayout rootFrame;
    private FrameLayout menuOverlay;
    /** Package being moved with the D-pad, or null when not in move mode. */
    /** Prefix of an entry in the app order that stands for a folder, e.g. "folder:f123". */
    private static final String FOLDER_PREFIX = "folder:";
    private String movingPkg;
    /** Rows of the open panel (action menu, folder picker), in order, for remote up/down. */
    private final List<View> menuRows = new ArrayList<>();

    private TextView clockTime;
    private TextView clockDate;
    private WatchFaceView watchFace;
    private TextView weatherCity;
    private ImageView weatherIcon;
    private ImageView headerBlur;
    private View headerPanel;
    private TextView weatherTemp;
    private TextView weatherDesc;
    private TextView weatherDetails;
    private TextView cleanerText;
    private TextView cleanerTotal;
    private TextView cleanerPct;
    private RingView cleanerRing;
    private GridLayout appGrid;
    private View screensaver;
    private final Runnable saverTick = () -> showScreensaver();

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            // The analog second hand needs a tick every second; digital time needs one every 15 s.
            ui.postDelayed(this, watchFace != null ? 1000L : CLOCK_INTERVAL_MS);
        }
    };

    private final Runnable weatherTick = new Runnable() {
        @Override
        public void run() {
            refreshWeather();
            ui.postDelayed(this, WEATHER_INTERVAL_MS);
        }
    };

    /** The interface scale this screen was created with; a change needs a restart. */
    private int createdUiScale = -1;

    @Override
    protected void attachBaseContext(Context base) {
        createdUiScale = new Prefs(base).getUiScale();
        super.attachBaseContext(Prefs.withUiScale(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs.getUiScale() != createdUiScale) {
            recreate();
            return;
        }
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
        ui.removeCallbacks(saverTick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        bg.shutdownNow();
    }

    /** Home screen: Back does nothing here, so the launcher is never closed by accident. */
    @Override
    public void onBackPressed() {
        // intentionally empty
    }

    /**
     * Handles the remote before the views do: the action menu, move mode and the
     * Menu / Settings keys.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) {
            return super.dispatchKeyEvent(event);
        }
        int key = event.getKeyCode();
        resetScreensaverTimer();
        if (screensaver != null) { hideScreensaver(); return true; }
        // Holding OK repeats the key; those repeats must not press the row the menu just focused.
        if ((key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER)
                && event.getRepeatCount() > 0) {
            return true;
        }
        if (menuOverlay != null) {
            if (key == KeyEvent.KEYCODE_BACK) {
                hideMenu();
                return true;
            }
            // Keep up/down inside the panel: the grid behind it must not take focus.
            if (!menuRows.isEmpty() && (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN
                    || key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                int cur = -1;
                for (int i = 0; i < menuRows.size(); i++) {
                    if (menuRows.get(i).hasFocus()) { cur = i; break; }
                }
                int next = cur < 0 ? 0 : cur;
                if (cur >= 0 && (key == KeyEvent.KEYCODE_DPAD_DOWN || key == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                    next = Math.min(cur + 1, menuRows.size() - 1);
                } else if (cur >= 0 && (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_LEFT)) {
                    next = Math.max(cur - 1, 0);
                }
                menuRows.get(next).requestFocus();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (movingPkg != null) {
            switch (key) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    moveMoving(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    moveMoving(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    moveMoving(-prefs.getGrid());
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    moveMoving(prefs.getGrid());
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_BACK:
                    endMove();
                    return true;
                default:
                    break;
            }
        }
        if (key == KeyEvent.KEYCODE_MENU || key == KeyEvent.KEYCODE_SETTINGS) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.dispatchKeyEvent(event);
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
                AppInfo info = new AppInfo(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm));
                info.banner = ri.activityInfo.applicationInfo.loadBanner(pm);
                apps.add(info);
            }
        }
        // Folders take their place in the grid like apps do.
        for (Prefs.Folder f : prefs.getFolders()) {
            apps.add(new AppInfo(FOLDER_PREFIX + f.id, f.name, null));
        }
        // Apps keep the order the user chose; new apps go to the end, sorted by name.
        final List<String> order = prefs.getOrder();
        Collections.sort(apps, (a, b) -> {
            int ia = order.indexOf(a.pkg);
            int ib = order.indexOf(b.pkg);
            if (ia < 0 && ib < 0) {
                return a.label.compareToIgnoreCase(b.label);
            }
            if (ia < 0) {
                return 1;
            }
            if (ib < 0) {
                return -1;
            }
            return ia - ib;
        });
    }

    private void buildUi() {
        menuOverlay = null;
        menuRows.clear();
        // Widget views exist only while their widget is switched on; forget the old ones.
        clockTime = null;
        clockDate = null;
        watchFace = null;
        weatherCity = null;
        weatherTemp = null;
        weatherDesc = null;
        weatherDetails = null;
        cleanerText = null;
        cleanerTotal = null;
        cleanerPct = null;
        cleanerRing = null;
        weatherIcon = null;
        headerBlur = null;
        headerPanel = null;
        rootFrame = new FrameLayout(this);
        applyWallpaper();

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        // Side and bottom padding as before; the top is kept small so no empty band shows above the header.
        int pad = Ui.dp(this, 40);
        column.setPadding(pad, Ui.dp(this, 8), pad, pad);

        column.addView(buildHeader());
        column.addView(buildWidgets());

        appGrid = new GridLayout(this);
        appGrid.setColumnCount(prefs.getGrid());
        // The app grid starts low on the screen, below the widgets, as in the reference launcher.
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gridLp.topMargin = (int) (getResources().getDisplayMetrics().heightPixels * 0.2f);
        column.addView(appGrid, gridLp);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(column);
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> updateBlurs());
        rootFrame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(rootFrame);

        fillApps();
        resetScreensaverTimer();
        updateClock();
    }

    private void resetScreensaverTimer() { ui.removeCallbacks(saverTick); if (screensaver!=null) return; ui.postDelayed(saverTick, 120000L); }
    private void showScreensaver() {
        if (isFinishing() || rootFrame==null || screensaver!=null) return;
        TextView view=Ui.text(this,"TS",54,0xFFFFFFFF,true); view.setGravity(Gravity.CENTER);
        view.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xFF071426,0xFF173D5A,0xFF513A70}));
        screensaver=view; rootFrame.addView(view,new FrameLayout.LayoutParams(-1,-1));
    }
    private void hideScreensaver() { if(screensaver!=null){rootFrame.removeView(screensaver);screensaver=null;} resetScreensaverTimer(); }

    /** Title on the left; Wi-Fi, Bluetooth and Settings shortcuts in the top-right corner. */
    private View buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = Ui.text(this, "Ts launcher", 22, theme.text, true);
        row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // One shared panel behind the three shortcut icons: a blurred copy of the wallpaper,
        // a translucent tint on top of it, and the icons.
        FrameLayout panel = new FrameLayout(this);
        ImageView blur = new ImageView(this);
        blur.setScaleType(ImageView.ScaleType.FIT_XY);
        // The blur effect needs Android 12; older boxes show the wallpaper behind the tint without it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blur.setRenderEffect(RenderEffect.createBlurEffect(14f, 14f, Shader.TileMode.CLAMP));
        }
        panel.addView(blur, new FrameLayout.LayoutParams(Ui.dp(this, 124), Ui.dp(this, 42)));
        View tint = new View(this);
        tint.setBackground(frostedPanel());
        panel.addView(tint, new FrameLayout.LayoutParams(Ui.dp(this, 124), Ui.dp(this, 42)));
        LinearLayout icons = new LinearLayout(this);
        icons.setOrientation(LinearLayout.HORIZONTAL);
        icons.setGravity(Gravity.CENTER_VERTICAL);
        int pp = Ui.dp(this, 4);
        icons.setPadding(pp, pp, pp, pp);
        icons.addView(quickTile(R.drawable.ic_wifi, "Wi-Fi", () -> openSettings(Settings.ACTION_WIFI_SETTINGS)));
        icons.addView(quickTile(R.drawable.ic_bluetooth, "Bluetooth", () -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS)));
        icons.addView(quickTile(R.drawable.ic_settings, Lang.t(this, "Настройки"), () -> startActivity(new Intent(this, SettingsActivity.class))));
        panel.addView(icons, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        // The panel is a pill: blur and tint are clipped to the rounded shape, not the icons.
        Ui.roundClip(blur, Ui.dp(this, 21));
        headerBlur = blur;
        headerPanel = panel;
        panel.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> updateBlurs());
        row.addView(panel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    /** Icon button in the header: a transparent tile with a theme-coloured glyph. */
    private View quickTile(int iconRes, String description, Runnable action) {
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        int p = Ui.dp(this, 6);
        icon.setPadding(p, p, p, p);
        icon.setContentDescription(description);
        icon.setColorFilter(theme.text);
        // Bare icon on the panel's backdrop: no plate and no square. When focused, a soft white light
        // shines around the icon itself.
        icon.setBackgroundColor(0x00000000);
        icon.setFocusable(true);
        icon.setOnClickListener(v -> action.run());
        int spread = Ui.dp(this, 4);
        FrameLayout frame = new FrameLayout(this);
        Halo halo = new Halo(this, Ui.dp(this, 10) + spread, spread);
        frame.addView(halo, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        frame.addView(icon, new FrameLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28), Gravity.CENTER));
        icon.setOnFocusChangeListener((v, hasFocus) -> halo.setOn(hasFocus));
        // 28 dp glyph + 4 dp glow on each side = 36 dp, three of them plus padding fit the 124 dp pill.
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                Ui.dp(this, 28) + 2 * spread, Ui.dp(this, 28) + 2 * spread);
        flp.setMargins(Ui.dp(this, 2), 0, 0, 0);
        frame.setLayoutParams(flp);
        return frame;
    }

    /**
     * Draws the part of the wallpaper that lies behind the header panel into a bitmap;
     * the blur effect on that view then makes it look frosted. Called on layout, scroll and wallpaper change.
     */
    private void updateBlurs() {
        updateHeaderBlur();
    }

    private void updateHeaderBlur() {
        drawBlur(headerPanel, headerBlur, 1);
    }

    /**
     * Draws the part of the wallpaper that lies behind an area into a bitmap of 1/downscale size;
     * the blur effect on the target view then makes it look frosted.
     */
    private void drawBlur(View area, ImageView target, int downscale) {
        if (target == null || area == null || rootFrame == null) {
            return;
        }
        Drawable wallpaper = rootFrame.getBackground();
        int w = area.getWidth();
        int h = area.getHeight();
        if (wallpaper == null || w <= 0 || h <= 0) {
            return;
        }
        int[] areaAt = new int[2];
        int[] rootAt = new int[2];
        area.getLocationInWindow(areaAt);
        rootFrame.getLocationInWindow(rootAt);
        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, w / downscale), Math.max(1, h / downscale),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(1f / downscale, 1f / downscale);
        canvas.translate(rootAt[0] - areaAt[0], rootAt[1] - areaAt[1]);
        wallpaper.setBounds(0, 0, rootFrame.getWidth(), rootFrame.getHeight());
        wallpaper.draw(canvas);
        target.setImageBitmap(bitmap);
    }

    /** Light frosted-glass panel behind the header icons: translucent theme colour with a light edge. */
    private GradientDrawable frostedPanel() {
        GradientDrawable g = Ui.box(this, (0x8C << 24) | (theme.card & 0xFFFFFF), 21);
        return g;
    }

    private ImageView iconView(int iconRes, int tint, int sizeDp) {
        ImageView v = new ImageView(this);
        v.setImageResource(iconRes);
        v.setColorFilter(tint);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, sizeDp), Ui.dp(this, sizeDp)));
        return v;
    }

    /** Shows only the widgets that are switched on in settings. */
    private View buildWidgets() {
        LinearLayout row = buildWidgetRow();
        // The row's width is a share of the page: the rest is split evenly on both sides.
        int pct = prefs.widgetWidthPct();
        float side = (100 - pct) / 2f;
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.HORIZONTAL);
        outer.addView(new View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, side));
        outer.addView(row, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, pct));
        outer.addView(new View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, side));
        return outer;
    }

    private LinearLayout buildWidgetRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (prefs.isWidgetVisible("clock")) {
            addWidget(row, buildClockCard(), 1f);
        }
        if (prefs.isWidgetVisible("weather")) {
            addWidget(row, buildWeatherCard(), 1.6f);
        }
        if (prefs.isWidgetVisible("cleaner")) {
            addWidget(row, buildCleanerCard(), 1f);
        }
        // Every widget takes the height of the tallest one, so no content is cut off at a small size.
        row.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> equalizeHeights(row));
        return row;
    }

    private void addWidget(LinearLayout row, View card, float weight) {
        // The size setting is the minimum height; a widget grows if its content needs more room.
        card.setMinimumHeight(Ui.dp(this, 240 * prefs.widgetScale() * prefs.widgetHeightPct() / 100f));
        row.addView(card, cardParams(weight));
    }

    private void equalizeHeights(LinearLayout row) {
        int max = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            max = Math.max(max, row.getChildAt(i).getHeight());
        }
        for (int i = 0; i < row.getChildCount(); i++) {
            View card = row.getChildAt(i);
            if (max > 0 && card.getHeight() != max) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) card.getLayoutParams();
                lp.height = max;
                card.setLayoutParams(lp);
            }
        }
    }

    private LinearLayout.LayoutParams cardParams(float weight) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        int m = Ui.dp(this, 8);
        int v = Ui.dp(this, 4);
        lp.setMargins(m, v, m, v);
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
        if (prefs.getClockStyle() == Prefs.CLOCK_ANALOG) {
            // Card with the same background as the weather card: the dial centred, then the
            // digital time and the date with the month underneath.
            LinearLayout card = newCard();
            int total = Ui.dp(this, 240 * prefs.widgetScale() * prefs.widgetHeightPct() / 100f);
            card.setMinimumHeight(total);
            watchFace = new WatchFaceView(this, (int) (total * 0.66f));
            card.addView(watchFace, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            clockTime = singleLine("--:--", 30, theme.text, true);
            clockTime.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = Ui.dp(this, 6);
            card.addView(clockTime, tlp);
            clockDate = singleLine("", 16, theme.textSecondary, false);
            clockDate.setGravity(Gravity.CENTER);
            card.addView(clockDate, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return card;
        }
        LinearLayout card = newCard();
        addClockText(card, 84, 18);
        return card;
    }

    /** Digital time with the date pill under it, added to a card. */
    private void addClockText(LinearLayout card, int timeSp, int dateSp) {
        clockTime = singleLine("--:--", timeSp, theme.text, true);
        clockTime.setGravity(Gravity.CENTER);
        clockDate = singleLine("", dateSp, theme.text, false);
        clockDate.setGravity(Gravity.CENTER);
        clockDate.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        clockDate.setBackground(Ui.box(this, 0x33FFFFFF, 14));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(this, 10);
        card.addView(clockTime, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(clockDate, dlp);
    }

    /** Weather: the colour condition icon centred on top, then city, temperature and details. */
    private View buildWeatherCard() {
        LinearLayout card = newCard();
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        // Colour icons keep their own colours, so no tint is set on this view.
        weatherIcon = new ImageView(this);
        weatherIcon.setImageResource(R.drawable.ic_wx_partly);
        weatherIcon.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 92), Ui.dp(this, 92)));
        card.addView(weatherIcon);
        weatherCity = Ui.text(this, Lang.t(this, "Загрузка…"), 16, theme.textSecondary, false);
        weatherCity.setGravity(Gravity.CENTER);
        weatherTemp = Ui.text(this, "--°", 52, theme.text, true);
        weatherTemp.setGravity(Gravity.CENTER);
        card.addView(weatherCity);
        card.addView(weatherTemp);
        weatherDesc = Ui.text(this, "", 18, theme.text, false);
        weatherDesc.setGravity(Gravity.CENTER);
        weatherDetails = Ui.text(this, "", 13, theme.textSecondary, false);
        weatherDetails.setGravity(Gravity.CENTER);
        card.addView(weatherDesc);
        card.addView(weatherDetails);
        Ui.makeFocusable(card, this, () -> theme.surface(this, 24), theme.accent);
        card.setOnClickListener(v -> openForecast());
        card.setOnLongClickListener(v -> {
            cycleCity();
            return true;
        });
        return card;
    }

    private void openForecast() {
        List<City> cities = prefs.getCities();
        int index = prefs.getCurrentCityIndex();
        if (index < 0 || index >= cities.size()) {
            index = 0;
        }
        City city = cities.get(index);
        startActivity(new Intent(this, WeatherActivity.class)
                .putExtra("name", city.name)
                .putExtra("lat", city.lat)
                .putExtra("lon", city.lon));
    }

    private View buildCleanerCard() {
        LinearLayout card = newCard();
        // The whole content scales to fill the widget and sits in its middle.
        ScaleToFit fit = new ScaleToFit(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        fit.addView(body, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Ring with the used share of memory on the left; the free amount sits beside it, centred vertically.
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int ring = Ui.dp(this, 84);
        FrameLayout ringBox = new FrameLayout(this);
        cleanerRing = new RingView(this, 0x33FFFFFF, theme.accent, Ui.dp(this, 8));
        ringBox.addView(cleanerRing, new FrameLayout.LayoutParams(ring, ring));
        cleanerPct = singleLine("--%", 20, theme.text, true);
        cleanerPct.setGravity(Gravity.CENTER);
        ringBox.addView(cleanerPct, new FrameLayout.LayoutParams(ring, ring, Gravity.CENTER));
        row.addView(ringBox, new LinearLayout.LayoutParams(ring, ring));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setPadding(Ui.dp(this, 16), 0, 0, 0);
        info.addView(singleLine(Lang.t(this, "Память"), 14, theme.textSecondary, false));
        cleanerText = singleLine("", 22, theme.text, true);
        cleanerTotal = singleLine("", 13, theme.textSecondary, false);
        info.addView(cleanerText);
        info.addView(cleanerTotal);
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView button = Ui.text(this, Lang.t(this, "Очистить"), 16, 0xFFFFFFFF, true);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        int bp = Ui.dp(this, 10);
        button.setPadding(bp * 2, bp, bp * 2, bp);
        Ui.makeFocusable(button, this, () -> Ui.box(this, theme.accent, 14), theme.text);
        button.setOnClickListener(v -> runCleaner());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 12);
        body.addView(button, blp);
        card.addView(fit, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    /** Text that stays on one line and ends with "…" when there is no room. */
    private TextView singleLine(String text, float sp, int color, boolean bold) {
        TextView t = Ui.text(this, text, sp, color, bold);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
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
        if (cleanerText == null || cleanerTotal == null || cleanerPct == null || cleanerRing == null) {
            return;
        }
        long[] m = CleanerHelper.memory(this);
        long total = m[0];
        long avail = m[1];
        int usedPct = (int) ((total - avail) * 100 / total);
        cleanerPct.setText(usedPct + "%");
        cleanerRing.setProgress(usedPct);
        cleanerText.setText(String.format(Locale.US, "%.1f ГБ", avail / 1073741824.0));
        cleanerTotal.setText(Lang.t(this, "из ")
                + String.format(Locale.US, "%.1f ГБ", total / 1073741824.0));
    }

    private void cycleCity() {
        int count = prefs.getCities().size();
        prefs.setCurrentCityIndex((prefs.getCurrentCityIndex() + 1) % count);
        refreshWeather();
    }

    private void refreshWeather() {
        if (weatherCity == null) {
            return;
        }
        List<City> cities = prefs.getCities();
        int index = prefs.getCurrentCityIndex();
        if (index < 0 || index >= cities.size()) {
            index = 0;
        }
        final City city = cities.get(index);
        final String key = WeatherClient.key(city.lat, city.lon, "current");
        weatherCity.setText(city.name);
        // Show the last saved reading straight away, so the card works without internet.
        String cached = prefs.getWeatherCache(key);
        if (cached != null) {
            showCachedWeather(cached, prefs.getWeatherCacheTime(key));
        } else {
            weatherDesc.setText(Lang.t(this, "Обновляю…"));
        }
        bg.execute(() -> {
            try {
                String json = WeatherClient.fetchCurrentJson(city.lat, city.lon);
                prefs.putWeatherCache(key, json);
                WeatherClient.Current w = WeatherClient.parseCurrent(json);
                ui.post(() -> showWeather(w));
            } catch (Exception e) {
                ui.post(() -> {
                    if (weatherDesc != null && prefs.getWeatherCache(key) == null) {
                        weatherDesc.setText(Lang.t(this, "Нет связи с сервером погоды"));
                    }
                });
            }
        });
    }

    /** Shows a saved reading with the time it was saved; replaced by live data when it arrives. */
    private void showCachedWeather(String json, long savedAt) {
        try {
            WeatherClient.Current w = WeatherClient.parseCurrent(json);
            showWeather(w);
            weatherDetails.setText(weatherDetails.getText() + "\n" + Lang.t(this, "Последние данные: ")
                    + new SimpleDateFormat("HH:mm", Locale.US).format(new Date(savedAt)));
        } catch (Exception ignored) {
            // A damaged saved reading is simply not shown.
        }
    }

    private void showWeather(WeatherClient.Current w) {
        if (weatherTemp == null) {
            return;
        }
        if (weatherIcon != null) {
            weatherIcon.setImageResource(WeatherClient.iconFor(w.code));
        }
        weatherTemp.setText(Math.round(w.temp) + "°");
        if (watchFace != null) {
            watchFace.setWeather(Math.round(w.temp) + "°C", w.code);
        }
        weatherDesc.setText(WeatherClient.describe(w.code));
        weatherDetails.setText(String.format(Locale.US,
                Lang.t(this, "Влажность %d%%  ·  Ветер %.0f км/ч  ·  Давление %.0f гПа"),
                w.humidity, w.wind, w.pressure));
    }

    /** Width of one grid cell in pixels, so the chosen number of columns fills the screen. */
    private int cellWidth() {
        int usable = getResources().getDisplayMetrics().widthPixels - 2 * Ui.dp(this, 40);
        return usable / prefs.getGrid() - 2 * Ui.dp(this, 8);
    }

    /** Applies the chosen wallpaper: theme background, a gradient preset or the user's image. */
    private void applyWallpaper() {
        String wp = prefs.getWallpaper();
        if (wp.startsWith(Prefs.ONLINE_PREFIX)) {
            final String id = wp.substring(Prefs.ONLINE_PREFIX.length());
            bg.execute(() -> {
                final Bitmap bitmap = loadOnlineWallpaper(id);
                if (bitmap != null) {
                    ui.post(() -> {
                        rootFrame.setBackground(new BitmapDrawable(getResources(), bitmap));
                        updateBlurs();
                    });
                }
            });
            rootFrame.setBackground(theme.backdrop());
            return;
        }
        if (wp.startsWith(Prefs.LOCAL_PREFIX)) {
            final int id = getResources().getIdentifier(
                    wp.substring(Prefs.LOCAL_PREFIX.length()), "drawable", getPackageName());
            if (id != 0) {
                bg.execute(() -> {
                    // Full size, so the picture stays sharp on the TV.
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = 1;
                    final Bitmap bitmap = BitmapFactory.decodeResource(getResources(), id, opts);
                    if (bitmap != null) {
                        ui.post(() -> {
                            rootFrame.setBackground(new BitmapDrawable(getResources(), bitmap));
                            updateBlurs();
                        });
                    }
                });
            }
            rootFrame.setBackground(theme.backdrop());
            return;
        }
        if ("custom".equals(wp) && prefs.getWallpaperUri() != null) {
            final String uri = prefs.getWallpaperUri();
            bg.execute(() -> {
                final Bitmap bitmap = loadBitmap(uri);
                if (bitmap != null) {
                    ui.post(() -> {
                        rootFrame.setBackground(new BitmapDrawable(getResources(), bitmap));
                        updateBlurs();
                    });
                }
            });
            rootFrame.setBackground(theme.backdrop());
            return;
        }
        for (int i = 0; i < WALLPAPER_GRADIENTS.length; i++) {
            if (wp.equals("grad" + i)) {
                rootFrame.setBackground(new GradientDrawable(
                        GradientDrawable.Orientation.TL_BR, WALLPAPER_GRADIENTS[i]));
                return;
            }
        }
        rootFrame.setBackground(theme.backdrop());
    }

    /** Preset online wallpaper, downloaded once and kept on the device. */
    private Bitmap loadOnlineWallpaper(String id) {
        return Wallpapers.load(this, Prefs.onlineWallpaperUrl(id), 2);
    }

    /** Decodes the user's image at reduced size, so it fits in memory on a TV box. */
    private Bitmap loadBitmap(String uri) {
        try (InputStream in = getContentResolver().openInputStream(Uri.parse(uri))) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 2;
            return BitmapFactory.decodeStream(in, null, opts);
        } catch (Exception e) {
            return null;
        }
    }

    private void updateClock() {
        Date now = new Date();
        if (watchFace != null) {
            watchFace.setTime(now);
        }
        if (clockTime != null) {
            clockTime.setText(timeFormat.format(now));
        }
        if (clockDate != null) {
            clockDate.setText(dateFormat.format(now));
        }
    }

    /** Tile width in dp for the chosen tile style: wide 180 dp, square 128 dp. */
    private int tileWidthDp() {
        return prefs.getTileStyle() == Prefs.TILES_WIDE ? 180 : 128;
    }

    /**
     * Tile width actually used: the chosen width, but never wider than its grid cell, so a row of
     * columns always fits the screen and the grid stays centred (six columns on a 180 dp tile would not).
     */
    private int tileDp() {
        float density = getResources().getDisplayMetrics().density;
        // Room left for the focused tile to grow and for its glow, at any interface scale.
        int fits = (int) (cellWidth() / density) - 24;
        int wanted = tileWidthDp() * prefs.tileWidthPct() / 100;
        return Math.max(64, Math.min(wanted, fits));
    }

    private void fillApps() {
        appGrid.removeAllViews();
        for (AppInfo app : visibleApps()) {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            // A cell is never narrower than its tile, so the tile keeps its size on small grids.
            lp.width = cellWidth();
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            int m = Ui.dp(this, 8);
            int v = Ui.dp(this, 20); // more room above and below, so the focused glow stays in its own row
            lp.setMargins(m, v, m, v);
            View tile = createTile(app);
            if (app.pkg.equals(movingPkg)) {
                tile.setAlpha(0.5f);
            }
            appGrid.addView(tile, lp);
        }
    }

    /** Apps that are not hidden, in the order the user chose. */
    private List<AppInfo> visibleApps() {
        List<String> hidden = prefs.getHidden();
        Set<String> members = prefs.folderMembers();
        List<AppInfo> out = new ArrayList<>();
        for (AppInfo app : apps) {
            if (!hidden.contains(app.pkg) && !members.contains(app.pkg)) {
                out.add(app);
            }
        }
        return out;
    }

    private LinearLayout.LayoutParams tileParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Ui.dp(this, 168), ViewGroup.LayoutParams.WRAP_CONTENT);
        int m = Ui.dp(this, 8);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    /** App tile: a large rounded icon that fills the tile, with the name below it. */
    /** Banner-style art: the app's TV banner fills a 16:9 frame; without one, the icon sits in the middle. */
    private View bannerFrame(AppInfo app, IconPack.Entry pack, int radius) {
        AspectFrameLayout frame = new AspectFrameLayout(this);
        frame.setBackground(theme.surface(this, 24));
        Ui.roundClip(frame, radius);
        if (pack == null && app.banner != null) {
            ImageView b = new ImageView(this);
            b.setImageDrawable(app.banner);
            b.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.addView(b, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            ImageView icon = new ImageView(this);
            icon.setTag(AspectFrameLayout.ICON_TAG);
            if (pack != null) {
                icon.setImageResource(pack.glyph);
                icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
                icon.setBackground(Ui.box(this, pack.color, 18));
            } else {
                icon.setImageDrawable(app.icon);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            }
            frame.addView(icon, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return frame;
    }

    /** Translucent rounded box, the same look as the quick bar buttons. */
    private GradientDrawable glassBox(float radiusDp) {
        GradientDrawable g = Ui.box(this, 0x33FFFFFF, radiusDp);
        g.setStroke(Ui.dp(this, 1), 0x33FFFFFF);
        return g;
    }

    /** Adds the white halo to a view's focus change, keeping whatever focus handling it already has. */
    private void chainFocus(View v, Halo halo) {
        View.OnFocusChangeListener base = v.getOnFocusChangeListener();
        v.setOnFocusChangeListener((view, hasFocus) -> {
            if (base != null) {
                base.onFocusChange(view, hasFocus);
            }
            halo.setOn(hasFocus);
        });
    }

    /** Translucent glass tile, like the quick bar: a light veil and a faint edge. */
    private android.graphics.drawable.GradientDrawable glassTile(float radiusDp) {
        android.graphics.drawable.GradientDrawable g = Ui.box(this, 0x33000000, radiusDp);
        g.setStroke(Ui.dp(this, 1), 0x40FFFFFF);
        return g;
    }

    private View createTile(AppInfo app) {
        if (app.pkg.startsWith(FOLDER_PREFIX)) {
            return createFolderTile(app);
        }
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);

        final IconPack.Entry pack = IconPack.forLabel(app.label);
        final boolean wide = prefs.getTileStyle() == Prefs.TILES_WIDE;
        final int tileW = Ui.dp(this, tileDp());
        // Every size below is a share of the tile's own width. The glow, the corners and the icon keep their
        // proportions at any grid (4, 5 or 6 columns) and any interface scale, because the tile does.
        final int spread = Math.max(Ui.dp(this, 3), Math.round(tileW * 0.035f));
        final int innerW = tileW - 2 * spread;
        final int innerH = (wide ? innerW / 2 : innerW) * prefs.tileHeightPct() / 100; // wide 2:1 (180x90), square 1:1
        final int boxH = innerH + 2 * spread;
        // Corners: 30% of the icon's shorter side.
        final int radius = Math.round(Math.min(innerW, innerH) * 0.3f);
        final float radiusDp = radius / getResources().getDisplayMetrics().density;
        View art;
        if (wide) {
            // Wide tile: a banner fills the 2:1 frame; an icon sits in its middle.
            art = bannerFrame(app, pack, radius);
        } else {
            ImageView iv = new ImageView(this);
            if (pack != null) {
                iv.setImageResource(pack.glyph);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackground(Ui.box(this, pack.color, radiusDp));
            } else {
                iv.setImageDrawable(app.icon);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackground(glassTile(radiusDp));
            }
            Ui.roundClip(iv, radius);
            art = iv;
        }

        // The icon sits inside a box that holds the glow: the glow is drawn in the ring between the two,
        // so it stays inside the tile and never reaches into the rows above or below.
        FrameLayout frame = new FrameLayout(this);
        Halo halo = new Halo(this, radius + spread, spread);
        frame.addView(halo, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        frame.addView(art, new FrameLayout.LayoutParams(innerW, innerH, Gravity.CENTER));
        tile.addView(frame, new LinearLayout.LayoutParams(tileW, boxH));

        TextView label = Ui.text(this, app.label, 15, theme.text, false);
        label.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        label.setLetterSpacing(0.02f);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        label.setAlpha(0f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 8);
        tile.addView(label, lp);

        Ui.makeFocusable(art, this,
                () -> pack != null ? Ui.box(this, pack.color, radiusDp) : glassTile(radiusDp),
                0x00000000, tile);
        // The name fades in while the app is focused and fades out when focus moves on.
        View.OnFocusChangeListener base = art.getOnFocusChangeListener();
        art.setOnFocusChangeListener((view, hasFocus) -> {
            if (base != null) {
                base.onFocusChange(view, hasFocus);
            }
            halo.setOn(hasFocus);
            label.animate().alpha(hasFocus ? 1f : 0f).setDuration(180).start();
        });
        // Short OK opens the app; long OK opens the action menu.
        art.setOnClickListener(v -> launch(app.pkg));
        art.setLongClickable(true);
        art.setOnLongClickListener(v -> {
            showMenu(app);
            return true;
        });
        return tile;
    }

    // ---- Action menu (OK on an app) -------------------------------------------------

    private void showMenu(final AppInfo app) {
        hideMenu();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        panel.setPadding(p, p, p, p);
        panel.setBackground(Ui.box(this, panelColor(), 20));

        panel.addView(Ui.text(this, app.label, 20, theme.text, true));
        View first = addMenuOption(panel, R.drawable.ic_play, Lang.t(this, "Открыть"), () -> launch(app.pkg));
        addMenuOption(panel, R.drawable.ic_move, Lang.t(this, "Переместить"), () -> startMove(app.pkg));
        String folderId = prefs.folderOf(app.pkg);
        if (folderId == null) {
            addMenuOption(panel, 0, Lang.t(this, "В папку"), () -> showFolderPicker(app.pkg));
        } else {
            addMenuOption(panel, 0, Lang.t(this, "Вынуть из папки"), () -> removeFromFolder(app.pkg));
        }
        addMenuOption(panel, R.drawable.ic_hide, Lang.t(this, "Скрыть"), () -> hideApp(app.pkg));
        addMenuOption(panel, R.drawable.ic_info, Lang.t(this, "Информация о приложении"), () -> openAppInfo(app.pkg));
        addMenuOption(panel, R.drawable.ic_delete, Lang.t(this, "Удалить"), () -> uninstall(app.pkg));
        addMenuOption(panel, 0, Lang.t(this, "Отмена"), null);

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xB3000000);
        overlay.addView(panel, new FrameLayout.LayoutParams(
                Ui.dp(this, 460), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        rootFrame.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        menuOverlay = overlay;
        first.requestFocus();
    }

    private void hideMenu() {
        menuRows.clear();
        if (menuOverlay != null) {
            rootFrame.removeView(menuOverlay);
            menuOverlay = null;
            for (int i = 0; i < rootFrame.getChildCount(); i++) {
                if (rootFrame.getChildAt(i) instanceof ViewGroup) {
                    ((ViewGroup) rootFrame.getChildAt(i)).setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
            }
            }
            if (appGrid != null && appGrid.getChildCount() > 0) {
                appGrid.getChildAt(0).requestFocus();
            }
        }
    }

    private int panelColor() {
        return theme.translucent ? 0xFF1C1C1E : (0xFF000000 | theme.card);
    }

    /** One row of the action menu: an optional icon and a label. */
    private View addMenuOption(LinearLayout panel, int iconRes, String label, final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 14);
        row.setPadding(pad, pad, pad, pad);
        if (iconRes != 0) {
            row.addView(iconView(iconRes, theme.text, 24));
        }
        TextView t = Ui.text(this, label, 18, theme.text, false);
        t.setPadding(iconRes != 0 ? Ui.dp(this, 14) : 0, 0, 0, 0);
        row.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 6), 0, 0);
        row.setLayoutParams(lp);
        Ui.makeFocusable(row, this, () -> theme.surface(this, 12), theme.accent);
        row.setOnClickListener(v -> {
            hideMenu();
            if (action != null) {
                action.run();
            }
        });
        panel.addView(row);
        menuRows.add(row);
        return row;
    }

    // ---- Folders ---------------------------------------------------------------------

    private Prefs.Folder findFolder(String id) {
        for (Prefs.Folder f : prefs.getFolders()) {
            if (f.id.equals(id)) {
                return f;
            }
        }
        return null;
    }

    /** Opens a panel over the launcher, like the action menu. Returns the panel to fill. */
    private LinearLayout openPanel(String title, int widthDp) {
        hideMenu();
        // While a panel is open, focus must stay inside it: the home grid behind must not take arrow keys.
        for (int i = 0; i < rootFrame.getChildCount(); i++) {
            if (rootFrame.getChildAt(i) instanceof ViewGroup) {
                ((ViewGroup) rootFrame.getChildAt(i)).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
        }
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        panel.setPadding(p, p, p, p);
        panel.setBackground(Ui.box(this, panelColor(), 20));
        panel.addView(Ui.text(this, title, 20, theme.text, true));
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xB3000000);
        overlay.addView(panel, new FrameLayout.LayoutParams(
                Ui.dp(this, widthDp), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        rootFrame.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        menuOverlay = overlay;
        return panel;
    }

    /** Folder tile: a transparent glass square with up to four icons from inside, and the name below. */
    private View createFolderTile(AppInfo entry) {
        final String id = entry.pkg.substring(FOLDER_PREFIX.length());
        Prefs.Folder folder = findFolder(id);
        if (folder == null) {
            return new View(this);
        }
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);

        // The same footprint as an app tile (tileDp wide, 2:1 in the wide style, square otherwise),
        // so a folder is never bigger than the icons next to it.
        final boolean wide = prefs.getTileStyle() == Prefs.TILES_WIDE;
        final int tileW = Ui.dp(this, tileDp());
        final int spread = Math.max(Ui.dp(this, 3), Math.round(tileW * 0.035f));
        final int innerW = tileW - 2 * spread;
        final int innerH = (wide ? innerW / 2 : innerW) * prefs.tileHeightPct() / 100;
        final int boxH = innerH + 2 * spread;
        FrameLayout art = new FrameLayout(this);
        art.setBackground(theme.surface(this, 24));
        Ui.roundClip(art, Ui.dp(this, 24));
        int mini = (Math.min(innerW, innerH) - Ui.dp(this, 16)) / 2 - Ui.dp(this, 8);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 2; col++) {
                int index = row * 2 + col;
                String pkg = index < folder.pkgs.size() ? folder.pkgs.get(index) : null;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(mini, mini);
                int m = Ui.dp(this, 4);
                lp.setMargins(m, m, m, m);
                line.addView(miniIcon(pkg), lp);
            }
            grid.addView(line);
        }
        art.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        FrameLayout box = new FrameLayout(this);
        box.addView(art, new FrameLayout.LayoutParams(innerW, innerH, Gravity.CENTER));
        tile.addView(box, new LinearLayout.LayoutParams(tileW, boxH));

        TextView label = Ui.text(this, folder.name, 15, theme.text, false);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = Ui.dp(this, 10);
        tile.addView(label, llp);

        Ui.makeFocusable(art, this, () -> theme.surface(this, 24), theme.accent);
        art.setOnClickListener(v -> openFolder(id));
        art.setLongClickable(true);
        art.setOnLongClickListener(v -> {
            showFolderMenu(id);
            return true;
        });
        return tile;
    }

    /** One small icon inside a folder tile; an empty slot when there is no app. */
    private ImageView miniIcon(String pkg) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AppInfo app = pkg == null ? null : findApp(pkg);
        if (app == null) {
            iv.setBackground(theme.surface(this, 8));
            return iv;
        }
        IconPack.Entry pack = IconPack.forLabel(app.label);
        if (pack != null) {
            iv.setImageResource(pack.glyph);
            iv.setBackground(Ui.box(this, pack.color, 8));
        } else {
            iv.setImageDrawable(app.icon);
        }
        Ui.roundClip(iv, Ui.dp(this, 8));
        return iv;
    }

    private void openFolder(String id) {
        Prefs.Folder folder = findFolder(id);
        if (folder == null) {
            return;
        }
        LinearLayout panel = openPanel(folder.name, 820);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        View first = null;
        for (String pkg : folder.pkgs) {
            AppInfo app = findApp(pkg);
            if (app == null || prefs.getHidden().contains(pkg)) {
                continue;
            }
            View tile = createTile(app);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = Ui.dp(this, tileDp()) + 2 * Ui.dp(this, 8);
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            int m = Ui.dp(this, 8);
            lp.setMargins(m, m, m, m);
            grid.addView(tile, lp);
            if (first == null) {
                first = ((ViewGroup) tile).getChildAt(0);
            }
        }
        panel.addView(grid);
        if (first == null) {
            panel.addView(Ui.text(this, Lang.t(this, "В папке пока пусто"), 16, theme.textSecondary, false));
        }
        View close = addMenuOption(panel, 0, Lang.t(this, "Закрыть"), null);
        // The arrows must move freely between the icons and "Закрыть" (the menu's up/down list would trap them
        // on the one row), so the folder is left to normal focus movement.
        menuRows.clear();
        (first != null ? first : close).requestFocus();
    }

    private void showFolderMenu(final String id) {
        Prefs.Folder folder = findFolder(id);
        if (folder == null) {
            return;
        }
        LinearLayout panel = openPanel(folder.name, 460);
        View first = addMenuOption(panel, R.drawable.ic_play, Lang.t(this, "Открыть"), () -> openFolder(id));
        addMenuOption(panel, R.drawable.ic_move, Lang.t(this, "Переместить"), () -> startMove(FOLDER_PREFIX + id));
        addMenuOption(panel, R.drawable.ic_delete, Lang.t(this, "Удалить папку"), () -> deleteFolder(id));
        addMenuOption(panel, 0, Lang.t(this, "Отмена"), null);
        first.requestFocus();
    }

    /** Choose a folder for an app, or make a new one. */
    private void showFolderPicker(final String pkg) {
        LinearLayout panel = openPanel(Lang.t(this, "В папку"), 460);
        View first = null;
        for (Prefs.Folder f : prefs.getFolders()) {
            View v = addMenuOption(panel, 0, f.name, () -> addToFolder(pkg, f.id));
            if (first == null) {
                first = v;
            }
        }
        View create = addMenuOption(panel, 0, Lang.t(this, "Новая папка"), () -> createFolder(pkg));
        if (first == null) {
            first = create;
        }
        addMenuOption(panel, 0, Lang.t(this, "Отмена"), null);
        first.requestFocus();
    }

    /** A new folder takes the place of the app in the grid; the app moves inside it. */
    private void createFolder(String pkg) {
        List<Prefs.Folder> folders = prefs.getFolders();
        String id = "f" + System.currentTimeMillis();
        List<String> members = new ArrayList<>();
        members.add(pkg);
        Prefs.Folder folder = new Prefs.Folder(id, Lang.t(this, "Папка ") + (folders.size() + 1), members);
        folders.add(folder);
        prefs.saveFolders(folders);
        int at = -1;
        for (int i = 0; i < apps.size(); i++) {
            if (apps.get(i).pkg.equals(pkg)) {
                at = i;
                break;
            }
        }
        apps.add(at >= 0 ? at : apps.size(), new AppInfo(FOLDER_PREFIX + id, folder.name, null));
        saveOrder();
        fillApps();
        toast(Lang.t(this, "Папка создана"));
    }

    private void addToFolder(String pkg, String id) {
        List<Prefs.Folder> folders = prefs.getFolders();
        for (Prefs.Folder f : folders) {
            if (f.id.equals(id) && !f.pkgs.contains(pkg)) {
                f.pkgs.add(pkg);
            }
        }
        prefs.saveFolders(folders);
        fillApps();
        toast(Lang.t(this, "Добавлено в папку"));
    }

    /** Takes an app out of its folder; a folder left empty is removed. */
    private void removeFromFolder(String pkg) {
        List<Prefs.Folder> folders = prefs.getFolders();
        String emptied = null;
        for (Prefs.Folder f : folders) {
            if (f.pkgs.remove(pkg) && f.pkgs.isEmpty()) {
                emptied = f.id;
            }
        }
        prefs.saveFolders(folders);
        if (emptied != null) {
            deleteFolder(emptied);
        } else {
            fillApps();
            toast(Lang.t(this, "Вынуто из папки"));
        }
    }

    /** Deletes a folder; its apps go back to the grid. */
    private void deleteFolder(String id) {
        List<Prefs.Folder> folders = prefs.getFolders();
        folders.removeIf(f -> f.id.equals(id));
        prefs.saveFolders(folders);
        apps.removeIf(a -> a.pkg.equals(FOLDER_PREFIX + id));
        saveOrder();
        fillApps();
        toast(Lang.t(this, "Папка удалена"));
    }

    // ---- Move mode -------------------------------------------------------------------

    private void startMove(String pkg) {
        movingPkg = pkg;
        fillApps();
        focusAppTile(indexOf(visibleApps(), pkg));
        toast(Lang.t(this, "Стрелками переместите приложение, OK — готово"));
    }

    private void endMove() {
        movingPkg = null;
        fillApps();
        focusAppTile(0);
    }

    private void moveMoving(int step) {
        List<AppInfo> shown = visibleApps();
        int from = indexOf(shown, movingPkg);
        int to = from + step;
        if (from < 0 || to < 0 || to >= shown.size()) {
            return;
        }
        Collections.swap(apps, apps.indexOf(shown.get(from)), apps.indexOf(shown.get(to)));
        saveOrder();
        fillApps();
        focusAppTile(to);
    }

    private void focusAppTile(int index) {
        if (index >= 0 && index < appGrid.getChildCount()) {
            appGrid.getChildAt(index).requestFocus();
        }
    }

    private void saveOrder() {
        List<String> pkgs = new ArrayList<>();
        for (AppInfo app : apps) {
            pkgs.add(app.pkg);
        }
        prefs.saveOrder(pkgs);
    }

    // ---- Actions ---------------------------------------------------------------------

    private void launch(String pkg) {
        // Close any open folder or menu first, so coming back to the launcher does not reopen it.
        hideMenu();
        Intent intent = findLaunchIntent(pkg);
        if (intent == null) {
            toast(Lang.t(this, "Это приложение нельзя открыть"));
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            toast(Lang.t(this, "Это приложение нельзя открыть"));
        }
    }

    /**
     * The intent that opens an app. Most apps have a normal launcher entry. Home screens and some system
     * apps (other launchers, settings on some boxes) have only a HOME or DEFAULT entry, so those are used too.
     */
    private Intent findLaunchIntent(String pkg) {
        PackageManager pm = getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (intent == null) {
            intent = pm.getLaunchIntentForPackage(pkg);
        }
        if (intent != null) {
            return intent;
        }
        for (String category : new String[]{Intent.CATEGORY_HOME, Intent.CATEGORY_DEFAULT}) {
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(pkg);
            for (ResolveInfo ri : pm.queryIntentActivities(query, 0)) {
                return new Intent(Intent.ACTION_MAIN)
                        .addCategory(category)
                        .setClassName(pkg, ri.activityInfo.name);
            }
        }
        return null;
    }

    private void hideApp(String pkg) {
        List<String> hidden = new ArrayList<>(prefs.getHidden());
        if (!hidden.contains(pkg)) {
            hidden.add(pkg);
        }
        prefs.saveHidden(hidden);
        fillApps();
        toast(Lang.t(this, "Скрыто. Вернуть можно в настройках"));
    }

    /**
     * "App info" from the action menu: opens the system's app details screen. If this box has no such
     * screen, the same details are shown here, without buttons; OK or Back closes them.
     */
    private void openAppInfo(String pkg) {
        Intent[] options = {
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)),
                new Intent().setClassName("com.android.settings", "com.android.settings.applications.InstalledAppDetails")
                        .putExtra("package", pkg)
        };
        for (Intent option : options) {
            try {
                startActivity(option);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                // This box has no such screen: try the next way.
            }
        }
        showAppInfoCard(pkg);
    }

    /** The launcher's own copy of the app details, with no buttons: OK or Back closes it. */
    private void showAppInfoCard(String pkg) {
        PackageManager pm = getPackageManager();
        final String name;
        final String version;
        final String installed;
        final boolean system;
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            PackageInfo pi = pm.getPackageInfo(pkg, 0);
            name = pm.getApplicationLabel(ai).toString();
            version = pi.versionName + " (" + pi.versionCode + ")";
            installed = java.text.DateFormat.getDateInstance().format(new java.util.Date(pi.firstInstallTime));
            system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        } catch (PackageManager.NameNotFoundException e) {
            return;
        }
        hideMenu();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        panel.setPadding(p, p, p, p);
        panel.setBackground(Ui.box(this, panelColor(), 20));

        panel.addView(Ui.text(this, name, 20, theme.text, true));
        addInfoLine(panel, "Пакет: " + pkg);
        addInfoLine(panel, "Версия: " + version);
        addInfoLine(panel, "Установлено: " + installed);
        addInfoLine(panel, system ? "Системное приложение" : "Установленное приложение");

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xB3000000);
        overlay.setFocusable(true);
        overlay.setOnClickListener(v -> hideMenu());
        overlay.addView(panel, new FrameLayout.LayoutParams(
                Ui.dp(this, 460), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        rootFrame.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        menuOverlay = overlay;
        overlay.requestFocus();
    }

    private void addInfoLine(LinearLayout panel, String text) {
        TextView t = Ui.text(this, text, 16, theme.textSecondary, false);
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        panel.addView(t);
    }

    private void uninstall(String pkg) {
        try {
            ApplicationInfo info = getPackageManager().getApplicationInfo(pkg, 0);
            if ((info.flags & ApplicationInfo.FLAG_SYSTEM) != 0) {
                toast(Lang.t(this, "Системное приложение нельзя удалить"));
                return;
            }
        } catch (PackageManager.NameNotFoundException e) {
            return;
        }
        // Most TV boxes have no uninstall dialog for ACTION_DELETE; when there is none, say so plainly.
        Intent del = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg));
        if (del.resolveActivity(getPackageManager()) != null) {
            startSafely(del);
        } else {
            toast(Lang.t(this, "Удаление на этой приставке недоступно. Скройте приложение или удалите его в настройках приставки."));
        }
    }

    private void openSettings(String action) {
        startSafely(new Intent(action));
    }

    private void startSafely(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            toast(Lang.t(this, "Этот раздел недоступен на вашей приставке"));
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private AppInfo findApp(String pkg) {
        for (AppInfo app : apps) {
            if (app.pkg.equals(pkg)) {
                return app;
            }
        }
        return null;
    }

    private static int indexOf(List<AppInfo> list, String pkg) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).pkg.equals(pkg)) {
                return i;
            }
        }
        return -1;
    }
}
