import 'dart:async';

import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../../widgets/photos.dart';
import '../../widgets/ratings.dart';
import '../../widgets/sos.dart';
import '../common/account_screen.dart';
import '../common/notifications_screen.dart';
import 'driver_profile_screen.dart';

/// Driver app: Jobs (go online, accept, deliver), Earnings (graph + Sunday payouts), Account.
class DriverHome extends StatefulWidget {
  const DriverHome({super.key});

  @override
  State<DriverHome> createState() => _DriverHomeState();
}

class _DriverHomeState extends State<DriverHome> {
  int _tab = 0;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Kalulu Driver'), actions: const [NotificationBell()]),
      body: IndexedStack(index: _tab, children: [
        const _JobsTab(),
        const _EarningsTab(),
        AccountScreen(extra: [
          ListTile(
            leading: const Icon(Icons.badge),
            title: const Text('My driver details'),
            onTap: () async {
              final res = await safely(context, () => Api.instance.get('/api/driver/profile'));
              if (res == null || !context.mounted) return;
              Navigator.push(
                  context, MaterialPageRoute(builder: (_) => DriverProfileScreen(existing: res['profile'])));
            },
          ),
        ]),
      ]),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _tab,
        onDestinationSelected: (i) => setState(() => _tab = i),
        destinations: const [
          NavigationDestination(icon: Icon(Icons.work), label: 'Jobs'),
          NavigationDestination(icon: Icon(Icons.bar_chart), label: 'Earnings'),
          NavigationDestination(icon: Icon(Icons.person), label: 'Account'),
        ],
      ),
    );
  }
}

// ---------------------------------------------------------------- Jobs

class _JobsTab extends StatefulWidget {
  const _JobsTab();

  @override
  State<_JobsTab> createState() => _JobsTabState();
}

class _JobsTabState extends State<_JobsTab> {
  dynamic _profile;
  dynamic _current;
  List<dynamic> _jobs = [];
  bool _loading = true;
  Timer? _timer;

  bool get _online => _profile?['online'] == true;

  @override
  void initState() {
    super.initState();
    _refresh();
    // Every 10 seconds: send GPS position (for live tracking) and look for new jobs.
    _timer = Timer.periodic(const Duration(seconds: 10), (_) => _tick());
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  Future<void> _tick() async {
    if (!_online) return;
    final me = await currentLatLng();
    if (me != null) {
      try {
        await Api.instance.post('/api/driver/location', {'lat': me.latitude, 'lng': me.longitude});
      } catch (_) {}
    }
    await _refresh(quiet: true);
  }

  Future<void> _refresh({bool quiet = false}) async {
    try {
      final p = await Api.instance.get('/api/driver/profile');
      dynamic current;
      List<dynamic> jobs = [];
      if (p['profile'] != null) {
        current = (await Api.instance.get('/api/driver/jobs/current'))['order'];
        if (current == null && p['profile']['online'] == true) {
          jobs = await Api.instance.get('/api/driver/jobs') as List<dynamic>;
        }
      }
      if (!mounted) return;
      setState(() {
        _profile = p['profile'];
        _current = current;
        _jobs = jobs;
        _loading = false;
      });
    } on ApiError catch (e) {
      if (!mounted) return;
      setState(() => _loading = false);
      if (!quiet) showSnack(context, e.message, error: true);
    }
  }

  Future<void> _setOnline(bool online) async {
    final me = online ? await currentLatLng() : null;
    if (online && me == null && mounted) {
      showSnack(context, 'Turn on GPS so customers can track you', error: true);
    }
    if (!mounted) return;
    final res = await safely(context,
        () => Api.instance.post('/api/driver/online', {'online': online, 'lat': me?.latitude, 'lng': me?.longitude}));
    if (res != null) _refresh();
  }

  Future<dynamic> _action(String path, [Object? body]) async {
    final res = await safely(context, () => Api.instance.post(path, body));
    if (res != null) _refresh();
    return res;
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    if (_profile == null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            const Icon(Icons.badge, size: 64, color: kaluluOrange),
            const SizedBox(height: 12),
            const Text('Complete your driver details and background check to start earning.',
                textAlign: TextAlign.center),
            const SizedBox(height: 16),
            FilledButton(
              onPressed: () async {
                await Navigator.push(context, MaterialPageRoute(builder: (_) => const DriverProfileScreen()));
                _refresh();
              },
              child: const Text('Complete my details'),
            ),
          ]),
        ),
      );
    }
    final check = _profile['checkStatus'];
    return RefreshIndicator(
      onRefresh: _refresh,
      child: ListView(padding: const EdgeInsets.all(12), children: [
        if (check == 'PENDING')
          Card(
            color: Colors.amber.shade50,
            child: const ListTile(
              leading: Icon(Icons.hourglass_top),
              title: Text('Background check in progress'),
              subtitle: Text('We will notify you when you are approved to drive.'),
            ),
          ),
        if (check == 'REJECTED')
          Card(
            color: Colors.red.shade50,
            child: const ListTile(
              leading: Icon(Icons.block, color: Colors.red),
              title: Text('Not approved'),
              subtitle: Text('Your background check was not successful. Contact Kalulu support.'),
            ),
          ),
        Card(
          child: SwitchListTile(
            secondary: Icon(vehicleIcon(_profile['vehicleType']), color: _online ? kaluluGreen : Colors.grey),
            title: Text(_online ? 'You are online' : 'You are offline',
                style: const TextStyle(fontWeight: FontWeight.bold)),
            subtitle: Text(_online ? 'Looking for jobs near you' : 'Go online to receive jobs'),
            value: _online,
            onChanged: check == 'CLEARED' ? _setOnline : null,
          ),
        ),
        if (_current != null) _CurrentJob(order: _current, onAction: _action),
        if (_current == null && _online) ...[
          const Padding(
            padding: EdgeInsets.fromLTRB(4, 12, 4, 4),
            child: Text('Available jobs', style: TextStyle(fontWeight: FontWeight.bold, fontSize: 16)),
          ),
          if (_jobs.isEmpty)
            const Padding(
              padding: EdgeInsets.all(24),
              child: Text('No jobs near you right now. New jobs appear automatically.', textAlign: TextAlign.center),
            ),
          ..._jobs.map((j) {
            final o = j['order'];
            return Card(
              child: ListTile(
                leading: Icon(serviceIcons[o['serviceType']], color: kaluluOrange),
                title: Text('${serviceNames[o['serviceType']]} · earn ${money(o['deliveryFee'])}',
                    style: const TextStyle(fontWeight: FontWeight.bold)),
                subtitle: Text('${j['kmToPickup']} km to pickup · trip ${o['distanceKm']} km\n'
                    'From: ${o['pickup']?['label'] ?? o['pickup']?['address'] ?? 'map pin'}'
                    '${o['weightKg'] != null ? ' · ${o['weightKg']} kg' : ''}'),
                isThreeLine: true,
                trailing: FilledButton(
                  onPressed: () => _action('/api/driver/jobs/${o['id']}/accept'),
                  child: const Text('Accept'),
                ),
              ),
            );
          }),
        ],
      ]),
    );
  }
}

