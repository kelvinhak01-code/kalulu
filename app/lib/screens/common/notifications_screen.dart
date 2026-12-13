import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../services/push.dart';
import '../../widgets/common.dart';

class NotificationsScreen extends StatelessWidget {
  const NotificationsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Notifications')),
      body: LoadView(
        load: () async {
          final res = await Api.instance.get('/api/notifications');
          await Api.instance.post('/api/notifications/seen');
          return res;
        },
        builder: (context, data, reload) {
          final items = data['items'] as List<dynamic>;
          return RefreshIndicator(
            onRefresh: reload,
            child: items.isEmpty
                ? const EmptyState(icon: Icons.notifications_none, text: 'No notifications yet')
                : ListView.separated(
                    itemCount: items.length,
                    separatorBuilder: (_, __) => const Divider(height: 1),
                    itemBuilder: (context, i) {
                      final n = items[i];
                      return ListTile(
                        leading: Icon(n['seen'] == true ? Icons.notifications_none : Icons.notifications_active,
                            color: kaluluOrange),
                        title: Text('${n['title']}'),
                        subtitle: Text('${n['body'] ?? ''}'),
                      );
                    },
                  ),
          );
        },
      ),
    );
  }
}

/// Bell icon with a red dot when there are unread notifications.
/// Updates at once when a push arrives; otherwise checks every 20 seconds (every 2 minutes when push works).
class NotificationBell extends StatefulWidget {
  const NotificationBell({super.key});

  @override
  State<NotificationBell> createState() => _NotificationBellState();
}

class _NotificationBellState extends State<NotificationBell> {
  int _unread = 0;
  bool _alive = true;

  @override
  void initState() {
    super.initState();
    Push.instance.received.addListener(_check);
    _loop();
  }

  @override
  void dispose() {
    _alive = false;
    Push.instance.received.removeListener(_check);
    super.dispose();
  }

  Future<void> _check() async {
    try {
      final res = await Api.instance.get('/api/notifications');
      if (mounted) setState(() => _unread = (res['unread'] as num).toInt());
    } catch (_) {}
  }

  Future<void> _loop() async {
    while (_alive) {
      await _check();
      await Future.delayed(Duration(seconds: Push.instance.enabled ? 120 : 20));
    }
  }

  @override
  Widget build(BuildContext context) {
    return IconButton(
      icon: Badge(isLabelVisible: _unread > 0, label: Text('$_unread'), child: const Icon(Icons.notifications)),
      onPressed: () async {
        await Navigator.push(context, MaterialPageRoute(builder: (_) => const NotificationsScreen()));
        if (mounted) setState(() => _unread = 0);
      },
    );
  }
}
