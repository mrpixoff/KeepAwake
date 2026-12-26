<div align="center">
  <img src="docs/icon.png" width="96" height="96" alt="KeepAwake icon">
  <h1>KeepAwake</h1>
  <p>Утилита для Android, которая не даёт экрану погаснуть, пока вы не выключите режим или не сработает таймер.<br>
  <sub>An Android utility that keeps the screen on until you turn it off or the timer fires.</sub></p>

  <p>
    <img src="https://img.shields.io/badge/version-v1.0.0-blue?style=flat-square" alt="Version v1.0.0">
    <img src="https://img.shields.io/badge/platform-Android%207.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 7.0+">
    <img src="https://img.shields.io/badge/license-MIT-blue?style=flat-square" alt="License MIT">
  </p>

  <table>
    <tr>
      <td align="center"><img src="docs/screenshots/main-light.png" width="220" alt="KeepAwake light theme"><br><sub>Light</sub></td>
      <td align="center"><img src="docs/screenshots/main-dark.png" width="220" alt="KeepAwake dark theme"><br><sub>Dark</sub></td>
    </tr>
  </table>
</div>

> **v1.0.0.** 152 юнит-теста; на разных OEM-прошивках поведение может отличаться.<br>
> **v1.0.0.** 152 unit tests; behavior may vary across OEM firmware.

---

## Возможности

- **Экран не гаснет.** Приложение выставляет `SCREEN_OFF_TIMEOUT` в `Int.MAX_VALUE` и дополнительно держит `PowerManager.WakeLock`. Это страховка для агрессивных прошивок — Realme UI, ColorOS, One UI, HyperOS/MIUI — которые зажимают или сбрасывают большой системный таймаут.
- **Таймер и восстановление после выгрузки.** Режим работает бесконечно или выключается через 15 / 30 / 60 минут. Остаток считается по `SystemClock.elapsedRealtime()`, поэтому перевод часов и смена часового пояса его не сдвигают. На дедлайн ставится резервный `AlarmManager` → `TimerExpiredReceiver`: даже если система выгрузит процесс, исходный `SCREEN_OFF_TIMEOUT` вернётся. Без разрешения `SCHEDULE_EXACT_ALARM` на Android 12+ будильник работает как неточный (inexact, best-effort), поэтому срабатывание возможно с небольшой задержкой.
- **Плитка в Quick Settings.** Включение и выключение из шторки. Поддерживаются Android 14–16 и актуальный `PendingIntent` API.
- **Material 3.** Светлая и тёмная темы, Dynamic Colors на Android 12+.
- **Без сети.** Нет интернета, аналитики и рекламы.

## Features

- **Keeps the screen on.** Sets `SCREEN_OFF_TIMEOUT` to `Int.MAX_VALUE` and also holds a `PowerManager.WakeLock`. The wake lock is a safety net for aggressive skins such as Realme UI, ColorOS, One UI, and HyperOS/MIUI, which may clamp or reset large system timeouts.
- **Timer and process-death recovery.** Runs indefinitely or turns off after 15 / 30 / 60 minutes. Remaining time uses `SystemClock.elapsedRealtime()`, so clock or time-zone changes do not move the deadline. A backup `AlarmManager` alarm targets `TimerExpiredReceiver`; if Android kills the process, the original `SCREEN_OFF_TIMEOUT` is still restored. Without `SCHEDULE_EXACT_ALARM` on Android 12+, the alarm is inexact (best-effort) and may fire slightly late.
- **Quick Settings tile.** Toggle the mode from the shade. Supports Android 14–16 with the current `PendingIntent` API.
- **Material 3.** Light and dark themes, Dynamic Colors on Android 12+.
- **No network.** No internet access, analytics, or ads.

---

## Разрешения

| Разрешение | Зачем нужно |
|---|---|
| `WRITE_SETTINGS` | Меняет системный `SCREEN_OFF_TIMEOUT`, пока включён режим. Выдаётся вручную в настройках Android. |
| `POST_NOTIFICATIONS` | На Android 13+ показывает уведомление foreground-сервиса со статусом и кнопкой «Выключить». |

Также используются `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` и разрешения foreground-сервиса. Разрешение `INTERNET` приложение не запрашивает.

## Permissions

| Permission | Why it is needed |
|---|---|
| `WRITE_SETTINGS` | Modifies `SCREEN_OFF_TIMEOUT` while the mode is active. Granted manually in Android settings. |
| `POST_NOTIFICATIONS` | On Android 13+, shows the foreground-service notification with the current status and a "Turn off" action. |

The app also uses `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, and foreground-service permissions. It does not request `INTERNET`.

---

## Установка

1. Скачайте `KeepAwake-v1.0.0.apk` в разделе [Releases](../../releases).
2. Разрешите установку из неизвестного источника, если Android попросит.
3. Установите APK. Нужен Android 7.0 / API 24 или новее.
4. Запустите KeepAwake и выдайте разрешение **«Изменение системных настроек»** (`WRITE_SETTINGS`).
5. На Android 13+ разрешите уведомления.
6. При желании добавьте плитку **KeepAwake** в быстрые настройки.

Сборка подписана developer-ключом. Play Protect может показать стандартное предупреждение для sideload-APK.

## Installation

1. Download `KeepAwake-v1.0.0.apk` from [Releases](../../releases).
2. Allow installation from unknown sources if Android prompts.
3. Install the APK. Android 7.0 / API 24 or newer is required.
4. Launch KeepAwake and grant **Modify system settings** (`WRITE_SETTINGS`).
5. On Android 13+, allow notifications.
6. Optionally add the **KeepAwake** tile to Quick Settings.

The build is signed with a developer key. Play Protect may show a generic warning for sideloaded APKs.

---

## Лицензия / License

MIT — see [LICENSE](LICENSE).
