import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import '../common/account_screen.dart';
import '../common/notifications_screen.dart';
import 'orders_tab.dart';
import 'places_tab.dart';
import 'restaurants_screen.dart';
import 'trip_request_screen.dart';

/// The customer (and business) app: Home, Orders, Places, Account.
class CustomerHome extends StatefulWidget {
  const CustomerHome({super.key});

  @override
  State<CustomerHome> createState() => _CustomerHomeState();
}

class _CustomerHomeState extends State<CustomerHome> {
  int _tab = 0;
  final _ordersKey = GlobalKey<OrdersTabState>();

  void _openOrders() {
    setState(() => _tab = 1);
    _ordersKey.currentState?.refresh();
  }

  @override
  Widget build(BuildContext context) {
    final pages = [
      ServicesTab(onOrderPlaced: _openOrders),
      OrdersTab(key: _ordersKey),
      const PlacesTab(),
      const AccountScreen(),
    ];
    return Scaffold(
      appBar: AppBar(
        title: const Text('Kalulu', style: TextStyle(fontWeight: FontWeight.bold, color: kaluluOrange)),
        actions: const [NotificationBell()],
      ),
      body: IndexedStack(index: _tab, children: pages),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _tab,
        onDestinationSelected: (i) {
          setState(() => _tab = i);
          if (i == 1) _ordersKey.currentState?.refresh();
        },
        destinations: const [
          NavigationDestination(icon: Icon(Icons.home), label: 'Home'),
          NavigationDestination(icon: Icon(Icons.receipt_long), label: 'Orders'),
          NavigationDestination(icon: Icon(Icons.bookmark), label: 'Places'),
          NavigationDestination(icon: Icon(Icons.person), label: 'Account'),
        ],
      ),
    );
  }
}

class ServicesTab extends StatelessWidget {
  final VoidCallback onOrderPlaced;
  const ServicesTab({super.key, required this.onOrderPlaced});

  @override
  Widget build(BuildContext context) {
    final isBusiness = Api.instance.role == 'BUSINESS';
    final tiles = <_Service>[
      _Service('Kalu Eats', 'Food delivered to you', Icons.delivery_dining,
          () => RestaurantsScreen(pickup: false, onOrderPlaced: onOrderPlaced)),
      _Service('Pickup', 'Order ahead, collect at the restaurant', Icons.storefront,
          () => RestaurantsScreen(pickup: true, onOrderPlaced: onOrderPlaced)),
      _Service('Rides', 'Get a ride, add stops', Icons.local_taxi,
          () => TripRequestScreen(serviceType: 'RIDE', onOrderPlaced: onOrderPlaced)),
      _Service('Kalu Deli', 'Send items. Bike, car or truck by weight', Icons.inventory_2,
          () => TripRequestScreen(serviceType: 'PARCEL', onOrderPlaced: onOrderPlaced)),
      _Service('City to city', 'Send items to another city', Icons.local_shipping,
          () => TripRequestScreen(serviceType: 'CITY_TO_CITY', onOrderPlaced: onOrderPlaced)),
      _Service('Business delivery', 'Bulk supplies from suppliers to your shop', Icons.warehouse,
          () => TripRequestScreen(serviceType: 'BULK', onOrderPlaced: onOrderPlaced)),
    ];
    if (isBusiness) {
      // Businesses see bulk delivery first
      tiles.insert(0, tiles.removeLast());
    }
    final name = (Api.instance.user?['fullName'] ?? '').toString().split(' ').first;
    return ListView(padding: const EdgeInsets.all(16), children: [
      Text('Hi $name 👋', style: const TextStyle(fontSize: 24, fontWeight: FontWeight.bold)),
      const Text('What do you need today?'),
      const SizedBox(height: 16),
      GridView.count(
        crossAxisCount: 2,
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        mainAxisSpacing: 12,
        crossAxisSpacing: 12,
        childAspectRatio: 1.05,
        children: tiles
            .map((t) => Card(
                  clipBehavior: Clip.antiAlias,
                  child: InkWell(
                    onTap: () => Navigator.push(context, MaterialPageRoute(builder: (_) => t.page())),
                    child: Padding(
                      padding: const EdgeInsets.all(14),
                      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                        CircleAvatar(
                          backgroundColor: kaluluOrange.withOpacity(0.12),
                          child: Icon(t.icon, color: kaluluOrange),
                        ),
                        const Spacer(),
                        Text(t.title, style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 16)),
                        const SizedBox(height: 4),
                        Text(t.subtitle, style: TextStyle(color: Colors.grey.shade400, fontSize: 12)),
                      ]),
                    ),
                  ),
                ))
            .toList(),
      ),
    ]);
  }
}

class _Service {
  final String title, subtitle;
  final IconData icon;
  final Widget Function() page;
  _Service(this.title, this.subtitle, this.icon, this.page);
}
