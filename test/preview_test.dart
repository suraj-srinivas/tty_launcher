import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:minimal_home/main.dart';

/// Renders the launcher offscreen at Galaxy S24 proportions so the layout can be
/// reviewed without the phone. Writes PNGs to /tmp/opencode/previews/.
///
///   flutter test test/preview_test.dart
/// Locate the SDK without baking this machine's home directory into the test.
String _flutterRoot() {
  final env = Platform.environment['FLUTTER_ROOT'];
  if (env != null && env.isNotEmpty) return env;
  // dart lives at <flutter>/bin/cache/dart-sdk/bin/dart
  final exe = File(Platform.resolvedExecutable);
  return exe.parent.parent.parent.parent.parent.path;
}

void main() {
  final previewKey = GlobalKey();

  setUp(() async {
    SharedPreferences.setMockInitialValues({
      'terminal_style': 'ubuntu',
      'favorites_seed': 2,
      'favorites': [
        'com.google.android.calendar',
        'com.whatsapp',
        'com.google.android.apps.maps',
        'com.google.android.gm',
        'com.spotify.music',
        'com.google.android.apps.bard',
        'com.anthropic.claude',
        'xyz.chatboxapp.chatbox',
        'com.android.settings',
        'com.Slack',
        'com.samsung.android.messaging',
      ],
    });
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(
          const MethodChannel('dev.ssrinivas/minimal'),
          (call) async {
            switch (call.method) {
              case 'getApps':
                return const [
                  {
                    'package': 'com.google.android.calendar',
                    'label': 'Calendar',
                  },
                  {'package': 'com.whatsapp', 'label': 'WhatsApp'},
                  {'package': 'com.google.android.apps.maps', 'label': 'Maps'},
                  {'package': 'com.google.android.gm', 'label': 'Gmail'},
                  {'package': 'com.spotify.music', 'label': 'Spotify'},
                  {
                    'package': 'com.google.android.apps.bard',
                    'label': 'Gemini',
                  },
                  {'package': 'com.anthropic.claude', 'label': 'Claude'},
                  {'package': 'xyz.chatboxapp.chatbox', 'label': 'Chatbox'},
                  {'package': 'com.samsung.android.dialer', 'label': 'Phone'},
                  {'package': 'com.sec.android.app.camera', 'label': 'Camera'},
                  {'package': 'com.android.chrome', 'label': 'Chrome'},
                  {'package': 'com.android.settings', 'label': 'Settings'},
                  {'package': 'com.Slack', 'label': 'Slack'},
                  {
                    'package': 'com.samsung.android.messaging',
                    'label': 'Messages',
                  },
                ];
              case 'batteryStatus':
                return {'level': 72, 'charging': true};
              case 'launch':
                return true;
              case 'openHomeSettings':
                return true;
            }
            return null;
          },
        );
  });

  Future<void> capture(WidgetTester tester, String name) async {
    await tester.runAsync(() async {
      final boundary = tester.renderObject<RenderRepaintBoundary>(
        find.byKey(previewKey),
      );
      final image = await boundary.toImage(pixelRatio: 2.6);
      final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
      final dir = Directory('/tmp/opencode/previews');
      await dir.create(recursive: true);
      await File('${dir.path}/$name.png')
          .writeAsBytes(bytes!.buffer.asUint8List());
    });
  }

  testWidgets('previews', (tester) async {
    tester.view.physicalSize = const Size(360, 780);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final fontDir = Directory(
      '${_flutterRoot()}/bin/cache/artifacts/material_fonts',
    );
    final roboto = File('${fontDir.path}/Roboto-Regular.ttf');
    final icons = File('${fontDir.path}/MaterialIcons-Regular.otf');

    await tester.runAsync(() async {
      final ubuntuMono = File('assets/fonts/UbuntuMono-Regular.ttf');
      if (ubuntuMono.existsSync()) {
        final loader = FontLoader('UbuntuMono')
          ..addFont(
            Future.value(ByteData.sublistView(ubuntuMono.readAsBytesSync())),
          );
        await loader.load();
      }
      if (roboto.existsSync()) {
        final loader = FontLoader('Roboto')
          ..addFont(
            Future.value(ByteData.sublistView(roboto.readAsBytesSync())),
          );
        await loader.load();
      }
      if (icons.existsSync()) {
        final iconLoader = FontLoader(
          'MaterialIcons',
        )..addFont(Future.value(ByteData.sublistView(icons.readAsBytesSync())));
        await iconLoader.load();
      }
    });

    final prefs = await SharedPreferences.getInstance();
    await tester.pumpWidget(
      RepaintBoundary(
        key: previewKey,
        child: MinimalApp(prefs: prefs),
      ),
    );
    await tester.pump();
    // Image.asset decoding is real async; warm the eight masks before the
    // first capture so the keys are not blank in the preview.
    await tester.runAsync(() async {
      final context = tester.element(find.byType(PageView));
      for (final asset in const [
        'assets/icons/arrow_up.png',
        'assets/icons/arrow_right.png',
        'assets/icons/arrow_down.png',
        'assets/icons/arrow_left.png',
        'assets/icons/enter.png',
        'assets/icons/phone.png',
        'assets/icons/camera.png',
        'assets/icons/settings.png',
      ]) {
        await precacheImage(AssetImage(asset), context);
      }
    });
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    await capture(tester, 'home');

    // PageView gestures are disabled on purpose; drive the controller instead.
    final pageView = tester.widget<PageView>(find.byType(PageView));
    pageView.controller!.jumpToPage(1);
    await tester.pumpAndSettle();
    await capture(tester, 'apps');

    await tester.enterText(find.byType(TextField), 'c');
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 50));
    await capture(tester, 'search');

    await tester.pumpWidget(const SizedBox.shrink());
  });
}
