import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../../widgets/photos.dart';

/// Driver sign-up details for the background check.
class DriverProfileScreen extends StatefulWidget {
  final dynamic existing;
  const DriverProfileScreen({super.key, this.existing});

  @override
  State<DriverProfileScreen> createState() => _DriverProfileScreenState();
}

const _docNames = {
  'licence': "driver's licence",
  'nrc': 'NRC',
  'police': 'police clearance certificate',
};

class _DriverProfileScreenState extends State<DriverProfileScreen> {
  late final dynamic e = widget.existing;
  late String _vehicle = e?['vehicleType'] ?? 'BIKE';
  late final _plate = TextEditingController(text: e?['plateNumber'] ?? '');
  late final _licence = TextEditingController(text: e?['licenceNumber'] ?? '');
  late final _nrc = TextEditingController(text: e?['nrcNumber'] ?? '');
  late final _police = TextEditingController(text: e?['policeClearanceNumber'] ?? '');
  late final _momo = TextEditingController(text: e?['mobileMoneyNumber'] ?? (Api.instance.user?['phone'] ?? ''));
  late String _network = e?['mobileMoneyNetwork'] ?? 'MTN';
  late bool _consent = e?['consentToBackgroundCheck'] ?? false;
  // Document photos: URL shown in the box, key sent to the server when a new photo was uploaded.
  late final Map<String, String?> _photoUrls = {
    'licence': e?['licencePhotoUrl'],
    'nrc': e?['nrcPhotoUrl'],
    'police': e?['policeClearancePhotoUrl'],
  };
  final Map<String, String> _photoKeys = {};
  bool _busy = false;

  Future<void> _save() async {
    if (!_consent) {
      showSnack(context, 'You must agree to the background check', error: true);
      return;
    }
    final missing = _photoUrls.entries.where((p) => p.value == null).map((p) => _docNames[p.key]).toList();
    if (missing.isNotEmpty) {
      showSnack(context, 'Add a photo of your ${missing.join(', ')}', error: true);
      return;
    }
    setState(() => _busy = true);
    final res = await safely(
        context,
        () => Api.instance.put('/api/driver/profile', {
              'licencePhotoKey': _photoKeys['licence'],
              'nrcPhotoKey': _photoKeys['nrc'],
              'policeClearancePhotoKey': _photoKeys['police'],
              'vehicleType': _vehicle,
              'plateNumber': _plate.text.trim(),
              'licenceNumber': _licence.text.trim(),
              'nrcNumber': _nrc.text.trim(),
              'policeClearanceNumber': _police.text.trim(),
              'consentToBackgroundCheck': _consent,
              'city': Api.instance.user?['city'],
              'mobileMoneyNumber': _momo.text.trim(),
              'mobileMoneyNetwork': _network,
            }));
    if (!mounted) return;
    setState(() => _busy = false);
    if (res != null) {
      showSnack(context, 'Details sent. Kalulu will review your background check.');
      Navigator.pop(context, res);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Driver details')),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        const Text('Vehicle', style: TextStyle(fontWeight: FontWeight.bold)),
        const SizedBox(height: 8),
        SegmentedButton<String>(
          segments: const [
            ButtonSegment(value: 'BIKE', label: Text('Bike'), icon: Icon(Icons.two_wheeler)),
            ButtonSegment(value: 'CAR', label: Text('Car'), icon: Icon(Icons.directions_car)),
            ButtonSegment(value: 'TRUCK', label: Text('Truck'), icon: Icon(Icons.local_shipping)),
          ],
          selected: {_vehicle},
          onSelectionChanged: (v) => setState(() => _vehicle = v.first),
        ),
        const SizedBox(height: 12),
        TextField(
            controller: _plate,
            decoration: InputDecoration(
                labelText: _vehicle == 'BIKE' ? 'Number plate (if any)' : 'Number plate', hintText: 'ABC 1234')),
        const SizedBox(height: 12),
        TextField(controller: _licence, decoration: const InputDecoration(labelText: "Driver's licence number")),
        const SizedBox(height: 12),
        TextField(controller: _nrc, decoration: const InputDecoration(labelText: 'NRC number', hintText: '123456/10/1')),
        const SizedBox(height: 12),
        TextField(
            controller: _police,
            decoration: const InputDecoration(
                labelText: 'Police clearance certificate number',
                helperText: 'From Zambia Police. Needed for the background check.')),
        const SizedBox(height: 16),
        const Text('Photos of your documents', style: TextStyle(fontWeight: FontWeight.bold)),
        const Text('Clear photos, all corners visible. Only Kalulu staff can see them.',
            style: TextStyle(fontSize: 12, color: Colors.grey)),
        const SizedBox(height: 8),
        for (final doc in _docNames.keys)
          PhotoField(
            kind: 'DRIVER_DOC',
            label: _docNames[doc]![0].toUpperCase() + _docNames[doc]!.substring(1),
            initialUrl: _photoUrls[doc],
            onUploaded: (f) => setState(() {
              _photoUrls[doc] = f['url'] as String;
              _photoKeys[doc] = f['key'] as String;
            }),
          ),
        const SizedBox(height: 16),
        const Text('Weekly pay (every Sunday)', style: TextStyle(fontWeight: FontWeight.bold)),
        const SizedBox(height: 8),
        DropdownButtonFormField<String>(
          value: _network,
          decoration: const InputDecoration(labelText: 'Mobile money network'),
          items: const ['MTN', 'AIRTEL', 'ZAMTEL'].map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
          onChanged: (v) => setState(() => _network = v!),
        ),
        const SizedBox(height: 12),
        TextField(
            controller: _momo,
            keyboardType: TextInputType.phone,
            decoration: const InputDecoration(labelText: 'Mobile money number')),
        const SizedBox(height: 16),
        Card(
          color: kaluluOrange.withOpacity(0.06),
          child: CheckboxListTile(
            value: _consent,
            onChanged: (v) => setState(() => _consent = v ?? false),
            title: const Text('I agree to a background check'),
            subtitle: const Text(
                'Kalulu will check for criminal records including theft, murder or attempted murder, domestic violence, '
                'rape, human trafficking, drug trafficking and serious physical assault. '
                'Drivers with these records cannot work on Kalulu.'),
          ),
        ),
        const SizedBox(height: 16),
        FilledButton(
          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(50)),
          onPressed: _busy ? null : _save,
          child: _busy ? const CircularProgressIndicator() : const Text('Submit for review'),
        ),
      ]),
    );
  }
}
