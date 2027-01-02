package com.tslauncher;

import android.content.Context;
import java.util.HashMap;
import java.util.Map;

/** Small runtime language dictionary; language choice is persisted in launcher preferences. */
final class Lang {
    private static final Map<String,String> EN = new HashMap<>();
    static {
        String[][] pairs = {
            {"Настройки Ts launcher","TsLauncher Settings"},{"Тема","Theme"},{"Тёмная","Dark"},{"Светлая","Light"},{"Прозрачная","Transparent"},{"Стекло","Glass"},{"Градиент","Gradient"},{"Цветная","Colorful"},
            {"Города погоды","Weather cities"},{"OK — сделать город текущим, долгое нажатие — удалить","OK — set as current city, long-press — delete"},{"Добавить город","Add city"},{"Название города, например Душанбе","City name, e.g. Dushanbe"},{"Найти","Search"},
            {"Виджеты на главном экране","Home screen widgets"},{"Часы","Clock"},{"Погода","Weather"},{"Очистка и ускорение","Cleanup and performance"},{"Сетка приложений","App grid"},{"4 в ряд","4 per row"},{"5 в ряд","5 per row"},{"6 в ряд","6 per row"},
            {"Обои","Wallpaper"},{"Из темы","Theme default"},{"Градиент 1","Gradient 1"},{"Градиент 2","Gradient 2"},{"Градиент 3","Gradient 3"},{"Своё изображение","Custom image"},{"Дополнительно","More"},{"Экспортировать резервную копию настроек","Export settings backup"},{"Резервная копия сохраняет тему, обои, города и порядок приложений.","Backup includes theme, wallpaper, cities and app order."},{"Восстановить настройки из копии","Restore settings from backup"},{"Файл копии: ","Backup file: "},{"Скрытые приложения","Hidden apps"},{"Вернуть: ","Restore: "},{"Закрыть","Close"},
            {"Недавно открывали","Recently opened"},{"Поиск приложений","Search apps"},{"Все","All"},{"Видео","Video"},{"Музыка","Music"},{"Игры","Games"},{"Другое","Other"},{"Избранное","Favorites"},{"Все приложения","All apps"},
            {"Добро пожаловать домой","Welcome home"},{"Избранное, развлечения и приложения — всё в одном месте","Favorites, entertainment and apps — all in one place"},{"Здесь появятся недавно запущенные приложения","Recently launched apps will appear here"},{"Настройки","Settings"},
            {"Загрузка…","Loading…"},{"Очистить","Clean"},{"Скачиваю обновление… ","Downloading the update… "},{"Устанавливаю…","Installing…"},{"Проверить обновления","Check for updates"},{"Проверяю обновления…","Checking for updates…"},{"У вас последняя версия","You have the latest version"},{"Доступна версия ","Version available: "},{"Не удалось проверить: нет связи с сервером обновлений","Couldn't check: no connection to the update server"},{"Установить версию ","Install version "},{"Скачиваю обновление…","Downloading the update…"},{"Подтвердите установку на экране","Confirm the install on screen"},{"Не удалось скачать обновление","Couldn't download the update"},{"Очищаю…","Cleaning…"},{"Нет связи с сервером погоды","Weather server unavailable"},{"Обновляю…","Updating…"},{"Открыть","Open"},{"Убрать из избранного","Remove from favorites"},{"В избранное","Add to favorites"},{"Переместить","Move"},{"Скрыть","Hide"},{"Информация о приложении","App info"},{"Удалить","Uninstall"},{"Отмена","Cancel"},
            {"Стрелками переместите приложение, OK — готово","Use arrows to move the app, press OK when done"},{"Это приложение нельзя открыть","This app can't be opened"},{"Убрано из избранного","Removed from favorites"},{"Добавлено в избранное","Added to favorites"},{"Скрыто. Вернуть можно в настройках","Hidden. Restore it in Settings"},{"Системное приложение нельзя удалить","System apps can't be uninstalled"},{"Удаление на этой приставке недоступно. Скройте приложение или удалите его в настройках приставки.","Uninstalling isn't available on this TV box. Hide the app or remove it in the box's settings."},{"Этот раздел недоступен на вашей приставке","This section isn't available on this TV box"},
            {"Язык / Language","Language / Язык"},{"Влажность %d%%  ·  Ветер %.0f км/ч  ·  Давление %.0f гПа","Humidity %d%%  ·  Wind %.0f km/h  ·  Pressure %.0f hPa"},{"%d%% занято\nСвободно ","%d%% used\nFree "},{"Обновляю…","Updating…"},{"Загрузка…","Loading…"},{"Русский","Russian"},{"English","English"},{"Язык изменён","Language changed"},
            {"Прогноз на 10 дней","10-day forecast"},{"Сегодня","Today"},{"Осадки","Rain"},{"Назад","Back"},{"Последние данные: ","Last data: "},{"Онлайн ","Online "},{"Установить эти обои","Set this wallpaper"},{"Другая картинка","Another picture"},{"Обои","Wallpapers"},{"Заставка","Screensaver"},{"Заставка появится в следующей версии.","Screensaver will come in a later version."},{"Активно","Active"},{"Другое","Other"},{"Природа","Nature"},{"Машины","Cars"},{"Животные","Animals"},{"Экран и размеры","Screen and sizes"},{"Экран","Screen"},{"Разрешение: ","Resolution: "},{"Диагональ: ","Diagonal: "},{"Плотность: ","Density: "},{"Масштаб интерфейса","Interface scale"},{"Маленький","Small"},{"Обычный","Normal"},{"Большой","Large"},{"Сетка приложений","App grid"},{"Размер иконок","Icon size"},{"Маленькие","Small"},{"Обычные","Normal"},{"Большие","Large"},{"Размер виджетов","Widget size"},{"Аврора","Aurora"},{"Память","Memory"},{"свободно из ","free of "},{"Приложения","Apps"},{"Очистка","Cleaner"},{"из ","of "},{"В папку","Add to folder"},{"Вынуть из папки","Remove from folder"},{"Новая папка","New folder"},{"Удалить папку","Delete folder"},{"Папка ","Folder "},{"Папка создана","Folder created"},{"Папка удалена","Folder deleted"},{"В папке пока пусто","The folder is empty"},{"Добавлено в папку","Added to folder"},{"Вынуто из папки","Removed from folder"},{"Модель: ","Model: "},{"Иконки приложений","App icons"},{"Иконки","Icons"},{"ТВ-баннеры","TV banners"},{"Онлайн-обоев нет. Ниже можно выбрать свою картинку или цвет.","No online wallpapers. Pick your own picture or a colour below."},
            {"Перламутр","Pearl"},{"Стиль часов","Clock style"},{"Цифровые","Digital"},{"Аналоговые","Analog"},
            {"Размер плиток","Tile size"},{"Широкие 180×90","Wide 180×90"},{"Квадратные 128×128","Square 128×128"},
        };
        for (String[] p : pairs) EN.put(p[0], p[1]);
    }
    static String t(Context c, String value) {
        String language = new Prefs(c).getLanguage();
        return "en".equals(language) ? EN.getOrDefault(value, value) : value;
    }
    private Lang() {}
}
