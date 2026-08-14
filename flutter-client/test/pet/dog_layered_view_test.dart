import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/pet/animation/dog/dog_animation_presentation.dart';
import 'package:virtual_ai_pet/pet/animation/dog/dog_asset_registry_v2.dart';
import 'package:virtual_ai_pet/pet/animation/dog/dog_layered_view.dart';
import 'package:virtual_ai_pet/pet/visual/dog_visual_state.dart';

void main() {
  test(
    'runtime layers are aligned 1024 RGBA images with transparency',
    () async {
      for (final path in DogAssetRegistryV2.runtimeAssets.where(
        (path) => path.endsWith('.png'),
      )) {
        final data = await rootBundle.load(path);
        final codec = await ui.instantiateImageCodec(
          data.buffer.asUint8List(data.offsetInBytes, data.lengthInBytes),
        );
        final frame = await codec.getNextFrame();
        final image = frame.image;
        expect(image.width, 1024, reason: path);
        expect(image.height, 1024, reason: path);
        final rgba = await image.toByteData(format: ui.ImageByteFormat.rawRgba);
        expect(rgba, isNotNull, reason: path);
        final bytes = rgba!.buffer.asUint8List();
        final alpha = <int>{};
        for (var index = 3; index < bytes.length; index += 4) {
          alpha.add(bytes[index]);
          if (alpha.contains(0) && alpha.any((value) => value > 0)) break;
        }
        expect(alpha, contains(0), reason: '$path must retain transparency');
        expect(
          alpha.any((value) => value > 0),
          isTrue,
          reason: '$path must retain visible pixels',
        );
        image.dispose();
        codec.dispose();
      }
    },
  );

  testWidgets('state heads are real layered assets rather than one raster', (
    tester,
  ) async {
    await _pump(tester, _presentation(DogVisualState.neutral));
    expect(find.byKey(const Key('dog-v2-layer-head-neutral')), findsOneWidget);
    expect(
      find.byKey(const Key('dog-v2-layer-reference-body')),
      findsOneWidget,
    );
    expect(find.byKey(const Key('dog-v2-layer-tail')), findsNothing);

    await _pump(tester, _presentation(DogVisualState.happy));
    expect(find.byKey(const Key('dog-v2-layer-head-happy')), findsOneWidget);
    expect(find.byKey(const Key('dog-v2-layer-head-neutral')), findsNothing);

    await _pump(tester, _presentation(DogVisualState.worried));
    expect(find.byKey(const Key('dog-v2-layer-head-worried')), findsOneWidget);

    await _pump(tester, _presentation(DogVisualState.sleepy));
    expect(find.byKey(const Key('dog-v2-layer-head-sleepy')), findsOneWidget);
  });

  testWidgets('blink and talking alter visible DOG layers', (tester) async {
    await _pump(
      tester,
      _presentation(DogVisualState.neutral, blinkProgress: 0),
    );
    expect(_opacity(tester, 'dog-v2-blink-layer'), 0);

    await _pump(
      tester,
      _presentation(DogVisualState.neutral, blinkProgress: .45),
    );
    expect(_opacity(tester, 'dog-v2-blink-layer'), 1);

    await _pump(
      tester,
      _presentation(
        DogVisualState.neutral,
        talking: true,
        talkingProgress: .12,
      ),
    );
    expect(_opacity(tester, 'dog-v2-talking-layer'), 1);

    await _pump(
      tester,
      _presentation(DogVisualState.neutral, talking: true, talkingProgress: .3),
    );
    expect(_opacity(tester, 'dog-v2-talking-layer'), 0);
  });

  testWidgets('tap transform is independent from persistent breathing', (
    tester,
  ) async {
    await _pump(
      tester,
      _presentation(
        DogVisualState.neutral,
        persistentProgress: .25,
        tapProgress: 0,
      ),
    );
    final before = _matrix(tester, 'pet-body-transform');

    await _pump(
      tester,
      _presentation(
        DogVisualState.neutral,
        persistentProgress: .25,
        tapProgress: .5,
      ),
    );
    final peak = _matrix(tester, 'pet-body-transform');
    expect(peak.storage, isNot(orderedEquals(before.storage)));
  });

  testWidgets(
    'layer failure falls back to the V2 reference then generic icon',
    (tester) async {
      await _pumpWithBundle(
        tester,
        _SelectiveAssetBundle(failRuntimeLayers: true),
      );
      expect(
        find.byKey(const Key('dog-v2-layer-reference-fallback')),
        findsOneWidget,
      );

      await _pumpWithBundle(
        tester,
        _SelectiveAssetBundle(failRuntimeLayers: true, failReference: true),
      );
      expect(find.byKey(const Key('dog-v2-generic-fallback')), findsOneWidget);
    },
  );

  testWidgets('neutral happy worried sleepy and open mouth differ in pixels', (
    tester,
  ) async {
    final captures = <String, Uint8List>{};
    for (final entry in <String, DogAnimationPresentation>{
      'neutral': _presentation(DogVisualState.neutral),
      'happy': _presentation(DogVisualState.happy),
      'worried': _presentation(DogVisualState.worried),
      'sleepy': _presentation(DogVisualState.sleepy),
      'talking': _presentation(
        DogVisualState.neutral,
        talking: true,
        talkingProgress: .12,
      ),
      'blink': _presentation(DogVisualState.neutral, blinkProgress: .45),
    }.entries) {
      await _pump(tester, entry.value);
      captures[entry.key] = await _capture(tester);
    }

    for (final name in ['happy', 'worried', 'sleepy', 'talking', 'blink']) {
      final changed = _differentBytes(captures['neutral']!, captures[name]!);
      expect(changed, greaterThan(800), reason: 'neutral vs $name');
    }
  });
}

