# Security notes

- Treat any Gemini or Tripo key ever embedded in an APK or Git history as compromised. Revoke it at the provider console and rotate it.
- Never put provider API keys in Android resources, BuildConfig, Gradle properties committed to source control, Remote Config, or APK assets.
- `TRIPO_API_KEY` belongs in Firebase Secret Manager and is only bound to Cloud Functions.
- Keep App Check enforcement enabled for callable Functions and Firebase Storage. Release builds use Play Integrity; Debug builds use the Debug provider and must never be distributed.
- Firestore task, asset, export, quota and system documents are server-write-only. Storage generated assets are Admin SDK write-only.
- The Cloud Function creates a short-lived signed URL for the uploaded reference image. Grant the Cloud Functions runtime service account the permissions needed to sign Cloud Storage URLs (including `iam.serviceAccounts.signBlob` / Service Account Token Creator on itself where required by your project).
- Never commit `google-services.json`, upload keystores, signing passwords, APKs, AABs, Firebase debug tokens, or provider credentials.
- Use Firebase Authentication account linking before production launch. Anonymous identities can be lost when app data is cleared or the app is reinstalled.
- Configure billing budgets for Google Cloud and separate spending limits/alerts for the 3D provider.
