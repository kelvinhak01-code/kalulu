import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../common/map_picker_screen.dart';

/// Navigation feature: saved places + directions.
class PlacesTab extends StatefulWidget {
  const PlacesTab({super.key});

  @override
  State<PlacesTab> createState() => _PlacesTabState();
}

class _PlacesTabState extends State<PlacesTab> {
  final _key = GlobalKey<LoadViewState>();

  Future<void> _add() async {
    final p = await Navigator.push<Map<String, dynamic>>(context,
        MaterialPageRoute(builder: (_) => const MapPickerScreen(title: 'Save a place', showSavedPlaces: false)));
    if (p == null || !mounted) return;
    final res = await safely(context, () => Api.instance.post('/api/places', p));
    if (res != null) _key.currentState?.reload();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        heroTag: 'addPlace',
        onPressed: _add,
        icon: const Icon(Icons.add_location_alt),
        label: const Text('Save a place'),
      ),
      body: LoadView(
        key: _key,
        load: () => Api.instance.get('/api/places'),
        builder: (context, data, reload) {
          final list = data as List<dynamic>;
          return RefreshIndicator(
            onRefresh: reload,
            child: list.isEmpty
                ? const EmptyState(
                    icon: Icons.bookmark_border,
                    text: 'Save places like Home or Work.\nThey appear when you choose a location.')
                : ListView.builder(
                    itemCount: list.length,
                    itemBuilder: (context, i) {
                      final p = list[i];
                      return ListTile(
                        leading: const Icon(Icons.place, color: kaluluOrange),
                        title: Text('${p['label']}'),
                        subtitle: Text('${p['address'] ?? ''}'),
                        trailing: Row(mainAxisSize: MainAxisSize.min, children: [
                          IconButton(
                            tooltip: 'Directions',
                            icon: const Icon(Icons.directions),
                            onPressed: () =>
                                openDirections((p['lat'] as num).toDouble(), (p['lng'] as num).toDouble()),
                          ),
                          IconButton(
                            tooltip: 'Delete',
                            icon: const Icon(Icons.delete_outline),
                            onPressed: () async {
                              final res = await safely(context, () => Api.instance.delete('/api/places/${p['id']}'));
                              if (res != null) reload();
                            },
                          ),
                        ]),
                      );
                    },
                  ),
          );
        },
      ),
    );
  }
}
