import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'package:minimal_home/main.dart';

void main() {
  test('dark palette is the sampled slate theme', () {
    const dark = Palette(light: false);
    const light = Palette(light: true);

    // Sampled from the reference home screen.
    expect(dark.bg, const Color(0xFF264653));
    expect(dark.fg, const Color(0xFFF9FAFA));
    expect(light.bg, const Color(0xFFF4F2ED));
    expect(light.fg, const Color(0xFF121211));
  });
}
