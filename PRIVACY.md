# TempShot privacy

TempShot processes images on the device. It has no account system, network permission, analytics, advertising, crash upload or cloud backup. TempShot does not watch the screen or the gallery. External pickers, document providers, gallery backup services and receiving apps have their own privacy practices.

## Data kept

A private original-quality copy and a JPEG preview are kept under the app’s internal files directory. Room stores random IDs, display names, relative filenames, dimensions, file sizes, MIME types, timestamps, mode, a SHA-256 content digest for duplicate matching, origin and the source content URI when available. A URI can identify a source item. TempShot does not take a persistent folder grant. DataStore holds user preferences. Cleanup statistics contain totals and the last cleanup time, without item names or images.

Private means protected by Android’s app sandbox and the device’s storage security. There is no extra app password or separate app-level encryption. Anyone able to use the unlocked app can see the library. Backups and device transfer are excluded in the manifest and extraction rules. On Android 13 and later the app also suppresses its recents screenshot.

## Access

- The photo picker, Android document and tree selectors, and incoming shares grant access to selected content. AndroidX can fall back to a document picker.
- Sharing grants the selected recipient read access to one private image through a non-exported FileProvider. A recipient can make a separate copy.
- Export creates a public gallery copy, including the image’s embedded metadata. Other apps and system backups may access that copy.
- `POST_NOTIFICATIONS` is optional and requested on Android 13+ only for user-enabled cleanup summaries. The notification contains a count and byte total.
- WorkManager uses `WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED` for persistent work. A receiver also requests a check after a reboot or a clock adjustment. AndroidX’s app-specific signature permission protects internal receiver communication.
- No media-library, all-files, accessibility, camera, microphone, overlay, exact-alarm or screen-capture permission is needed.

## Deletion

Automatic expiry affects private temporary copies only. Deletion removes the managed file, thumbnail and record. File deletion is logical, with no guarantee of forensic erasure. Cleanup may run late. The original, exports and copies retained by recipients are independent. For directly addressed MediaStore images on Android 11+, an explicit action checks that the original and private copy still match before asking Android for confirmation. Unsupported or expired source grants require managing the original in the source app.

Deleting app data or uninstalling removes **all** private copies, including those marked permanent. Export important files first.