class _CurrentJob extends StatelessWidget {
  final dynamic order;
  final Future<dynamic> Function(String path, [Object? body]) onAction;
  const _CurrentJob({required this.order, required this.onAction});

  /// Drop-off: ask for the customer's PIN (or a photo), then offer to rate the customer.
  Future<void> _finish(BuildContext context) async {
    final o = order;
    final path = '/api/driver/jobs/${o['id']}/delivered';
    dynamic res;
    if (o['needsProof'] == true) {
      final proof = await showDialog<Map<String, dynamic>>(context: context, builder: (_) => const _ProofDialog());
      if (proof == null || !context.mounted) return;
      res = await onAction(path, proof);
    } else {
      res = await onAction(path);
    }
    if (res == null || !context.mounted) return;
    showSnack(context, 'Job done. Well done!');
    if ((res['canRate'] as List? ?? []).contains('CUSTOMER')) await showRateDialog(context, res, 'CUSTOMER');
  }

  @override
  Widget build(BuildContext context) {
    final o = order;
    final s = o['status'];
    final pickedUp = s == 'PICKED_UP';
    final food = o['serviceType'] == 'FOOD_DELIVERY';
    final target = pickedUp ? o['dropoff'] : o['pickup'];
    final stops = o['stops'] as List<dynamic>;
    return Card(
      color: kaluluOrange.withOpacity(0.06),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Row(children: [
            Expanded(
              child: Text('Current job · ${o['code']}', style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 16)),
            ),
            StatusChip('$s'),
          ]),
          const SizedBox(height: 8),
          Text('${serviceNames[o['serviceType']]} · you earn ${money(o['deliveryFee'])}'),
          if (o['paymentMethod'] == 'CASH')
            Text('Collect cash: ${money(o['total'])}',
                style: const TextStyle(fontWeight: FontWeight.bold, color: Colors.red)),
          const Divider(),
          Text('Pickup: ${o['pickup']?['label'] ?? ''} ${o['pickup']?['address'] ?? ''}'),
          for (var i = 0; i < stops.length; i++) Text('Stop ${i + 1}: ${stops[i]['label'] ?? stops[i]['address'] ?? 'map pin'}'),
          Text('Drop-off: ${o['dropoff']?['label'] ?? ''} ${o['dropoff']?['address'] ?? ''}'),
          if (o['itemDescription'] != null) Text('Item: ${o['itemDescription']} (${o['weightKg']} kg)'),
          if ((o['items'] as List).isNotEmpty)
            Text((o['items'] as List).map((i) => '${i['quantity']}x ${i['name']}').join(', ')),
          Text('Customer: ${o['customerName']} ${o['customerPhone']} · ${ratingText(o['customerRating'])}'),
          if (o['recipientName'] != null && '${o['recipientName']}'.isNotEmpty)
            Text('Receiver: ${o['recipientName']} ${o['recipientPhone'] ?? ''}'),
          if (o['notes'] != null) Text('Note: ${o['notes']}', style: const TextStyle(fontStyle: FontStyle.italic)),
          if (food && !pickedUp && s != 'READY')
            const Padding(
              padding: EdgeInsets.only(top: 8),
              child: Text('Head to the restaurant. The food is still being prepared.'),
            ),
          const SizedBox(height: 10),
          Wrap(spacing: 8, runSpacing: 8, children: [
            if (target != null && target['lat'] != null)
              OutlinedButton.icon(
                icon: const Icon(Icons.navigation),
                label: Text(pickedUp ? 'Navigate to drop-off' : 'Navigate to pickup'),
                onPressed: () => openDirections((target['lat'] as num).toDouble(), (target['lng'] as num).toDouble()),
              ),
            OutlinedButton.icon(
              icon: const Icon(Icons.call),
              label: const Text('Call customer'),
              onPressed: () => callPhone('${o['customerPhone']}'),
            ),
            if (!pickedUp && (!food || s == 'READY'))
              FilledButton(
                onPressed: () => onAction('/api/driver/jobs/${o['id']}/picked-up'),
                child: Text(o['serviceType'] == 'RIDE' ? 'Passenger on board' : 'Picked up'),
              ),
            if (pickedUp)
              FilledButton(
                style: FilledButton.styleFrom(backgroundColor: kaluluGreen),
                onPressed: () => _finish(context),
                child: Text(o['serviceType'] == 'RIDE' ? 'Trip finished' : 'Delivered'),
              ),
            if (o['serviceType'] == 'RIDE') SosButton(orderId: o['id'] as int),
          ]),
          if (pickedUp && o['needsProof'] == true)
            const Padding(
              padding: EdgeInsets.only(top: 8),
              child: Text('At drop-off, ask for the 4-digit PIN from the customer\'s app. '
                  'If nobody is there, you can take a photo instead.',
                  style: TextStyle(fontSize: 12, color: Colors.grey)),
            ),
        ]),
      ),
    );
  }
}

