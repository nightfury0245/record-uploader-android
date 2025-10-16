# Audio Directory Upload POC

This proof-of-concept pairs a background Android uploader with a lightweight FastAPI receiver. The Android app periodically scans a user-selected directory for new audio files and streams them to the backend using WorkManager with exponential backoff and reboot resilience.

```
+-----------------+      HTTP multipart        +-----------------------+
| Android Worker  | -------------------------> | FastAPI /upload       |
| - SAF folder     |                           | - Streams to disk      |
| - Dedup cache    | <------------------------- | - Returns status JSON  |
| - Exponential backoff                         +-----------------------+
```

## Android app
- Open the project in Android Studio (Gradle Kotlin DSL; minSdk 26, targetSdk 34).
- First launch opens a Storage Access Framework folder picker; the chosen `treeUri` is stored in shared preferences.
- The periodic worker (`DirScanUploadWorker`) scans the folder (non-recursive) for audio MIME types or `.mp3`/`.wav` files, deduplicates via filename/size/mtime, and streams new files with OkHttp.
- Exponential backoff is configured (Base 30s) and the periodic work is re-scheduled on boot via `BootReceiver`.
- To change the upload endpoint, edit `DirScanUploadWorker.BACKEND_UPLOAD_URL` (`app/src/main/java/com/example/uploader/DirScanUploadWorker.kt`) and point it at your server (use `http://10.0.2.2:8080/upload` for the Android emulator).
- Build/debug as usual: `./gradlew assembleDebug` or Android Studio's Build actions.

## FastAPI backend
```
cd server
python -m venv .venv
# Windows
.venv\Scripts\activate
# macOS/Linux
source .venv/bin/activate
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8080
```
- Uploaded files are stored in `server/uploads/<timestamp>_<originalName>`.
- The backend intentionally skips authentication and complex validation for clarity.

## Test plan
1. Launch the Android app, pick a directory containing `.mp3` or `.wav` files.
2. Watch `logcat` for `ScanStart`, `Uploading:<filename>`, and `Uploaded:<filename>` messages.
3. Toggle airplane mode to break connectivity and confirm `Retry:<reason>` log entries respect exponential backoff.
4. Reboot the device/emulator; after boot completes, confirm the periodic worker runs again without opening the app.
5. Verify the uploaded files exist under `server/uploads/` on the FastAPI machine.

## Known limitations
- No authentication, encryption, or presigned URLs.
- Upload scope is non-recursive; only the top-level of the picked folder is scanned.
- Deduplication uses filename/size/mtime rather than strong hashes.
- No Room database or UI diagnostics; state lives in shared preferences.
- Large uploads do not currently use a ForegroundService.

## Next steps
1. Swap the dedup cache to Room with SHA-256 fingerprints.
2. Move uploads to presigned PUT URLs or authenticated APIs.
3. Add an audio processing/post-upload pipeline.
4. Provide a ForegroundService path for very large files.
5. Surface worker status in the UI for troubleshooting.
