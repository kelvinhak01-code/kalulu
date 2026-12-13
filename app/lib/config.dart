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

  /// Phone push notifications (Firebase Cloud Messaging), Firebase project "kalulu-97f61".
  /// These are public app identifiers (every copy of the app contains them), not secrets.
  /// The secret service-account key lives only on the server (FIREBASE_CREDENTIALS).
  /// Each value can be overridden with --dart-define. Empty = push is off and the app
  /// falls back to checking for notifications every 20 seconds.
  static const String firebaseProjectId = String.fromEnvironment('FIREBASE_PROJECT_ID', defaultValue: 'kalulu-97f61');
  static const String firebaseSenderId = String.fromEnvironment('FIREBASE_SENDER_ID', defaultValue: '899449893503');
  static const String firebaseAndroidApiKey =
      String.fromEnvironment('FIREBASE_ANDROID_API_KEY', defaultValue: 'AIzaSyAV6J1cL-qpj4-Zkzrch2PzShfPmMUcqyc');
  static const String firebaseIosApiKey =
      String.fromEnvironment('FIREBASE_IOS_API_KEY', defaultValue: 'AIzaSyCMWVHAyTiF4P26YDZGZ5F0Jz7m_09YDcQ');
  static const String firebaseAndroidAppId =
      String.fromEnvironment('FIREBASE_ANDROID_APP_ID', defaultValue: '1:899449893503:android:cb2df17da6ec6faac9854a');
  static const String firebaseIosAppId =
      String.fromEnvironment('FIREBASE_IOS_APP_ID', defaultValue: '1:899449893503:ios:357b661228d7f824c9854a');

  /// Map starts here when we don't know the user's location (Cairo Road, Lusaka).
  static const double defaultLat = -15.4167;
  static const double defaultLng = 28.2833;
}