/// Proof of delivery: PIN from the customer, or a photo when nobody is there.
/// Returns {"pin": "1234"} or {"photoKey": "..."}.
class _ProofDialog extends StatefulWidget {
  const _ProofDialog();

  @override
  State<_ProofDialog> createState() => _ProofDialogState();
}

class _ProofDialogState extends State<_ProofDialog> {
  final _pin = TextEditingController();
  bool _uploading = false;

  Future<void> _photo() async {
    setState(() => _uploading = true);
    final f = await pickAndUpload(context, 'DELIVERY_PROOF', kIsWebSafeCamera);
    if (!mounted) return;
    setState(() => _uploading = false);
    if (f != null) Navigator.pop(context, {'photoKey': f['key']});
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Confirm delivery'),
      content: Column(mainAxisSize: MainAxisSize.min, children: [
        const Text("Ask for the 4-digit PIN shown in the customer's app."),
        const SizedBox(height: 12),
        TextField(
          controller: _pin,
          autofocus: true,
          keyboardType: TextInputType.number,
          maxLength: 4,
          textAlign: TextAlign.center,
          style: const TextStyle(fontSize: 28, letterSpacing: 12),
          decoration: const InputDecoration(labelText: 'PIN', counterText: ''),
          onChanged: (_) => setState(() {}),
        ),
        const SizedBox(height: 8),
        TextButton.icon(
          onPressed: _uploading ? null : _photo,
          icon: _uploading
              ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
              : const Icon(Icons.photo_camera),
          label: const Text('Nobody there? Take a photo instead'),
        ),
      ]),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context), child: const Text('Cancel')),
        FilledButton(
          onPressed: _pin.text.trim().length == 4 ? () => Navigator.pop(context, {'pin': _pin.text.trim()}) : null,
          child: const Text('Confirm'),
        ),
      ],
    );
  }
}

// ---------------------------------------------------------------- Earnings

class _EarningsTab extends StatefulWidget {
  const _EarningsTab();

  @override
  State<_EarningsTab> createState() => _EarningsTabState();
}

