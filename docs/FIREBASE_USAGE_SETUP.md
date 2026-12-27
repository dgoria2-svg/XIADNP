# Firebase account-based trial usage

The Android app uses Firebase Authentication with Google Sign-In and Cloud
Firestore directly. It does not require Cloud Functions or the Blaze plan.

## Firebase Console

1. In project `precaldnp`, enable Google under **Authentication > Sign-in method**.
2. Create the default Firestore database.
3. Register the production and `.uitest` Android app signing fingerprints in
   Firebase. Keep the existing release and debug Firebase app configurations.
4. Deploy the repository's Firestore rules:

   ```sh
   firebase deploy --only firestore:rules --project precaldnp
   ```

5. Add the Firebase project's Web OAuth client ID to the local root
   `local.properties` file (which is ignored by Git):

   ```properties
   firebaseWebClientId=YOUR_WEB_CLIENT_ID.apps.googleusercontent.com
   ```

   The same value can be supplied as a Gradle property or through the
   `FIREBASE_WEB_CLIENT_ID` environment variable in CI.

## Behavior and limits

- Google Sign-In is required before either measurement flow starts.
- Firestore stores only per-account Precal/DNP counts and SHA-256 evidence IDs;
  no patient images or measurement data are uploaded.
- Firestore rules allow an account's free counter to increase only up to five
  for each measurement type. The transaction and evidence ID make retries of
  the same result idempotent; the counts are shared across devices signed
  into the same account.
- Google Play purchases are still queried and granted by the app on-device.
  Without a server, purchase tokens cannot be verified by the Google Play
  Developer API, so this is less resistant to a modified client than server
  verification.
- The Firebase project must disclose Google sign-in and account-based usage
  counters in its privacy policy and Play Data safety declaration.
