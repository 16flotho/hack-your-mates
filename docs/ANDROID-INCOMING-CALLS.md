# Android incoming call setup

The Android app uses Firebase Cloud Messaging to wake the app and Android Telecom to show incoming call notifications. The app fetches call details with its existing session; push messages contain only a call ID. Calls expire after 60 seconds. Foreground polling remains available when push is not configured.

1. Create or use a Firebase project and register Android package `com.hackyourmates.app`. Put its `google-services.json` at `android/app/google-services.json` before building. The file is ignored by Git. Use a Google Play services-enabled device or emulator.
2. Set the backend secret `FCM_SERVICE_ACCOUNT` to the compact JSON for a service account authorized to send Firebase Cloud Messaging messages for that project. Keep the private key out of Git and logs. For local development, add it to the ignored `backend/.dev.vars` file; for production, supply it through the Worker's secret configuration.
3. Apply `backend/migrations/0003_push_devices.sql` to the target D1 database before deploying the updated backend. Build and install the configured Android app, then open it while signed in so it registers the device token.
4. Check that incoming-call notifications and full-screen intents are allowed in the device's app settings. Android can display a heads-up notification instead of launching a full-screen screen depending on device state and settings. Force-stopping the app prevents normal background delivery until it is opened again.

For a smoke test, send a voice exercise to the signed-in recipient while their app is backgrounded, answer or decline it, and check the result. Repeat with the app process stopped, the screen locked, and the recipient signed out. Do not use the production demo reset endpoint for testing.
