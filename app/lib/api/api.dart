import 'dart:convert';
import 'dart:typed_data';

import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';

import '../config.dart';

class ApiError implements Exception {
  final String message;
  final int status;
  ApiError(this.message, this.status);

  @override
  String toString() => message;
}

/// Talks to the Kalulu backend and remembers who is logged in.
class Api {
  Api._();
  static final Api instance = Api._();

  String? token;
  Map<String, dynamic>? user;

  /// Called after login/registration (used to register the phone for push notifications).
  static Future<void> Function()? onLoggedIn;

  String get role => (user?['role'] ?? '') as String;
  bool get loggedIn => token != null;

  /// Called once when the app starts: restores the saved login.
  Future<void> load() async {
    final prefs = await SharedPreferences.getInstance();
    token = prefs.getString('token');
    final u = prefs.getString('user');
    user = u == null ? null : Map<String, dynamic>.from(jsonDecode(u) as Map);
    if (user == null) token = null;
  }

  Future<void> saveLogin(dynamic auth) async {
    token = auth['token'] as String;
    user = Map<String, dynamic>.from(auth['user'] as Map);
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('token', token!);
    await prefs.setString('user', jsonEncode(user));
    final hook = onLoggedIn;
    if (hook != null) hook().catchError((_) {});
  }

  Future<void> logout() async {
    token = null;
    user = null;
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove('token');
    await prefs.remove('user');
  }

  Uri _uri(String path, Map<String, String>? query) {
    final uri = Uri.parse('${AppConfig.apiBaseUrl}$path');
    return query == null ? uri : uri.replace(queryParameters: query);
  }

  Map<String, String> get _headers => {
        'Content-Type': 'application/json',
        if (token != null) 'Authorization': 'Bearer $token',
      };

  Future<dynamic> get(String path, {Map<String, String>? query}) =>
      _send(() => http.get(_uri(path, query), headers: _headers));

  Future<dynamic> post(String path, [Object? body, Map<String, String>? query]) =>
      _send(() => http.post(_uri(path, query), headers: _headers, body: body == null ? null : jsonEncode(body)));

  Future<dynamic> put(String path, Object body) =>
      _send(() => http.put(_uri(path, null), headers: _headers, body: jsonEncode(body)));

  Future<dynamic> delete(String path) => _send(() => http.delete(_uri(path, null), headers: _headers));

  /// Just the login header, for showing private photos (driver documents, delivery photos).
  Map<String, String> get authHeaders => {if (token != null) 'Authorization': 'Bearer $token'};

  /// Photos uploaded to Kalulu come back as "/api/..." paths; old ones may be full links.
  String fileUrl(String path) => path.startsWith('/') ? '${AppConfig.apiBaseUrl}$path' : path;

  /// Uploads a photo. kind = MENU, RESTAURANT, DRIVER_DOC or DELIVERY_PROOF. Returns {key, url}.
  Future<Map<String, dynamic>> upload(String kind, Uint8List bytes, String filename) async {
    final data = await _send(() async {
      final req = http.MultipartRequest('POST', _uri('/api/files', {'kind': kind}))
        ..headers.addAll(authHeaders)
        ..files.add(http.MultipartFile.fromBytes('file', bytes, filename: filename));
      return http.Response.fromStream(await req.send());
    }, timeout: const Duration(seconds: 60));
    return Map<String, dynamic>.from(data as Map);
  }

  Future<dynamic> _send(Future<http.Response> Function() request,
      {Duration timeout = const Duration(seconds: 25)}) async {
    http.Response r;
    try {
      r = await request().timeout(timeout);
    } catch (_) {
      throw ApiError('Cannot reach the Kalulu server. Check your internet connection.', 0);
    }
    final text = utf8.decode(r.bodyBytes);
    dynamic data;
    try {
      data = text.isEmpty ? null : jsonDecode(text);
    } catch (_) {
      data = null;
    }
    if (r.statusCode >= 200 && r.statusCode < 300) return data;
    if (r.statusCode == 401 && token != null) {
      await logout();
      throw ApiError('Your session has expired. Please log in again.', 401);
    }
    final msg = (data is Map && data['error'] != null) ? data['error'].toString() : 'Something went wrong (${r.statusCode})';
    throw ApiError(msg, r.statusCode);
  }
}
