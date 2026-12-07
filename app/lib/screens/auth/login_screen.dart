import 'package:flutter/material.dart';

import '../../api/api.dart';
import '../../main.dart';
import '../../widgets/common.dart';
import 'register_screen.dart';

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final _phone = TextEditingController();
  final _password = TextEditingController();
  bool _busy = false;

  Future<void> _login() async {
    if (_phone.text.trim().isEmpty || _password.text.isEmpty) {
      showSnack(context, 'Enter your phone number and password', error: true);
      return;
    }
    setState(() => _busy = true);
    final res = await safely(context,
        () => Api.instance.post('/api/auth/login', {'phone': _phone.text.trim(), 'password': _password.text}));
    if (res != null) {
      await Api.instance.saveLogin(res);
      if (!mounted) return;
      Navigator.of(context).pushReplacement(MaterialPageRoute(builder: (_) => homeForRole()));
      return;
    }
    if (mounted) setState(() => _busy = false);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: ListView(padding: const EdgeInsets.all(24), children: [
          const SizedBox(height: 40),
          const Icon(Icons.pets, size: 64, color: kaluluOrange),
          const SizedBox(height: 8),
          const Text('Kalulu',
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 34, fontWeight: FontWeight.bold, color: kaluluOrange)),
          const Text('Food, rides & deliveries across Zambia', textAlign: TextAlign.center),
          const SizedBox(height: 40),
          TextField(
            controller: _phone,
            keyboardType: TextInputType.phone,
            decoration: const InputDecoration(labelText: 'Phone number', prefixIcon: Icon(Icons.phone)),
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _password,
            obscureText: true,
            decoration: const InputDecoration(labelText: 'Password', prefixIcon: Icon(Icons.lock)),
            onSubmitted: (_) => _login(),
          ),
          const SizedBox(height: 20),
          FilledButton(
            onPressed: _busy ? null : _login,
            style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(50)),
            child: _busy ? const CircularProgressIndicator() : const Text('Log in'),
          ),
          const SizedBox(height: 12),
          TextButton(
            onPressed: () => Navigator.of(context).push(MaterialPageRoute(builder: (_) => const RegisterScreen())),
            child: const Text('New to Kalulu? Create an account'),
          ),
        ]),
      ),
    );
  }
}
