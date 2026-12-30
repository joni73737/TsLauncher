# Ts launcher

Лаунчер для Android TV и приставок (в том числе SberBox). Без сторонних библиотек: только Android SDK.

## Что умеет

- Часы, погода онлайн (Open-Meteo, без ключа), несколько городов (добавляются поиском, OK переключает).
- Виджет очистки: показывает занятую память и останавливает фоновые приложения.
- Избранное отдельным рядом (долгое нажатие OK на приложении).
- Сетка всех приложений, 5 в ряд (`GRID_COLUMNS` в `MainActivity.java`).
- Кнопки Wi-Fi, Bluetooth и Настройки в правом верхнем углу.
- Три темы: тёмная, светлая, прозрачная. Выбираются в настройках.
- Пульт: стрелки, OK, Назад, Домой. Кнопка Меню или Настройки открывает настройки лаунчера.

## Ограничения Android

- Очистка останавливает только фоновые процессы пользовательских приложений. Системные приложения не трогаются. Кэш чужих приложений очистить нельзя без системных прав.
- Прозрачная тема показывает обои только если прошивка их поддерживает.

## Как собрать

1. Установите Android Studio (Koala или новее) и откройте папку `TsLauncher`.
2. Дождитесь синхронизации Gradle. Android Studio сама создаст wrapper.
3. Build → Build Bundle(s) / APK(s) → Build APK(s).
4. Готовый файл: `app/build/outputs/apk/debug/app-debug.apk`.

## Как установить на приставку

1. На приставке включите режим разработчика и отладку по сети (ADB). Путь в настройках зависит от прошивки.
2. С компьютера: `adb connect <IP приставки>:5555`, затем `adb install -r app-debug.apk`.
3. Или скопируйте APK на флешку и установите через файловый менеджер приставки (нужно разрешить установку из неизвестных источников).

## Сделать лаунчером по умолчанию

Нажмите кнопку Домой на пульте, выберите Ts launcher и отметьте «Всегда». Либо откройте Настройки → Приложения → Приложения по умолчанию → Домашний экран.

## Минимальная версия Android

Android 12 (API 31). Приложение не использует Google-сервисы, поэтому работает и без Google Play.


## TsLauncher 1.1.0 enhancements

- Modern featured hero panel on the home screen.
- Recently launched apps (up to 8, showing 5).
- Live app search and simple app category filters.
- D-pad inactivity screensaver after 2 minutes; any remote key dismisses it.
- Export settings backup to a user-selected JSON file.
- Default weather city set to Dushanbe for fresh installs.
- Keeps the Android framework-only implementation and Android 12+ compatibility (tested target: Android 13).

Note: the backup currently exports settings; automatic restore/import is not included yet. The screensaver is a lightweight built-in gradient screen, not a downloaded 4K video.
