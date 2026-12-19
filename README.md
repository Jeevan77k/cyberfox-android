# CyberFox — Android Floating Companion App (Kotlin)

A native Android Kotlin app that floats **CyberFox** over every app on your phone (`SYSTEM_ALERT_WINDOW`), reads screens and taps buttons via `AccessibilityService`, speaks in a cute tuned female voice, and syncs directly with your Windows CyberFox bot over local Wi-Fi!

## Option A: Build APK in the Cloud (No Android Studio Needed!)

1. Create a new **private** repository on GitHub (e.g. `cyberfox-android`).
2. Unzip `cyberfox_android_bot.zip` and upload all files inside `cyberfox_android_bot/` (including the `.github/workflows/build-apk.yml` folder) to that repo—or push with `git push`.
3. Open your repo's **Actions** tab on GitHub and wait ~2 minutes for **Build CyberFox Android APK** to turn green (you can also trigger it manually via **Run workflow**).
4. Click the completed run → scroll to **Artifacts** → download **`CyberFox-Android-APK`**, unzip `app-debug.apk` on your Android phone, and tap it to install!

## Option B: Build Locally with Android Studio

1. Open the unzipped `cyberfox_android_bot` folder in **Android Studio** on your Windows laptop.
2. Connect your phone via USB (with USB Debugging enabled) and click **Run (▶)**.

## Pairing with Your Windows Laptop

1. Make sure both devices are on the **same Wi-Fi**.
2. On Windows, right-click CyberFox's System Tray icon → **Phone Sync Address (Android)** to get your URL (e.g. `http://192.168.1.15:8765`).
3. Paste that URL into the Android app, grant **Floating Overlay** + **Accessibility** permissions, and tap **Launch Floating CyberFox**.
