import 'dart:async';

import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../../widgets/photos.dart';
import '../../widgets/ratings.dart';
import '../common/account_screen.dart';
import '../common/notifications_screen.dart';
import 'restaurant_setup_screen.dart';

/// Restaurant app: Dashboard (order tracking & stats), Orders, Menu slots, Plan.
class RestaurantHome extends StatefulWidget {
  const RestaurantHome({super.key});

  @override
  State<RestaurantHome> createState() => _RestaurantHomeState();
}

class _RestaurantHomeState extends State<RestaurantHome> {
  int _tab = 0;
  dynamic _restaurant;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _loadRestaurant();
  }

  Future<void> _loadRestaurant() async {
    if (_restaurant == null) setState(() => _loading = true);
    final res = await safely(context, () => Api.instance.get('/api/restaurant-owner/restaurant'));
    if (!mounted) return;
    setState(() {
      _restaurant = res?['restaurant'];
      _loading = false;
    });
  }

  Future<void> _edit() async {
    final saved = await Navigator.push(
        context, MaterialPageRoute(builder: (_) => RestaurantSetupScreen(existing: _restaurant)));
    if (saved != null) _loadRestaurant();
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Scaffold(body: Center(child: CircularProgressIndicator()));
    if (_restaurant == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Welcome to Kalulu')),
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              const Icon(Icons.restaurant, size: 64, color: kaluluOrange),
              const SizedBox(height: 12),
              const Text('Set up your restaurant to start selling on Kalulu Eats.', textAlign: TextAlign.center),
              const SizedBox(height: 16),
              FilledButton(onPressed: _edit, child: const Text('Set up my restaurant')),
              TextButton(onPressed: _loadRestaurant, child: const Text('Refresh')),
            ]),
          ),
        ),
      );
    }
    final pages = [
      _DashboardTab(onEdit: _edit),
      const _OrdersTab(),
      const _MenuTab(),
      _PlanTab(onChanged: _loadRestaurant),
      AccountScreen(extra: [
        ListTile(
          leading: const Icon(Icons.edit),
          title: const Text('Restaurant details'),
          onTap: _edit,
        ),
      ]),
    ];
    return Scaffold(
      appBar: AppBar(title: Text('${_restaurant['name']}'), actions: const [NotificationBell()]),
      body: IndexedStack(index: _tab, children: pages),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _tab,
        onDestinationSelected: (i) => setState(() => _tab = i),
        destinations: const [
          NavigationDestination(icon: Icon(Icons.dashboard), label: 'Dashboard'),
          NavigationDestination(icon: Icon(Icons.receipt_long), label: 'Orders'),
          NavigationDestination(icon: Icon(Icons.menu_book), label: 'Menu'),
          NavigationDestination(icon: Icon(Icons.workspace_premium), label: 'Plan'),
          NavigationDestination(icon: Icon(Icons.person), label: 'Account'),
        ],
      ),
    );
  }
}

// ---------------------------------------------------------------- Dashboard

class _DashboardTab extends StatelessWidget {
  final VoidCallback onEdit;
  const _DashboardTab({required this.onEdit});

