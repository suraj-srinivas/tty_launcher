import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:minimal_home/main.dart';

/// Search ergonomics: the whole box focuses, the clear target is thumb-sized,
/// and leaving the page drops the filter.
void main() {
  setUp(() {
    SharedPreferences.setMockInitialValues({});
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

  Future<void> pumpLauncher(WidgetTester tester) async {
    final prefs = await SharedPreferences.getInstance();
    await tester.pumpWidget(MinimalApp(prefs: prefs));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));
  }

  Future<void> showApps(WidgetTester tester) async {
    final pageView = tester.widget<PageView>(find.byType(PageView));
    pageView.controller!.jumpToPage(1);
    await tester.pumpAndSettle();
  }

  Finder semantic(String label) => find.byWidgetPredicate(
    (widget) => widget is Semantics && widget.properties.label == label,
    description: 'semantics "$label"',
  );

  testWidgets('tapping anywhere in the box focuses the search field', (
    tester,
  ) async {
    await pumpLauncher(tester);
    await showApps(tester);

    final field = find.byType(TextField);
    expect(tester.widget<TextField>(field).focusNode!.hasFocus, isFalse);

    // The search prompt is outside the TextField itself; the box wrapper must
    // take it. The first '>' is the search prompt, before the list rows.
    await tester.tap(find.text('> ').first);
    await tester.pump();

    expect(tester.widget<TextField>(field).focusNode!.hasFocus, isTrue);

    // Tapping the list should dismiss the keyboard (onTapOutside).
    await tester.tap(find.text('Camera'));
    await tester.pump();
    expect(tester.widget<TextField>(field).focusNode!.hasFocus, isFalse);
  });

  testWidgets('clear target is 44 dp and leaving drops the filter', (
    tester,
  ) async {
    await pumpLauncher(tester);
    await showApps(tester);

    await tester.enterText(find.byType(TextField), 'Chro');
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 50));

    final clear = semantic('clear search');
    expect(clear, findsOneWidget);
    final size = tester.getSize(clear);
    expect(size.width, greaterThanOrEqualTo(44));
    expect(size.height, greaterThanOrEqualTo(44));

    await tester.tap(clear);
    await tester.pump();
    expect(
      tester.widget<TextField>(find.byType(TextField)).controller!.text,
      isEmpty,
    );
    expect(
      tester.widget<TextField>(find.byType(TextField)).focusNode!.hasFocus,
      isTrue,
    );
    expect(find.text('Camera'), findsOneWidget);

    await tester.enterText(find.byType(TextField), 'Chro');
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 50));

    await tester.tap(semantic('left'));
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<TextField>(find.byType(TextField, skipOffstage: false))
          .focusNode!
          .hasFocus,
      isFalse,
    );

    final pageView = tester.widget<PageView>(find.byType(PageView));
    pageView.controller!.jumpToPage(1);
    await tester.pumpAndSettle();

    expect(
      tester.widget<TextField>(find.byType(TextField)).controller!.text,
      isEmpty,
    );
    expect(find.text('Camera'), findsOneWidget);
  });

  testWidgets('pad lifts so enter and down clear the keyboard', (tester) async {
    tester.view.physicalSize = const Size(360, 780);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    await pumpLauncher(tester);
    await showApps(tester);

    final down = semantic('down');
    final before = tester.getRect(down);

    tester.view.viewInsets = const FakeViewPadding(bottom: 300);
    addTearDown(tester.view.resetViewInsets);
    await tester.pump();

    final after = tester.getRect(down);
    // viewInsets 300 - clearance 138 = 162 dp lift.
    expect(before.top - after.top, closeTo(162, 0.01));
    // The keyboard top is at 780 - 300 = 480; down now ends 14 dp above it.
    expect(after.bottom, lessThan(480));
    expect(after.bottom, closeTo(466, 0.01));

    tester.view.resetViewInsets();
    await tester.pump();
    expect(tester.getRect(down).top, closeTo(before.top, 0.01));
  });

  testWidgets('wrapping up from the first app reveals the last', (
    tester,
  ) async {
    await pumpLauncher(tester);
    await showApps(tester);

    final listScroll = find.descendant(
      of: find.byType(ListView),
      matching: find.byType(Scrollable),
    );
    final state = tester.state<ScrollableState>(listScroll);
    expect(state.position.pixels, 0);

    await tester.tap(semantic('up'));
    for (var i = 0; i < 6; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }

    expect(state.position.pixels, closeTo(state.position.maxScrollExtent, 0.1));
  });

  testWidgets('home wrapping up from the first app reveals the last', (
    tester,
  ) async {
    SharedPreferences.setMockInitialValues({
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
    tester.view.physicalSize = const Size(360, 780);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    await pumpLauncher(tester);

    final cardScroll = find.descendant(
      of: find.byType(SingleChildScrollView),
      matching: find.byType(Scrollable),
    );
    final state = tester.state<ScrollableState>(cardScroll);
    expect(state.position.pixels, 0);

    await tester.tap(semantic('up'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 200));
    await tester.pump(const Duration(milliseconds: 200));

    expect(state.position.pixels, greaterThan(0));
  });

  testWidgets('home card caps at ten rows and the pad scrolls the rest', (
    tester,
  ) async {
    SharedPreferences.setMockInitialValues({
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
    tester.view.physicalSize = const Size(360, 780);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    await pumpLauncher(tester);

    final cardScroll = find.descendant(
      of: find.byType(SingleChildScrollView),
      matching: find.byType(Scrollable),
    );
    final state = tester.state<ScrollableState>(cardScroll);
    expect(state.position.maxScrollExtent, greaterThan(0));
    expect(state.position.pixels, 0);

    // Touch is disabled inside the drawer.
    await tester.drag(cardScroll, const Offset(0, -120));
    await tester.pump();
    expect(state.position.pixels, 0);

    for (var i = 0; i < 10; i++) {
      await tester.tap(semantic('down'));
      await tester.pump(const Duration(milliseconds: 200));
    }
    // The reveal callback is scheduled after the frame that selected row 10,
    // then the 140 ms scroll animation needs another frame to run.
    await tester.pump(const Duration(milliseconds: 200));
    await tester.pump(const Duration(milliseconds: 200));

    expect(state.position.pixels, greaterThan(0));
  });
}
