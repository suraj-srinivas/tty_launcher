import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// Guards the handoff docs against code drift. If this fails, update
/// `AGENTS.md` / `README.md` in the same commit rather than loosening the test.
void main() {
  final mainDart = File('lib/main.dart').readAsStringSync();
  final agents = File('AGENTS.md').readAsStringSync();
  final readme = File('README.md').readAsStringSync();
  final kotlin = File(
    'android/app/src/main/kotlin/dev/ssrinivas/minimal_home/MainActivity.kt',
  ).readAsStringSync();
  final pubspec = File('pubspec.yaml').readAsStringSync();

  final agentsCompact = agents.replaceAll(RegExp(r'\s+'), '');
  final readmeCompact = readme.replaceAll(RegExp(r'\s+'), '');

  test('every terminal preset is documented', () {
    final ids = RegExp(r"id: '([a-z0-9]+)'")
        .allMatches(mainDart)
        .map((match) => match.group(1)!)
        .toSet();
    expect(ids, isNotEmpty);

    for (final id in ids) {
      expect(
        agents.contains('`$id`'),
        isTrue,
        reason: 'AGENTS.md does not document preset `$id`',
      );
      expect(
        readme.contains('`$id`'),
        isTrue,
        reason: 'README.md does not document preset `$id`',
      );
    }
  });

  test('every platform channel method is documented', () {
    final methods = RegExp(r'"([a-zA-Z]+)" ->')
        .allMatches(kotlin)
        .map((match) => match.group(1)!)
        .toSet();
    expect(methods, isNotEmpty);

    for (final method in methods) {
      expect(
        agents.contains('`$method`'),
        isTrue,
        reason: 'AGENTS.md does not document channel method $method',
      );
      expect(
        readme.contains('`$method`'),
        isTrue,
        reason: 'README.md does not document channel method $method',
      );
    }
  });

  test('every bundled font is documented', () {
    final families = pubspec
        .split('\n')
        .where((line) => !line.trimLeft().startsWith('#'))
        .map((line) => RegExp(r'family:\s*(\w+)').firstMatch(line))
        .whereType<RegExpMatch>()
        .map((match) => match.group(1)!)
        .toSet();
    expect(families, isNotEmpty);

    for (final family in families) {
      expect(
        agentsCompact.contains(family),
        isTrue,
        reason: 'AGENTS.md does not mention font family $family',
      );
      expect(
        readmeCompact.contains(family),
        isTrue,
        reason: 'README.md does not mention font family $family',
      );
    }
  });

  test('action icons and their attribution exist', () {
    const icons = [
      'phone.png',
      'camera.png',
      'settings.png',
      'enter.png',
      'arrow_up.png',
      'arrow_down.png',
      'arrow_left.png',
      'arrow_right.png',
    ];
    for (final icon in icons) {
      expect(
        File('assets/icons/$icon').existsSync(),
        isTrue,
        reason: 'missing assets/icons/$icon',
      );
    }
    expect(File('assets/icons/NOTICE.md').existsSync(), isTrue);
    expect(agents.contains('Lucide'), isTrue);
    expect(readme.contains('Lucide'), isTrue);
  });

  test('package id and docs cross-link stay accurate', () {
    expect(mainDart.contains('dev.ssrinivas/minimal'), isTrue);
    expect(agents.contains('dev.ssrinivas.minimal_home'), isTrue);
    expect(readme.contains('dev.ssrinivas.minimal_home'), isTrue);
    expect(readme.contains('AGENTS.md'), isTrue);
    expect(agents.contains('README'), isTrue);
  });
}
