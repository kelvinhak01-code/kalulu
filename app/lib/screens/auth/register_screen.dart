import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../main.dart';
import '../../widgets/common.dart';

class RegisterScreen extends StatefulWidget {
  const RegisterScreen({super.key});

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  final _name = TextEditingController();
  final _phone = TextEditingController();
  final _email = TextEditingController();
  final _password = TextEditingController();
  String _role = 'CUSTOMER';
  String _city = 'Lusaka';
  bool _busy = false;

  static const roles = {
    'CUSTOMER': ('I want to order food, rides or send items', Icons.person),
    'BUSINESS': ('I run a shop/restaurant and need bulk supplies delivered', Icons.store),
    'RESTAURANT': ('I own a restaurant or cafe and want to sell on Kalulu', Icons.restaurant),
    'DRIVER': ('I want to drive or deliver with Kalulu', Icons.two_wheeler),
  };

  static const cities = ['Lusaka', 'Ndola', 'Kitwe', 'Kabwe', 'Livingstone', 'Chingola', 'Mufulira',
    'Luanshya', 'Chipata', 'Solwezi', 'Kasama', 'Mansa', 'Mongu', 'Choma'];

  Future<void> _register() async {
    setState(() => _busy = true);
    final res = await safely(
        context,
        () => Api.instance.post('/api/auth/register', {
              'fullName': _name.text.trim(),
              'phone': _phone.text.trim(),
              'email': _email.text.trim().isEmpty ? null : _email.text.trim(),
              'password': _password.text,
              'role': _role,
              'city': _city,
            }));
    if (res != null) {
      await Api.instance.saveLogin(res);
      if (!mounted) return;
      Navigator.of(context).pushAndRemoveUntil(MaterialPageRoute(builder: (_) => homeForRole()), (r) => false);
      return;
    }
    if (mounted) setState(() => _busy = false);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Create account')),
      body: ListView(padding: const EdgeInsets.all(20), children: [
        const Text('I am...', style: TextStyle(fontWeight: FontWeight.bold)),
        ...roles.entries.map((e) => RadioListTile<String>(
              value: e.key,
              groupValue: _role,
              onChanged: (v) => setState(() => _role = v!),
              title: Text(nice(e.key)),
              subtitle: Text(e.value.$1),
              secondary: Icon(e.value.$2),
            )),
        const SizedBox(height: 12),
        TextField(controller: _name, decoration: const InputDecoration(labelText: 'Full name')),
        const SizedBox(height: 12),
        TextField(
            controller: _phone,
            keyboardType: TextInputType.phone,
            decoration: const InputDecoration(labelText: 'Phone number', hintText: '097xxxxxxx')),
        const SizedBox(height: 12),
        TextField(
            controller: _email,
            keyboardType: TextInputType.emailAddress,
            decoration: const InputDecoration(labelText: 'Email (optional)')),
        const SizedBox(height: 12),
        DropdownButtonFormField<String>(
          value: _city,
          decoration: const InputDecoration(labelText: 'City'),
          items: cities.map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
          onChanged: (v) => setState(() => _city = v!),
        ),
        const SizedBox(height: 12),
        TextField(
            controller: _password,
            obscureText: true,
            decoration: const InputDecoration(labelText: 'Password (at least 6 characters)')),
        const SizedBox(height: 20),
        FilledButton(
          onPressed: _busy ? null : _register,
          style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(50)),
          child: _busy ? const CircularProgressIndicator() : const Text('Create account'),
        ),
      ]),
    );
  }
}
