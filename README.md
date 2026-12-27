# DeX Browser Switcher

Android app that acts as the default HTTP/HTTPS browser and forwards links to a selected browser:
- Normal phone mode -> browser selected in "일반 모드 브라우저 선택"
- Samsung DeX mode -> browser selected in "DeX 모드 브라우저 선택"

## Important
Android does not let an ordinary third-party app silently replace the system's default browser whenever DeX connects. Instead, set this app as the system default browser once. This app then routes each incoming web link to the browser selected for the current mode.

## Build
Requirements:
- JDK 17
- Android SDK Platform 35
- Gradle 8.9

From the repository root:
```bash
gradle assembleDebug
```
APK output:
`app/build/outputs/apk/debug/app-debug.apk`

## Install and configure
1. Install the APK on the Samsung phone.
2. Open Android Settings -> Apps -> Choose default apps -> Browser app.
3. Select **DeX Browser Switcher** as the default browser.
4. Open this app.
5. Select the desired browser for normal mode (e.g. Naver Whale).
6. Select the desired browser for DeX mode (e.g. Island Browser).
7. Open a web link from another app to test the routing.

Browser packages are discovered dynamically from installed apps; the app does not hard-code the package IDs of Whale or Island Browser.

## DeX detection
The app first checks Samsung's `semDesktopModeEnabled` configuration fields documented by Samsung. It then falls back to Android desk UI mode plus 160 dpi. Firmware differences may affect detection, so verify on the target phone.

## Project
- `app/src/main/AndroidManifest.xml`: registers the app as an HTTP/HTTPS browser handler.
- `MainActivity.kt`: browser selection, link routing, and DeX detection.
