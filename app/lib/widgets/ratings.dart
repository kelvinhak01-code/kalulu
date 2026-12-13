import 'package:flutter/material.dart';

import '../api/api.dart';
import 'common.dart';

/// "★ 4.6 (23)" or "New" when nobody has rated yet.
String ratingText(dynamic rating, [dynamic count]) {
  if (rating == null) return 'New';
  final r = (rating as num).toStringAsFixed(1);
  return count == null ? '★ $r' : '★ $r ($count)';
}

const _targetNames = {'DRIVER': 'driver', 'RESTAURANT': 'restaurant', 'CUSTOMER': 'customer'};

/// Asks for 1-5 stars and an optional comment, then saves it. Returns the updated order, or null.
Future<dynamic> showRateDialog(BuildContext context, dynamic order, String target) async {
  int stars = 0;
  final comment = TextEditingController();
  final who = switch (target) {
    'DRIVER' => order['driver']?['name'] ?? 'your driver',
    'RESTAURANT' => order['restaurantName'] ?? 'the restaurant',
    _ => order['customerName'] ?? 'the customer',
  };
  final ok = await showDialog<bool>(
    context: context,
    builder: (c) => StatefulBuilder(
      builder: (c, setS) => AlertDialog(
        title: Text('Rate $who'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          Row(mainAxisAlignment: MainAxisAlignment.center, children: [
            for (var i = 1; i <= 5; i++)
              IconButton(
                iconSize: 36,
                tooltip: '$i star${i == 1 ? '' : 's'}',
                icon: Icon(i <= stars ? Icons.star : Icons.star_border, color: kaluluOrange),
                onPressed: () => setS(() => stars = i),
              ),
          ]),
          TextField(
            controller: comment,
            maxLength: 500,
            maxLines: 2,
            decoration: const InputDecoration(labelText: 'Comment (optional)'),
          ),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('Not now')),
          FilledButton(onPressed: stars == 0 ? null : () => Navigator.pop(c, true), child: const Text('Send')),
        ],
      ),
    ),
  );
  if (ok != true || !context.mounted) return null;
  final res = await safely(
      context,
      () => Api.instance.post('/api/orders/${order['id']}/rate',
          {'target': target, 'stars': stars, 'comment': comment.text.trim().isEmpty ? null : comment.text.trim()}));
  if (res != null && context.mounted) showSnack(context, 'Thanks for rating!');
  return res;
}

/// "Rate driver" / "Rate restaurant" / "Rate customer" buttons for whatever the viewer can still rate.
class RateButtons extends StatelessWidget {
  final dynamic order;
  final VoidCallback onRated;
  const RateButtons({super.key, required this.order, required this.onRated});

  @override
  Widget build(BuildContext context) {
    final targets = (order['canRate'] as List<dynamic>? ?? const []).cast<String>();
    if (targets.isEmpty) return const SizedBox.shrink();
    return Wrap(spacing: 8, runSpacing: 8, children: [
      for (final t in targets)
        OutlinedButton.icon(
          icon: const Icon(Icons.star_border, color: kaluluOrange),
          label: Text('Rate ${_targetNames[t] ?? t.toLowerCase()}'),
          onPressed: () async {
            final res = await showRateDialog(context, order, t);
            if (res != null) onRated();
          },
        ),
    ]);
  }
}
