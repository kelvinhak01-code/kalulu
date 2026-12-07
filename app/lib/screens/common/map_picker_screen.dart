import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';

import '../../api/api.dart';
import '../../config.dart';
import '../../widgets/common.dart';

/// Shared map widget (OpenStreetMap tiles: free, no API key needed).
class KaluluMap extends StatelessWidget {
  final MapController? controller;
  final LatLng center;
  final double zoom;
  final List<Marker> markers;
  final List<Polyline> lines;
  final void Function(MapCamera camera, bool hasGesture)? onMoved;

  const KaluluMap({
    super.key,
    this.controller,
    required this.center,
    this.zoom = 14,
    this.markers = const [],
    this.lines = const [],
    this.onMoved,
  });

  @override
  Widget build(BuildContext context) {
    return FlutterMap(
      mapController: controller,
      options: MapOptions(initialCenter: center, initialZoom: zoom, onPositionChanged: onMoved),
      children: [
        TileLayer(
          urlTemplate: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
          userAgentPackageName: 'zm.kalulu.app',
        ),
        if (lines.isNotEmpty) PolylineLayer(polylines: lines),
        if (markers.isNotEmpty) MarkerLayer(markers: markers),
      ],
    );
  }
}

Marker pin(LatLng p, Color color, {IconData icon = Icons.location_on, double size = 40}) =>
    Marker(point: p, width: size, height: size, alignment: Alignment.topCenter, child: Icon(icon, color: color, size: size));

/// Lets the user move the map under a pin and describe the place.
/// Returns {"label", "address", "lat", "lng"} or null.
class MapPickerScreen extends StatefulWidget {
  final String title;
  final Map<String, dynamic>? initial;
  final bool showSavedPlaces;

  const MapPickerScreen({super.key, required this.title, this.initial, this.showSavedPlaces = true});

  @override
  State<MapPickerScreen> createState() => _MapPickerScreenState();
}

class _MapPickerScreenState extends State<MapPickerScreen> {
  final _map = MapController();
  final _address = TextEditingController();
  final _label = TextEditingController();
  late LatLng _center;
  List<dynamic> _saved = [];

  @override
  void initState() {
    super.initState();
    final i = widget.initial;
    _center = i != null
        ? LatLng((i['lat'] as num).toDouble(), (i['lng'] as num).toDouble())
        : const LatLng(AppConfig.defaultLat, AppConfig.defaultLng);
    _address.text = (i?['address'] ?? '') as String;
    _label.text = (i?['label'] ?? '') as String;
    if (i == null) _goToMe(silent: true);
    if (widget.showSavedPlaces && Api.instance.loggedIn) {
      Api.instance.get('/api/places').then((v) {
        if (mounted) setState(() => _saved = v as List<dynamic>);
      }).catchError((_) {});
    }
  }

  Future<void> _goToMe({bool silent = false}) async {
    final me = await currentLatLng();
    if (!mounted) return;
    if (me == null) {
      if (!silent) showSnack(context, 'Turn on location (GPS) and allow Kalulu to use it', error: true);
      return;
    }
    try {
      _map.move(me, 16);
    } catch (_) {}
    setState(() => _center = me);
  }

  void _useSaved(dynamic s) {
    Navigator.pop(context, {
      'label': s['label'],
      'address': s['address'],
      'lat': s['lat'],
      'lng': s['lng'],
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(widget.title)),
      body: Column(children: [
        if (_saved.isNotEmpty)
          SizedBox(
            height: 52,
            child: ListView(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
              children: _saved
                  .map((s) => Padding(
                        padding: const EdgeInsets.only(right: 6),
                        child: ActionChip(
                            avatar: const Icon(Icons.bookmark, size: 18),
                            label: Text('${s['label']}'),
                            onPressed: () => _useSaved(s)),
                      ))
                  .toList(),
            ),
          ),
        Expanded(
          child: Stack(children: [
            KaluluMap(
              controller: _map,
              center: _center,
              zoom: 15,
              onMoved: (camera, _) => _center = camera.center,
            ),
            const IgnorePointer(
              child: Center(
                child: Padding(
                  padding: EdgeInsets.only(bottom: 40),
                  child: Icon(Icons.location_on, size: 44, color: kaluluOrange),
                ),
              ),
            ),
            Positioned(
              right: 12,
              bottom: 12,
              child: FloatingActionButton.small(
                heroTag: 'me',
                onPressed: _goToMe,
                child: const Icon(Icons.my_location),
              ),
            ),
          ]),
        ),
        Padding(
          padding: const EdgeInsets.all(12),
          child: Column(children: [
            const Text('Move the map so the pin is on the exact spot.', style: TextStyle(color: Colors.grey)),
            const SizedBox(height: 8),
            TextField(
              controller: _address,
              decoration: const InputDecoration(
                  labelText: 'Directions / landmark', hintText: 'e.g. Plot 12, opposite Shoprite, blue gate'),
            ),
            const SizedBox(height: 8),
            TextField(
              controller: _label,
              decoration: const InputDecoration(labelText: 'Name (optional)', hintText: 'Home, Work, Shop...'),
            ),
            const SizedBox(height: 8),
            FilledButton.icon(
              style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(48)),
              icon: const Icon(Icons.check),
              label: const Text('Use this location'),
              onPressed: () => Navigator.pop(context, {
                'label': _label.text.trim().isEmpty ? null : _label.text.trim(),
                'address': _address.text.trim(),
                'lat': _center.latitude,
                'lng': _center.longitude,
              }),
            ),
          ]),
        ),
      ]),
    );
  }
}

/// Shows a place as one line.
String placeText(dynamic p) {
  if (p == null) return 'Choose on map';
  final parts = [p['label'], p['address']].where((x) => x != null && '$x'.isNotEmpty).toList();
  if (parts.isEmpty) {
    return '${(p['lat'] as num).toStringAsFixed(4)}, ${(p['lng'] as num).toStringAsFixed(4)}';
  }
  return parts.join(' - ');
}
