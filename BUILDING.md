# Build and install

Open the project root in Android Studio. Use JDK 17 for Gradle. The pinned versions are Gradle 8.13, Android Gradle Plugin 8.13.2, Kotlin 2.2.21 and KSP 2.3.4. The version catalog is in `gradle/libs.versions.toml`. Install Android SDK Platform 36, Build Tools 35.0.0 and Platform Tools in SDK Manager. Use an Android Studio version that supports AGP 8.13.

## Windows 11

Use the following PowerShell commands for a new checkout. If the directory already contains a checkout, open that checkout and preserve local edits. An existing SDK may be on another drive. Let Android Studio write the untracked `local.properties` file or point `ANDROID_HOME` to the existing SDK.

```powershell
git clone https://github.com/AnonAmit/TempShot.git D:\Projects\TempShot
Set-Location D:\Projects\TempShot
$env:GRADLE_USER_HOME = "$PWD\.local\gradle-home"
$env:ANDROID_USER_HOME = "$PWD\.local\android-home"
java -version
.\gradlew.bat --version
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
adb devices -l
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n dev.tempshot/.MainActivity
```

The debug APK is `D:\Projects\TempShot\app\build\outputs\apk\debug\app-debug.apk`. On Linux or macOS use `./gradlew` with the same tasks. The first build needs network access to Gradle, Google Maven and Maven Central. Robolectric also downloads Android runtime jars. The installed app does not need network access.

For direct installation, transfer the APK to the phone, open it in Files, permit installation from that source when prompted, then revoke that permission if desired. For ADB, enable USB debugging and authorize the development machine. Use `adb -s SERIAL` when multiple devices are connected.

**Protect existing screenshots.** A debug build uses a machine-specific key. Android rejects an update signed with a different key. Export any private images you need before uninstalling, clearing data or switching signing keys. Never use an untrusted key to sign a production build.

## Release

```powershell
.\gradlew.bat :app:lintDebug :app:testDebugUnitTest :app:assembleRelease :app:bundleRelease
```

Release enables R8 code shrinking, optimization and resource shrinking. No signing secret is committed. The default release APK is unsigned. Use **Build → Generate Signed Bundle / APK** in Android Studio, select the release variant and use your own securely backed-up upload key. Verify the signed output with the SDK’s `apksigner verify --verbose --print-certs`. For Play App Signing use the signed AAB. Archive the mapping file in `app/build/outputs/mapping/release` with each published version.

Before publishing, confirm the application ID `dev.tempshot`, version code, store target-SDK policy, data safety disclosure and signing identity. Repeat the device matrix in [TESTING.md](TESTING.md) on the signed build. The debug APK is for testing.
