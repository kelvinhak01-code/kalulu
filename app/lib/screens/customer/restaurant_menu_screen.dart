import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../common/map_picker_screen.dart';
import 'place_order.dart';

class RestaurantMenuScreen extends StatefulWidget {
  final dynamic restaurant;
  final bool pickup;
  final VoidCallback onOrderPlaced;
  const RestaurantMenuScreen({super.key, required this.restaurant, required this.pickup, required this.onOrderPlaced});

  @override
  State<RestaurantMenuScreen> createState() => _RestaurantMenuScreenState();
}

class _RestaurantMenuScreenState extends State<RestaurantMenuScreen> {
  /// menuItemId -> quantity
  final Map<int, int> _cart = {};
  final Map<int, dynamic> _items = {};

  num get _total => _cart.entries.fold<num>(0, (sum, e) => sum + (_items[e.key]['price'] as num) * e.value);
  int get _count => _cart.values.fold(0, (a, b) => a + b);

  void _change(dynamic item, int delta) {
    final id = item['id'] as int;
    _items[id] = item;
    setState(() {
      final q = (_cart[id] ?? 0) + delta;
      if (q <= 0) {
        _cart.remove(id);
      } else {
        _cart[id] = q;
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final r = widget.restaurant;
    return Scaffold(
      appBar: AppBar(title: Text('${r['name']}')),
      body: LoadView(
        load: () => Api.instance.get('/api/public/restaurants/${r['id']}/menu'),
        builder: (context, data, reload) {
          final menu = data as List<dynamic>;
          if (menu.isEmpty) return const EmptyState(icon: Icons.menu_book, text: 'No menu items yet');
          String? lastCategory;
          final children = <Widget>[];
          for (final m in menu) {
            final cat = (m['category'] ?? 'Menu') as String;
            if (cat != lastCategory) {
              children.add(Padding(
                padding: const EdgeInsets.fromLTRB(16, 16, 16, 4),
                child: Text(cat, style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 16)),
              ));
              lastCategory = cat;
            }
            final q = _cart[m['id']] ?? 0;
            children.add(ListTile(
              leading: m['imageUrl'] != null
                  ? ClipRRect(
                      borderRadius: BorderRadius.circular(8),
                      child: Image.network('${m['imageUrl']}', width: 56, height: 56, fit: BoxFit.cover,
                          errorBuilder: (_, __, ___) => const Icon(Icons.fastfood)))
                  : const Icon(Icons.fastfood, color: kaluluOrange),
              title: Text('${m['name']}'),
              subtitle: Text('${m['description'] ?? ''}\n${money(m['price'])}'),
              isThreeLine: true,
              trailing: q == 0
                  ? IconButton.filledTonal(icon: const Icon(Icons.add), onPressed: () => _change(m, 1))
                  : Row(mainAxisSize: MainAxisSize.min, children: [
                      IconButton(icon: const Icon(Icons.remove_circle_outline), onPressed: () => _change(m, -1)),
                      Text('$q', style: const TextStyle(fontWeight: FontWeight.bold)),
                      IconButton(icon: const Icon(Icons.add_circle_outline), onPressed: () => _change(m, 1)),
                    ]),
            ));
          }
          children.add(const SizedBox(height: 90));
          return ListView(children: children);
        },
      ),
      bottomNavigationBar: _count == 0
          ? null
          : SafeArea(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: FilledButton(
                  style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
                  onPressed: () => Navigator.push(
                      context,
                      MaterialPageRoute(
                          builder: (_) => CheckoutScreen(
                                restaurant: r,
                                pickup: widget.pickup,
                                cart: Map.of(_cart),
                                items: Map.of(_items),
                                onOrderPlaced: widget.onOrderPlaced,
                              ))),
                  child: Text('View cart ($_count) - ${money(_total)}'),
                ),
              ),
            ),
    );
  }
}

class CheckoutScreen extends StatefulWidget {
  final dynamic restaurant;
  final bool pickup;
  final Map<int, int> cart;
  final Map<int, dynamic> items;
  final VoidCallback onOrderPlaced;
  const CheckoutScreen(
      {super.key,
      required this.restaurant,
      required this.pickup,
      required this.cart,
      required this.items,
      required this.onOrderPlaced});

