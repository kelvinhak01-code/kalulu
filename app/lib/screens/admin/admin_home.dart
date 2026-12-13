import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../common/account_screen.dart';
import '../common/notifications_screen.dart';
import '../customer/orders_tab.dart';
import '../../widgets/photos.dart';
import '../../widgets/ratings.dart';
import 'sos_screen.dart';

/// Kalulu staff app: overview, background checks, restaurants, Sunday payouts, orders.
/// Works on a phone, and in a browser with `flutter run -d chrome`.
class AdminHome extends StatefulWidget {
  const AdminHome({super.key});

  @override
  State<AdminHome> createState() => _AdminHomeState();
}

class _AdminHomeState extends State<AdminHome> {
  int _tab = 0;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Kalulu Admin'), actions: const [NotificationBell()]),
      body: IndexedStack(index: _tab, children: const [
        _OverviewTab(),
        _DriversTab(),
        _RestaurantsTab(),
        _PayoutsTab(),
        _OrdersTab(),
        AccountScreen(),
      ]),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _tab,
        onDestinationSelected: (i) => setState(() => _tab = i),
        labelBehavior: NavigationDestinationLabelBehavior.onlyShowSelected,
        destinations: const [
          NavigationDestination(icon: Icon(Icons.insights), label: 'Overview'),
          NavigationDestination(icon: Icon(Icons.verified_user), label: 'Drivers'),
          NavigationDestination(icon: Icon(Icons.restaurant), label: 'Restaurants'),
          NavigationDestination(icon: Icon(Icons.payments), label: 'Payouts'),
          NavigationDestination(icon: Icon(Icons.receipt_long), label: 'Orders'),
          NavigationDestination(icon: Icon(Icons.person), label: 'Me'),
        ],
      ),
    );
  }
}

class _OverviewTab extends StatelessWidget {
  const _OverviewTab();

  @override
  Widget build(BuildContext context) {
    return LoadView(
      load: () => Api.instance.get('/api/admin/overview'),
      builder: (context, d, reload) => RefreshIndicator(
        onRefresh: reload,
        child: ListView(padding: const EdgeInsets.all(12), children: [
          Card(
            color: (d['openSos'] as num) > 0 ? Colors.red.shade900 : null,
            child: ListTile(
              leading: Icon(Icons.sos, color: (d['openSos'] as num) > 0 ? Colors.white : Colors.grey),
              title: Text((d['openSos'] as num) > 0 ? '${d['openSos']} open SOS alert(s)' : 'No open SOS alerts',
                  style: const TextStyle(fontWeight: FontWeight.bold)),
              subtitle: const Text('Ride safety alerts from passengers and drivers'),
              trailing: const Icon(Icons.chevron_right),
              onTap: () async {
                await Navigator.push(context, MaterialPageRoute(builder: (_) => const SosScreen()));
                reload();
              },
            ),
          ),
          GridView.count(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          crossAxisCount: MediaQuery.of(context).size.width > 700 ? 4 : 2,
          childAspectRatio: 1.4,
          children: [
            StatCard(label: 'Refunds waiting', value: '${d['refundsWaiting']}', icon: Icons.currency_exchange),
            StatCard(label: 'Orders today', value: '${d['ordersToday']}', icon: Icons.receipt),
            StatCard(label: 'Drivers online', value: '${d['driversOnline']}', icon: Icons.two_wheeler),
            StatCard(label: 'Checks waiting', value: '${d['pendingDriverChecks']}', icon: Icons.hourglass_top),
            StatCard(label: 'Restaurants waiting', value: '${d['pendingRestaurants']}', icon: Icons.storefront),
            StatCard(label: 'Service fees (month)', value: money(d['serviceFeesThisMonth']), icon: Icons.savings),
            StatCard(label: 'Plan income (month)', value: money(d['planIncomeThisMonth']), icon: Icons.workspace_premium),
            StatCard(label: 'Customers', value: '${d['customers']}', icon: Icons.people),
            StatCard(label: 'Businesses', value: '${d['businesses']}', icon: Icons.store),
            StatCard(label: 'Restaurants', value: '${d['restaurants']}', icon: Icons.restaurant),
            StatCard(label: 'Drivers', value: '${d['drivers']}', icon: Icons.badge),
          ],
          ),
        ]),
      ),
    );
  }
}

// ---------------------------------------------------------------- Drivers / background checks

