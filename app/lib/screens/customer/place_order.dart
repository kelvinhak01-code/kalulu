import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import 'order_tracking_screen.dart';

/// Sends the order, takes the customer to the payment page if needed, then opens live tracking.
Future<void> placeOrder(BuildContext context, Map<String, dynamic> body, VoidCallback onOrderPlaced) async {
  final res = await safely(context, () => Api.instance.post('/api/orders', body));
  if (res == null || !context.mounted) return;
  final order = res['order'];
  if (res['paymentLink'] != null) {
    await payAndConfirm(context, res['paymentLink'] as String, res['txRef'] as String);
  }
  if (!context.mounted) return;
  onOrderPlaced();
  Navigator.of(context).popUntil((r) => r.isFirst);
  Navigator.of(context).push(MaterialPageRoute(builder: (_) => OrderTrackingScreen(orderId: order['id'] as int)));
}

/// Mobile money / card / cash selector.
class PaymentPicker extends StatelessWidget {
  final String value;
  final ValueChanged<String> onChanged;
  const PaymentPicker({super.key, required this.value, required this.onChanged});

  @override
  Widget build(BuildContext context) {
    const options = {
      'MOBILE_MONEY': ('Mobile money', 'Airtel Money, MTN MoMo, Zamtel', Icons.phone_android),
      'CARD': ('Card', 'Visa / Mastercard', Icons.credit_card),
      'CASH': ('Cash', 'Pay the driver or at the counter', Icons.payments),
    };
    return Column(
      children: options.entries
          .map((e) => RadioListTile<String>(
                value: e.key,
                groupValue: value,
                onChanged: (v) => onChanged(v!),
                title: Text(e.value.$1),
                subtitle: Text(e.value.$2),
                secondary: Icon(e.value.$3),
              ))
          .toList(),
    );
  }
}

/// Price breakdown: items, trip fare, Kalulu service fee, total.
class PriceBox extends StatelessWidget {
  final dynamic quote;
  const PriceBox({super.key, required this.quote});

  Widget _row(String a, String b, {bool bold = false}) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 3),
        child: Row(children: [
          Expanded(child: Text(a, style: TextStyle(fontWeight: bold ? FontWeight.bold : null))),
          Text(b, style: TextStyle(fontWeight: bold ? FontWeight.bold : null, fontSize: bold ? 18 : null)),
        ]),
      );

  @override
  Widget build(BuildContext context) {
    final q = quote;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(children: [
          if (q['vehicleType'] != null)
            Row(children: [
              Icon(vehicleIcon(q['vehicleType']), color: kaluluOrange),
              const SizedBox(width: 8),
              Text('${nice(q['vehicleType'])} - ${q['distanceKm']} km'),
            ]),
          if ((q['itemsTotal'] as num) > 0) _row('Items', money(q['itemsTotal'])),
          if ((q['deliveryFee'] as num) > 0) _row('Trip fare (goes to the driver)', money(q['deliveryFee'])),
          _row('Kalulu service fee', money(q['serviceFee'])),
          const Divider(),
          _row('Total', money(q['total']), bold: true),
        ]),
      ),
    );
  }
}