DogAnimationPresentation _presentation(
  DogVisualState state, {
  bool talking = false,
  double persistentProgress = 0,
  double blinkProgress = 0,
  double talkingProgress = 0,
  double tapProgress = 0,
}) => DogAnimationPresentation(
  visualState: state,
  intensity: DogReactionIntensity.fresh,
  talking: talking,
  ambientTone: DogAmbientTone.day,
  persistentProgress: persistentProgress,
  blinkProgress: blinkProgress,
  talkingProgress: talkingProgress,
  tapProgress: tapProgress,
);

Future<void> _pump(
  WidgetTester tester,
  DogAnimationPresentation presentation,
) async {
  await tester.pumpWidget(
    MaterialApp(
      home: Scaffold(
        body: Center(
          child: RepaintBoundary(
            key: const Key('capture'),
            child: SizedBox.square(
              dimension: 240,
              child: DogLayeredView(
                presentation: presentation,
                size: 240,
                showContactShadow: true,
              ),
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pump(const Duration(milliseconds: 220));
  expect(tester.takeException(), isNull);
}

Future<void> _pumpWithBundle(WidgetTester tester, AssetBundle bundle) async {
  await tester.pumpWidget(
    DefaultAssetBundle(
      bundle: bundle,
      child: MaterialApp(
        home: Scaffold(
          body: Center(
            child: SizedBox.square(
              dimension: 240,
              child: DogLayeredView(
                presentation: _presentation(DogVisualState.neutral),
                size: 240,
              ),
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 240));
  await tester.pump();
}

double _opacity(WidgetTester tester, String key) =>
    tester.widget<Opacity>(find.byKey(Key(key))).opacity;

Matrix4 _matrix(WidgetTester tester, String key) =>
    tester.widget<Transform>(find.byKey(Key(key))).transform.clone();

Future<Uint8List> _capture(WidgetTester tester) async {
  final boundary = tester.renderObject<RenderRepaintBoundary>(
    find.byKey(const Key('capture')),
  );
  final bytes = await tester.runAsync(() async {
    final image = await boundary.toImage(pixelRatio: 1);
    final data = await image.toByteData(format: ui.ImageByteFormat.rawRgba);
    image.dispose();
    return data!.buffer.asUint8List();
  });
  return bytes!;
}

int _differentBytes(Uint8List left, Uint8List right) {
  expect(left.length, right.length);
  var different = 0;
  for (var index = 0; index < left.length; index++) {
    if ((left[index] - right[index]).abs() > 8) different++;
  }
  return different;
}

class _SelectiveAssetBundle extends CachingAssetBundle {
  _SelectiveAssetBundle({
    this.failRuntimeLayers = false,
    this.failReference = false,
  });

  final bool failRuntimeLayers;
  final bool failReference;

  @override
  Future<ByteData> load(String key) {
    if (failReference && key == DogAssetRegistryV2.reference) {
      return Future<ByteData>.error(FlutterError('missing V2 reference'));
    }
    if (failRuntimeLayers &&
        key.startsWith(DogAssetRegistryV2.root) &&
        key != DogAssetRegistryV2.reference) {
      return Future<ByteData>.error(FlutterError('missing V2 layer'));
    }
    return rootBundle.load(key);
  }
}