class _DriversTab extends StatefulWidget {
  const _DriversTab();

  @override
  State<_DriversTab> createState() => _DriversTabState();
}

class _DriversTabState extends State<_DriversTab> {
  String _status = 'PENDING';
  final _key = GlobalKey<LoadViewState>();

  static const offences = {
    'THEFT': 'Theft',
    'MURDER_OR_ATTEMPTED_MURDER': 'Murder or attempted murder',
    'DOMESTIC_VIOLENCE': 'Domestic violence',
    'RAPE': 'Rape',
    'HUMAN_TRAFFICKING': 'Human trafficking',
    'DRUG_TRAFFICKING': 'Drug trafficking',
    'SERIOUS_PHYSICAL_ASSAULT': 'Serious physical assault',
    'OTHER_SERIOUS_OFFENCE': 'Other serious offence',
  };

  Future<void> _review(dynamic d) async {
    final flagged = <String>{};
    final notes = TextEditingController();
    final decision = await showDialog<String>(
      context: context,
      builder: (c) => StatefulBuilder(
        builder: (c, setS) => AlertDialog(
          title: Text('Background check: ${d['name']}'),
          content: SingleChildScrollView(
            child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text('Phone: ${d['phone']}\nVehicle: ${nice(d['vehicleType'])} ${d['plateNumber'] ?? ''}\n'
                  'Licence: ${d['licenceNumber']}\nNRC: ${d['nrcNumber']}\n'
                  'Police clearance: ${d['policeClearanceNumber']}\n'
                  'Consent given: ${d['consentToBackgroundCheck'] == true ? 'Yes' : 'NO'}\n'
                  'Rating: ${ratingText(d['rating'], d['ratingCount'])}'),
              const SizedBox(height: 8),
              const Text('Document photos (tap to enlarge):', style: TextStyle(fontWeight: FontWeight.bold)),
              const SizedBox(height: 6),
              Wrap(spacing: 8, children: [
                for (final doc in [
                  ['licencePhotoUrl', 'Licence'],
                  ['nrcPhotoUrl', 'NRC'],
                  ['policeClearancePhotoUrl', 'Police clearance'],
                ])
                  Column(mainAxisSize: MainAxisSize.min, children: [
                    GestureDetector(
                      onTap: d[doc[0]] == null ? null : () => showPhoto(context, '${d[doc[0]]}', title: doc[1]),
                      child: ClipRRect(
                        borderRadius: BorderRadius.circular(6),
                        child: AppImage(d[doc[0]], width: 72, height: 72,
                            fallback: const Text('No photo', style: TextStyle(fontSize: 11, color: Colors.red))),
                      ),
                    ),
                    Text(doc[1], style: const TextStyle(fontSize: 11)),
                  ]),
              ]),
              const SizedBox(height: 8),
              const Text('Offences found (any = rejected):', style: TextStyle(fontWeight: FontWeight.bold)),
              ...offences.entries.map((e) => CheckboxListTile(
                    dense: true,
                    contentPadding: EdgeInsets.zero,
                    value: flagged.contains(e.key),
                    title: Text(e.value),
                    onChanged: (v) => setS(() => v == true ? flagged.add(e.key) : flagged.remove(e.key)),
                  )),
              TextField(controller: notes, decoration: const InputDecoration(labelText: 'Notes')),
            ]),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(c), child: const Text('Close')),
            TextButton(
                onPressed: () => Navigator.pop(c, 'REJECTED'),
                style: TextButton.styleFrom(foregroundColor: Colors.red),
                child: const Text('Reject')),
            FilledButton(
                onPressed: flagged.isEmpty ? () => Navigator.pop(c, 'CLEARED') : null, child: const Text('Clear driver')),
          ],
        ),
      ),
    );
    if (decision == null || !mounted) return;
    final res = await safely(
        context,
        () => Api.instance.post('/api/admin/drivers/${d['id']}/review',
            {'decision': decision, 'flaggedOffences': flagged.toList(), 'notes': notes.text.trim()}));
    if (res != null) _key.currentState?.reload();
  }

  @override
  Widget build(BuildContext context) {
    return Column(children: [
      Padding(
        padding: const EdgeInsets.all(8),
        child: SegmentedButton<String>(
          segments: const [
            ButtonSegment(value: 'PENDING', label: Text('Waiting')),
            ButtonSegment(value: 'CLEARED', label: Text('Cleared')),
            ButtonSegment(value: 'REJECTED', label: Text('Rejected')),
          ],
          selected: {_status},
          onSelectionChanged: (v) {
            setState(() => _status = v.first);
            _key.currentState?.reload();
          },
        ),
      ),
      Expanded(
        child: LoadView(
          key: _key,
          load: () => Api.instance.get('/api/admin/drivers', query: {'status': _status}),
          builder: (context, data, reload) {
            final list = data as List<dynamic>;
            return RefreshIndicator(
              onRefresh: reload,
              child: list.isEmpty
                  ? const EmptyState(icon: Icons.badge, text: 'No drivers here')
                  : ListView.builder(
                      itemCount: list.length,
                      itemBuilder: (context, i) {
                        final d = list[i];
                        return ListTile(
                          leading: Icon(vehicleIcon(d['vehicleType']), color: kaluluOrange),
                          title: Text('${d['name']} · ${d['phone']}'),
                          subtitle: Text('${nice(d['vehicleType'])} ${d['plateNumber'] ?? ''} · ${d['city'] ?? ''}'
                              '${d['flaggedOffences'] != null ? '\nFlagged: ${d['flaggedOffences']}' : ''}'),
                          trailing: StatusChip('${d['checkStatus']}'),
                          onTap: () => _review(d),
                        );
                      },
                    ),
            );
          },
        ),
      ),
    ]);
  }
}

