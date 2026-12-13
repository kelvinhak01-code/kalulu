import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';

/// Safety alerts from the SOS button. Open alerts first: call the person, check the map, then mark handled.
class SosScreen extends StatefulWidget {
  const SosScreen({super.key});

  @override
  State<SosScreen> createState() => _SosScreenState();
}

class _SosScreenState extends State<SosScreen> {
  final _key = GlobalKey<LoadViewState>();

  Future<void> _resolve(dynamic a) async {
    final note = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('Mark as handled'),
        content: TextField(
          controller: note,
          maxLines: 3,
          decoration: const InputDecoration(labelText: 'What happened?', hintText: 'e.g. called passenger, all fine'),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('Cancel')),
          FilledButton(onPressed: () => Navigator.pop(c, true), child: const Text('Handled')),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    final res = await safely(context, () => Api.instance.post('/api/admin/sos/${a['id']}/resolve', {'note': note.text.trim()}));
    if (res != null) _key.currentState?.reload();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('SOS alerts')),
      body: LoadView(
        key: _key,
        load: () => Api.instance.get('/api/admin/sos'),
        builder: (context, data, reload) {
          final list = data as List<dynamic>;
          return RefreshIndicator(
            onRefresh: reload,
            child: list.isEmpty
                ? const EmptyState(icon: Icons.verified_user, text: 'No SOS alerts')
                : ListView.builder(
                    itemCount: list.length,
                    itemBuilder: (context, i) {
                      final a = list[i];
                      final open = a['resolvedAt'] == null;
                      final when = DateTime.tryParse('${a['updatedAt']}')?.toLocal();
                      return Card(
                        color: open ? Colors.red.shade900.withValues(alpha: 0.5) : null,
                        margin: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                        child: Padding(
                          padding: const EdgeInsets.all(12),
                          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                            Row(children: [
                              Icon(Icons.sos, color: open ? Colors.white : Colors.grey),
                              const SizedBox(width: 8),
                              Expanded(
                                child: Text('Ride ${a['orderCode']} · ${nice(a['raisedByRole'])}',
                                    style: const TextStyle(fontWeight: FontWeight.bold)),
                              ),
                              StatusChip(open ? 'OPEN' : 'HANDLED'),
                            ]),
                            const SizedBox(height: 6),
                            Text('Pressed by ${a['raisedByName']} (${a['raisedByPhone']})'
                                '${when == null ? '' : ' · last at ${DateFormat('d MMM, HH:mm').format(when)}'}'),
                            Text('Passenger: ${a['customerName']} ${a['customerPhone']}'),
                            if (a['driverName'] != null) Text('Driver: ${a['driverName']} ${a['driverPhone']}'),
                            if (!open) Text('Handled by ${a['resolvedBy']}: ${a['note'] ?? ''}',
                                style: const TextStyle(fontStyle: FontStyle.italic)),
                            const SizedBox(height: 8),
                            Wrap(spacing: 8, runSpacing: 8, children: [
                              OutlinedButton.icon(
                                icon: const Icon(Icons.call),
                                label: Text('Call ${a['raisedByName']}'),
                                onPressed: () => callPhone('${a['raisedByPhone']}'),
                              ),
                              if (a['lat'] != null)
                                OutlinedButton.icon(
                                  icon: const Icon(Icons.map),
                                  label: const Text('Location'),
                                  onPressed: () =>
                                      openDirections((a['lat'] as num).toDouble(), (a['lng'] as num).toDouble()),
                                ),
                              if (open)
                                FilledButton(onPressed: () => _resolve(a), child: const Text('Mark handled')),
                            ]),
                          ]),
                        ),
                      );
                    },
                  ),
          );
        },
      ),
    );
  }
}
