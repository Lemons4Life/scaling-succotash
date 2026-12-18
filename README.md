# FaceCheck Offline (Android)

FaceCheck is a small Android app intended to be called by MacroDroid. It checks a supplied image for faces using the **bundled** Google ML Kit face-detection model.

- Detection runs on the Android device.
- No internet permission is declared.
- The model is bundled in the APK; it does not need to be downloaded at first use.
- The app sends a result broadcast to MacroDroid.

## Build the APK with GitHub Actions

The workflow is already included at:

`.github/workflows/android.yml`

1. Create a GitHub repository.
2. Upload **the contents of this ZIP** to the repository root. Make sure the `.github` folder is included.
3. Push/commit the files to the `main` branch.
4. Open the repository's **Actions** tab and select **Build FaceCheck Android APK**.
5. After a successful run, open the run and download the `FaceCheck-debug-apk` artifact.
6. Extract the artifact ZIP to get `app-debug.apk`.

The workflow runs on pushes to `main`/`master`, pull requests, and manual dispatch.

## MacroDroid integration

### 1. Start detection

Use MacroDroid's **Launch Activity** action to launch:

- Package: `com.facecheck.offline`
- Activity: `com.facecheck.offline.MainActivity`
- Action: `com.facecheck.offline.DETECT`

Add these String extras:

| Extra name | Value |
|---|---|
| `image_path` | Full path to the image MacroDroid saved |
| `request_id` | Optional unique value to match a result to a request |

Example path:

`/storage/emulated/0/Download/macro-photo.jpg`

You can pass `image_uri` instead of `image_path` when MacroDroid provides a readable `content://` URI.

### 2. Receive the result

Create another MacroDroid macro with an **Intent Received** trigger:

- Action: `com.facecheck.offline.RESULT`

Read these extras:

| Extra name | Type | Meaning |
|---|---|---|
| `face_detected` | Boolean | `true` when at least one face was detected |
| `face_count` | Integer | Number of faces found |
| `result` | String | `TRUE` or `FALSE` |
| `error` | String | Empty on success; otherwise describes the error |
| `request_id` | String | The request ID supplied when launching detection |

Branch using `face_detected` or `result`.

**Important:** Detection is asynchronous. Do not delete the photo immediately after launching the activity. Delete it after the result broadcast arrives, or retain a longer timeout as a fallback.

### 3. Storage access

When a raw shared-storage file path is supplied, Android may ask for storage-read permission the first time. Grant it so FaceCheck can read the picture. A `content://` URI must be passed with read access granted by the app that provides it.

## Intent example (ADB)

```bash
adb shell am start \
  -n com.facecheck.offline/.MainActivity \
  -a com.facecheck.offline.DETECT \
  --es image_path "/storage/emulated/0/Download/macro-photo.jpg" \
  --es request_id "test-001"
```

## Project configuration

- Android Gradle Plugin: 8.7.2
- Kotlin Gradle Plugin: 2.1.20
- Gradle: 8.9 (CI)
- Compile SDK: 35
- Minimum Android: 6.0 (API 23)
- ML Kit face detection: 16.1.7
- Java and Kotlin bytecode targets: 17

## Notes

This repository contains the source project and GitHub Actions workflow, not a prebuilt APK. The APK is produced by a successful GitHub Actions run.
