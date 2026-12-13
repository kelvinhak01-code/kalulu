import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../../widgets/ratings.dart';
import 'restaurant_menu_screen.dart';

class RestaurantsScreen extends StatefulWidget {
  final bool pickup;
  final VoidCallback onOrderPlaced;
  const RestaurantsScreen({super.key, required this.pickup, required this.onOrderPlaced});

  @override
  State<RestaurantsScreen> createState() => _RestaurantsScreenState();
}

class _RestaurantsScreenState extends State<RestaurantsScreen> {
  String _search = '';

  @override
  Widget build(BuildContext context) {
    final city = Api.instance.user?['city'];
    return Scaffold(
      appBar: AppBar(title: Text(widget.pickup ? 'Order for pickup' : 'Kalu Eats')),
      body: LoadView(
        load: () => Api.instance.get('/api/public/restaurants', query: city == null ? null : {'city': '$city'}),
        builder: (context, data, reload) {
          var list = (data as List<dynamic>)
              .where((r) => widget.pickup ? r['offersPickup'] == true : r['offersDelivery'] == true)
              .where((r) => '${r['name']} ${r['description'] ?? ''}'.toLowerCase().contains(_search.toLowerCase()))
              .toList();
          return Column(children: [
            Padding(
              padding: const EdgeInsets.all(12),
              child: TextField(
                decoration: const InputDecoration(prefixIcon: Icon(Icons.search), hintText: 'Search restaurants'),
                onChanged: (v) => setState(() => _search = v),
              ),
            ),
            Expanded(
              child: RefreshIndicator(
                onRefresh: reload,
                child: list.isEmpty
                    ? EmptyState(icon: Icons.restaurant, text: 'No restaurants in ${city ?? 'your city'} yet')
                    : ListView.builder(
                        itemCount: list.length,
                        itemBuilder: (context, i) {
                          final r = list[i];
                          final open = r['open'] == true;
                          return Card(
                            margin: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                            child: ListTile(
                              contentPadding: const EdgeInsets.all(12),
                              leading: CircleAvatar(
                                radius: 26,
                                backgroundColor: kaluluOrange.withOpacity(0.12),
                                backgroundImage:
                                    r['imageUrl'] != null ? NetworkImage(Api.instance.fileUrl('${r['imageUrl']}')) : null,
                                child: r['imageUrl'] == null ? const Icon(Icons.restaurant, color: kaluluOrange) : null,
                              ),
                              title: Text('${r['name']}', style: const TextStyle(fontWeight: FontWeight.bold)),
                              subtitle: Text(
                                  '${ratingText(r['rating'], r['ratingCount'])} · ${r['description'] ?? ''}\n${r['address'] ?? ''}',
                                  maxLines: 3),
                              isThreeLine: true,
                              trailing: open ? const Icon(Icons.chevron_right) : const StatusChip('CLOSED'),
                              onTap: !open
                                  ? null
                                  : () => Navigator.push(
                                      context,
                                      MaterialPageRoute(
                                          builder: (_) => RestaurantMenuScreen(
                                              restaurant: r, pickup: widget.pickup, onOrderPlaced: widget.onOrderPlaced))),
                            ),
                          );
                        },
                      ),
              ),
            ),
          ]);
        },
      ),
    );
  }
}
