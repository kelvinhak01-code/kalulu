import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../../api/api.dart';
import '../../widgets/common.dart';
import 'order_tracking_screen.dart';

class OrdersTab extends StatefulWidget {
  const OrdersTab({super.key});

  @override
  State<OrdersTab> createState() => OrdersTabState();
}

class OrdersTabState extends State<OrdersTab> {
  final _key = GlobalKey<LoadViewState>();

  void refresh() => _key.currentState?.reload();

  @override
  Widget build(BuildContext context) {
    return LoadView(
      key: _key,
      load: () => Api.instance.get('/api/orders'),
      builder: (context, data, reload) {
        final list = data as List<dynamic>;
        return RefreshIndicator(
          onRefresh: reload,
          child: list.isEmpty
              ? const EmptyState(icon: Icons.receipt_long, text: 'Your orders will show here')
              : ListView.builder(
                  itemCount: list.length,
                  itemBuilder: (context, i) => OrderCard(
                    order: list[i],
                    onTap: () async {
                      await Navigator.push(context,
                          MaterialPageRoute(builder: (_) => OrderTrackingScreen(orderId: list[i]['id'] as int)));
                      reload();
                    },
                  ),
                ),
        );
      },
    );
  }
}

class OrderCard extends StatelessWidget {
  final dynamic order;
  final VoidCallback? onTap;
  final Widget? trailing;
  const OrderCard({super.key, required this.order, this.onTap, this.trailing});

  @override
  Widget build(BuildContext context) {
    final o = order;
    final when = DateTime.tryParse('${o['createdAt']}')?.toLocal();
    final title = o['restaurantName'] ?? serviceNames[o['serviceType']] ?? nice(o['serviceType']);
    final route = o['serviceType'] == 'CITY_TO_CITY'
        ? '${o['fromCity']} → ${o['toCity']}'
        : (o['dropoff'] != null ? 'To: ${o['dropoff']['address'] ?? o['dropoff']['label'] ?? 'map pin'}' : 'Pickup at restaurant');
    return Card(
      margin: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
      child: ListTile(
        onTap: onTap,
        leading: CircleAvatar(
          backgroundColor: kaluluOrange.withOpacity(0.12),
          child: Icon(serviceIcons[o['serviceType']] ?? Icons.receipt, color: kaluluOrange),
        ),
        title: Text('$title', style: const TextStyle(fontWeight: FontWeight.bold)),
        subtitle: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('${o['code']} · ${when == null ? '' : DateFormat('d MMM, HH:mm').format(when)}'),
          Text(route, maxLines: 1, overflow: TextOverflow.ellipsis),
          const SizedBox(height: 4),
          StatusChip('${o['status']}'),
        ]),
        trailing: trailing ?? Text(money(o['total']), style: const TextStyle(fontWeight: FontWeight.bold)),
      ),
    );
  }
}