// ---------------------------------------------------------------- Restaurants

class _RestaurantsTab extends StatelessWidget {
  const _RestaurantsTab();

  @override
  Widget build(BuildContext context) {
    return LoadView(
      load: () => Api.instance.get('/api/admin/restaurants'),
      builder: (context, data, reload) {
        final list = data as List<dynamic>;
        return RefreshIndicator(
          onRefresh: reload,
          child: list.isEmpty
              ? const EmptyState(icon: Icons.restaurant, text: 'No restaurants yet')
              : ListView.builder(
                  itemCount: list.length,
                  itemBuilder: (context, i) {
                    final r = list[i];
                    return ExpansionTile(
                      leading: Icon(Icons.restaurant, color: r['approved'] == true ? kaluluGreen : Colors.amber.shade800),
                      title: Text('${r['name']}'),
                      subtitle: Text('${r['city'] ?? ''} · ${nice(r['plan'])}'
                          '${r['proRequested'] == true ? ' · wants PRO' : ''}'
                          '${r['approved'] == true ? '' : ' · waiting approval'}'),
                      children: [
                        ListTile(
                          title: Text('Owner: ${r['ownerName']} · ${r['ownerPhone']}'),
                          subtitle: Text('${r['address'] ?? ''}\nPlan paid until: ${r['planPaidUntil'] ?? '-'}'),
                        ),
                        Wrap(spacing: 8, children: [
                          r['approved'] == true
                              ? OutlinedButton(
                                  onPressed: () async {
                                    await safely(context, () =>
                                        Api.instance.post('/api/admin/restaurants/${r['id']}/approve', null, {'approved': 'false'}));
                                    reload();
                                  },
                                  child: const Text('Hide'))
                              : FilledButton(
                                  onPressed: () async {
                                    await safely(context, () =>
                                        Api.instance.post('/api/admin/restaurants/${r['id']}/approve', null, {'approved': 'true'}));
                                    reload();
                                  },
                                  child: const Text('Approve')),
                          OutlinedButton(
                            onPressed: () async {
                              final plan = await showDialog<String>(
                                context: context,
                                builder: (c) => SimpleDialog(
                                  title: const Text('Set plan (after payment is agreed)'),
                                  children: ['FREE', 'STANDARD', 'PLUS', 'PREMIUM', 'PRO']
                                      .map((p) => SimpleDialogOption(
                                          onPressed: () => Navigator.pop(c, p), child: Text(nice(p))))
                                      .toList(),
                                ),
                              );
                              if (plan == null || !context.mounted) return;
                              await safely(context, () =>
                                  Api.instance.post('/api/admin/restaurants/${r['id']}/plan', {'plan': plan, 'months': 1}));
                              reload();
                            },
                            child: const Text('Set plan'),
                          ),
                        ]),
                        const SizedBox(height: 8),
                      ],
                    );
                  },
                ),
        );
      },
    );
  }
}

