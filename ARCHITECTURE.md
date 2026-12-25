# TempShot architecture

The application has one Gradle module. Its AndroidX dependencies are pinned in the version catalog. Packages separate platform contracts, persistence, domain rules, scheduling and UI. `Services`, initialized by `TempShotApp`, is an application-scoped composition root shared by the activity and worker. The app uses one process and one repository writer.

## Request flow

1. `MainActivity` registers AndroidX activity result contracts for multiple photos, documents, one tree, notification permission and an optional Android deletion request. A single-top activity also handles image `ACTION_SEND` and `ACTION_SEND_MULTIPLE`. It accepts content URIs only, rejects its own sharing authority and treats provider labels as untrusted text.
2. `TempShotViewModel` exposes observable settings, a library, storage totals, time, progress and dialogs. One-off messages and system launches travel through a channel. Navigation Compose passes an ID to details. Screens receive metadata, while image loading uses the private files on an IO dispatcher. The UI never sends bitmaps through navigation, a saved state bundle or WorkManager.
3. The importer reads a bounded stream, hashes the bytes and checks the digest against a unique Room index. It validates dimensions and MIME with Android codecs and rejects partial decodes and animation. It writes a sampled JPEG thumbnail, leaving the original image bytes untouched. Thumbnails and full previews are decoded to bounded dimensions. No external image cache or network client is involved.
4. Conversion updates the type and all deadline fields in one row. Both kinds of copy live in private storage. The user can separately export either through MediaStore, without changing retention. With `IS_PENDING` set, exports remain hidden until the stream closes and publication succeeds. On failure the app removes its new pending row. Android handles eventual expiry of pending media left by process death.
5. FileProvider exposes only the managed subdirectory and grants read access to the selected URI. Private deletion and original removal use different actions. Only Android 11+ direct MediaStore image rows qualify for a deletion request. Both copies must still match the import digest. No document-provider delete operation is inferred from a picker grant.

## Files and Room

`files/managed/<uuid>.<ext>` holds the full copy, `files/previews/<uuid>.jpg` the preview, and `files/staging/` contains unpublished files. The user-visible label never supplies a path. Paths are checked against the UUID and format, including before unlink. Staging and published files share an internal volume for atomic rename.

| State | Meaning and recovery |
| --- | --- |
| No row, staging only | Incomplete input. Unreferenced staging files are safe to discard. |
| IMPORTING | The two streams have been synced and a row is committed. Finish any pending renames, verify the original length and regenerate a missing preview. Only an uncommitted import with neither original nor staging data is abandoned. |
| READY | Both files exist. Reconcile on resume and in scheduled checks. If the content is missing or the size has changed, drop the preview and mark the row missing. |
| MISSING | Keep metadata visible. An identical reimport can restore a missing file while retaining its mode. A user can remove the record. A due temporary record can be retired. |
| EXPIRING | A conditional database update has claimed a due temporary copy. After an interruption, retry both unlinks and then commit the metadata removal and aggregate counters in one transaction. Repeated unlinks are safe. |

A coroutine mutex serializes file publication, reads for export, conversion, manual deletion and reconciliation. An SQLite transaction cannot include a filesystem rename or unlink. The journal states bridge those operations. An expiry claim checks the ID, type, current state and all deadline components against the examined row. A second read guards the unlink. The final SQL deletion requires both TEMPORARY and EXPIRING. A damaged permanent row in that state is repaired. A successful claim ends the opportunity for conversion.

Cleanup removes unreferenced thumbnails and partial files. It attempts to reindex a recognizable, unclaimed full-size image as permanent. Unknown, invalid or duplicate full-size files are left alone if ownership cannot be established. Metadata loss never authorizes deleting an unknown original. Totals count successfully finalized expirations and bytes observed at unlink, so a crash after unlink can undercount reclaimed bytes. The stored usage is the sum of managed image and preview lengths, excluding app code, database overhead and gallery copies.

Schema 1 contains the indexed screenshot records. Schema 2 adds a singleton cleanup aggregate without individual deletion history. Both generated schemas are checked in. The upgrade uses an additive migration and no destructive fallback. DataStore handles preference updates independently.

## Deadlines and scheduling

Save times are UTC epoch milliseconds at import. A temporary deadline also stores elapsed realtime at expiry and the Android boot counter. Elapsed realtime includes deep sleep and is monotonic during a boot. Moving the wall clock during that boot does not move the relative deadline. A reconciliation rebases the UTC value after a clock change. After reboot, or if a reliable boot counter is unavailable, UTC is the fallback. A wrong device clock across a reboot can affect expiry. Time zones and daylight saving affect local display only.

WorkManager gets a unique one-time deadline and a daily recovery check while temporary entries exist and background cleanup is enabled. The worker chains the next deadline without cancelling itself. It retries failures and avoids immediate loops on failed file deletion. WorkManager persists jobs across boot. A boot or time-change broadcast queues a recalculation. Foreground checks run on resume even with background cleanup disabled. The UI computes remaining time independently and labels an overdue file as expired even while Android defers the worker. There is no exact alarm.

## Native screenshot integration

Android’s screenshot preview is owned by SystemUI. A regular application cannot replace the system save dialog, intercept all screenshots or turn another app’s screenshot into a private copy before the system writes it. Android’s screen-capture callback on newer releases reports captures of the observing activity and provides no image. Sharing from the preview is the shortest supported input path.

**MediaProjection evaluation.** This build omits live capture. A projection requires explicit consent, a visible media-projection foreground service and a notification. Modern Android also requires the matching service type and permission, a fresh consent token per session and a registered stop callback. A one-shot implementation would obtain consent, start foreground work, register the callback, create one virtual display backed by an ImageReader, copy one user-requested frame through the same bounded importer, then release all resources on completion, revocation, rotation or failure. Secure windows may be black. This would be a separate capture session and would add sensitive permissions without changing the system screenshot button.

**Future AOSP work.** In an OEM or custom SystemUI build, prototype a Temporary action next to Save and Share. Let SystemUI own the interaction and grant one read-only content URI to a user-selected handler. Keep the system copy until the handler acknowledges a durable import. Test cancellation, locked profiles, device policy, user switching and process death. If Android publishes an official retention or temporary-screenshot contract, adapt it at the activity boundary without changing the repository.
