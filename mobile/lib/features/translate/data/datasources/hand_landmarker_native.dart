import 'dart:developer' as dev;
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import '../../domain/services/hand_landmarker_service.dart';

class HandLandmarkerPlaceholderDataSource implements HandLandmarkerService {
  static const MethodChannel _channel = MethodChannel(
    'com.example.mobile/hand_landmarker',
  );

  bool _isInitialized = false;

  bool get isInitialized => _isInitialized;

  @override
  Future<void> initialize() async {
    if (defaultTargetPlatform != TargetPlatform.android) {
      _isInitialized = true;
      return;
    }

    try {
      final ok = await _channel.invokeMethod<bool>('initialize');
      _isInitialized = ok ?? false;
    } on MissingPluginException {
      _isInitialized = false;
    } catch (e) {
      dev.log(
        'Native HandLandmarker init failed: $e',
        name: 'HandLandmarkerNative',
      );
      _isInitialized = false;
    }
  }

  @override
  Future<List<HandLandmarkerResult>> detect(dynamic imageInput) async {
    if (imageInput is! HandFrameInput ||
        defaultTargetPlatform != TargetPlatform.android) {
      return const [];
    }

    try {
      final rawHands = await _channel.invokeMethod<List<dynamic>>(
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
    if (defaultTargetPlatform != TargetPlatform.android) return;
    try {
      await _channel.invokeMethod<void>('dispose');
    } on MissingPluginException {
      // Ignored in unit tests / unsupported embedders.
    } catch (_) {}
  }
}
