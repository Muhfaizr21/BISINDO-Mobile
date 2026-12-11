class ApiConstants {
  // Supabase Configuration
  static const String supabaseUrl = 'https://kdhsejrotfajtqygkcse.supabase.co';
  static const String supabasePublishableKey =
      'sb_publishable_5WWbMQmB9mEK9-RaSeqnWg_UoBkblXJ';

  // Production Backend API Base URL (Vercel Golang Serverless)
  // Override locally via: --dart-define=API_BASE_URL=http://10.0.2.2:8080
  static const String _envBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'https://bisindo-api.vercel.app',
  );

  static String get backendBaseUrl => _envBaseUrl;

  // Endpoints
  static String get healthEndpoint => '$backendBaseUrl/api/health';
  static String get historyEndpoint => '$backendBaseUrl/api/history';
  static String get learnEndpoint => '$backendBaseUrl/api/learn';
}