// ---------------------------------------------------------------- Payouts

class _PayoutsTab extends StatelessWidget {
  const _PayoutsTab();

  @override
  Widget build(BuildContext context) {
    return LoadView(
      load: () => Api.instance.get('/api/admin/payouts'),
      builder: (context, data, reload) {
        final list = data as List<dynamic>;
        return RefreshIndicator(
          onRefresh: reload,
          child: ListView(children: [
            Padding(
              padding: const EdgeInsets.all(12),
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                const Text('Payouts are created automatically every Sunday at 06:00 for the week before '
                    '(Sunday to Saturday). You can also create them now.'),
                const SizedBox(height: 8),
                FilledButton.icon(
                  icon: const Icon(Icons.calculate),
                  label: const Text('Create payouts for last week'),
                  onPressed: () async {
                    final res = await safely(context, () => Api.instance.post('/api/admin/payouts/generate'));
                    if (res != null && context.mounted) {
                      showSnack(context, 'Created ${res['created']} payouts for week starting ${res['weekStart']}');
                    }
                    reload();
                  },
                ),
              ]),
            ),
            if (list.isEmpty) const Padding(padding: EdgeInsets.all(24), child: Text('No payouts yet')),
            ...list.map((p) => ListTile(
                  leading: Icon(p['payeeType'] == 'DRIVER' ? Icons.two_wheeler : Icons.restaurant, color: kaluluOrange),
                  title: Text('${p['payeeName']} · ${money(p['net'])}'),
                  subtitle: Text('${p['periodStart']} to ${p['periodEnd']} · ${p['jobs']} jobs · '
                      'gross ${money(p['gross'])}, cash held ${money(p['cashCollected'])}'
                      '${(p['net'] as num) < 0 ? '\nOWES KALULU' : ''}'),
                  trailing: p['status'] == 'PAID'
                      ? const StatusChip('PAID')
                      : FilledButton(
                          onPressed: () async {
                            final ref = TextEditingController();
                            final ok = await showDialog<bool>(
                              context: context,
                              builder: (c) => AlertDialog(
                                title: Text('Pay ${p['payeeName']} ${money(p['net'])}'),
                                content: TextField(
                                  controller: ref,
                                  decoration: const InputDecoration(
                                      labelText: 'Mobile money transaction ID',
                                      helperText: 'Leave empty to send automatically (if transfers are enabled)'),
                                ),
                                actions: [
                                  TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('Cancel')),
                                  FilledButton(onPressed: () => Navigator.pop(c, true), child: const Text('Mark paid')),
                                ],
                              ),
                            );
                            if (ok != true || !context.mounted) return;
                            await safely(context, () => Api.instance.post('/api/admin/payouts/${p['id']}/pay',
                                {'reference': ref.text.trim().isEmpty ? null : ref.text.trim()}));
                            reload();
                          },
                          child: const Text('Pay'),
                        ),
                )),
          ]),
        );
      },
    );
  }
}

// ---------------------------------------------------------------- Orders

class _OrdersTab extends StatelessWidget {
  const _OrdersTab();

  @override
  Widget build(BuildContext context) {
    return LoadView(
      load: () => Api.instance.get('/api/admin/orders'),
      builder: (context, data, reload) {
        final list = data as List<dynamic>;
        return RefreshIndicator(
          onRefresh: reload,
          child: list.isEmpty
              ? const EmptyState(icon: Icons.receipt_long, text: 'No orders yet')
              : ListView.builder(
                  itemCount: list.length,
                  itemBuilder: (context, i) {
                    final o = list[i];
                    final waiting = o['paymentStatus'] == 'REFUND_DUE';
                    return OrderCard(
                      order: o,
                      trailing: !waiting
                          ? null
                          : TextButton(
                              onPressed: () async {
                                final res = await safely(
                                    context, () => Api.instance.post('/api/admin/orders/${o['id']}/refund'));
                                if (res == null || !context.mounted) return;
                                showSnack(context,
                                    res['paymentStatus'] == 'REFUNDED' ? 'Refund sent' : 'Refund failed again. See server log.',
                                    error: res['paymentStatus'] != 'REFUNDED');
                                reload();
                              },
                              child: const Text('Retry\nrefund', textAlign: TextAlign.center),
                            ),
                    );
                  },
                ),
        );
      },
    );
  }
}
