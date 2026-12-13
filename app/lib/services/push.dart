import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';

import '../api/api.dart';
import '../config.dart';

/// Phone push notifications through Firebase Cloud Messaging.
/// Off until the Firebase values are set in config.dart (or passed with --dart-define),
/// and always off on the web version.
class Push {
  Push._();
  static final Push instance = Push._();

  /// Counts pushes that arrived while the app was open, so the bell can refresh at once.
  final ValueNotifier<int> received = ValueNotifier(0);

  /// Set by main.dart: used to show a banner and to open the right screen.
  GlobalKey<ScaffoldMessengerState>? messengerKey;
  void Function(int orderId)? openOrder;

  bool enabled = false;
  String? _token;

  static bool get configured =>
      _apiKey.isNotEmpty &&
      AppConfig.firebaseProjectId.isNotEmpty &&
      AppConfig.firebaseSenderId.isNotEmpty &&
      _appId.isNotEmpty;

  static bool get _ios => defaultTargetPlatform == TargetPlatform.iOS;
  static String get _appId => _ios ? AppConfig.firebaseIosAppId : AppConfig.firebaseAndroidAppId;
  static String get _apiKey => _ios ? AppConfig.firebaseIosApiKey : AppConfig.firebaseAndroidApiKey;

  Future<void> init() async {
    if (kIsWeb || !configured) return;
    try {
      await Firebase.initializeApp(
        options: FirebaseOptions(
          apiKey: _apiKey,
          appId: _appId,
          messagingSenderId: AppConfig.firebaseSenderId,
          projectId: AppConfig.firebaseProjectId,
        ),
      );
      enabled = true;
    } catch (e) {
      debugPrint('Push notifications off: $e');
      return;
    }
    final fm = FirebaseMessaging.instance;
    // App open: show a banner (the phone doesn't show one by itself while the app is in front).
    FirebaseMessaging.onMessage.listen((m) {
      received.value++;
      final n = m.notification;
      if (n == null) return;
      messengerKey?.currentState?.showSnackBar(SnackBar(
        content: Text([n.title, n.body].whereType<String>().join('\n')),
        action: _orderAction(m),
      ));
    });
    // User tapped a notification.
    FirebaseMessaging.onMessageOpenedApp.listen(_opened);
    fm.getInitialMessage().then((m) {
      if (m != null) _opened(m);
    });
    fm.onTokenRefresh.listen((t) => _send(t));
  }

  SnackBarAction? _orderAction(RemoteMessage m) {
    final id = int.tryParse('${m.data['orderId'] ?? ''}');
    if (id == null || openOrder == null) return null;
    return SnackBarAction(label: 'Open', onPressed: () => openOrder!(id));
  }

  void _opened(RemoteMessage m) {
    received.value++;
    final id = int.tryParse('${m.data['orderId'] ?? ''}');
    if (id != null) openOrder?.call(id);
  }

  /// After login (and on app start when already logged in): ask permission and send the token.
  Future<void> registerDevice() async {
    if (!enabled || !Api.instance.loggedIn) return;
    try {
      final fm = FirebaseMessaging.instance;
      final settings = await fm.requestPermission();
      if (settings.authorizationStatus == AuthorizationStatus.denied) return;
      final t = await fm.getToken();
      if (t != null) await _send(t);
    } catch (e) {
      debugPrint('Push registration failed: $e');
    }
  }

  Future<void> _send(String token) async {
    _token = token;
    if (!Api.instance.loggedIn) return;
    await Api.instance.post('/api/devices', {
      'token': token,
      'platform': defaultTargetPlatform == TargetPlatform.iOS ? 'ios' : 'android',
    });
  }

  /// Before logging out: stop pushes to this phone for this account.
  Future<void> onLogout() async {
    if (!enabled || _token == null) return;
    try {
      await Api.instance.post('/api/devices/remove', {'token': _token});
      await FirebaseMessaging.instance.deleteToken();
    } catch (_) {}
    _token = null;
  }
}
