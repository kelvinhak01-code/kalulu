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

  /// Map starts here when we don't know the user's location (Cairo Road, Lusaka).
  static const double defaultLat = -15.4167;
  static const double defaultLng = 28.2833;
}
