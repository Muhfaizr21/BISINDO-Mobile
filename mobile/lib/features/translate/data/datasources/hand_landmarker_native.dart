import 'dart:developer' as dev;
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import '../../domain/services/hand_landmarker_service.dart';

class HandLandmarkerPlaceholderDataSource implements HandLandmarkerService {
  static const MethodChannel _channel = MethodChannel(
    'com.example.mobile/hand_landmarker',
  );

  bool _isInitialized = false;
  String? _initializationError;

  @override
  bool get isInitialized => _isInitialized;

  @override
  String? get initializationError => _initializationError;

  @override
  Future<void> initialize() async {
    if (defaultTargetPlatform != TargetPlatform.android) {
      _isInitialized = true;
      _initializationError = null;
      return;
    }

    try {
      final rawResult = await _channel.invokeMethod<dynamic>('initialize');
      if (rawResult is Map) {
        _isInitialized = rawResult['initialized'] == true;
        _initializationError = rawResult['error'] as String?;
      } else if (rawResult is bool) {
        _isInitialized = rawResult;
        _initializationError = rawResult ? null : 'MediaPipe gagal diinisialisasi';
      } else {
        _isInitialized = false;
        _initializationError = 'Respons inisialisasi MediaPipe tidak valid';
      }
    } on MissingPluginException {
      _isInitialized = false;
      _initializationError = null;
    } catch (e) {
      dev.log(
        'Native HandLandmarker init failed: $e',
        name: 'HandLandmarkerNative',
      );
      _isInitialized = false;
      _initializationError = e.toString();
    }
  }

  @override
  Future<List<HandLandmarkerResult>> detect(dynamic imageInput) async {
    if (imageInput is! HandFrameInput ||
        defaultTargetPlatform != TargetPlatform.android) {
      return const [];
    }

    try {
      final rawResponse = await _channel.invokeMethod<dynamic>(
        'detectFrame',
        <String, dynamic>{
          'width': imageInput.width,
          'height': imageInput.height,
          'rotationDegrees': imageInput.rotationDegrees,
          'format': imageInput.format,
          'planes': imageInput.planes,
          'bytesPerRow': imageInput.bytesPerRow,
          'bytesPerPixel': imageInput.bytesPerPixel,
        },
      );

      final List<dynamic>? rawHands;
      if (rawResponse is Map) {
        if (rawResponse.containsKey('initialized')) {
          _isInitialized = rawResponse['initialized'] == true;
        }
        final runtimeError = rawResponse['error'] as String?;
        if (runtimeError != null && runtimeError.isNotEmpty) {
          _initializationError = runtimeError;
        } else if (_isInitialized) {
          _initializationError = null;
        }
        rawHands = rawResponse['hands'] as List<dynamic>?;
      } else if (rawResponse is List) {
        _isInitialized = true;
        rawHands = rawResponse;
      } else {
        rawHands = null;
      }

      if (rawHands == null || rawHands.isEmpty) return const [];

      final results = <HandLandmarkerResult>[];
      for (final rawHand in rawHands) {
        if (rawHand is! Map) continue;
        final handedness = (rawHand['handedness'] as String?) ?? 'Right';
        final confidence = (rawHand['confidence'] as num?)?.toDouble() ?? 0.95;
        final rawLandmarks = rawHand['landmarks'];
        if (rawLandmarks is! List || rawLandmarks.length < 21) continue;

        final points = <LandmarkPoint>[];
        for (final pt in rawLandmarks) {
          if (pt is! Map) continue;
          points.add(
            LandmarkPoint(
              x: (pt['x'] as num).toDouble(),
              y: (pt['y'] as num).toDouble(),
              z: (pt['z'] as num?)?.toDouble() ?? 0.0,
            ),
          );
        }

        if (points.length >= 21) {
          results.add(
            HandLandmarkerResult(
              landmarks: points,
              handedness: handedness,
              score: confidence,
            ),
          );
        }
      }

      return results;
    } on MissingPluginException {
      return const [];
    } catch (e) {
      dev.log(
        'Native HandLandmarker detect error: $e',
        name: 'HandLandmarkerNative',
      );
      return const [];
    }
  }

  @override
  Future<void> dispose() async {
    _isInitialized = false;
    _initializationError = null;
    if (defaultTargetPlatform != TargetPlatform.android) return;
    try {
      await _channel.invokeMethod<void>('dispose');
    } on MissingPluginException {
      // Ignored in unit tests / unsupported embedders.
    } catch (_) {}
  }
}