class _EarningsTabState extends State<_EarningsTab> {
  String _period = 'WEEKLY';
  final _key = GlobalKey<LoadViewState>();

  @override
  Widget build(BuildContext context) {
    return LoadView(
      key: _key,
      load: () => Api.instance.get('/api/driver/earnings', query: {'period': _period}),
      builder: (context, d, reload) {
        final bars = d['bars'] as List<dynamic>;
        final payouts = d['payouts'] as List<dynamic>;
        final maxY = bars.fold<double>(10, (m, b) => (b['amount'] as num).toDouble() > m ? (b['amount'] as num).toDouble() : m);
        return RefreshIndicator(
          onRefresh: reload,
          child: ListView(padding: const EdgeInsets.all(12), children: [
            GridView.count(
              crossAxisCount: 2,
              shrinkWrap: true,
              physics: const NeverScrollableScrollPhysics(),
              childAspectRatio: 1.6,
              children: [
                StatCard(label: 'Today', value: money(d['today']), icon: Icons.today),
                StatCard(label: 'This week (${d['jobsThisWeek']} jobs)', value: money(d['thisWeek']), icon: Icons.date_range),
                StatCard(label: 'All time', value: money(d['total']), icon: Icons.savings),
                StatCard(label: 'Next payout (Sunday)', value: '${d['nextPayoutDate']}', icon: Icons.event),
              ],
            ),
            const SizedBox(height: 12),
            SegmentedButton<String>(
              segments: const [
                ButtonSegment(value: 'WEEKLY', label: Text('Weekly')),
                ButtonSegment(value: 'MONTHLY', label: Text('Monthly')),
                ButtonSegment(value: 'ANNUAL', label: Text('Annual')),
              ],
              selected: {_period},
              onSelectionChanged: (v) {
                setState(() => _period = v.first);
                _key.currentState?.reload();
              },
            ),
            const SizedBox(height: 16),
            SizedBox(
              height: 220,
              child: BarChart(BarChartData(
                maxY: maxY * 1.2,
                gridData: const FlGridData(show: true, drawVerticalLine: false),
                borderData: FlBorderData(show: false),
                barTouchData: BarTouchData(
                  touchTooltipData: BarTouchTooltipData(
                    getTooltipItem: (group, gi, rod, ri) => BarTooltipItem(
                        '${bars[group.x]['label']}\n${money(rod.toY)}', const TextStyle(color: Colors.white)),
                  ),
                ),
                titlesData: FlTitlesData(
                  topTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                  rightTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                  leftTitles: AxisTitles(
                    sideTitles: SideTitles(
                      showTitles: true,
                      reservedSize: 44,
                      getTitlesWidget: (v, meta) => Text('K${v.toInt()}', style: const TextStyle(fontSize: 10)),
                    ),
                  ),
                  bottomTitles: AxisTitles(
                    sideTitles: SideTitles(
                      showTitles: true,
                      reservedSize: 28,
                      getTitlesWidget: (v, meta) {
                        final i = v.toInt();
                        if (i < 0 || i >= bars.length) return const SizedBox();
                        // Show every second label for 12 bars so they fit
                        if (bars.length > 6 && i % 2 == 1) return const SizedBox();
                        return Padding(
                          padding: const EdgeInsets.only(top: 6),
                          child: Text('${bars[i]['label']}', style: const TextStyle(fontSize: 10)),
                        );
                      },
                    ),
                  ),
                ),
                barGroups: [
                  for (var i = 0; i < bars.length; i++)
                    BarChartGroupData(x: i, barRods: [
                      BarChartRodData(
                        toY: (bars[i]['amount'] as num).toDouble(),
                        color: kaluluOrange,
                        width: bars.length > 6 ? 12 : 28,
                        borderRadius: BorderRadius.circular(4),
                      ),
                    ]),
                ],
              )),
            ),
            const SizedBox(height: 16),
            const Text('Sunday payouts', style: TextStyle(fontWeight: FontWeight.bold, fontSize: 16)),
            if (payouts.isEmpty) const Padding(padding: EdgeInsets.all(12), child: Text('No payouts yet')),
            ...payouts.map((p) => ListTile(
                  leading: const Icon(Icons.account_balance_wallet, color: kaluluOrange),
                  title: Text('${p['periodStart']} to ${p['periodEnd']}'),
                  subtitle: Text('${p['jobs']} jobs · earned ${money(p['gross'])}'
                      '${(p['cashCollected'] as num) > 0 ? ' · cash held ${money(p['cashCollected'])}' : ''}'),
                  trailing: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.end, children: [
                    Text(money(p['net']), style: const TextStyle(fontWeight: FontWeight.bold)),
                    StatusChip('${p['status']}'),
                  ]),
                )),
          ]),
        );
      },
    );
  }
}
