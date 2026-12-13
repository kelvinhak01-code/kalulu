import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../../widgets/photos.dart';
import '../../widgets/ratings.dart';
import '../../widgets/sos.dart';
import '../common/map_picker_screen.dart';

/// Real-time order tracking: refreshes every 5 seconds and shows the driver on the map.
class OrderTrackingScreen extends StatefulWidget {
  final int orderId;
  const OrderTrackingScreen({super.key, required this.orderId});

  @override
  State<OrderTrackingScreen> createState() => _OrderTrackingScreenState();
}

class _OrderTrackingScreenState extends State<OrderTrackingScreen> {
  dynamic _order;
  String? _error;
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    _load();
    _timer = Timer.periodic(const Duration(seconds: 5), (_) => _load());
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final o = await Api.instance.get('/api/orders/${widget.orderId}');
      if (!mounted) return;
      setState(() {
        _order = o;
        _error = null;
      });
      if (['DELIVERED', 'COMPLETED', 'CANCELLED'].contains(o['status'])) _timer?.cancel();
    } on ApiError catch (e) {
      if (mounted) setState(() => _error = e.message);
    }
  }

  List<String> _steps(dynamic o) {
    switch (o['serviceType']) {
      case 'FOOD_DELIVERY':
        return ['PLACED', 'ACCEPTED', 'PREPARING', 'READY', 'PICKED_UP', 'DELIVERED'];
      case 'PICKUP':
        return ['PLACED', 'ACCEPTED', 'PREPARING', 'READY', 'COMPLETED'];
      default:
        return ['PLACED', 'DRIVER_ASSIGNED', 'PICKED_UP', 'DELIVERED'];
    }
  }

  String _stepLabel(String s, dynamic o) {
    final ride = o['serviceType'] == 'RIDE';
    switch (s) {
      case 'PLACED':
        return 'Order placed';
      case 'ACCEPTED':
        return 'Restaurant accepted';
      case 'PREPARING':
        return 'Preparing your food';
      case 'READY':
        return o['serviceType'] == 'PICKUP' ? 'Ready for you to collect' : 'Ready, waiting for driver';
      case 'DRIVER_ASSIGNED':
        return ride ? 'Driver on the way to you' : 'Driver on the way to pickup';
      case 'PICKED_UP':
        return ride ? 'On the trip' : 'Picked up, on the way';
      case 'DELIVERED':
        return ride ? 'Arrived' : 'Delivered';
      case 'COMPLETED':
        return 'Collected';
    }
    return nice(s);
  }

  LatLng? _ll(dynamic p) =>
      p == null || p['lat'] == null ? null : LatLng((p['lat'] as num).toDouble(), (p['lng'] as num).toDouble());

  Future<void> _cancel() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('Cancel this order?'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('No')),
          FilledButton(onPressed: () => Navigator.pop(c, true), child: const Text('Yes, cancel')),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    final res = await safely(context, () => Api.instance.post('/api/orders/${widget.orderId}/cancel'));
    if (res != null) _load();
  }

  @override
  Widget build(BuildContext context) {
    final o = _order;
    if (o == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Order')),
        body: Center(child: _error != null ? Text(_error!) : const CircularProgressIndicator()),
      );
    }
    final status = o['status'] as String;
    final pickup = _ll(o['pickup']);
    final drop = _ll(o['dropoff']);
    final driverPos = o['driverLat'] == null
        ? null
        : LatLng((o['driverLat'] as num).toDouble(), (o['driverLng'] as num).toDouble());
    final stops = (o['stops'] as List<dynamic>).map(_ll).whereType<LatLng>().toList();
    final route = [if (pickup != null) pickup, ...stops, if (drop != null) drop];
    final steps = _steps(o);
    final current = steps.indexOf(status);
    final driver = o['driver'];

    return Scaffold(
      appBar: AppBar(title: Text('${o['code']}')),
      body: ListView(children: [
        if (route.isNotEmpty)
          SizedBox(
            height: 260,
            child: KaluluMap(
              center: driverPos ?? route.first,
              zoom: 13,
              lines: route.length > 1
                  ? [Polyline(points: route, strokeWidth: 4, color: kaluluOrange.withOpacity(0.7))]
                  : [],
              markers: [
                if (pickup != null) pin(pickup, kaluluGreen, icon: Icons.trip_origin, size: 28),
                ...stops.map((s) => pin(s, Colors.grey, icon: Icons.circle, size: 18)),
                if (drop != null) pin(drop, kaluluOrange),
                if (driverPos != null)
                  Marker(
                    point: driverPos,
                    width: 44,
                    height: 44,
                    child: CircleAvatar(
                        backgroundColor: Colors.white,
                        child: Icon(vehicleIcon(o['vehicleType']), color: Colors.black87)),
                  ),
              ],
            ),
          ),
        Padding(
          padding: const EdgeInsets.all(16),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Row(children: [
              Expanded(
                child: Text(o['restaurantName'] ?? serviceNames[o['serviceType']] ?? '',
                    style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold)),
              ),
              StatusChip(status),
            ]),
            const SizedBox(height: 12),
            if (status == 'PENDING_PAYMENT')
              Card(
                color: Colors.amber.shade50,
                child: const ListTile(
                  leading: Icon(Icons.hourglass_top),
                  title: Text('Waiting for payment'),
                  subtitle: Text('If you already paid, this updates automatically in a moment.'),
                ),
              ),
            if (status == 'CANCELLED')
              Card(
                color: Colors.red.shade50,
                child: ListTile(
                  leading: const Icon(Icons.cancel, color: Colors.red),
                  title: const Text('Cancelled'),
                  subtitle: Text(switch (o['paymentStatus']) {
                    'REFUND_DUE' || 'REFUNDING' => 'Your ${money(o['total'])} is being refunded automatically.',
                    'REFUNDED' => 'Refunded: ${money(o['total'])} sent back to your mobile money or card. '
                        'It can take a few days to show.',
                    _ => '${o['notes'] ?? ''}',
                  }),
                ),
              )
            else
              ...steps.asMap().entries.map((e) {
                final done = current >= e.key;
                return Row(children: [
                  Icon(done ? Icons.check_circle : Icons.radio_button_unchecked,
                      color: done ? kaluluGreen : Colors.grey),
                  const SizedBox(width: 10),
                  Padding(
                    padding: const EdgeInsets.symmetric(vertical: 6),
                    child: Text(_stepLabel(e.value, o),
                        style: TextStyle(
                            fontWeight: e.key == current ? FontWeight.bold : FontWeight.normal,
                            color: done ? null : Colors.grey)),
                  ),
                ]);
              }),
            if (o['deliveryPin'] != null) ...[
              const SizedBox(height: 12),
              Card(
                color: kaluluOrange.withValues(alpha: 0.12),
                child: ListTile(
                  leading: const Icon(Icons.pin, color: kaluluOrange),
                  title: Text('Delivery PIN: ${o['deliveryPin']}',
                      style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold, letterSpacing: 2)),
                  subtitle: Text(o['recipientName'] != null && '${o['recipientName']}'.isNotEmpty
                      ? 'Send this PIN to ${o['recipientName']}. The driver needs it to hand over the parcel.'
                      : 'Give this PIN to the driver when your order arrives.'),
                ),
              ),
            ],
            if (o['proofPhotoUrl'] != null) ...[
              const SizedBox(height: 12),
              Card(
                child: ListTile(
                  leading: ClipRRect(
                    borderRadius: BorderRadius.circular(6),
                    child: AppImage('${o['proofPhotoUrl']}', width: 56, height: 56),
                  ),
                  title: const Text('Delivery photo'),
                  subtitle: const Text('Nobody was there, so the driver took this photo. Tap to see it.'),
                  onTap: () => showPhoto(context, '${o['proofPhotoUrl']}', title: 'Delivery photo'),
                ),
              ),
            ],
            if (o['serviceType'] == 'RIDE' && (status == 'DRIVER_ASSIGNED' || status == 'PICKED_UP'))
              Padding(
                padding: const EdgeInsets.only(top: 12),
                child: Row(children: [
                  const Expanded(child: Text('Feel unsafe? Press SOS to alert the Kalulu safety team.')),
                  SosButton(orderId: o['id'] as int),
                ]),
              ),
            if ((o['canRate'] as List? ?? []).isNotEmpty) ...[
              const Divider(height: 28),
              const Text('How did it go?', style: TextStyle(fontWeight: FontWeight.bold)),
              const SizedBox(height: 8),
              RateButtons(order: o, onRated: _load),
            ],
            if (driver != null) ...[
              const Divider(height: 28),
              ListTile(
                contentPadding: EdgeInsets.zero,
                leading: CircleAvatar(child: Icon(vehicleIcon(driver['vehicleType']))),
                title: Text('${driver['name']} · ${ratingText(driver['rating'], driver['ratingCount'])}'),
                subtitle: Text('${nice(driver['vehicleType'])} ${driver['plateNumber'] ?? ''}'),
                trailing: IconButton.filledTonal(
                    icon: const Icon(Icons.call), onPressed: () => callPhone('${driver['phone']}')),
              ),
            ],
            if (o['serviceType'] == 'PICKUP' && pickup != null && status != 'COMPLETED')
              OutlinedButton.icon(
                icon: const Icon(Icons.directions),
                label: const Text('Directions to the restaurant'),
                onPressed: () => openDirections(pickup.latitude, pickup.longitude),
              ),
            const Divider(height: 28),
            ...(o['items'] as List<dynamic>).map((i) => Row(children: [
                  Expanded(child: Text('${i['quantity']} x ${i['name']}')),
                  Text(money((i['unitPrice'] as num) * (i['quantity'] as num))),
                ])),
            if (o['itemDescription'] != null) Text('Item: ${o['itemDescription']} (${o['weightKg']} kg)'),
            if (o['recipientName'] != null && '${o['recipientName']}'.isNotEmpty)
              Text('Receiver: ${o['recipientName']} ${o['recipientPhone'] ?? ''}'),
            const SizedBox(height: 8),
            if ((o['deliveryFee'] as num) > 0) Text('Trip fare: ${money(o['deliveryFee'])}'),
            Text('Service fee: ${money(o['serviceFee'])}'),
            Text('Total: ${money(o['total'])} · ${nice(o['paymentMethod'])} (${nice(o['paymentStatus'])})',
                style: const TextStyle(fontWeight: FontWeight.bold)),
            const SizedBox(height: 16),
            if ((status == 'PENDING_PAYMENT' || status == 'PLACED') && driver == null)
              OutlinedButton(
                style: OutlinedButton.styleFrom(foregroundColor: Colors.red),
                onPressed: _cancel,
                child: const Text('Cancel order'),
              ),
          ]),
        ),
      ]),
    );
  }
}
