import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../common/map_picker_screen.dart';
import 'place_order.dart';

/// One form for Rides, Kalu Deli (parcels), City to city and Business (bulk) deliveries.
class TripRequestScreen extends StatefulWidget {
  final String serviceType; // RIDE, PARCEL, CITY_TO_CITY, BULK
  final VoidCallback onOrderPlaced;
  const TripRequestScreen({super.key, required this.serviceType, required this.onOrderPlaced});

  @override
  State<TripRequestScreen> createState() => _TripRequestScreenState();
}

class _TripRequestScreenState extends State<TripRequestScreen> {
  static const cities = ['Lusaka', 'Ndola', 'Kitwe', 'Kabwe', 'Livingstone', 'Chingola', 'Mufulira',
    'Luanshya', 'Chipata', 'Solwezi', 'Kasama', 'Mansa', 'Mongu', 'Choma'];

  Map<String, dynamic>? _pickup;
  Map<String, dynamic>? _dropoff;
  final List<Map<String, dynamic>> _stops = [];
  final _weight = TextEditingController();
  final _what = TextEditingController();
  final _recipientName = TextEditingController();
  final _recipientPhone = TextEditingController();
  final _notes = TextEditingController();
  String _fromCity = 'Lusaka';
  String _toCity = 'Kitwe';
  String _payment = 'MOBILE_MONEY';
  dynamic _quote;
  bool _busy = false;

  String get type => widget.serviceType;
  bool get isRide => type == 'RIDE';
  bool get hasGoods => !isRide;

  String get _title => {
        'RIDE': 'Book a ride',
        'PARCEL': 'Kalu Deli - send an item',
        'CITY_TO_CITY': 'City to city delivery',
        'BULK': 'Business delivery',
      }[type]!;

  @override
  void initState() {
    super.initState();
    _fromCity = (Api.instance.user?['city'] as String?) ?? 'Lusaka';
    if (!cities.contains(_fromCity)) _fromCity = 'Lusaka';
    _toCity = _fromCity == 'Kitwe' ? 'Lusaka' : 'Kitwe';
  }

  Map<String, dynamic> get _body => {
        'serviceType': type,
        'pickup': _pickup,
        'dropoff': _dropoff,
        if (isRide) 'stops': _stops,
        if (hasGoods) 'weightKg': double.tryParse(_weight.text.trim()),
        if (hasGoods) 'itemDescription': _what.text.trim(),
        if (hasGoods) 'recipientName': _recipientName.text.trim(),
        if (hasGoods) 'recipientPhone': _recipientPhone.text.trim(),
        if (type == 'CITY_TO_CITY') 'fromCity': _fromCity,
        if (type == 'CITY_TO_CITY') 'toCity': _toCity,
        'paymentMethod': _payment,
        'notes': _notes.text.trim().isEmpty ? null : _notes.text.trim(),
      };

  String? _missing() {
    if (_pickup == null) return 'Choose the pickup location';
    if (_dropoff == null) return 'Choose the drop-off location';
    if (hasGoods && (double.tryParse(_weight.text.trim()) ?? 0) <= 0) return 'Enter the weight in kg';
    if (hasGoods && _what.text.trim().isEmpty) return 'Describe what you are sending';
    return null;
  }

  Future<void> _getQuote() async {
    final m = _missing();
    if (m != null) {
      showSnack(context, m, error: true);
      return;
    }
    final q = await safely(context, () => Api.instance.post('/api/orders/quote', _body));
    if (mounted && q != null) setState(() => _quote = q);
  }

  Future<Map<String, dynamic>?> _pick(String title, Map<String, dynamic>? initial) =>
      Navigator.push<Map<String, dynamic>>(
          context, MaterialPageRoute(builder: (_) => MapPickerScreen(title: title, initial: initial)));

  Future<void> _book() async {
    final m = _missing();
    if (m != null) {
      showSnack(context, m, error: true);
      return;
    }
    setState(() => _busy = true);
    await placeOrder(context, _body, widget.onOrderPlaced);
    if (mounted) setState(() => _busy = false);
  }

  Widget _placeTile(IconData icon, Color color, String title, Map<String, dynamic>? p, VoidCallback onTap,
          {VoidCallback? onRemove}) =>
      Card(
        child: ListTile(
          leading: Icon(icon, color: color),
          title: Text(title),
          subtitle: Text(placeText(p)),
          trailing: onRemove != null
              ? IconButton(icon: const Icon(Icons.close), onPressed: onRemove)
              : const Icon(Icons.map),
          onTap: onTap,
        ),
      );

