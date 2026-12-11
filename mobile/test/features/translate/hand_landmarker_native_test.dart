import 'package:camera/camera.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/translate/data/datasources/hand_landmarker_native.dart';
import 'package:mobile/features/translate/domain/services/hand_landmarker_service.dart';
import 'package:mobile/features/translate/presentation/widgets/camera_view_widget.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const channel = MethodChannel('com.example.mobile/hand_landmarker');

  tearDown(() {
    debugDefaultTargetPlatformOverride = null;
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, null);
  });

  group('HandLandmarkerNative bridge tests', () {
    test('parses native initialization success & error diagnostics on Android',
        () async {
      debugDefaultTargetPlatformOverride = TargetPlatform.android;
      final service = HandLandmarkerPlaceholderDataSource();

      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, (MethodCall call) async {
        if (call.method == 'initialize') {
          return {'initialized': true, 'delegate': 'CPU', 'error': null};
        }
        return null;
      });

      await service.initialize();
      expect(service.isInitialized, isTrue);
      expect(service.initializationError, isNull);

      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, (MethodCall call) async {
        if (call.method == 'initialize') {
          return {
            'initialized': false,
            'delegate': null,
            'error': 'Asset open failed',
          };
        }
        return null;
      });

      await service.initialize();
      expect(service.isInitialized, isFalse);
      expect(service.initializationError, equals('Asset open failed'));
    });

    test('serializes YUV420 HandFrameInput and decodes 21 landmarks from native',
        () async {
      debugDefaultTargetPlatformOverride = TargetPlatform.android;
      final service = HandLandmarkerPlaceholderDataSource();
      Map<dynamic, dynamic>? sentArgs;

      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, (MethodCall call) async {
        if (call.method == 'detectFrame') {
          sentArgs = call.arguments as Map<dynamic, dynamic>;
          final landmarks = List.generate(
            21,
            (i) => {'x': 0.2 + i * 0.01, 'y': 0.3 + i * 0.01, 'z': -0.02},
          );
          return {
            'initialized': true,
            'error': null,
            'hands': [
              {
                'handedness': 'Right',
                'confidence': 0.96,
                'landmarks': landmarks,
              },
            ],
          };
        }
        return null;
      });

      final frame = HandFrameInput(
        width: 640,
        height: 480,
        rotationDegrees: 270,
        format: 'yuv420',
        planes: [
          Uint8List(640 * 480),
          Uint8List(320 * 240),
          Uint8List(320 * 240),
        ],
        bytesPerRow: const [640, 320, 320],
        bytesPerPixel: const [1, 1, 1],
      );

      final results = await service.detect(frame);
      expect(sentArgs, isNotNull);
      expect(sentArgs!['width'], equals(640));
      expect(sentArgs!['height'], equals(480));
      expect(sentArgs!['rotationDegrees'], equals(270));
      expect(sentArgs!['format'], equals('yuv420'));

      expect(results, hasLength(1));
      expect(results.first.handedness, equals('Right'));
      expect(results.first.score, closeTo(0.96, 0.001));
      expect(results.first.landmarks, hasLength(21));
      expect(results.first.landmarks.first.x, closeTo(0.2, 0.0001));
    });

    test('CameraViewWidget.resolveRotationDegrees handles front/back sensors',
        () {
      const frontCam = CameraDescription(
        name: '1',
        lensDirection: CameraLensDirection.front,
        sensorOrientation: 270,
      );
      const backCam = CameraDescription(
        name: '0',
        lensDirection: CameraLensDirection.back,
        sensorOrientation: 90,
      );

      // Landscape 640x480 sensor buffer in portraitUp
      expect(
        CameraViewWidget.resolveRotationDegrees(
          frontCam,
          DeviceOrientation.portraitUp,
          640,
          480,
        ),
        equals(270),
      );
      expect(
        CameraViewWidget.resolveRotationDegrees(
          backCam,
          DeviceOrientation.portraitUp,
          640,
          480,
        ),
        equals(90),
      );

      // LandscapeLeft (90 CCW) alignment
      expect(
        CameraViewWidget.resolveRotationDegrees(
          frontCam,
          DeviceOrientation.landscapeLeft,
          640,
          480,
        ),
        equals(0),
      );
      expect(
        CameraViewWidget.resolveRotationDegrees(
          backCam,
          DeviceOrientation.landscapeLeft,
          640,
          480,
        ),
        equals(0),
      );

      // Pre-rotated portrait buffer (height > width) avoids double rotation
      expect(
        CameraViewWidget.resolveRotationDegrees(
          frontCam,
          DeviceOrientation.portraitUp,
          480,
          640,
        ),
        equals(0),
      );
    });
  });
}
