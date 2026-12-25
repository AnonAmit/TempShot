# TempShot

**Not every screenshot needs to stay forever.**

TempShot keeps private copies of screenshots on Android 10 and newer. Choose a timer for each import, or keep the copy until you delete it. No account, cloud service, root access or broad photo permission is required.

## Try it

1. Take a screenshot using Android’s normal controls. In the preview or gallery, tap **Share → TempShot**. Alternatively, tap **Import screenshot** and choose photos, files or a folder.
2. Select **Temporary** or **Permanent**. Choose 1 hour, 24 hours, 7 days, 30 days, or a custom interval from 1 minute to 365 days. Optionally remember the choice.
3. Check the private copy before removing the original in your gallery. **Importing a screenshot leaves Android’s original in place.** TempShot cannot intercept or replace the screenshot preview.
4. Tap a card to zoom, share, change the deadline, switch modes, export, or delete. **Export** writes a separate copy to `Pictures/Screenshots`. It does not change the timer.

| Copy | Lifetime |
| --- | --- |
| Original | Controlled by the source app. On supported MediaStore items Android can confirm a separate removal request. |
| Temporary | Private until cleanup runs at or after expiry. Android schedules background work inexactly. |
| Permanent | Private until manually removed, app storage is cleared or TempShot is uninstalled. |
| Export or recipient’s copy | Independent of TempShot. The gallery or recipient can keep or sync it. |

The photo picker uses AndroidX’s document fallback when the Android picker is unavailable. Choose up to 50 files at a time. Folder selection lists one level, with 50 images per page. TempShot checks the image bytes and accepts static PNG, JPEG and WebP up to 64 MiB, 100 megapixels and 65,535 pixels on either axis. Identical bytes reuse the existing copy and preserve its mode. Search by name and sort by size, name, import time or expiration.

**Settings → Background cleanup** controls background work. Foreground checks still run when the app resumes. **Run cleanup** also checks for expired files and repairs missing thumbnails. If the phone is off, force-stopped or conserving power, an expired copy can be visible until a later check. Optional summaries show counts and freed space.

## Build and review

- [Build, sign and install on Windows](BUILDING.md)
- [Storage, scheduling and Android integration](ARCHITECTURE.md)
- [Privacy and permissions](PRIVACY.md)
- [Tests and verification limits](TESTING.md)

This repository contains a single Android Studio application module. The Gradle wrapper is included. Generated APKs, local SDKs, device data and signing keys stay out of Git.
