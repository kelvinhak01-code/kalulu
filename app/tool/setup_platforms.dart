// Adds the permissions Kalulu needs to the Android and iOS projects.
//
// Run these two commands inside the "app" folder (only once):
//   flutter create --org zm.kalulu --project-name kalulu --platforms=android,ios,web .
//   dart run tool/setup_platforms.dart
import 'dart:io';

void main() {
  _android();
  _ios();
  stdout.writeln('\nDone. Now run:  flutter pub get  and then  flutter run');
}

void _android() {
  final f = File('android/app/src/main/AndroidManifest.xml');
  if (!f.existsSync()) {
    stdout.writeln('Android project not found. Run "flutter create ..." first (see the top of this file).');
    return;
  }
  var s = f.readAsStringSync();
  const perms = [
    'android.permission.INTERNET',
    'android.permission.ACCESS_FINE_LOCATION',
    'android.permission.ACCESS_COARSE_LOCATION',
  ];
  for (final p in perms) {
    if (!s.contains(p)) {
      s = s.replaceFirst('<application', '<uses-permission android:name="$p"/>\n    <application');
    }
  }
  // Allows http:// to your computer while testing. Use https:// in production.
  if (!s.contains('usesCleartextTraffic')) {
    s = s.replaceFirst('<application', '<application\n        android:usesCleartextTraffic="true"');
  }
  // Lets the app open web pages (payments, Google Maps) and the phone dialer on Android 11+.
  if (!s.contains('android.intent.action.DIAL')) {
    const queries = '''
    <queries>
        <intent><action android:name="android.intent.action.VIEW"/><data android:scheme="https"/></intent>
        <intent><action android:name="android.intent.action.VIEW"/><data android:scheme="http"/></intent>
        <intent><action android:name="android.intent.action.DIAL"/><data android:scheme="tel"/></intent>
    </queries>''';
    if (s.contains('<queries>')) {
      s = s.replaceFirst('<queries>', '<queries>${queries.replaceAll('<queries>', '').replaceAll('</queries>', '')}');
    } else {
      s = s.replaceFirst('</manifest>', '$queries\n</manifest>');
    }
  }
  f.writeAsStringSync(s);
  stdout.writeln('Android: permissions added.');
}

void _ios() {
  final f = File('ios/Runner/Info.plist');
  if (!f.existsSync()) {
    stdout.writeln('iOS project not found (that is fine on Windows).');
    return;
  }
  var s = f.readAsStringSync();
  final add = StringBuffer();
  if (!s.contains('NSLocationWhenInUseUsageDescription')) {
    add.write('\t<key>NSLocationWhenInUseUsageDescription</key>\n'
        '\t<string>Kalulu uses your location to find pickup points and to show your driver on the map.</string>\n');
  }
  if (!s.contains('LSApplicationQueriesSchemes')) {
    add.write('\t<key>LSApplicationQueriesSchemes</key>\n\t<array>\n\t\t<string>https</string>\n'
        '\t\t<string>tel</string>\n\t</array>\n');
  }
  if (!s.contains('NSAllowsArbitraryLoads')) {
    // Allows http:// while testing. Remove this before publishing to the App Store.
    add.write('\t<key>NSAppTransportSecurity</key>\n\t<dict>\n\t\t<key>NSAllowsArbitraryLoads</key>\n'
        '\t\t<true/>\n\t</dict>\n');
  }
  if (add.isNotEmpty) {
    final i = s.lastIndexOf('</dict>');
    s = s.substring(0, i) + add.toString() + s.substring(i);
    f.writeAsStringSync(s);
  }
  stdout.writeln('iOS: permissions added.');
}
