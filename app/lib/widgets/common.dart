import 'package:flutter/material.dart';
import 'package:geolocator/geolocator.dart';
import 'package:latlong2/latlong.dart';
import 'package:url_launcher/url_launcher.dart';

import '../api/api.dart';

// Brand colours, taken from the Kalulu logo.
const kaluluOrange = Color(0xFFFF440C);
const kaluluBlack = Color(0xFF000000);
const kaluluSurface = Color(0xFF141414);
const kaluluGreen = Color(0xFF1B7F4B);

/// K45 or K12.50
String money(dynamic v) {
  final n = v is num ? v : (num.tryParse('$v') ?? 0);
  return 'K${n % 1 == 0 ? n.toStringAsFixed(0) : n.toStringAsFixed(2)}';
}

/// "FOOD_DELIVERY" -> "Food Delivery"
String nice(dynamic s) {
  if (s == null) return '';
  return s
      .toString()
      .replaceAll('_', ' ')
      .toLowerCase()
      .split(' ')
      .map((w) => w.isEmpty ? w : w[0].toUpperCase() + w.substring(1))
      .join(' ');
}

const serviceNames = {
  'FOOD_DELIVERY': 'Kalu Eats delivery',
  'PICKUP': 'Kalu Eats pickup',
  'PARCEL': 'Kalu Deli',
  'CITY_TO_CITY': 'City to city',
  'BULK': 'Business delivery',
  'RIDE': 'Ride',
};

const serviceIcons = {
  'FOOD_DELIVERY': Icons.delivery_dining,
  'PICKUP': Icons.storefront,
  'PARCEL': Icons.inventory_2,
  'CITY_TO_CITY': Icons.local_shipping,
  'BULK': Icons.warehouse,
  'RIDE': Icons.local_taxi,
};

IconData vehicleIcon(dynamic v) {
  switch (v) {
    case 'BIKE':
      return Icons.two_wheeler;
    case 'TRUCK':
      return Icons.local_shipping;
    default:
      return Icons.directions_car;
  }
}

void showSnack(BuildContext context, String msg, {bool error = false}) {
  ScaffoldMessenger.of(context).showSnackBar(SnackBar(
    content: Text(msg),
    backgroundColor: error ? Colors.red.shade700 : null,
  ));
}

/// Runs an API call and shows the error message if it fails. Returns null on failure.
Future<T?> safely<T>(BuildContext context, Future<T> Function() fn) async {
  try {
    return await fn();
  } on ApiError catch (e) {
    if (context.mounted) showSnack(context, e.message, error: true);
  } catch (e) {
    if (context.mounted) showSnack(context, 'Something went wrong: $e', error: true);
  }
  return null;
}

/// Loads data from the server, shows a spinner, an error with "Try again", or your screen.
class LoadView extends StatefulWidget {
  final Future<dynamic> Function() load;
  final Widget Function(BuildContext context, dynamic data, Future<void> Function() reload) builder;

  const LoadView({super.key, required this.load, required this.builder});

  @override
  State<LoadView> createState() => LoadViewState();
}

class LoadViewState extends State<LoadView> {
  late Future<dynamic> _future;

  @override
  void initState() {
    super.initState();
    _future = widget.load();
  }

  Future<void> reload() async {
    final f = widget.load();
    setState(() => _future = f);
    try {
      await f;
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<dynamic>(
      future: _future,
      builder: (context, snap) {
        if (snap.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snap.hasError) {
          return Center(
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Column(mainAxisSize: MainAxisSize.min, children: [
                const Icon(Icons.wifi_off, size: 48, color: Colors.grey),
                const SizedBox(height: 12),
                Text('${snap.error}', textAlign: TextAlign.center),
                const SizedBox(height: 12),
                FilledButton(onPressed: reload, child: const Text('Try again')),
              ]),
            ),
          );
        }
        return widget.builder(context, snap.data, reload);
      },
    );
  }
}

