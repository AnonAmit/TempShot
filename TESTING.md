# Testing TempShot

Use a clean, disposable emulator or test profile. The platform tests create a temporary gallery fixture and remove only the URIs they create. Do not clear or uninstall a real library to prepare a test.

```powershell
Set-Location D:\Projects\TempShot
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
adb devices -l
.\gradlew.bat :app:connectedDebugAndroidTest
```

The first command includes Kotlin/JUnit, real files, Robolectric, Room, native Android image codecs, WorkManager and Compose. The connected suite opens the app, delivers an Android share intent, saves through Compose and verifies the scheduled WorkManager deadline. It also exercises MediaStore, FileProvider, intent resolution and permissions on Android. JVM tests use a controlled content provider for error injection. Picker contract tests check the request and selected URI handling. They cannot validate every OEM’s interactive picker or screenshot preview.

Find local results in `app/build/reports/tests/testDebugUnitTest/index.html`, rendered Compose test images in `app/build/reports/screenshots/`, device results in `app/build/reports/androidTests/connected/` and static checks in `app/build/reports/lint-results-debug.html`.

## Device matrix for release review

- Android 10 (API 29) covers scoped MediaStore writes and the document fallback. Direct original removal must be absent.
- Android 11–12 cover the MediaStore delete request and picker backport where installed. Try grant revocation and cancellation.
- Android 13–14 cover system picker availability, opt-in notification permission, denial and per-channel settings.
- Android 15–16 cover edge-to-edge, gesture and three-button navigation, large screens and current background limits.

## Manual scenarios

1. From an empty library, cancel every picker. Share a PNG directly from the native screenshot preview. Save for one minute. Confirm the original still opens in the gallery.
2. Reimport identical bytes with a different name and mode. Check the existing deadline is unchanged. Import a JPEG, WebP, truncated image and a folder with subdirectories. Confirm only selected valid files are saved.
3. Switch to airplane mode. Zoom and pan a long image, export one temporary copy and share another. Check the recipients receive a read-only URI and the exports survive expiry.
4. Change a timer, promote a temporary copy, then reboot. Compare the permanent copy and an overdue temporary copy. Inexact WorkManager checks may need time. Resume the app to force reconciliation. Change time zones and adjust the wall clock within the same boot.
5. Turn background cleanup off. Wait through a deadline in the foreground. Verify the expired state, then use Run cleanup. Check that originals and permanent copies remain intact.
6. Cancel a private delete and an original removal request separately. Confirm no changes. Approve each on separate disposable fixtures. Ensure Android’s original-removal prompt appears only when the URI is supported and still readable.
7. Test small windows, tablet landscape, large text, dark mode, TalkBack, process recreation and low space. Interrupt a large batch and verify that the next resume repairs incomplete publication.