  @override
  Widget build(BuildContext context) {
    return LoadView(
      load: () => Api.instance.get('/api/restaurant-owner/dashboard'),
      builder: (context, d, reload) {
        final r = d['restaurant'];
        final days = d['last7Days'] as List<dynamic>;
        final maxCount = days.fold<num>(1, (m, e) => (e['count'] as num) > m ? e['count'] as num : m);
        return RefreshIndicator(
          onRefresh: reload,
          child: ListView(padding: const EdgeInsets.all(12), children: [
            if (r['approved'] != true)
              Card(
                color: Colors.amber.shade50,
                child: const ListTile(
                  leading: Icon(Icons.hourglass_top),
                  title: Text('Waiting for approval'),
                  subtitle: Text('Kalulu will review your restaurant. Customers will see it once approved.'),
                ),
              ),
            SwitchListTile(
              title: Text(r['open'] == true ? 'Open for orders' : 'Closed'),
              subtitle: const Text('Turn off when you are not taking orders'),
              value: r['open'] == true,
              onChanged: (v) async {
                await safely(context, () => Api.instance.post('/api/restaurant-owner/restaurant/open', null, {'open': '$v'}));
                reload();
              },
            ),
            GridView.count(
              crossAxisCount: 2,
              shrinkWrap: true,
              physics: const NeverScrollableScrollPhysics(),
              childAspectRatio: 1.5,
              children: [
                StatCard(label: 'Orders today', value: '${d['ordersToday']}', icon: Icons.today),
                StatCard(label: 'Active orders', value: '${d['activeOrders']}', icon: Icons.local_fire_department),
                StatCard(label: 'Orders this week', value: '${d['ordersThisWeek']}', icon: Icons.date_range),
                StatCard(label: 'Orders this month', value: '${d['ordersThisMonth']}', icon: Icons.calendar_month),
                StatCard(label: 'Sales this month', value: money(d['salesThisMonth']), icon: Icons.payments),
                StatCard(
                    label: 'Menu slots used',
                    value: '${d['slotsUsed']} / ${d['slotsMax'] ?? '∞'}',
                    icon: Icons.menu_book),
              ],
            ),
            const SizedBox(height: 8),
            const Text('Orders - last 7 days', style: TextStyle(fontWeight: FontWeight.bold)),
            const SizedBox(height: 8),
            SizedBox(
              height: 120,
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: days.map((e) {
                  final c = e['count'] as num;
                  final date = DateTime.parse('${e['date']}');
                  return Expanded(
                    child: Column(mainAxisAlignment: MainAxisAlignment.end, children: [
                      Text('$c', style: const TextStyle(fontSize: 11)),
                      Container(
                        height: 80 * c / maxCount + 2,
                        margin: const EdgeInsets.symmetric(horizontal: 4),
                        color: kaluluOrange,
                      ),
                      Text(['Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa', 'Su'][date.weekday - 1],
                          style: const TextStyle(fontSize: 11)),
                    ]),
                  );
                }).toList(),
              ),
            ),
            const SizedBox(height: 16),
            const Text('Top items this month', style: TextStyle(fontWeight: FontWeight.bold)),
            if ((d['topItems'] as List).isEmpty) const Text('No sales yet'),
            ...(d['topItems'] as List<dynamic>).map((t) => ListTile(
                  dense: true,
                  leading: const Icon(Icons.star, color: kaluluOrange),
                  title: Text('${t['name']}'),
                  trailing: Text('${t['quantity']} sold'),
                )),
          ]),
        );
      },
    );
  }
}

// ---------------------------------------------------------------- Orders

class _OrdersTab extends StatefulWidget {
  const _OrdersTab();

  @override
  State<_OrdersTab> createState() => _OrdersTabState();
}

class _OrdersTabState extends State<_OrdersTab> {
  final _key = GlobalKey<LoadViewState>();
  Timer? _timer;
  bool _history = false;