class EmptyState extends StatelessWidget {
  final IconData icon;
  final String text;
  const EmptyState({super.key, required this.icon, required this.text});

  @override
  Widget build(BuildContext context) {
    return ListView(children: [
      const SizedBox(height: 80),
      Icon(icon, size: 64, color: Colors.grey.shade400),
      const SizedBox(height: 12),
      Text(text, textAlign: TextAlign.center, style: TextStyle(color: Colors.grey.shade400)),
    ]);
  }
}

class StatusChip extends StatelessWidget {
  final String status;
  const StatusChip(this.status, {super.key});

  @override
  Widget build(BuildContext context) {
    Color c;
    switch (status) {
      case 'DELIVERED':
      case 'COMPLETED':
      case 'CLEARED':
      case 'PAID':
        c = kaluluGreen;
        break;
      case 'CANCELLED':
      case 'REJECTED':
      case 'FAILED':
        c = Colors.red;
        break;
      case 'PENDING_PAYMENT':
      case 'PENDING':
        c = Colors.amber.shade800;
        break;
      default:
        c = kaluluOrange;
    }
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(color: c.withOpacity(0.12), borderRadius: BorderRadius.circular(12)),
      child: Text(nice(status), style: TextStyle(color: c, fontSize: 12, fontWeight: FontWeight.w600)),
    );
  }
}

class StatCard extends StatelessWidget {
  final String label;
  final String value;
  final IconData icon;
  const StatCard({super.key, required this.label, required this.value, required this.icon});

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Icon(icon, color: kaluluOrange),
          const SizedBox(height: 8),
          Text(value, style: const TextStyle(fontSize: 22, fontWeight: FontWeight.bold)),
          Text(label, style: TextStyle(color: Colors.grey.shade400)),
        ]),
      ),
    );
  }
}

/// Phone GPS position, or null if the user said no / GPS is off.
Future<LatLng?> currentLatLng() async {
  try {
    if (!await Geolocator.isLocationServiceEnabled()) return null;
    var p = await Geolocator.checkPermission();
    if (p == LocationPermission.denied) p = await Geolocator.requestPermission();
    if (p == LocationPermission.denied || p == LocationPermission.deniedForever) return null;
    final pos = await Geolocator.getCurrentPosition(
        locationSettings: const LocationSettings(accuracy: LocationAccuracy.high));
    return LatLng(pos.latitude, pos.longitude);
  } catch (_) {
    return null;
  }
}

/// Opens Google Maps with directions to a point (Navigation feature).
Future<void> openDirections(double lat, double lng) async {
  final uri = Uri.parse('https://www.google.com/maps/dir/?api=1&destination=$lat,$lng');
  await launchUrl(uri, mode: LaunchMode.externalApplication);
}

Future<void> callPhone(String phone) async {
  await launchUrl(Uri.parse('tel:$phone'));
}

/// Opens the Flutterwave payment page, then checks with the server whether the payment went through.
/// Returns true when paid.
Future<bool> payAndConfirm(BuildContext context, String link, String txRef) async {
  await launchUrl(Uri.parse(link), mode: LaunchMode.externalApplication);
  if (!context.mounted) return false;
  while (true) {
    final again = await showDialog<bool>(
      context: context,
      barrierDismissible: false,
      builder: (c) => AlertDialog(
        title: const Text('Complete your payment'),
        content: const Text(
            'Pay with Airtel Money, MTN MoMo, Zamtel or card on the payment page. When you have finished, tap "I have paid".'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('Pay later')),
          FilledButton(onPressed: () => Navigator.pop(c, true), child: const Text('I have paid')),
        ],
      ),
    );
    if (again != true || !context.mounted) return false;
    final res = await safely(context, () => Api.instance.post('/api/payments/verify/$txRef'));
    if (res != null && res['status'] == 'PAID') {
      if (context.mounted) showSnack(context, 'Payment received. Thank you!');
      return true;
    }
    if (context.mounted) showSnack(context, 'We have not received the payment yet. Please wait a moment.', error: true);
  }
}
