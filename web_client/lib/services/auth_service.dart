import 'dart:convert';
import 'package:http/http.dart' as http;

class SessionResult {
  final bool authenticated;
  final String? email;
  final bool isAdmin;
  final bool hasLicence;

  const SessionResult({
    required this.authenticated,
    this.email,
    this.isAdmin = false,
    this.hasLicence = false,
  });
}

class AuthService {
  static const _baseUrl = 'https://nexstream.uk/api';
  static const _timeout = Duration(seconds: 8);

  Future<SessionResult> checkSession() async {
    try {
      final response = await http
          .get(Uri.parse('$_baseUrl/web_me.php'))
          .timeout(_timeout);

      if (response.statusCode == 200) {
        final body = jsonDecode(response.body) as Map<String, dynamic>;
        return SessionResult(
          authenticated: true,
          email:      body['email']       as String? ?? '',
          isAdmin:    (body['is_admin']   as bool?) ?? false,
          hasLicence: (body['has_licence'] as bool?) ?? false,
        );
      }
      return const SessionResult(authenticated: false);
    } catch (_) {
      return const SessionResult(authenticated: false);
    }
  }
}