  @override
  void initState() {
    super.initState();
    // New orders appear automatically
    _timer = Timer.periodic(const Duration(seconds: 15), (_) => _key.currentState?.reload());
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  Future<void> _act(dynamic o, String action) async {
    final res = await safely(context, () => Api.instance.post('/api/restaurant-owner/orders/${o['id']}/$action'));
    if (res != null) _key.currentState?.reload();
  }

  List<Widget> _buttons(dynamic o) {
    final s = o['status'];
    final pickup = o['serviceType'] == 'PICKUP';
    if (s == 'PLACED') {
      return [
        TextButton(onPressed: () => _act(o, 'reject'), child: const Text('Reject')),
        FilledButton(onPressed: () => _act(o, 'accept'), child: const Text('Accept')),
      ];
    }
    if (s == 'ACCEPTED') return [FilledButton(onPressed: () => _act(o, 'preparing'), child: const Text('Start preparing'))];
    if (s == 'PREPARING') return [FilledButton(onPressed: () => _act(o, 'ready'), child: const Text('Food is ready'))];
    if (s == 'READY' && pickup) {
      return [FilledButton(onPressed: () => _act(o, 'collected'), child: const Text('Customer collected'))];
    }
    if (s == 'READY') return [const Text('Waiting for driver')];
    return [];
  }

  @override
  Widget build(BuildContext context) {
    return Column(children: [
      Padding(
        padding: const EdgeInsets.all(8),
        child: SegmentedButton<bool>(
          segments: const [
            ButtonSegment(value: false, label: Text('Active')),
            ButtonSegment(value: true, label: Text('All orders')),
          ],
          selected: {_history},
          onSelectionChanged: (v) {
            setState(() => _history = v.first);
            _key.currentState?.reload();
          },
        ),
      ),
      Expanded(
        child: LoadView(
          key: _key,
          load: () => Api.instance.get(_history ? '/api/restaurant-owner/orders' : '/api/restaurant-owner/orders/active'),
          builder: (context, data, reload) {
            final list = data as List<dynamic>;
            return RefreshIndicator(
              onRefresh: reload,
              child: list.isEmpty
                  ? const EmptyState(icon: Icons.inbox, text: 'No orders right now')
                  : ListView.builder(
                      itemCount: list.length,
                      itemBuilder: (context, i) {
                        final o = list[i];
                        return Card(
                          margin: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                          child: Padding(
                            padding: const EdgeInsets.all(12),
                            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                              Row(children: [
                                Icon(serviceIcons[o['serviceType']], color: kaluluOrange),
                                const SizedBox(width: 8),
                                Expanded(
                                  child: Text('${o['code']} · ${o['serviceType'] == 'PICKUP' ? 'Pickup' : 'Delivery'}',
                                      style: const TextStyle(fontWeight: FontWeight.bold)),
                                ),
                                StatusChip('${o['status']}'),
                              ]),
                              const SizedBox(height: 6),
                              Text('${o['customerName']} · ${o['customerPhone']} · ${ratingText(o['customerRating'])}'),
                              ...(o['items'] as List<dynamic>).map((it) => Text('• ${it['quantity']} x ${it['name']}')),
                              if (o['notes'] != null) Text('Note: ${o['notes']}', style: const TextStyle(fontStyle: FontStyle.italic)),
                              if (o['driver'] != null) Text('Driver: ${o['driver']['name']} (${o['driver']['phone']})'),
                              Text('Food total: ${money(o['itemsTotal'])} · ${nice(o['paymentMethod'])}'),
                              const SizedBox(height: 6),
                              Row(mainAxisAlignment: MainAxisAlignment.end, children: [
                                for (final b in _buttons(o)) Padding(padding: const EdgeInsets.only(left: 8), child: b),
                              ]),
                              Align(
                                alignment: Alignment.centerRight,
                                child: RateButtons(order: o, onRated: () => _key.currentState?.reload()),
                              ),
                            ]),
                          ),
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

// ---------------------------------------------------------------- Menu

class _MenuTab extends StatefulWidget {
  const _MenuTab();

  @override
  State<_MenuTab> createState() => _MenuTabState();
}

class _MenuTabState extends State<_MenuTab> {
  final _key = GlobalKey<LoadViewState>();

  Future<void> _edit([dynamic item]) async {
    final saved = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      builder: (_) => _MenuItemForm(item: item),
    );
    if (saved == true) _key.currentState?.reload();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        heroTag: 'addItem',
        onPressed: () => _edit(),
        icon: const Icon(Icons.add),
        label: const Text('Add item'),
      ),
      body: LoadView(
        key: _key,
        load: () => Api.instance.get('/api/restaurant-owner/menu'),
        builder: (context, data, reload) {
          final list = data as List<dynamic>;
          return RefreshIndicator(
            onRefresh: reload,
            child: list.isEmpty
                ? const EmptyState(icon: Icons.menu_book, text: 'Add your first menu item')
                : ListView.builder(
                    padding: const EdgeInsets.only(bottom: 90),
                    itemCount: list.length,
                    itemBuilder: (context, i) {
                      final m = list[i];
                      return ListTile(
                        leading: Icon(Icons.fastfood, color: m['available'] == true ? kaluluOrange : Colors.grey),
                        title: Text('${m['name']}'),
                        subtitle: Text('${m['category'] ?? ''} · ${money(m['price'])}'
                            '${m['available'] == true ? '' : ' · hidden'}'),
                        onTap: () => _edit(m),
                        trailing: IconButton(
                          icon: const Icon(Icons.delete_outline),
                          onPressed: () async {
                            final res = await safely(
                                context, () => Api.instance.delete('/api/restaurant-owner/menu/${m['id']}'));
                            if (res != null) reload();
                          },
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

class _MenuItemForm extends StatefulWidget {
  final dynamic item;
  const _MenuItemForm({this.item});

  @override
  State<_MenuItemForm> createState() => _MenuItemFormState();
}

class _MenuItemFormState extends State<_MenuItemForm> {
  late final _name = TextEditingController(text: widget.item?['name'] ?? '');
  late final _desc = TextEditingController(text: widget.item?['description'] ?? '');
  late final _cat = TextEditingController(text: widget.item?['category'] ?? '');
  late final _price = TextEditingController(text: widget.item == null ? '' : '${widget.item['price']}');
  late String? _imageUrl = widget.item?['imageUrl'];
  late bool _available = widget.item?['available'] ?? true;

  Future<void> _save() async {
    final body = {
      'name': _name.text.trim(),
      'description': _desc.text.trim(),
      'category': _cat.text.trim().isEmpty ? null : _cat.text.trim(),
      'price': double.tryParse(_price.text.trim()),
      'imageUrl': _imageUrl,
      'available': _available,
    };
    final res = await safely(
        context,
        () => widget.item == null
            ? Api.instance.post('/api/restaurant-owner/menu', body)
            : Api.instance.put('/api/restaurant-owner/menu/${widget.item['id']}', body));
    if (res != null && mounted) Navigator.pop(context, true);
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.fromLTRB(16, 16, 16, MediaQuery.of(context).viewInsets.bottom + 16),
      child: SingleChildScrollView(
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Text(widget.item == null ? 'New menu item' : 'Edit item', style: const TextStyle(fontSize: 18)),
          const SizedBox(height: 12),
          TextField(controller: _name, decoration: const InputDecoration(labelText: 'Name')),
          const SizedBox(height: 8),
          TextField(controller: _desc, decoration: const InputDecoration(labelText: 'Description')),
          const SizedBox(height: 8),
          TextField(controller: _cat, decoration: const InputDecoration(labelText: 'Category (e.g. Mains, Drinks)')),
          const SizedBox(height: 8),
          TextField(
              controller: _price,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: const InputDecoration(labelText: 'Price', prefixText: 'K')),
          const SizedBox(height: 8),
          PhotoField(
            kind: 'MENU',
            label: 'Photo of the dish (optional)',
            initialUrl: _imageUrl,
            onUploaded: (f) => _imageUrl = f['url'] as String,
          ),
          SwitchListTile(
            title: const Text('Available'),
            value: _available,
            onChanged: (v) => setState(() => _available = v),
          ),
          FilledButton(
              style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(48)),
              onPressed: _save,
              child: const Text('Save')),
        ]),
      ),
    );
  }
}

// ---------------------------------------------------------------- Plan

class _PlanTab extends StatelessWidget {
  final VoidCallback onChanged;
  const _PlanTab({required this.onChanged});

  @override
  Widget build(BuildContext context) {
    return LoadView(
      load: () async => [
        await Api.instance.get('/api/public/plans'),
        await Api.instance.get('/api/restaurant-owner/restaurant'),
      ],
      builder: (context, data, reload) {
        final plans = data[0] as List<dynamic>;
        final r = data[1]['restaurant'];
        return RefreshIndicator(
          onRefresh: reload,
          child: ListView(padding: const EdgeInsets.all(12), children: [
            Text('Current plan: ${nice(r['plan'])}', style: const TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
            if (r['planPaidUntil'] != null) Text('Paid until ${r['planPaidUntil']}'),
            const SizedBox(height: 12),
            ...plans.map((p) {
              final current = p['tier'] == r['plan'];
              final price = p['tier'] == 'FREE'
                  ? 'Free'
                  : p['customPrice'] == true
                      ? 'K50,000 - K150,000'
                      : '${money(p['price'])} / month';
              return Card(
                shape: current
                    ? RoundedRectangleBorder(
                        side: const BorderSide(color: kaluluOrange, width: 2), borderRadius: BorderRadius.circular(12))
                    : null,
                child: Padding(
                  padding: const EdgeInsets.all(14),
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Row(children: [
                      Expanded(
                          child: Text(nice(p['tier']),
                              style: const TextStyle(fontSize: 18, fontWeight: FontWeight.bold))),
                      Text(price, style: const TextStyle(fontWeight: FontWeight.bold, color: kaluluOrange)),
                    ]),
                    const SizedBox(height: 6),
                    ...(p['features'] as List<dynamic>).map((f) => Row(children: [
                          const Icon(Icons.check, size: 16, color: kaluluGreen),
                          const SizedBox(width: 6),
                          Expanded(child: Text('$f')),
                        ])),
                    const SizedBox(height: 8),
                    if (!current)
                      Align(
                        alignment: Alignment.centerRight,
                        child: FilledButton(
                          onPressed: () async {
                            final res = await safely(
                                context, () => Api.instance.post('/api/restaurant-owner/plan', {'plan': p['tier']}));
                            if (res == null || !context.mounted) return;
                            showSnack(context, '${res['message']}');
                            if (res['paymentLink'] != null) {
                              await payAndConfirm(context, res['paymentLink'] as String, res['txRef'] as String);
                            }
                            reload();
                            onChanged();
                          },
                          child: Text(p['customPrice'] == true ? 'Talk to us' : 'Choose ${nice(p['tier'])}'),
                        ),
                      ),
                  ]),
                ),
              );
            }),
          ]),
        );
      },
    );
  }
}
