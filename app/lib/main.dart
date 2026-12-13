import 'package:flutter/material.dart';

import 'api/api.dart';
import 'screens/admin/admin_home.dart';
import 'screens/auth/login_screen.dart';
import 'screens/customer/customer_home.dart';
import 'screens/driver/driver_home.dart';
import 'screens/customer/order_tracking_screen.dart';
import 'screens/restaurant/restaurant_home.dart';
import 'services/push.dart';
import 'widgets/common.dart';

final navigatorKey = GlobalKey<NavigatorState>();
final messengerKey = GlobalKey<ScaffoldMessengerState>();

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Api.instance.load();
  final push = Push.instance
    ..messengerKey = messengerKey
    ..openOrder = (id) {
      // Customers go straight to the order; other roles see it in their own home screen.
      final role = Api.instance.role;
      if (role == 'CUSTOMER' || role == 'BUSINESS') {
        navigatorKey.currentState?.push(MaterialPageRoute(builder: (_) => OrderTrackingScreen(orderId: id)));
      }
    };
  await push.init();
  Api.onLoggedIn = push.registerDevice;
  if (Api.instance.loggedIn) push.registerDevice();
  runApp(const KaluluApp());
}

class KaluluApp extends StatelessWidget {
  const KaluluApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Kalulu',
      navigatorKey: navigatorKey,
      scaffoldMessengerKey: messengerKey,
      debugShowCheckedModeBanner: false,
      themeMode: ThemeMode.dark,
      darkTheme: _kaluluTheme(),
      theme: _kaluluTheme(),
      home: Api.instance.loggedIn ? homeForRole() : const LoginScreen(),
    );
  }
}

/// Black, orange and white, to match the logo.
ThemeData _kaluluTheme() {
  final scheme = ColorScheme.fromSeed(
    seedColor: kaluluOrange,
    brightness: Brightness.dark,
    primary: kaluluOrange,
    onPrimary: Colors.white,
    surface: kaluluBlack,
    onSurface: Colors.white,
  ).copyWith(
    surfaceContainerLowest: kaluluBlack,
    surfaceContainerLow: kaluluSurface,
    surfaceContainer: kaluluSurface,
    surfaceContainerHigh: const Color(0xFF1E1E1E),
    surfaceContainerHighest: const Color(0xFF262626),
  );
  return ThemeData(
    colorScheme: scheme,
    useMaterial3: true,
    scaffoldBackgroundColor: kaluluBlack,
    appBarTheme: const AppBarTheme(
      backgroundColor: kaluluBlack,
      foregroundColor: Colors.white,
      surfaceTintColor: Colors.transparent,
    ),
    cardTheme: const CardThemeData(color: kaluluSurface, surfaceTintColor: Colors.transparent),
    navigationBarTheme: NavigationBarThemeData(
      backgroundColor: kaluluSurface,
      indicatorColor: kaluluOrange.withValues(alpha: 0.25),
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(backgroundColor: kaluluOrange, foregroundColor: Colors.white),
    ),
    inputDecorationTheme: const InputDecorationTheme(
      border: OutlineInputBorder(),
      focusedBorder: OutlineInputBorder(borderSide: BorderSide(color: kaluluOrange, width: 2)),
    ),
  );
}

/// Each type of user gets their own part of the app.
Widget homeForRole() {
  switch (Api.instance.role) {
    case 'RESTAURANT':
      return const RestaurantHome();
    case 'DRIVER':
      return const DriverHome();
    case 'ADMIN':
      return const AdminHome();
    default:
      return const CustomerHome(); // CUSTOMER and BUSINESS
  }
}

/// Logs out and goes back to the login screen.
Future<void> logout(BuildContext context) async {
  await Push.instance.onLogout();
  await Api.instance.logout();
  if (!context.mounted) return;
  Navigator.of(context).pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const LoginScreen()), (route) => false);
}
