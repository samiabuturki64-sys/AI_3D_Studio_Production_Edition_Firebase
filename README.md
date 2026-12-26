# AI 3D Studio — Production Edition (Firebase + Tripo)

This repository is an Android + Firebase implementation foundation for real 3D asset generation. The Android app does **not** contain a Tripo API key or Gemini API key. Provider credentials are stored as Firebase Secret Manager secrets and used only by Cloud Functions.

## What is implemented

- Text-to-3D and image-to-3D through Tripo API v3 asynchronous tasks.
- Firebase Authentication (anonymous session bootstrap in this edition), App Check enforcement on callable functions, and per-user task ownership.
- Firebase Cloud Storage for generated GLB files and temporary input images.
- Firestore task, asset, quota reservation, and export metadata.
- Daily internal usage units, active-task caps, provider-credit recording, and admin-only usage summary.
- Cloud-side model conversion tasks for GLTF and FBX; Android share sheet for GLB / converted exports.
- Actual GLB preview with Google's `<model-viewer>` inside WebView. Local models are served through AndroidX WebViewAssetLoader from app-private storage.
- Room migrations for model paths and cloud asset IDs.
- Firebase Security Rules that prevent clients from writing task, asset, quota, or system records.

## Architecture

```text
Android (Kotlin / Compose)
  ├─ Firebase Auth
  ├─ Firebase App Check
  ├─ Firebase Storage (temporary reference image upload)
  └─ Firebase Callable Functions
       ├─ createModelTask
       ├─ getModelTask
       ├─ createExportTask
       ├─ getExportTask
       ├─ getUsageSummary
       └─ getAdminUsage (admin custom claim only)
              |
              ├─ Firestore (ownership, tasks, quota, usage ledger)
              ├─ Cloud Storage (private generated GLB / exports)
              └─ Tripo API v3 (secret kept in Secret Manager)
```

Gemini is not used as a 3D mesh generator. Firebase AI Logic remains available for optional image analysis/prompt refinement. Tripo produces the actual geometry and textures; generation is asynchronous and returns a provider task ID before the model is ready.

## Firebase project setup

1. Create a Firebase project and register the Android app using the current `applicationId` in `app/build.gradle.kts` (`com.aistudio.studio`). Changing this ID requires registering a new Android app in Firebase.
2. Enable **Authentication → Sign-in method → Anonymous** for this starter. Before a public commercial release, add Google/email sign-in and account linking so users can recover accounts across devices.
3. Enable **Cloud Firestore**, **Cloud Storage**, **Cloud Functions**, and **App Check**.
4. Add your private `google-services.json` to `app/google-services.json`. It is ignored by Git and must not be committed.
5. In App Check, register the Android app and configure Play Integrity for production. For local debug builds, use the Debug provider and register the generated debug token in Firebase Console. Never ship a debug token or debug provider in release.
6. In App Check, enable enforcement for Cloud Functions and Cloud Storage after validating both Debug and Play Integrity clients. Firebase AI Logic has its own App Check integration; keep it enabled.\n7. Use the Blaze plan for deployed Cloud Functions / Storage and set budget alerts in Google Cloud Billing before enabling public generation.

## Deploy the cloud backend

From the repository root:

```bash
npm --prefix functions install
npm --prefix functions run build
firebase login
firebase use YOUR_FIREBASE_PROJECT_ID
firebase functions:secrets:set TRIPO_API_KEY
firebase deploy --only functions,firestore:rules,firestore:indexes,storage
```

When prompted for `TRIPO_API_KEY`, paste the key from the Tripo developer console. Do not put it in `.env`, Kotlin, Gradle, `BuildConfig`, or source control. The function parameter `TRIPO_MODEL` defaults to `v3.1-20260211`; update it through the Firebase Functions parameter configuration if you deliberately select a different Tripo model supported by your account.

Cloud Functions are deployed in `europe-west1`. The app uses the same region for callable Functions. The default Storage bucket is used; choose the Firestore and Storage locations deliberately when creating the project because locations are not freely changeable later.

## Quotas and cost controls

The starter defaults are intentionally conservative:

- Daily limit: **5 internal usage units per user**.
- Text-to-3D consumes **1 internal unit**.
- Image-to-3D consumes **2 internal units**.
- At most **2 active generation/export tasks** per user.
- A scheduled cleanup marks abandoned tasks failed after two hours and releases reservations.
- Provider-reported `credits_consumed` is recorded when the Tripo response includes it.

Internal usage units are product quota units, **not USD and not Tripo credits**. Set the authoritative values in Firestore document `system/config` (server-only), for example:

```json
{
  "dailyUnitLimit": 5,
  "maxActiveTasks": 2
}
```

To report admin usage, assign the Firebase Auth custom claim `admin: true` to a trusted UID using a trusted Admin SDK environment. Never allow a client to set its own custom claims. The `getAdminUsage` callable reports task totals and provider credits for the last 30 days. Configure separate Google Cloud Billing budgets and Tripo account spending controls; Firebase quotas alone cannot cap the provider's external invoice.

## Model exports and engine handoff

- **GLB** is the primary stored/downloaded format and contains the mesh and embedded materials/textures.
- **glTF** and **FBX** conversion tasks are sent through Tripo's model conversion API. Validate converted files and companion texture files with your target engine before production publishing; a `.gltf` JSON may reference external texture/buffer files depending on provider output.
- **Godot 4**: copy the GLB into `res://Assets/Models/`, let the editor import it, then instantiate the imported scene (`PackedScene`) or use `GLTFDocument` / `GLTFState` for runtime loading. Keep texture files alongside `.gltf` exports.
- **Unity**: import GLB/glTF using a maintained glTF importer such as glTFast, or convert to FBX for a conventional asset pipeline. Verify material shader mappings and scale in the target render pipeline.
- **Unity/Godot starter handoff notes** are in `engine-templates/`.

## Build Android

Open the project in Android Studio, allow Gradle sync, and provide your own `google-services.json`.

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

For release, supply signing credentials through environment variables:

```text
KEYSTORE_PATH=/secure/path/upload.jks
STORE_PASSWORD=...
KEY_ALIAS=upload
KEY_PASSWORD=...
```

Never commit the upload keystore or passwords. This repository intentionally does not contain an APK, AAB, keystore, API key, or Firebase config.

## Important release gates

This is an implementation foundation, not a certified production release. Before publishing:
- Build and run on a physical Android device with Play Integrity App Check enabled.
- Add permanent sign-in and account linking; anonymous sign-in is a starter identity only.
- Verify Tripo account balance, current model identifier, actual provider credit costs, output retention, and conversion package behavior.
- Test GLB, GLTF and FBX imports in the supported Godot / Unity versions.
- Add billing alerts, abuse monitoring, App Check metrics, rate-limit alerts, privacy policy, terms, AI disclosure, and user deletion/export workflows.
- Confirm the generated asset license and commercial-use rights against the current provider plan and terms.
- Review Firebase Storage lifecycle / retention policies and user data deletion requirements.
- Run `lint`, unit tests, instrumented tests, and release minification on CI.

## Provider API reference

The Tripo API is asynchronous: create a generation task, poll its task ID, then download `output.model_url` before the provider's retention window expires. The cloud backend copies the result into the user's Firebase Storage path to retain it beyond the provider's temporary URL.