  @override
  State<CheckoutScreen> createState() => _CheckoutScreenState();
}

class _CheckoutScreenState extends State<CheckoutScreen> {
  Map<String, dynamic>? _dropoff;
  String _payment = 'MOBILE_MONEY';
  final _notes = TextEditingController();
  dynamic _quote;
  bool _busy = false;

  Map<String, dynamic> get _body => {
        'serviceType': widget.pickup ? 'PICKUP' : 'FOOD_DELIVERY',
        'restaurantId': widget.restaurant['id'],
        'items': widget.cart.entries.map((e) => {'menuItemId': e.key, 'quantity': e.value}).toList(),
        if (!widget.pickup) 'dropoff': _dropoff,
        'paymentMethod': _payment,
        'notes': _notes.text.trim().isEmpty ? null : _notes.text.trim(),
      };

  @override
  void initState() {
    super.initState();
    if (widget.pickup) _refreshQuote();
  }

  Future<void> _refreshQuote() async {
    final q = await safely(context, () => Api.instance.post('/api/orders/quote', _body));
    if (mounted && q != null) setState(() => _quote = q);
  }

  Future<void> _chooseDropoff() async {
    final p = await Navigator.push<Map<String, dynamic>>(
        context, MaterialPageRoute(builder: (_) => MapPickerScreen(title: 'Deliver to', initial: _dropoff)));
    if (p != null) {
      setState(() => _dropoff = p);
      _refreshQuote();
    }
  }

  Future<void> _order() async {
    if (!widget.pickup && _dropoff == null) {
      showSnack(context, 'Choose where to deliver', error: true);
      return;
    }
    setState(() => _busy = true);
    await placeOrder(context, _body, widget.onOrderPlaced);
    if (mounted) setState(() => _busy = false);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(widget.pickup ? 'Pickup order' : 'Delivery order')),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        Text('${widget.restaurant['name']}', style: const TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
        ...widget.cart.entries.map((e) {
          final item = widget.items[e.key];
          return ListTile(
            dense: true,
            contentPadding: EdgeInsets.zero,
            title: Text('${e.value} x ${item['name']}'),
            trailing: Text(money((item['price'] as num) * e.value)),
          );
        }),
        const Divider(),
        if (widget.pickup)
          ListTile(
            leading: const Icon(Icons.storefront, color: kaluluOrange),
            title: const Text('Collect at the restaurant'),
            subtitle: Text('${widget.restaurant['address'] ?? ''}'),
            trailing: widget.restaurant['lat'] == null
                ? null
                : IconButton(
                    icon: const Icon(Icons.directions),
                    onPressed: () => openDirections((widget.restaurant['lat'] as num).toDouble(),
                        (widget.restaurant['lng'] as num).toDouble())),
          )
        else
          ListTile(
            leading: const Icon(Icons.location_on, color: kaluluOrange),
            title: const Text('Deliver to'),
            subtitle: Text(placeText(_dropoff)),
            trailing: const Icon(Icons.edit),
            onTap: _chooseDropoff,
          ),
        TextField(
            controller: _notes,
            decoration: const InputDecoration(labelText: 'Note for the restaurant (optional)')),
        const SizedBox(height: 12),
        const Text('Payment', style: TextStyle(fontWeight: FontWeight.bold)),
        PaymentPicker(value: _payment, onChanged: (v) => setState(() => _payment = v)),
        if (_quote != null) PriceBox(quote: _quote),
        const SizedBox(height: 12),
        FilledButton(
          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
          onPressed: _busy ? null : _order,
          child: _busy
              ? const CircularProgressIndicator()
              : Text(_quote == null ? 'Place order' : 'Place order - ${money(_quote['total'])}'),
        ),
      ]),
    );
  }
}
