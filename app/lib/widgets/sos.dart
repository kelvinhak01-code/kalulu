import 'package:flutter/material.dart';

import '../api/api.dart';
import 'common.dart';

String? _emergencyNumber;

Future<String> emergencyNumber() async {
  if (_emergencyNumber != null) return _emergencyNumber!;
  try {
    final c = await Api.instance.get('/api/public/config');
    _emergencyNumber = '${c['emergencyNumber'] ?? '999'}';
  } catch (_) {
    return '999';
  }
  return _emergencyNumber!;
}

/// Red SOS button for rides: alert the Kalulu safety team with your location, or call the police.
class SosButton extends StatelessWidget {
  final int orderId;
  const SosButton({super.key, required this.orderId});

  Future<void> _alert(BuildContext context) async {
    final me = await currentLatLng();
    if (!context.mounted) return;
    final res = await safely(context,
        () => Api.instance.post('/api/orders/$orderId/sos', {'lat': me?.latitude, 'lng': me?.longitude}));
    if (res != null && context.mounted) {
      showSnack(context, me == null
          ? 'Kalulu safety team alerted. Turn on GPS so we can see where you are.'
          : 'Kalulu safety team alerted with your location. We will call you.');
    }
  }

  Future<void> _open(BuildContext context) async {
    // Never wait for the network here: open at once with the known (or default) number.
    final number = _emergencyNumber ?? '999';
    await showDialog<void>(
      context: context,
      builder: (c) => AlertDialog(
        icon: const Icon(Icons.sos, color: Colors.red, size: 40),
        title: const Text('Do you need help?'),
        content: const Text('The Kalulu safety team will see your location and this trip right away.'),
        actionsAlignment: MainAxisAlignment.center,
        actionsOverflowDirection: VerticalDirection.down,
        actions: [
          FilledButton.icon(
            style: FilledButton.styleFrom(backgroundColor: Colors.red, minimumSize: const Size.fromHeight(48)),
            icon: const Icon(Icons.campaign),
            label: const Text('Alert Kalulu safety team'),
            onPressed: () {
              Navigator.pop(c);
              _alert(context);
            },
          ),
          OutlinedButton.icon(
            style: OutlinedButton.styleFrom(foregroundColor: Colors.red, minimumSize: const Size.fromHeight(48)),
            icon: const Icon(Icons.local_police),
            label: Text('Call police ($number)'),
            onPressed: () {
              Navigator.pop(c);
              _alert(context); // tell Kalulu as well
              callPhone(number);
            },
          ),
          TextButton(onPressed: () => Navigator.pop(c), child: const Text('Cancel')),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    emergencyNumber(); // fetch early so the dialog shows the right number
    return FilledButton.icon(
      style: FilledButton.styleFrom(backgroundColor: Colors.red, foregroundColor: Colors.white),
      icon: const Icon(Icons.sos),
      label: const Text('SOS'),
      onPressed: () => _open(context),
    );
  }
}