  @override
  Widget build(BuildContext context) {
    final pickupTitle = type == 'BULK' ? 'Supplier pickup (e.g. Zambeef depot)' : (isRide ? 'Pick me up at' : 'Pickup from');
    final dropTitle = type == 'BULK' ? 'Deliver to (your shop / restaurant)' : (isRide ? 'Going to' : 'Deliver to');

    return Scaffold(
      appBar: AppBar(title: Text(_title)),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        if (type == 'PARCEL')
          const _Info('Items up to 20 kg go on a bike. Heavier items are collected by a car, and very heavy ones by a truck.'),
        if (type == 'BULK')
          const _Info('For shops and restaurants receiving stock from suppliers. A car or truck is sent depending on weight.'),
        if (type == 'CITY_TO_CITY') ...[
          Row(children: [
            Expanded(
              child: DropdownButtonFormField<String>(
                value: _fromCity,
                decoration: const InputDecoration(labelText: 'From city'),
                items: cities.map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
                onChanged: (v) => setState(() {
                  _fromCity = v!;
                  _quote = null;
                }),
              ),
            ),
            const Padding(padding: EdgeInsets.all(8), child: Icon(Icons.arrow_forward)),
            Expanded(
              child: DropdownButtonFormField<String>(
                value: _toCity,
                decoration: const InputDecoration(labelText: 'To city'),
                items: cities.map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
                onChanged: (v) => setState(() {
                  _toCity = v!;
                  _quote = null;
                }),
              ),
            ),
          ]),
          const SizedBox(height: 12),
        ],
        _placeTile(Icons.trip_origin, kaluluGreen, pickupTitle, _pickup, () async {
          final p = await _pick(pickupTitle, _pickup);
          if (p != null) setState(() {
            _pickup = p;
            _quote = null;
          });
        }),
        if (isRide)
          ..._stops.asMap().entries.map((e) => _placeTile(Icons.more_vert, Colors.grey, 'Stop ${e.key + 1}', e.value,
                  () async {
                final p = await _pick('Stop ${e.key + 1}', e.value);
                if (p != null) setState(() {
                  _stops[e.key] = p;
                  _quote = null;
                });
              }, onRemove: () => setState(() {
                _stops.removeAt(e.key);
                _quote = null;
              }))),
        if (isRide && _stops.length < 3)
          TextButton.icon(
            icon: const Icon(Icons.add_location_alt),
            label: const Text('Add a stop'),
            onPressed: () async {
              final p = await _pick('Add a stop', null);
              if (p != null) setState(() {
                _stops.add(p);
                _quote = null;
              });
            },
          ),
        _placeTile(Icons.location_on, kaluluOrange, dropTitle, _dropoff, () async {
          final p = await _pick(dropTitle, _dropoff);
          if (p != null) setState(() {
            _dropoff = p;
            _quote = null;
          });
        }),
        if (hasGoods) ...[
          const SizedBox(height: 12),
          TextField(
            controller: _what,
            decoration: const InputDecoration(labelText: 'What are you sending?', hintText: 'e.g. 2 boxes of chicken'),
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _weight,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: const InputDecoration(labelText: 'Total weight (kg)', suffixText: 'kg'),
            onChanged: (_) => setState(() => _quote = null),
          ),
          const SizedBox(height: 12),
          TextField(controller: _recipientName, decoration: const InputDecoration(labelText: 'Receiver name')),
          const SizedBox(height: 12),
          TextField(
              controller: _recipientPhone,
              keyboardType: TextInputType.phone,
              decoration: const InputDecoration(labelText: 'Receiver phone')),
        ],
        const SizedBox(height: 12),
        TextField(controller: _notes, decoration: const InputDecoration(labelText: 'Note for the driver (optional)')),
        const SizedBox(height: 12),
        const Text('Payment', style: TextStyle(fontWeight: FontWeight.bold)),
        PaymentPicker(value: _payment, onChanged: (v) => setState(() => _payment = v)),
        if (_quote != null) PriceBox(quote: _quote),
        const SizedBox(height: 12),
        if (_quote == null)
          OutlinedButton(
            style: OutlinedButton.styleFrom(minimumSize: const Size.fromHeight(50)),
            onPressed: _getQuote,
            child: const Text('See price'),
          )
        else
          FilledButton(
            style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
            onPressed: _busy ? null : _book,
            child: _busy
                ? const CircularProgressIndicator()
                : Text('${isRide ? 'Book ride' : 'Send'} - ${money(_quote['total'])}'),
          ),
      ]),
    );
  }
}

class _Info extends StatelessWidget {
  final String text;
  const _Info(this.text);

  @override
  Widget build(BuildContext context) => Card(
        color: kaluluOrange.withOpacity(0.08),
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Row(children: [
            const Icon(Icons.info_outline, color: kaluluOrange),
            const SizedBox(width: 8),
            Expanded(child: Text(text)),
          ]),
        ),
      );
}
