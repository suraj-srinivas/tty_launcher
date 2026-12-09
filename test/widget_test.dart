import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'package:minimal_home/main.dart';

void main() {
  test('dark palette is true black in this variation', () {
    const dark = Palette(light: false);
    const light = Palette(light: true);

    expect(dark.bg, const Color(0xFF000000));
    expect(dark.fg, const Color(0xFFF7F7F7));
    expect(light.bg, const Color(0xFFF4F2ED));
    expect(light.fg, const Color(0xFF121211));
  });
}
