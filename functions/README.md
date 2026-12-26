# Cloud Functions deployment notes

- Runtime: Node.js 20
- Region: `europe-west1`
- App Check is mandatory on all callable entry points.
- Secret: `TRIPO_API_KEY` (Firebase Secret Manager).
- Model parameter default: `v3.1-20260211`.
- Internal quota defaults are in code and can be overridden by the server-only Firestore document `system/config`.

Do not deploy with a production Tripo key until the Firebase project, billing alerts, App Check and Storage rules have been verified.
