import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../main.dart';
import '../../widgets/common.dart';

class AccountScreen extends StatelessWidget {
  final List<Widget> extra;
  const AccountScreen({super.key, this.extra = const []});

  @override
  Widget build(BuildContext context) {
    final u = Api.instance.user ?? {};
    return ListView(padding: const EdgeInsets.all(16), children: [
      CircleAvatar(
        radius: 36,
        backgroundColor: kaluluOrange,
        child: Text(
          (u['fullName'] ?? '?').toString().isEmpty ? '?' : u['fullName'].toString()[0],
          style: const TextStyle(fontSize: 28, color: Colors.white),
        ),
      ),
      const SizedBox(height: 12),
      Text('${u['fullName'] ?? ''}', textAlign: TextAlign.center, style: const TextStyle(fontSize: 20)),
      Text('${u['phone'] ?? ''} - ${nice(u['role'])}', textAlign: TextAlign.center),
      const SizedBox(height: 16),
      ...extra,
      ListTile(
        leading: const Icon(Icons.support_agent),
        title: const Text('Customer support'),
        subtitle: const Text('Call or WhatsApp the Kalulu team'),
        onTap: () => showSnack(context, 'Add your support phone number in account_screen.dart'),
      ),
      ListTile(
        leading: const Icon(Icons.logout, color: Colors.red),
        title: const Text('Log out'),
        onTap: () => logout(context),
      ),
    ]);
  }
}
