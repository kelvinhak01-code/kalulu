import 'package:flutter/material.dart';

import 'api/api.dart';
import 'screens/admin/admin_home.dart';
import 'screens/auth/login_screen.dart';
import 'screens/customer/customer_home.dart';
import 'screens/driver/driver_home.dart';
import 'screens/restaurant/restaurant_home.dart';
import 'widgets/common.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Api.instance.load();
  runApp(const KaluluApp());
}

class KaluluApp extends StatelessWidget {
  const KaluluApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Kalulu',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: kaluluOrange, primary: kaluluOrange),
        useMaterial3: true,
        inputDecorationTheme: const InputDecorationTheme(border: OutlineInputBorder()),
      ),
      home: Api.instance.loggedIn ? homeForRole() : const LoginScreen(),
    );
  }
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
  await Api.instance.logout();
  if (!context.mounted) return;
  Navigator.of(context).pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const LoginScreen()), (route) => false);
}
