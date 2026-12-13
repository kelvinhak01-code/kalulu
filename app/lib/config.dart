/// Where the Kalulu backend is running.
///
/// - Android emulator talking to your computer: http://10.0.2.2:8080
/// - iPhone simulator / web / desktop:          http://localhost:8080
/// - Real phone on the same Wi-Fi:              http://YOUR-COMPUTER-IP:8080  (e.g. http://192.168.1.20:8080)
/// - Production:                                https://api.your-domain.com
///
/// You can also pass it when running:  flutter run --dart-define=API_URL=http://192.168.1.20:8080
class AppConfig {
  static const String apiBaseUrl = String.fromEnvironment('API_URL', defaultValue: 'http://10.0.2.2:8080');

  /// Phone push notifications (Firebase Cloud Messaging). Empty = push is off and the app
  /// falls back to checking for notifications every 20 seconds. Values come from the
  /// Firebase console (Project settings > Your apps). See README "Push notifications".
  static const String firebaseApiKey = String.fromEnvironment('FIREBASE_API_KEY');
  static const String firebaseProjectId = String.fromEnvironment('FIREBASE_PROJECT_ID');
  static const String firebaseSenderId = String.fromEnvironment('FIREBASE_SENDER_ID');
  static const String firebaseAndroidAppId = String.fromEnvironment('FIREBASE_ANDROID_APP_ID');
  static const String firebaseIosAppId = String.fromEnvironment('FIREBASE_IOS_APP_ID');

  /// Map starts here when we don't know the user's location (Cairo Road, Lusaka).
  static const double defaultLat = -15.4167;
  static const double defaultLng = 28.2833;
}
