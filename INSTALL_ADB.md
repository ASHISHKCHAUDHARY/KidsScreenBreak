# Install KidsScreenBreak on a Sony Android TV

Debug-signed APK for ADB sideloading. Default parent PIN: **1234**. Change this PIN in Settings after install.

Replace `TV_IP` with the television’s LAN address. On many Sony sets, enable developer options from **Settings → Device Preferences → About**, then turn on **USB debugging** / **Network debugging**. Some models listen on port `5555`.

## 1. Connect

USB:

```bash
adb devices
```

Network (Sony Android TV):

```bash
adb connect TV_IP:5555
adb devices
```

## 2. Install the APK

From this repository after `./gradlew assembleDebug`:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or install the APK from the GitHub Releases page:

```bash
adb install -r kidsscreenbreak.apk
```

Launch once so the monitor service starts:

```bash
adb shell am start -n com.ashish.kidsscreenbreak/.ui.MainActivity
```

## 3. Grant Overlay (display over other apps)

Required for the corner warnings, full-screen eye-break lock, and parent PIN gate.

```bash
adb shell appops set com.ashish.kidsscreenbreak SYSTEM_ALERT_WINDOW allow
adb shell appops get com.ashish.kidsscreenbreak SYSTEM_ALERT_WINDOW
```

If the TV UI still shows Overlay as OFF:

```bash
adb shell am start -a android.settings.action.MANAGE_OVERLAY_PERMISSION -d package:com.ashish.kidsscreenbreak
```

Then enable **KidsScreenBreak** with the remote.

## 4. Grant Accessibility Service

Required for per-app watch tracking and for gating Settings / Package Installer / Play Store.

```bash
adb shell settings put secure enabled_accessibility_services com.ashish.kidsscreenbreak/com.ashish.kidsscreenbreak.service.EyeBreakAccessibilityService
adb shell settings put secure accessibility_enabled 1
```

If another accessibility service is already enabled, append KidsScreenBreak instead of replacing the list:

```bash
CURRENT=$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')
adb shell settings put secure enabled_accessibility_services "${CURRENT}:com.ashish.kidsscreenbreak/com.ashish.kidsscreenbreak.service.EyeBreakAccessibilityService"
adb shell settings put secure accessibility_enabled 1
```

Confirm:

```bash
adb shell settings get secure enabled_accessibility_services
```

On some Sony firmware you must also open **Settings → Device Preferences → Accessibility → KidsScreenBreak** and turn the service on with the remote.

## 5. Grant Usage Access

Shown under **Settings → Permissions Status**. Per-app timing uses Accessibility; Usage Access is still requested so the status can be verified.

```bash
adb shell appops set com.ashish.kidsscreenbreak GET_USAGE_STATS allow
adb shell appops get com.ashish.kidsscreenbreak GET_USAGE_STATS
```

UI fallback:

```bash
adb shell am start -a android.settings.USAGE_ACCESS_SETTINGS
```

## 6. Activate Device Admin

Blocks casual uninstall while Kids Mode is in use. Activate only after the APK is installed.

```bash
adb shell dpm set-active-admin --user 0 com.ashish.kidsscreenbreak/.admin.AdminReceiver
```

If that command is rejected on the TV build:

```bash
adb shell am start -a android.app.action.ADD_DEVICE_ADMIN --ez android.app.extra.DEVICE_ADMIN com.ashish.kidsscreenbreak/.admin.AdminReceiver
```

Or open KidsScreenBreak → **Settings** (PIN `1234`) → **Device Admin: OFF** and confirm **Activate**.

To remove admin later (needed before uninstall):

```bash
adb shell dpm remove-active-admin com.ashish.kidsscreenbreak/.admin.AdminReceiver
adb uninstall com.ashish.kidsscreenbreak
```

## 7. Verify enforcement

1. Open KidsScreenBreak. The Home screen stays clean when Overlay, Accessibility, and Usage Access are **ON**. If any of those three is **OFF**, a warning banner appears.
2. Open **Settings** (PIN `1234`) and confirm Overlay, Accessibility, Usage Access, and Device Admin under **Permissions Status**.
3. In **Settings** → **Test Lock (15 sec)**. The full-screen **Eye Break Time** lock should appear, pause media, and dismiss after 15 seconds.
4. Optional: **Parents Watching — Pause for Today** with PIN `1234` stops enforcement until the next morning.
5. Optional phone alerts: **Settings → Phone Alerts (ntfy)** → **Generate Private Topic**, subscribe to that topic in the ntfy phone app, then **Send Test Alert**.

## Useful checks

```bash
adb shell dumpsys package com.ashish.kidsscreenbreak | grep -E "versionName|enabled"
adb shell dumpsys devicepolicy | grep -i kidsscreenbreak
adb logcat -s KidsScreenBreak MonitorService
```
