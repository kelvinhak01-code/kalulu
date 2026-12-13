import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../../widgets/photos.dart';
import '../common/map_picker_screen.dart';

class RestaurantSetupScreen extends StatefulWidget {
  final dynamic existing;
  const RestaurantSetupScreen({super.key, this.existing});

  @override
  State<RestaurantSetupScreen> createState() => _RestaurantSetupScreenState();
}

class _RestaurantSetupScreenState extends State<RestaurantSetupScreen> {
  static const cities = ['Lusaka', 'Ndola', 'Kitwe', 'Kabwe', 'Livingstone', 'Chingola', 'Mufulira',
    'Luanshya', 'Chipata', 'Solwezi', 'Kasama', 'Mansa', 'Mongu', 'Choma'];

  late final dynamic e = widget.existing;
  late final _name = TextEditingController(text: e?['name'] ?? '');
  late final _desc = TextEditingController(text: e?['description'] ?? '');
  late String? _imageUrl = e?['imageUrl'];
  final _payoutNumber = TextEditingController();
  late String _city = e?['city'] ?? (Api.instance.user?['city'] ?? 'Lusaka');
  late bool _delivery = e?['offersDelivery'] ?? true;
  late bool _pickup = e?['offersPickup'] ?? true;
  String _network = 'AIRTEL';
  Map<String, dynamic>? _location;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    if (!cities.contains(_city)) _city = 'Lusaka';
    if (e != null && e['lat'] != null) {
      _location = {'address': e['address'], 'lat': e['lat'], 'lng': e['lng']};
    }
  }

  Future<void> _save() async {
    if (_location == null) {
      showSnack(context, 'Pin your restaurant on the map', error: true);
      return;
    }
    setState(() => _busy = true);
    final res = await safely(
        context,
        () => Api.instance.put('/api/restaurant-owner/restaurant', {
              'name': _name.text.trim(),
              'description': _desc.text.trim(),
              'address': _location!['address'],
              'lat': _location!['lat'],
              'lng': _location!['lng'],
              'city': _city,
              'imageUrl': _imageUrl,
              'offersDelivery': _delivery,
              'offersPickup': _pickup,
              'payoutNumber': _payoutNumber.text.trim().isEmpty ? null : _payoutNumber.text.trim(),
              'payoutNetwork': _payoutNumber.text.trim().isEmpty ? null : _network,
            }));
    if (!mounted) return;
    setState(() => _busy = false);
    if (res != null) Navigator.pop(context, res);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Restaurant details')),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        TextField(controller: _name, decoration: const InputDecoration(labelText: 'Restaurant / cafe name')),
        const SizedBox(height: 12),
        TextField(
            controller: _desc,
            maxLines: 2,
            decoration: const InputDecoration(labelText: 'Short description', hintText: 'e.g. Nshima, grills, burgers')),
        const SizedBox(height: 12),
        DropdownButtonFormField<String>(
          value: _city,
          decoration: const InputDecoration(labelText: 'City'),
          items: cities.map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
          onChanged: (v) => setState(() => _city = v!),
        ),
        const SizedBox(height: 12),
        Card(
          child: ListTile(
            leading: const Icon(Icons.location_on, color: kaluluOrange),
            title: const Text('Location'),
            subtitle: Text(_location == null ? 'Pin your restaurant on the map' : placeText(_location)),
            trailing: const Icon(Icons.map),
            onTap: () async {
              final p = await Navigator.push<Map<String, dynamic>>(
                  context,
                  MaterialPageRoute(
                      builder: (_) =>
                          MapPickerScreen(title: 'Restaurant location', initial: _location, showSavedPlaces: false)));
              if (p != null) setState(() => _location = p);
            },
          ),
        ),
        const SizedBox(height: 12),
        PhotoField(
          kind: 'RESTAURANT',
          label: 'Logo or photo (optional)',
          initialUrl: _imageUrl,
          onUploaded: (f) => setState(() => _imageUrl = f['url'] as String),
        ),
        SwitchListTile(
            title: const Text('Offer delivery'), value: _delivery, onChanged: (v) => setState(() => _delivery = v)),
        SwitchListTile(
            title: const Text('Offer pickup'), value: _pickup, onChanged: (v) => setState(() => _pickup = v)),
        const Divider(),
        const Text('Weekly payouts (every Sunday)', style: TextStyle(fontWeight: FontWeight.bold)),
        const SizedBox(height: 8),
        DropdownButtonFormField<String>(
          value: _network,
          decoration: const InputDecoration(labelText: 'Mobile money network'),
          items: const ['AIRTEL', 'MTN', 'ZAMTEL'].map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
          onChanged: (v) => setState(() => _network = v!),
        ),
        const SizedBox(height: 12),
        TextField(
            controller: _payoutNumber,
            keyboardType: TextInputType.phone,
            decoration: InputDecoration(
                labelText: 'Mobile money number for payouts',
                helperText: e == null ? null : 'Leave empty to keep your current number')),
        const SizedBox(height: 20),
        FilledButton(
          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(50)),
          onPressed: _busy ? null : _save,
          child: _busy ? const CircularProgressIndicator() : const Text('Save'),
        ),
      ]),
    );
  }
}
